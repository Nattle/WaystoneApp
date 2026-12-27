"""Run local release preflight in a disposable private history, stopping at Gradle."""
import base64
import json
import os
from pathlib import Path
import plistlib
import subprocess
import tempfile
import unittest

RELEASE = Path(__file__).with_name("release.sh")
PLIST = Path("iosApp/iosApp/GoogleService-Info.plist")


def firebase(app, project="waystone", bundle="dev.nattle.waystone"):
    return plistlib.dumps(dict(GOOGLE_APP_ID=app, PROJECT_ID=project, BUNDLE_ID=bundle))


class ReleaseFirebaseTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.plist = self.root / PLIST
        self.plist.parent.mkdir(parents=True)
        (self.plist.parent / "Info.plist").touch()
        self.git("init", "-q")
        self.git("commit", "--allow-empty", "-qm", "initial")
        for name in ("platform-tools/adb", "emulator/emulator", "cmdline-tools/latest/bin/avdmanager",
                     "system-images/android-34/default/arm64-v8a/package.xml"):
            path = self.root / "sdk" / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.touch()

    def git(self, *args):
        subprocess.run(["git", "-c", "user.name=Test", "-c", "user.email=test@example.org",
                        "-c", "commit.gpgsign=false", *args], cwd=self.root, check=True, capture_output=True)

    def private_history(self, contents):
        self.plist.write_bytes(contents)
        self.git("add", str(PLIST))
        self.git("commit", "-qm", "private client configuration")
        self.git("rm", str(PLIST))
        self.git("commit", "-qm", "remove client configuration from exports")

    def preflight(self, encoded=""):
        # Exercise the real local requirements, config preparation and EXIT trap.
        source = RELEASE.read_text()
        helpers = source[source.index("log() {"):source.index("require_command git")]
        checks = source[source.index("validate_secrets() {"):source.index('dist_dir="dist/$tag"')]
        stub = """
dry_run=false
release_sha=$(git rev-parse HEAD)
uname() { if [[ $1 == -s ]]; then echo Darwin; else echo arm64; fi; }
require_command() { :; }
security() { :; }
check_ios_disk_space() { :; }
ANDROID_KEYSTORE_BASE64=test ANDROID_KEYSTORE_PASSWORD=test ANDROID_KEY_ALIAS=test ANDROID_KEY_PASSWORD=test
APPLE_CERTIFICATE_BASE64=test APPLE_CERTIFICATE_PASSWORD=test APPLE_PROVISIONING_PROFILE_BASE64=test APPLE_KEYCHAIN_PASSWORD=test
"""
        android = json.dumps({"project_info": {"project_id": "waystone"}}).encode()
        env = dict(PATH=os.environ["PATH"], HOME=str(self.root), ANDROID_HOME=str(self.root / "sdk"),
                   GOOGLE_SERVICES_JSON_BASE64=base64.b64encode(android).decode(),
                   GOOGLE_SERVICE_INFO_PLIST_BASE64=encoded)
        script = helpers + stub + checks + 'cp "$ios_plist" captured.plist\nexit 23'
        return subprocess.run(["bash", "-euo", "pipefail", "-c", script], cwd=self.root,
                              env=env, capture_output=True, text=True)

    def test_private_history_restores_config_only_during_release(self):
        self.private_history(firebase("previous"))
        result = self.preflight()
        self.assertEqual(result.returncode, 23, result.stderr)
        self.assertEqual((self.root / "captured.plist").read_bytes(), firebase("previous"))
        self.assertFalse(self.plist.exists())

    def test_explicit_configuration_wins_and_local_file_survives(self):
        self.private_history(firebase("old"))
        encoded = base64.b64encode(firebase("override")).decode()
        result = self.preflight(encoded)
        self.assertEqual(result.returncode, 23, result.stderr)
        self.assertEqual((self.root / "captured.plist").read_bytes(), firebase("override"))
        self.assertFalse(self.plist.exists())
        self.plist.write_bytes(firebase("local"))
        result = self.preflight(encoded)
        self.assertEqual(result.returncode, 23, result.stderr)
        self.assertEqual((self.root / "captured.plist").read_bytes(), firebase("local"))
        self.assertEqual(self.plist.read_bytes(), firebase("local"))

    def test_missing_history_explains_both_local_options(self):
        result = self.preflight()
        self.assertEqual(result.returncode, 1)
        self.assertIn(str(PLIST), result.stderr)
        self.assertIn("GOOGLE_SERVICE_INFO_PLIST_BASE64", result.stderr)
        self.assertFalse(self.plist.exists())

    def test_wrong_project_or_bundle_and_invalid_override_stop_before_build(self):
        self.private_history(firebase("previous", project="other"))
        for encoded in ("", base64.b64encode(firebase("wrong", bundle="other")).decode(),
                        base64.b64encode(b"malformed").decode()):
            with self.subTest(encoded=encoded):
                result = self.preflight(encoded)
                self.assertEqual(result.returncode, 1, result.stderr)
                self.assertIn("Firebase", result.stderr)
                self.assertFalse(self.plist.exists())
                self.assertFalse((self.root / "captured.plist").exists())
