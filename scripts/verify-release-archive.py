#!/usr/bin/env python3
"""Run one frozen release-verification case against its hash-checked original ZIP."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parent.parent


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--case', required=True, type=int)
    parser.add_argument('--archive', required=True, type=Path)
    parser.add_argument('--native', action='store_true', help='Accepted for compatibility. All probes now use PackSanity JNI.')
    args = parser.parse_args()
    cases = json.loads((ROOT / 'shared/src/jvmTest/resources/release-verification/cases.json').read_text())
    case = next((entry for entry in cases if entry['index'] == args.case), None)
    if not case or not case.get('probe') or not case.get('variant'):
        parser.error('This case has no recorded runnable probe and variant; consult the checkpoint.')
    archive = args.archive.resolve()
    if not archive.is_file():
        parser.error('The original archive must exist locally.')
    if hashlib.sha256(archive.read_bytes()).hexdigest() != case['sha256']:
        parser.error('Archive SHA-256 does not match the frozen release case.')
    env = os.environ.copy()
    env.pop('WAYSTONE_VERIFICATION_PLATFORM', None)
    env.update(WAYSTONE_VERIFICATION_ARCHIVE=str(archive),
               WAYSTONE_VERIFICATION_PROBE=str(ROOT / case['probe']),
               WAYSTONE_VERIFICATION_VARIANT=case['variant'])
    if case.get('platform'):
        env['WAYSTONE_VERIFICATION_PLATFORM'] = case['platform']
    print(f"Checking {case['repository']} {case['tag']} ({case['status']}); success covers only the recorded probe scope.", flush=True)
    return subprocess.call(['./gradlew', ':shared:jvmTest', '--tests', '*ExternalReleaseArchiveTest',
                            '--rerun', '-PexcludeLocalPacksCorpus=true'], cwd=ROOT, env=env)


if __name__ == '__main__':
    raise SystemExit(main())
