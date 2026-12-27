"""Download the archives selected by Waystone's generated catalog and GithubReleaseArchive."""

import argparse
import concurrent.futures
import hashlib
import json
import os
import re
import shutil
import subprocess
import tempfile
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BUNDLED = ROOT / "universalTrackerRuntime/build/staged-python/bundled-apworlds"


def records(name):
    return json.loads((ROOT / name).read_text())


def sources():
    overrides = {
        (r["githubUrl"], r.get("assetName")): r for r in records("imports.json")
    }
    for name, ext in [("packs.json", ".zip"), ("worlds.json", ".apworld")]:
        for row in records(name):
            url = row["githubUrl"]
            override = overrides.get(
                (url, row.get("assetName")), overrides.get((url, None), {})
            )
            yield dict(
                row,
                extension=ext,
                repository=url.removeprefix("https://github.com/"),
                **{
                    k: override[k]
                    for k in ("unavailableReason", "bundledWorldDirectory")
                    if k in override
                },
            )


def metadata(endpoint):
    for attempt in range(3):
        result = subprocess.run(
            ["gh", "api", "--cache", "10m", endpoint],
            check=False,
            capture_output=True,
            text=True,
            timeout=90,
        )
        if not result.returncode:
            return json.loads(result.stdout)
        if "404" in result.stderr or attempt == 2:
            raise ValueError(result.stderr.strip())
        time.sleep(3 * (attempt + 1))


def select(row, fallbacks=False):
    repo, ext = row["repository"], row["extension"]
    exact = row.get("assetName")
    tag = row.get("releaseTag")
    if commit := row.get("sourceCommit"):
        if tag or not re.fullmatch("[0-9a-f]{40}", commit):
            raise ValueError("Invalid source commit")
        row["version"] = commit
        if ext == ".zip" and not exact:
            row["url"] = f"https://api.github.com/repos/{repo}/zipball/{commit}"
            return commit[:12] + "-source.zip"
        if (
            ext == ".apworld"
            and exact
            and re.fullmatch(r"[A-Za-z0-9_.-]+\.apworld", exact)
        ):
            row["url"] = f"https://raw.githubusercontent.com/{repo}/{commit}/{exact}"
            return exact
        raise ValueError("Invalid source archive")
    endpoint = f"repos/{repo}/releases"
    if tag:
        release = metadata(f"{endpoint}/tags/{tag}")
    else:
        releases = [r for r in metadata(endpoint) if not r["draft"]]
        release = next((r for r in releases if not r["prerelease"]), None)
        if not release and fallbacks and releases:
            row["fallback"] = "No stable release. Tested prerelease separately."
            release = releases[0]
        if not release and fallbacks and not exact and ext == ".zip":
            commit = metadata(f"repos/{repo}/commits?per_page=1")[0]["sha"]
            row.update(
                version=commit,
                url=f"https://api.github.com/repos/{repo}/zipball/{commit}",
                fallback="No releases. Tested default branch snapshot separately.",
            )
            return commit[:12] + "-source.zip"
        if not release:
            raise ValueError("No stable release")
    if fallbacks and exact and not tag:

        def matches(candidate):
            return any(a["name"].lower() == exact.lower() for a in candidate["assets"])

        if not matches(release):
            previous = next((r for r in releases if matches(r)), None)
            if previous:
                row["fallback"] = (
                    f"{release['tag_name']} lacks {exact}. Tested newest matching release separately."
                )
                release = previous
    row["version"] = release["tag_name"]

    def priority(asset):
        name = asset["name"].lower()
        return 0 if "poptracker" in name else 1 if "tracker" in name else 2

    candidates = [
        a
        for a in release["assets"]
        if (
            a["name"].lower() == exact.lower()
            if exact
            else a["name"].lower().endswith(ext)
        )
    ]
    if candidates:
        asset = min(candidates, key=priority)
        row.update(url=asset["browser_download_url"], digest=asset.get("digest"))
        return asset["name"]
    if not exact and ext == ".zip" and release.get("zipball_url"):
        row["url"] = release["zipball_url"]
        return row["version"] + "-source.zip"
    raise ValueError(f"Release lacks {exact or ext}")


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def download(row, directory, fallbacks=False):
    repo = row["repository"]
    try:
        if row.get("unavailableReason"):
            return
        if not re.fullmatch(r"[\w.-]+/[\w.-]+", repo):
            raise ValueError("Invalid repository")
        bundled = row.get("bundledWorldDirectory")
        name = row["assetName"] if bundled else select(row, fallbacks)
        target = directory / (
            repo.replace("/", "-") + "-" + re.sub(r"[/\\]", "_", name)
        )
        with tempfile.TemporaryDirectory(dir=directory) as temp:
            archive = Path(temp) / ("archive" + row["extension"])
            if bundled:
                shutil.copyfile(BUNDLED / name, archive)
            else:
                result = subprocess.run(
                    [
                        "curl",
                        "--proto",
                        "=https",
                        "-fsSL",
                        "--retry",
                        "3",
                        "--max-time",
                        "180",
                        "--max-filesize",
                        "1073741824",
                        "-o",
                        str(archive),
                        row["url"],
                    ],
                    check=False,
                    capture_output=True,
                    text=True,
                )
                if result.returncode:
                    raise ValueError(result.stderr.strip())
            digest = sha(archive)
            if row.get("digest") and row["digest"] != "sha256:" + digest:
                raise ValueError("Release digest mismatch")
            if not zipfile.is_zipfile(archive):
                raise ValueError("Invalid ZIP container")
            if target.exists() and sha(target) != digest:
                target = directory / (
                    repo.replace("/", "-") + "-~" + digest[:12] + "~" + Path(name).name
                )
            try:
                os.link(archive, target)
            except FileExistsError:
                if sha(target) != digest:
                    raise ValueError("Conflicting filename")
            row.update(file=target.name, sha256=digest)
    except (ValueError, OSError, subprocess.TimeoutExpired) as error:
        row["error"] = str(error)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("exclude", nargs="*")
    parser.add_argument(
        "--fallbacks",
        action="store_true",
        help="Try prereleases, unreleased ZIP snapshots, or older exact assets on selection failure",
    )
    args = parser.parse_args()
    args.directory.mkdir(parents=True, exist_ok=True)
    rows = [r for r in sources() if r["repository"] not in args.exclude]
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        jobs = {
            pool.submit(download, row, args.directory, args.fallbacks): row
            for row in rows
        }
        for job in concurrent.futures.as_completed(jobs):
            job.result()
            print(json.dumps(jobs[job]), flush=True)
    return int(any("error" in row or "fallback" in row for row in rows))


if __name__ == "__main__":
    raise SystemExit(main())
