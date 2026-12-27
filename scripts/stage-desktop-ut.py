#!/usr/bin/env python3
"""Stage a pinned portable CPython and the same PackSanity modules shipped on mobile."""

import argparse
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import platform
import posixpath
import shutil
import tarfile
import tempfile
import urllib.request
import zipfile


def host_target():
    machine = platform.machine().lower()
    arch = {"arm64": "aarch64", "amd64": "x86_64"}.get(machine, machine)
    system = {"Darwin": "apple-darwin", "Linux": "unknown-linux-gnu",
              "Windows": "pc-windows-msvc"}.get(platform.system(), platform.system())
    return f"{arch}-{system}"


def stage(output, target, python_lock, packsanity_lock, aar, worlds, worker, cache, python_only):
    pin = json.loads(python_lock.read_text())
    packsanity = json.loads(packsanity_lock.read_text())
    if pin["version"] != packsanity["cpythonVersion"]:
        raise ValueError("The portable Python pin must match the PackSanity Python version")

    release = pin["release"]
    asset = f'cpython-{pin["version"]}+{release}-{target}-install_only_stripped.tar.gz'
    if target not in pin["sha256"]:
        raise ValueError(f"No pinned CPython download for {target} in {python_lock}")
    expected = pin["sha256"][target]
    cache.mkdir(parents=True, exist_ok=True)
    archive = cache / asset

    def checksum(path):
        with path.open("rb") as source:
            digest = hashlib.sha256()
            for chunk in iter(lambda: source.read(1024 * 1024), b""):
                digest.update(chunk)
            return digest.hexdigest()

    if not archive.is_file() or checksum(archive) != expected:
        with tempfile.TemporaryDirectory(dir=cache) as download:
            pending = Path(download) / asset
            url = f"https://github.com/astral-sh/python-build-standalone/releases/download/{release}/{asset}"
            with urllib.request.urlopen(url, timeout=90) as response, pending.open("wb") as destination:
                shutil.copyfileobj(response, destination)
            if checksum(pending) != expected:
                raise ValueError(f"CPython checksum mismatch for {asset}")
            pending.replace(archive)

    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as root:
        staged = Path(root) / "UTRuntime"
        staged.mkdir()
        with tarfile.open(archive, "r:gz") as bundle:
            members = bundle.getmembers()
            for member in members:
                path = PurePosixPath(member.name)
                if path.parts[:1] != ("python",) or ".." in path.parts or member.isdev():
                    raise ValueError(f"Unexpected CPython archive entry: {member.name}")
                if member.issym() or member.islnk():
                    base = str(path.parent) if member.issym() else ""
                    relative = PurePosixPath(posixpath.normpath(posixpath.join(base, member.linkname)))
                    if relative.parts[:1] != ("python",):
                        raise ValueError(f"Unsafe CPython archive link: {member.name}")
            if hasattr(tarfile, "data_filter"):
                bundle.extractall(staged, members=members, filter="data")
            else:
                bundle.extractall(staged, members=members)
        if python_only:
            if output.exists():
                shutil.rmtree(output)
            staged.replace(output)
            return

        with zipfile.ZipFile(aar) as android:
            runtime_id = android.read("assets/packsanity/packsanity-runtime-id.txt").decode().strip()
            if runtime_id != packsanity["runtimeId"]:
                raise ValueError("The mobile module archive does not match the PackSanity runtime pin")
            with zipfile.ZipFile(io.BytesIO(android.read("assets/packsanity/runtime.zip"))) as payload:
                for name in payload.namelist():
                    if name.startswith("modules/") and not name.endswith((".pyc", "/")):
                        payload.extract(name, staged)
        if not (staged / "modules/packsanity_ut_adapter.py").is_file():
            raise ValueError("The PackSanity release is missing its Universal Tracker adapter")
        shutil.copytree(worlds, staged / "bundled-apworlds")
        shutil.copyfile(worker, staged / "worker.py")
        (staged / "runtime.json").write_text(
            json.dumps({
                "runtimeId": runtime_id,
                "cpythonVersion": pin["version"],
                "adapterVersion": packsanity["adapterVersion"],
                "target": target,
                "pythonSha256": expected,
                "protocol": 1,
            }) + "\n",
            encoding="utf-8",
        )
        if output.exists():
            shutil.rmtree(output)
        staged.replace(output)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--python-only", action="store_true", help="Stage just the host interpreter for Gradle verification")
    for name in ("output", "python_lock", "packsanity_lock", "cache"):
        parser.add_argument(f"--{name.replace('_', '-')}", type=Path, required=True)
    for name in ("aar", "worlds", "worker"):
        parser.add_argument(f"--{name}", type=Path)
    parser.add_argument("--target", default=host_target())
    args = parser.parse_args()
    if not args.python_only and not (args.aar and args.worlds and args.worker):
        parser.error("Desktop staging requires --aar, --worlds and --worker")
    stage(**vars(args))
