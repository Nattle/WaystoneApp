#!/usr/bin/env python3
"""Export a history-free, checked source tree from the release commit."""
import argparse
import hashlib
from pathlib import Path
import subprocess
import tempfile
import zipfile

from public_source import PRIVATE_VALIDATION, validate_archive

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    target = args.output.resolve()
    if target.suffix != ".zip" or target.exists():
        parser.error("Choose a new .zip path")
    commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    names = subprocess.check_output(["git", "ls-tree", "-r", "-z", "--name-only", commit], cwd=ROOT)
    expected = {
        name for name in names.decode().split("\0") if name and not name.startswith(PRIVATE_VALIDATION)
    }
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        archive = Path(temp) / "source.zip"
        subprocess.run(["git", "archive", "--format=zip", "-o", archive, commit], check=True, cwd=ROOT)
        # git archive embeds the originating commit ID in the ZIP comment.
        with zipfile.ZipFile(archive, "a") as bundle:
            bundle.comment = b""
        validate_archive(archive, expected)
        archive.rename(target)
    print(f"Exported {len(expected)} files from {commit} to {target}")
    print(f"{hashlib.sha256(target.read_bytes()).hexdigest()}  {target.name}")


if __name__ == "__main__":
    main()
