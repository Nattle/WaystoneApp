#!/usr/bin/env python3
"""Refresh and test Waystone's supported catalog, or repeat a saved download manifest."""

import argparse
import json
import os
import subprocess
import tempfile
from pathlib import Path

from catalog_packs import ROOT, sha, sources

OUTPUT = ROOT / "build/catalog"
PACKS = ROOT / "packs"


def run_tests(rows):
    results = OUTPUT / "checks.tsv"
    results.write_text("")
    with tempfile.TemporaryDirectory(dir=OUTPUT) as tmp:
        for row in rows:
            if "file" not in row:
                continue
            name = row["file"]
            if Path(name).name != name or not name.lower().endswith(row["extension"]):
                raise ValueError(f"Invalid archive name: {name}")
            if sha(PACKS / name) != row["sha256"]:
                raise ValueError(f"Archive digest changed: {name}")
            if not (Path(tmp) / name).exists():
                (Path(tmp) / name).symlink_to(PACKS / name)
        env = dict(
            os.environ,
            PACK_CORPUS_DIR=tmp,
            PACK_CORPUS_FILTER="",
            PACK_CORPUS_RESULTS=str(results),
        )
        with (OUTPUT / "gradle.log").open("w") as log:
            return subprocess.call(
                [
                    "./gradlew",
                    ":shared:jvmTest",
                    "--tests",
                    "*LocalPacksCorpusTest.everyLocal*",
                    "--rerun",
                    "--no-configuration-cache",
                ],
                cwd=ROOT,
                env=env,
                stdout=log,
                stderr=subprocess.STDOUT,
            )


def report(rows, results):
    checks = {}
    for line in results.read_text().splitlines():
        name, stage, message = line.split("\t", 2)
        checks[name, stage] = message

    errors = []

    def error(row, stage, message):
        errors.append(
            "\t".join(
                [
                    row["gameName"],
                    row["repository"],
                    row.get("version", ""),
                    row.get("file", ""),
                    stage,
                    " ".join(message.split()),
                ]
            )
        )

    for row in sorted(rows, key=lambda r: r["gameName"].lower()):
        if row.get("unavailableReason"):
            continue
        if "error" in row:
            error(row, "download", row["error"])
            continue
        if "fallback" in row:
            error(row, "selection", row["fallback"])
        for stage in ["parse", "lua"] if row["extension"] == ".zip" else ["import"]:
            message = checks.get((row["file"], stage), "Check did not complete")
            if message:
                error(row, stage, message)
    path = OUTPUT / "errors.tsv"
    path.write_text(
        "Game\tRepository\tVersion\tArchive\tStage\tError\n"
        + "".join(line + "\n" for line in errors)
    )
    print(
        f"{len({r['file'] for r in rows if 'file' in r})} archives, {len(checks)} completed checks, {len(errors)} issues. See {path}"
    )
    return bool(errors)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--reuse",
        action="store_true",
        help="Retest the saved archives without downloading",
    )
    parser.add_argument(
        "--fallbacks",
        action="store_true",
        help="Include supplemental archives when no stable release exists",
    )
    args = parser.parse_args()
    OUTPUT.mkdir(parents=True, exist_ok=True)
    manifest = OUTPUT / "manifest.jsonl"
    if not args.reuse:
        command = [ROOT / "tools/download-catalog-packs.zsh", PACKS]
        if args.fallbacks:
            command.append("--fallbacks")
        with manifest.with_suffix(".tmp").open("w") as out:
            status = subprocess.call(command, stdout=out)
        if status not in (0, 1):
            return status
        rows = load_manifest(manifest.with_suffix(".tmp"))
        if len(rows) != sum(1 for _ in sources()):
            raise ValueError("Incomplete catalog download. Previous manifest retained.")
        manifest.with_suffix(".tmp").replace(manifest)
    else:
        rows = load_manifest(manifest)
    status = run_tests(rows)
    issues = report(rows, OUTPUT / "checks.tsv")
    return status or int(issues)


def load_manifest(path):
    rows = [json.loads(line) for line in path.read_text().splitlines()]
    if not any("file" in row for row in rows):
        raise ValueError("No archives to test")
    return rows


if __name__ == "__main__":
    raise SystemExit(main())
