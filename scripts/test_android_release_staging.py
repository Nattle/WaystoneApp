"""Release artifacts must survive Gradle cleaning the preceding distribution's outputs."""
from pathlib import Path
import os
import subprocess
import tempfile
import textwrap
import unittest

ROOT = Path(__file__).resolve().parent.parent


class AndroidReleaseStagingTest(unittest.TestCase):
    def check_staging(self, script, local=False):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "scripts").mkdir()
            (root / "dist").mkdir()
            gradle = root / "gradlew"
            gradle.write_text('''#!/usr/bin/env bash
set -eu
# Model Gradle's stale-output cleanup when switching the same task's build directory.
rm -rf androidApp/build
kind=googlePlay; output=androidApp/build
if [[ "$*" == *-PgooglePlayServices=false* ]]; then kind=noGoogle; output=androidApp/build/noGoogle; fi
mkdir -p "$output/outputs/apk/release" "$output/outputs/bundle/release"
printf '%s' "$kind" > "$output/outputs/apk/release/androidApp-release.apk"
printf bundle > "$output/outputs/bundle/release/androidApp-release.aab"
''')
            gradle.chmod(0o755)
            (root / "scripts/verify-android-release.sh").write_text('''#!/usr/bin/env bash
set -eu
output=androidApp/build
[[ "$1" != noGoogle ]] || output=androidApp/build/noGoogle
test -f "$output/outputs/apk/release/androidApp-release.apk"
printf '%s\n' "$1" >> verified.txt
''')
            environment = dict(os.environ, RELEASE_TAG="v1.2.3")
            if local:
                script = 'version=1.2.3; dist_dir=dist; log() { :; };\n' + script
            result = subprocess.run(["bash", "-euo", "pipefail", "-c", script], cwd=root, env=environment, text=True, capture_output=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
            self.assertEqual((root / "dist/waystone-v1.2.3.apk").read_text(), "googlePlay")
            self.assertEqual((root / "dist/waystone-v1.2.3-no-google.apk").read_text(), "noGoogle")
            self.assertEqual((root / "dist/waystone-v1.2.3.aab").read_text(), "bundle")
            self.assertEqual((root / "verified.txt").read_text().splitlines(), ["googlePlay", "noGoogle"])

    @unittest.skipIf((ROOT / ".waystone-source.json").exists(),
                     "The WaystoneApp source branch omits private CI workflows")
    def test_ci_stages_google_artifacts_before_switching_distribution(self):
        workflow = (ROOT / ".github/workflows/android-release.yml").read_text()
        step = workflow.split("      - name: Build, verify, and stage both signed Android distributions", 1)[1]
        script = textwrap.dedent(step.split("        run: |\n", 1)[1].split("      - name:", 1)[0])
        self.check_staging(script)

    def test_local_release_stages_google_artifacts_before_switching_distribution(self):
        source = (ROOT / "scripts/release.sh").read_text()
        block = source.split('  log "Building and validating Android release artifacts."\n', 1)[1]
        script = textwrap.dedent(block.split('  log "Android artifacts staged."', 1)[0])
        self.check_staging(script, local=True)
