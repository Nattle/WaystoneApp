"""Publish one verified mobile release to WaystoneApp from the release workflow."""

import argparse
import json
import os
from pathlib import Path
import re
import stat
import subprocess
import sys
import tempfile
import zipfile

from mobile_smoke import PUBLIC, digest, release_number
from public_source import PRIVATE_VALIDATION

ROOT = Path(__file__).resolve().parents[1]
REMOTE = f"https://github.com/{PUBLIC}.git"
INDEX = ".waystone-source.json"
GIT = ["git", "-c", "credential.helper=", "-c", "credential.helper=!gh auth git-credential"]


def git(directory, *args, data=None):
    return subprocess.check_output([*GIT, *args], cwd=directory, input=data).decode().rstrip("\n")


def tree(directory, ref):
    entries = git(directory, "ls-tree", "-rz", ref).split("\0")
    files = {}
    for item in filter(None, entries):
        entry, path = item.split("\t", 1)
        files[path] = entry
    return files


def source_files(commit):
    files = {
        path: entry for path, entry in tree(ROOT, commit).items()
        if not path.startswith((PRIVATE_VALIDATION, ".github/"))
    }
    if INDEX in files:
        raise ValueError(f"{INDEX} is reserved for the public repository")
    return files


def inventory(tag, files):
    return {"tag": tag, "files": sorted(files)}


def stage_source(repo, tag, archive, files):
    # The clone has no checkout. Only validated ZIP entries ever touch its working tree.
    previous = tree(repo, "HEAD")
    managed = set()
    if INDEX in previous:
        managed = set(json.loads(git(repo, "show", f"HEAD:{INDEX}"))["files"])
        if not managed <= previous.keys() or any(path.startswith(".github/") for path in managed):
            raise ValueError("Invalid WaystoneApp source inventory")
    git(repo, "read-tree", "HEAD")
    if managed:
        git(repo, "update-index", "--force-remove", "-z", "--stdin",
            data=b"".join(path.encode() + b"\0" for path in sorted(managed)))
    with zipfile.ZipFile(archive) as bundle:
        for path in files:
            info = bundle.getinfo(path)
            output = Path(bundle.extract(info, repo))
            if info.external_attr >> 16 & stat.S_IXUSR:
                output.chmod(0o755)
    (repo / INDEX).write_text(json.dumps(inventory(tag, files), indent=2) + "\n")
    git(repo, "--literal-pathspecs", "add", "-f", "--pathspec-from-file=-", "--pathspec-file-nul",
        data=b"".join(path.encode() + b"\0" for path in [*files, INDEX]))
    staged = git(repo, "write-tree")
    actual = tree(repo, staged)
    retained = {p: entry for p, entry in previous.items() if p not in managed and p != INDEX}
    actual.pop(INDEX)
    if actual != (retained | files):
        raise ValueError("Public tree differs from the checked source or would remove public-only files")
    subprocess.run([sys.executable, ROOT / "scripts/check-public-source.py", "--history"],
                   cwd=repo, check=True)
    return staged


def publish_source(repo, tag, archive, files):
    tags = git(repo, "tag", "--list").splitlines()
    if tag in tags:
        ref = f"refs/tags/{tag}"
        git(repo, "merge-base", "--is-ancestor", ref, "HEAD")
        published = tree(repo, ref)
        if (INDEX not in published or
                json.loads(git(repo, "show", f"{ref}:{INDEX}")) != inventory(tag, files) or
                any(published.get(path) != entry for path, entry in files.items())):
            raise ValueError(f"WaystoneApp tag {tag} already points at different source")
        return git(repo, "rev-parse", f"{ref}^{{commit}}")

    for other in tags:
        if re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", other) and release_number(other) >= release_number(tag):
            raise ValueError(f"WaystoneApp already has a newer release {other}")
    staged = stage_source(repo, tag, archive, files)
    commit = git(repo, "-c", "user.name=github-actions[bot]",
                 "-c", "user.email=41898282+github-actions[bot]@users.noreply.github.com",
                 "commit-tree", staged, "-p", "HEAD", "-m", f"Release Waystone {tag}")
    # A concurrent main update or tag collision rejects both refs.
    git(repo, "push", "--atomic", "origin", f"{commit}:refs/heads/main", f"{commit}:refs/tags/{tag}")
    return commit


def release_assets(directory, tag, commit):
    manifest = json.loads((directory / "release-manifest.json").read_text())
    if (manifest["tag"], manifest["git_sha"], manifest["local_checks"]) != (tag, commit, "mobile-v1"):
        raise ValueError("Release manifest does not match the tested tag and commit")
    assets = []
    for suffix in (".apk", "-no-google.apk"):
        apk = directory / f"waystone-{tag}{suffix}"
        expected, = [entry for entry in manifest["artifacts"] if entry["name"] == apk.name]
        if expected["platform"] != "android" or digest(apk) != expected["sha256"]:
            raise ValueError(f"APK differs from the tested release: {apk.name}")
        assets.append(apk)
    archive = directory / f"waystone-{tag}-source.zip"
    subprocess.run([sys.executable, ROOT / "scripts/export-public-source.py", archive], check=True)
    assets.append(archive)
    for path in tuple(assets):
        checksum = directory / (path.name + ".sha256")
        checksum.write_text(f"{digest(path)}  {path.name}\n")
        assets.append(checksum)
    return archive, assets


def release(command, tag, *args):
    return subprocess.check_output(["gh", "release", command, tag, "--repo", PUBLIC, *args], text=True)


def publish_assets(tag, commit, assets):
    expected = {path.name: "sha256:" + digest(path) for path in assets}
    title = f"Waystone {tag[1:]}"
    notes = (
        "Choose one Android APK. Both use the same application ID and signing key.\n\n"
        f"- `waystone-{tag}.apk` includes Firebase and Play Billing.\n"
        f"- `waystone-{tag}-no-google.apk` excludes Google services and Play Billing.\n\n"
        f"[Source at this release](https://github.com/{PUBLIC}/tree/{commit}) · "
        f"[GPL-3.0-only ZIP](https://github.com/{PUBLIC}/releases/download/{tag}/waystone-{tag}-source.zip)"
    )

    def release_url():
        return release("view", tag, "--json", "apiUrl", "--jq", ".apiUrl").strip()

    try:
        url = release_url()
    except subprocess.CalledProcessError:
        release("create", tag, "--draft", "--verify-tag", "--title", title, "--notes", notes)
        url = release_url()

    # The REST response includes asset digests even on older gh clients.
    current = json.loads(subprocess.check_output(["gh", "api", url]))
    if current["draft"]:
        if any(asset["name"] not in expected for asset in current["assets"]):
            raise ValueError("Unexpected assets in WaystoneApp draft")
        release("upload", tag, *map(str, assets), "--clobber")
        current = json.loads(subprocess.check_output(["gh", "api", url]))
    if {asset["name"]: asset["digest"] for asset in current["assets"]} != expected:
        raise ValueError("WaystoneApp assets differ from the checked release")
    if current["draft"]:
        release("edit", tag, "--title", title, "--notes", notes, "--draft=false")
        if release("view", tag, "--json", "isDraft", "--jq", ".isDraft").strip() != "false":
            raise ValueError("WaystoneApp release is still a draft")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag")
    parser.add_argument("commit")
    parser.add_argument("directory", type=Path)
    args = parser.parse_args()
    release_number(args.tag)
    identity = ROOT / PRIVATE_VALIDATION / "release-repository"
    expected = identity.read_text().strip() if identity.is_file() else ""
    if not expected or os.environ.get("GITHUB_REPOSITORY") != expected or not os.environ.get("GH_TOKEN"):
        parser.error("Run in the designated release workflow with WAYSTONE_APP_RELEASE_TOKEN")
    if git(ROOT, "rev-parse", "HEAD") != args.commit:
        parser.error("Checkout does not match the tested release commit")
    archive, assets = release_assets(args.directory.resolve(), args.tag, args.commit)
    files = source_files(args.commit)
    with tempfile.TemporaryDirectory() as work:
        repo = Path(work) / "WaystoneApp"
        git(work, "clone", "--no-checkout", "--branch", "main", REMOTE, str(repo))
        commit = publish_source(repo, args.tag, archive, files)
        publish_assets(args.tag, commit, assets)
    print(f"https://github.com/{PUBLIC}/releases/tag/{args.tag}")


if __name__ == "__main__":
    main()
