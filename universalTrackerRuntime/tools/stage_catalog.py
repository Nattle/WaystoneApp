"""Build Waystone's catalog from pinned Git objects and the released Android runtime."""
import argparse
import io
import json
from pathlib import Path
import re
import shutil
import subprocess
import tarfile
import tempfile
import zipfile

ARCHIPELAGO = "https://github.com/ArchipelagoMW/Archipelago"


def extract_modules(aar, runtime_id, output):
    with zipfile.ZipFile(aar) as android:
        if android.read("assets/packsanity/packsanity-runtime-id.txt").decode().strip() != runtime_id:
            raise ValueError("PackSanity runtime ID differs from the lock")
        with zipfile.ZipFile(io.BytesIO(android.read("assets/packsanity/runtime.zip"))) as payload:
            for name in payload.namelist():
                if not name.startswith("modules/") or name.endswith(("/", ".pyc")):
                    continue
                relative = name.removeprefix("modules/")
                if any(part in ("", ".", "..") for part in relative.split("/")) or "\\" in relative or ":" in relative:
                    raise ValueError(f"Invalid runtime module path {name}")
                target = output / relative
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(payload.read(name))
    for name in ("packsanity_ut_adapter.py", "worlds/tracker/__init__.py", "notices/UniversalTracker-MIT.txt"):
        if not (output / name).is_file():
            raise ValueError(f"Missing PackSanity module or notice {name}")


def package_worlds(repo, commit, records, output):
    worlds = {}
    for record in records:
        folder = record.get("bundledWorldDirectory")
        if not folder or record["githubUrl"] != ARCHIPELAGO:
            continue
        name = record["assetName"]
        if not re.fullmatch(r"[\w-]+", folder) or not re.fullmatch(r"[\w-]+\.apworld", name):
            raise ValueError(f"Invalid bundled world {name}")
        if folder in worlds or name in worlds.values():
            raise ValueError(f"Duplicate bundled world {name}")
        worlds[folder] = name
    if not worlds:
        raise ValueError("Empty bundled world catalog")
    destination = output / "bundled-apworlds"
    destination.mkdir()
    for folder, name in worlds.items():
        # Read the locked objects rather than potentially modified working files.
        prefix = f"worlds/{folder}/"
        data = subprocess.check_output(["git", "-C", repo, "archive", "--format=tar", commit, prefix])
        with tarfile.open(fileobj=io.BytesIO(data)) as tree, zipfile.ZipFile(destination / name, "w") as archive:
            root = Path(name).stem.lower()
            for member in tree:
                if not member.isfile() or not member.name.startswith(prefix):
                    continue
                path = member.name[len(prefix):]
                if "__pycache__" in path.split("/") or path.endswith(".pyc"):
                    continue
                archive.writestr(zipfile.ZipInfo(f"{root}/{path}"), tree.extractfile(member).read(),
                                 compress_type=zipfile.ZIP_DEFLATED)
            if f"{root}/__init__.py" not in archive.namelist():
                raise ValueError(f"Missing package initializer for {name}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("lock", "aar", "imports", "output"):
        parser.add_argument("--" + name, type=Path, required=True)
    parser.add_argument("--archipelago-source", type=Path)
    args = parser.parse_args()
    pin = json.loads(args.lock.read_text())
    commit = pin["archipelagoCommit"]
    if not re.fullmatch("[0-9a-f]{40}", commit):
        raise ValueError("Invalid Archipelago commit")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    repo = args.archipelago_source or args.output.parent / "archipelago.git"
    if not args.archipelago_source:
        if not repo.exists():
            subprocess.run(["git", "init", "--bare", "--quiet", repo], check=True)
        if subprocess.run(["git", "-C", repo, "cat-file", "-e", commit + "^{commit}"],
                          stderr=subprocess.DEVNULL).returncode:
            subprocess.run(["git", "-C", repo, "fetch", "--depth=1", ARCHIPELAGO + ".git", commit], check=True)
    with tempfile.TemporaryDirectory(dir=args.output.parent) as temp:
        staged = Path(temp) / "catalog"
        extract_modules(args.aar, pin["runtimeId"], staged)
        package_worlds(repo, commit, json.loads(args.imports.read_text()), staged)
        if args.output.exists():
            shutil.rmtree(args.output)
        staged.rename(args.output)


if __name__ == "__main__":
    main()
