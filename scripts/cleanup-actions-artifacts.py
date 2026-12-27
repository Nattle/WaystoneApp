#!/usr/bin/env python3
"""Remove only release-verified duplicate Actions artifacts; dry-run unless --delete is set."""
import argparse
from datetime import datetime, timedelta, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile


RELEASE_ARTIFACT = re.compile(r"(?:waystone-ios|waystone|poptrapper)-(v\d+\.\d+\.\d+)")


class GitHub:
    def __init__(self, repository):
        self.root = f"repos/{repository}"

    def json(self, endpoint, missing_ok=False):
        result = subprocess.run(["gh", "api", f"{self.root}/{endpoint}"],
                                capture_output=True, text=True, timeout=60)
        if result.returncode:
            if missing_ok and "(HTTP 404)" in result.stderr:
                return None
            raise RuntimeError(result.stderr.strip())
        return json.loads(result.stdout)

    def artifacts(self):
        # Materialize all pages before deleting, so mutation cannot shift pagination.
        records = []
        page = 1
        while True:
            batch = self.json(f"actions/artifacts?per_page=100&page={page}")
            records.extend(batch["artifacts"])
            if len(records) >= batch["total_count"] or not batch["artifacts"]:
                return records
            page += 1

    def release(self, tag):
        release = self.json(f"releases/tags/{tag}", missing_ok=True)
        if release is None or release["draft"]:
            return None
        assets = []
        page = 1
        while True:
            batch = self.json(f"releases/{release['id']}/assets?per_page=100&page={page}")
            assets.extend(batch)
            if len(batch) < 100:
                return assets
            page += 1

    def download(self, artifact_id, destination):
        with destination.open("wb") as stream:
            subprocess.run(["gh", "api", f"{self.root}/actions/artifacts/{artifact_id}/zip"],
                           stdout=stream, stderr=subprocess.PIPE, check=True, timeout=300)

    def delete(self, artifact_id):
        # Deliberately no release-asset, cache, or workflow-run deletion API.
        subprocess.run(["gh", "api", "--method", "DELETE",
                        f"{self.root}/actions/artifacts/{artifact_id}"],
                       capture_output=True, check=True, timeout=60)


def verified_files(archive, assets):
    """Return verified release identities, or a reason to retain the complete artifact."""
    by_name = {asset["name"]: asset for asset in assets}
    if len(by_name) != len(assets):
        return None, "ambiguous release asset names"
    verified = []
    with zipfile.ZipFile(archive) as contents:
        files = [entry for entry in contents.infolist() if not entry.is_dir()]
        if not files or len({entry.filename for entry in files}) != len(files):
            return None, "empty archive or duplicate ZIP members"
        for entry in files:
            asset = by_name.get(entry.filename)
            if asset is None or asset.get("state") != "uploaded":
                return None, f"no uploaded release counterpart for {entry.filename}"
            expected = asset.get("digest") or ""
            if not re.fullmatch(r"sha256:[0-9a-f]{64}", expected):
                return None, f"no release SHA-256 for {entry.filename}"
            digest = hashlib.sha256()
            size = 0
            # Read ZIP members without extracting paths or running any downloaded content.
            with contents.open(entry) as stream:
                for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                    digest.update(chunk)
                    size += len(chunk)
            if size != asset["size"] or "sha256:" + digest.hexdigest() != expected:
                return None, f"release content mismatch for {entry.filename}"
            verified.append((asset["id"], asset["name"], asset["size"], expected))
    return verified, None


def clean(client, *, delete=False, min_age_days=1, now=None):
    cutoff = (now or datetime.now(timezone.utc)) - timedelta(days=min_age_days)
    results = []
    for artifact in client.artifacts():
        row = {key: artifact[key] for key in ("id", "name", "size_in_bytes")}
        row["status"] = "retained"
        try:
            match = RELEASE_ARTIFACT.fullmatch(artifact["name"])
            if artifact["expired"] or match is None:
                row["reason"] = "expired or unrelated artifact"
            elif datetime.fromisoformat(artifact["created_at"].replace("Z", "+00:00")) > cutoff:
                row["reason"] = "within recovery window"
            else:
                tag = match[1]
                assets = client.release(tag)
                if not assets:
                    row["reason"] = "matching published release is missing or has no assets"
                else:
                    with tempfile.TemporaryDirectory(prefix="waystone-artifact-") as directory:
                        archive = Path(directory) / "artifact.zip"
                        client.download(artifact["id"], archive)
                        files, reason = verified_files(archive, assets)
                    if files is None:
                        row["reason"] = reason
                    else:
                        # A release could be replaced while the archive downloads. Re-read it
                        # before deletion, including whether it is still published.
                        current = client.release(tag) or []
                        identities = {(a["id"], a["name"], a["size"], a.get("digest"))
                                      for a in current if a.get("state") == "uploaded"}
                        if not set(files).issubset(identities):
                            row["reason"] = "release assets changed during verification"
                        elif delete:
                            client.delete(artifact["id"])
                            row["status"] = "deleted"
                        else:
                            row["status"] = "would_delete"
        except Exception as error:
            row.update(status="error", reason=str(error))
        results.append(row)
        print(json.dumps(row), flush=True)
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY"))
    parser.add_argument("--delete", action="store_true", help="Delete verified duplicates (default: dry-run)")
    parser.add_argument("--min-age-days", type=int, default=1)
    args = parser.parse_args()
    if not args.repo or not re.fullmatch(r"[\w.-]+/[\w.-]+", args.repo) or args.min_age_days < 0:
        parser.error("Supply --repo OWNER/REPO and a non-negative --min-age-days")
    results = clean(GitHub(args.repo), delete=args.delete, min_age_days=args.min_age_days)
    removed = [row for row in results if row["status"] == "deleted"]
    eligible = [row for row in results if row["status"] == "would_delete"]
    retained = sum(row["status"] == "retained" for row in results)
    errors = sum(row["status"] == "error" for row in results)
    summary = (f"Actions artifact cleanup ({'delete' if args.delete else 'dry-run'}): "
               f"{len(removed)} deleted, {len(eligible)} eligible, {retained} retained, {errors} errors; "
               f"{sum(row['size_in_bytes'] for row in removed)} bytes reclaimed.")
    print(summary)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as output:
            output.write(summary + "\n")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
