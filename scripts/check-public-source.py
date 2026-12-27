#!/usr/bin/env python3
"""Reject private filenames in the index, or in any reachable Git history."""

import argparse
import subprocess
import sys

from public_source import PRIVATE_VALIDATION, private_path


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--history", action="store_true", help="Check all local refs and reject private validation material"
    )
    args = parser.parse_args()
    commands = [["ls-files", "--cached", "--full-name", "-z", "--", ":/"]]
    if args.history:
        if subprocess.check_output(["git", "rev-parse", "--is-shallow-repository"]).strip() == b"true":
            parser.error("History checks need a full checkout. Fetch the missing history first.")
        commands.append([
            "log", "--all", "--full-history", "--no-renames", "-m", "--format=", "--name-only", "-z"
        ])
    rejected = set()
    for command in commands:
        output = subprocess.check_output(["git", *command])
        for raw in output.split(b"\0"):
            name = raw.decode("utf-8", errors="surrogateescape")
            if not name or not private_path(name, allow_validation=not args.history):
                continue
            if args.history and name.startswith(PRIVATE_VALIDATION):
                name = PRIVATE_VALIDATION
            rejected.add(name)
    for name in sorted(rejected):
        print(f"Private path in publication scope: {name!r}", file=sys.stderr)
    return int(bool(rejected))


if __name__ == "__main__":
    sys.exit(main())
