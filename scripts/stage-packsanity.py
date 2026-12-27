#!/usr/bin/env python3
"""Stage a checksum-pinned PackSanity release asset for Gradle or Xcode."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import platform
import shutil
import tarfile
import sys
import tempfile
import urllib.request

ROOT = Path(__file__).resolve().parents[1]


def artifact_key(component):
    if component != "host":
        return component
    machine = {"arm64": "aarch64", "AMD64": "x86_64"}.get(platform.machine(), platform.machine())
    return f"lua-{platform.system().lower()}-{machine}"


def stage(lock, component):
    version = lock["version"]
    key = artifact_key(component)
    if key not in lock["sha256"]:
        raise RuntimeError(f"PackSanity {version} does not provide the {key} bundle")
    digest = lock["sha256"][key]
    root = ROOT / "build/packsanity" / version
    output = root / component
    marker = output / ".sha256"
    root.mkdir(parents=True, exist_ok=True)
    with (root / f".{component}.lock").open("a+b") as guard:
        if sys.platform == "win32":
            import msvcrt
            guard.seek(0)
            msvcrt.locking(guard.fileno(), msvcrt.LK_LOCK, 1)
        else:
            import fcntl
            fcntl.flock(guard, fcntl.LOCK_EX)
        if marker.is_file() and marker.read_text().strip() == digest:
            return output
        asset = f"packsanity-{version}-{key}.tar.gz"
        url = f"https://github.com/Nattle/PackSanity/releases/download/v{version}/{asset}"
        with tempfile.TemporaryDirectory(dir=root) as temp:
            archive = Path(temp) / asset
            with urllib.request.urlopen(url, timeout=60) as response, archive.open("wb") as file:
                shutil.copyfileobj(response, file)
            actual = hashlib.sha256(archive.read_bytes()).hexdigest()
            if actual != digest:
                raise RuntimeError(f"SHA-256 mismatch for {asset}: expected {digest}, got {actual}")
            staged = Path(temp) / "staged"
            staged.mkdir()
            with tarfile.open(archive) as bundle:
                members = bundle.getmembers()
                for member in members:
                    path = PurePosixPath(member.name)
                    if path.is_absolute() or ".." in path.parts or not (member.isfile() or member.isdir()):
                        raise RuntimeError(f"Invalid {asset} entry: {member.name}")
                if hasattr(tarfile, "data_filter"):
                    bundle.extractall(staged, members=members, filter="data")
                else:
                    bundle.extractall(staged, members=members)
            (staged / ".sha256").write_text(digest + "\n")
            if output.exists():
                shutil.rmtree(output)
            staged.rename(output)
        return output


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("component", choices=("maven", "host", "ios"))
    args = parser.parse_args()
    lock = json.loads((ROOT / "gradle/packsanity.lock.json").read_text())
    print(stage(lock, args.component))


if __name__ == "__main__":
    main()
