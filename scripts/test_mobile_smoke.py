import io
import json
from pathlib import Path
import plistlib
import subprocess
import tempfile
import threading
import unittest
from unittest.mock import patch
import zipfile

import mobile_smoke as mobile


class MobileSmokeTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.directory = Path(temp.name)

    def test_manifest_binds_all_five_assets_and_commit(self):
        for suffix in (".apk", "-no-google.apk", ".aab", ".ipa", "-dSYMs.zip"):
            asset = self.directory / ("waystone-v1.2.3" + suffix)
            asset.write_text(suffix)
        manifest = mobile.manifest(self.directory, "v1.2.3", "tested")
        self.assertEqual(len(manifest["artifacts"]), 5)
        (self.directory / "release-manifest.json").write_text(json.dumps(manifest))
        mobile.verify_manifest(self.directory, "v1.2.3", "tested")
        with self.assertRaises(ValueError):
            mobile.verify_manifest(self.directory, "v1.2.3", "different")
        asset.write_text("replacement")
        with self.assertRaises(ValueError):
            mobile.verify_manifest(self.directory, "v1.2.3", "tested")

    def test_bundle_checks_staged_world_and_adapter_on_both_platforms(self):
        worlds = self.directory / "bundled-apworlds"
        worlds.mkdir()
        for suffix in (".apk", ".aab", ".ipa"):
            with self.subTest(suffix=suffix), patch.object(mobile, "WORLD_DIR", worlds):
                archive = self.directory / ("candidate" + suffix)
                with zipfile.ZipFile(archive, "w") as package:
                    if suffix == ".ipa":
                        app = "Payload/Waystone.app/"
                        package.writestr(app + "Info.plist", plistlib.dumps({
                            "CFBundleIdentifier": "dev.nattle.waystone",
                            "CFBundleShortVersionString": "1.2.3", "CFBundleVersion": "1002003"}))
                        for name in ("GoogleService-Info.plist", "Frameworks/Python.framework/Python",
                                     f"UTRuntime/lib/python{mobile.PYTHON}/zipfile/_path/__init__.py"):
                            package.writestr(app + name, "resource")
                        base = app + "UTRuntime/modules/"
                        package.writestr(base + mobile.ADAPTER, "current")
                        package.writestr(base + "packsanity-runtime-id.txt", mobile.LOCK["runtimeId"])
                    else:
                        prefix = "base/" if suffix == ".aab" else ""
                        for library in ("packsanity_lua_jni", "packsanity_python", "python" + mobile.PYTHON):
                            package.writestr(prefix + f"lib/arm64-v8a/lib{library}.so", "library")
                        base = prefix + "assets/"
                        buffer = io.BytesIO()
                        with zipfile.ZipFile(buffer, "w") as runtime:
                            runtime.writestr("modules/" + mobile.ADAPTER, "current")
                        package.writestr(base + "packsanity/runtime.zip", buffer.getvalue())
                        package.writestr(base + "packsanity/packsanity-runtime-id.txt", mobile.LOCK["runtimeId"])
                    package.writestr(base + "bundled-apworlds/example.apworld", "world")
                (worlds / "example.apworld").write_text("world")
                (self.directory / mobile.ADAPTER).write_text("current")
                self.assertEqual(mobile.verify_bundle(archive, "1.2.3", "1002003"), mobile.digest(archive))
                (worlds / "example.apworld").write_text("new world")
                with self.assertRaisesRegex(ValueError, "world mismatch"):
                    mobile.verify_bundle(archive, "1.2.3", "1002003")
                (self.directory / mobile.ADAPTER).write_text("changed")
                with self.assertRaisesRegex(ValueError, "Runtime mismatch"):
                    mobile.verify_bundle(archive, "1.2.3", "1002003")

    def test_previous_apk_requires_public_checksum(self):
        name = "waystone-v1.0.0.apk"
        (self.directory / name).write_text("wrong bytes")
        with patch.object(mobile, "run") as download, self.assertRaisesRegex(ValueError, "verification"):
            mobile.previous_apk({"tag_name": "v1.0.0", "assets": [{"name": name, "digest": "sha256:bad"}]},
                                "", self.directory)
        download.assert_called_once()

    def test_android_matrix_checks_matching_upgrade_reports(self):
        cases = []
        pair = threading.Barrier(2, timeout=5)

        def previous(release, suffix, cache):
            path = cache / ("previous" + suffix + ".apk")
            path.write_text("previous" + suffix)
            return path

        def smoke(*args):
            if args[0] == "./gradlew":
                self.assertIn(":smokeDriver:assembleDebugAndroidTest", args)
                return
            self.assertIn("--driver-built", args)
            if concurrent:
                pair.wait()
            apk = args[args.index("--apk") + 1]
            report = args[args.index("--output") + 1]
            report.mkdir(exist_ok=True)
            flags = args[args.index("--output") + 2:]
            cases.append((apk.name, flags[0] if flags else "basic"))
            data = dict(status="passed", checks=["launch"], gitCommit="tested", apkSha256=apk.name)
            if "--upgrade-from" in flags:
                self.assertEqual(flags[1].name, apk.name.replace("waystone-v2.0.0", "previous"))
                data["upgradeFrom"] = {"sha256": mobile.digest(flags[1]) if valid else "wrong"}
            (report / "report.json").write_text(json.dumps(data))

        with (patch.object(mobile, "ROOT", self.directory),
              patch.object(mobile, "output", return_value='{"tag_name":"v1.0.0"}'),
              patch.object(mobile, "verify_bundle", side_effect=lambda path, *_: path.name),
              patch.object(mobile, "previous_apk", side_effect=previous),
              patch.object(mobile, "run", side_effect=smoke)):
            for concurrent in (True, False):
                valid = True
                cases.clear()
                with patch.dict(mobile.os.environ, WAYSTONE_SMOKE_JOBS="2" if concurrent else "1"):
                    mobile.android(self.directory, "v2.0.0", "2000000", "tested")
                self.assertCountEqual(cases, [
                    ("waystone-v2.0.0" + suffix + ".apk", flag)
                    for suffix in ("", "-no-google")
                    for flag in (("basic" if suffix else "--layout-regressions"), "--offline-pack", "--upgrade-from")
                ])
                self.assertEqual([flag for _, flag in cases[:2]], ["--upgrade-from"] * 2)
            def failed(*args):
                if args[0] == "./gradlew":
                    return smoke(*args)
                report = args[args.index("--output") + 1]
                if report.name == "smoke-google-upgrade":
                    (report / "report.json").write_text(json.dumps({"error": "rename failed"}))
                    raise subprocess.CalledProcessError(1, args)
                smoke(*args)

            with patch.object(mobile, "run", side_effect=failed):
                with self.assertRaisesRegex(RuntimeError, "google upgrade: rename failed .*smoke-google-upgrade"):
                    mobile.android(self.directory, "v2.0.0", "2000000", "tested")
            cases.clear()
            valid = False
            with self.assertRaisesRegex(RuntimeError, "evidence"):
                mobile.android(self.directory, "v2.0.0", "2000000", "tested")
            self.assertEqual([flag for _, flag in cases], ["--upgrade-from"] * 2)

    def test_ios_rejects_empty_skipped_and_failed_runs_and_deletes_only_own_simulator(self):
        device = "11111111-2222-3333-4444-555555555555"
        for passed, skipped, failed in ((0, 0, 0), (1, 1, 0), (1, 0, 1), (1, 0, 0), (len(mobile.IOS_CASES), 0, 0)):
            summary = dict(passedTests=passed, skippedTests=skipped, failedTests=failed)
            cases = [{"nodeType": "Test Case", "result": "Passed", "nodeIdentifier": f"WaystoneSmokeTests/{case}()"}
                     for case in sorted(mobile.IOS_CASES)[:passed]]
            replies = [device, json.dumps(summary), json.dumps({"testNodes": cases})]
            with patch.object(mobile, "output", side_effect=replies), patch.object(mobile, "run") as run:
                if passed < len(mobile.IOS_CASES) or skipped or failed:
                    with self.assertRaises(RuntimeError):
                        mobile.ios_run(self.directory, "runtime", "model")
                else:
                    mobile.ios_run(self.directory, "runtime", "model")
                self.assertIn("platform=iOS Simulator,id=" + device, run.call_args_list[0].args)
                run.assert_called_with("xcrun", "simctl", "delete", device)

    def test_release_runs_full_suite_and_supported_compact_iphone(self):
        runtime = "com.apple.CoreSimulator.SimRuntime.iOS-27-3"
        model = "com.apple.CoreSimulator.SimDeviceType.iPhone-17"
        small = "com.apple.CoreSimulator.SimDeviceType.iPhone-SE-3rd-generation"
        devices = {"devices": {runtime: [{"isAvailable": True, "deviceTypeIdentifier": model}]}}
        runtimes = {"runtimes": [{"identifier": runtime, "supportedDeviceTypes": [
            {"identifier": model}, {"identifier": small}]}]}
        with (patch.object(mobile, "output", side_effect=[json.dumps(devices), json.dumps(runtimes)]),
              patch.object(mobile, "ios_run") as run):
            mobile.ios_smoke(self.directory)
            self.assertEqual(run.call_count, 2)
            self.assertEqual(run.call_args_list[0].args, (self.directory, runtime, model))
            run.assert_called_with(self.directory, runtime, small, compact=True)

    def test_compact_run_requires_large_type_and_always_cleans_up(self):
        device = "11111111-2222-3333-4444-555555555555"
        with patch.object(mobile, "output", side_effect=[device, "large"]), patch.object(mobile, "run") as run:
            with self.assertRaisesRegex(RuntimeError, "accessibility"):
                mobile.ios_run(self.directory, "runtime", "model", compact=True)
            run.assert_called_with("xcrun", "simctl", "delete", device)

    def test_release_cannot_skip_a_platform(self):
        for flag in ("--skip-ios", "--skip-android"):
            result = subprocess.run(["bash", "scripts/release.sh", flag, "--dry-run"], cwd=mobile.ROOT,
                                    capture_output=True, text=True)
            self.assertEqual(result.returncode, 2)
            self.assertIn("both local platform checks", result.stderr)

    def test_failed_smoke_stops_before_tag_or_upload(self):
        release = (mobile.ROOT / "scripts/release.sh").read_text()
        start = release.index("\nbuild_android\n")
        end = release.index("git push origin")
        # Exercise the real sequencing with no access to the repository or external commands.
        stub = """
set -euo pipefail
PATH=/nonexistent
tag=v1.2.3
dist_dir=dist
release_sha=tested
log() { :; }
build_android() { echo android; }
build_ios() { echo ios; }
require_clean_release_tree() { :; }
git() { echo tested; }
python3() { echo "$1"; return 23; }
"""
        result = subprocess.run(["bash", "-c", stub + release[start:end] + "echo publish"],
                                cwd=self.directory, capture_output=True, text=True)
        self.assertEqual(result.returncode, 23)
        self.assertEqual(result.stdout.splitlines(), ["android", "ios", "scripts/mobile_smoke.py"])
