#!/usr/bin/env python3
"""Run packaged native and Compose regression tests on an owned, disposable emulator."""
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import platform
import re
import subprocess
import tempfile
import time
import zipfile

spec = importlib.util.spec_from_file_location("android_smoke", Path(__file__).with_name("android-smoke.py"))
smoke = importlib.util.module_from_spec(spec)
spec.loader.exec_module(smoke)
ROOT = smoke.ROOT
DEFAULT_CLASSES = ["dev.nattle.waystone.LuaHostedItemInstrumentedTest",
                   "dev.nattle.waystone.PopTracker036InstrumentedTest",
                   "dev.nattle.waystone.GoogleApprovalRuntimeInstrumentedTest",
                   "dev.nattle.waystone.AboutSupportTipInstrumentedTest",
                   "dev.nattle.waystone.UniversalTrackerNativeInstrumentedTest",
                   "dev.nattle.waystone.ItemPresentationInstrumentedTest",
                   "dev.nattle.waystone.SupportTipBillingInstrumentedTest",
                   "dev.nattle.waystone.SavedTrackerSessionStoreInstrumentedTest",
                   "dev.nattle.waystone.SavedSlotNavigationInstrumentedTest"]


def assert_instrumentation_passed(output):
    if (not re.search(r"(?m)^OK \([1-9][0-9]* tests?\)", output)
            or re.search(r"FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|Process crashed|INSTRUMENTATION_STATUS_CODE: -[234]", output)):
        raise RuntimeError("Instrumentation failed or ran no tests; see instrumentation.log")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--class", dest="classes", action="append", help="Test class; repeat to select several")
    parser.add_argument("--sdk", type=Path, default=os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or str(Path.home()/"Library/Android/sdk"))
    parser.add_argument("--upgrade-from", type=Path, help="Previous debug-signed .dev APK; seed its UT cache and progress before updating")
    parser.add_argument("--upgrade-test-from", type=Path, help="Matching previous instrumentation APK when --upgrade-from uses an older runtime API")
    parser.add_argument("--pack-archive", type=Path, help="Also load this original PopTracker ZIP through the installed Android runtime")
    parser.add_argument("--pack-variant", help="Variant for --pack-archive (default: pack default)")
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    if args.upgrade_test_from is not None:
        args.upgrade_test_from = args.upgrade_test_from.expanduser().resolve()
        if args.upgrade_from is None or not args.upgrade_test_from.is_file():
            parser.error("--upgrade-test-from requires --upgrade-from and an existing instrumentation APK")
    if args.pack_variant is not None and args.pack_archive is None:
        parser.error("--pack-variant requires --pack-archive")
    if args.pack_archive is not None:
        args.pack_archive = args.pack_archive.resolve()
        if not args.pack_archive.is_file() or not zipfile.is_zipfile(args.pack_archive):
            parser.error("--pack-archive must be a local ZIP")
    report = (args.output or ROOT/"build/android-regressions"/time.strftime("%Y%m%d-%H%M%S")).resolve()
    report.mkdir(parents=True, exist_ok=False)
    result = {"status": "failed", "classes": args.classes or DEFAULT_CLASSES}
    runner = smoke.Smoke(args.sdk.resolve(), report)
    try:
        with (report/"build.log").open("wb") as log:
            build = subprocess.run([str(ROOT/"gradlew"), ":androidApp:assembleDebug", ":androidApp:bundleDebugClassesToCompileJar", "--rerun", ":androidApp:assembleDebugAndroidTest"], cwd=ROOT, stdout=log, stderr=subprocess.STDOUT, timeout=1200)
            if build.returncode:
                raise RuntimeError("Build failed; see build.log")
        apk = ROOT/"androidApp/build/outputs/apk/debug/androidApp-debug.apk"
        test_apk = ROOT/"androidApp/build/outputs/apk/androidTest/debug/androidApp-debug-androidTest.apk"
        result.update(apk=str(apk), apkSha256=hashlib.sha256(apk.read_bytes()).hexdigest(),
                      testApkSha256=hashlib.sha256(test_apk.read_bytes()).hexdigest(),
                      gitCommit=smoke.command(["git", "rev-parse", "HEAD"], cwd=ROOT).decode().strip(),
                      worktreeDirty=bool(smoke.command(["git", "status", "--porcelain"], cwd=ROOT).strip()))
        with zipfile.ZipFile(apk) as payload:
            lock = json.loads((ROOT/"gradle/packsanity.lock.json").read_text())
            runtime_id = payload.read("assets/packsanity/packsanity-runtime-id.txt").decode()
            if runtime_id != lock["runtimeId"]:
                raise RuntimeError("APK runtime identity does not match the PackSanity lock")
            result["runtimeEvidence"] = {
                "runtimeId": runtime_id, "lockedCpythonVersion": lock["cpythonVersion"],
                "lockedAdapterVersion": lock["adapterVersion"],
                "lockedArchipelagoVersion": lock["archipelagoVersion"],
                "lockedArchipelagoCommit": lock["archipelagoCommit"],
                "fixtureOptions": {"celeste64": {"friendsanity": False, "signsanity": True, "carsanity": False, "checkpointsanity": False}, "dlcquest": "defaults"},
                "archives": {name: hashlib.sha256(payload.read("assets/bundled-apworlds/"+name+".apworld")).hexdigest()
                             for name in ("celeste64", "dlcquest")},
                "nativeLibraries": {name: hashlib.sha256(payload.read("lib/arm64-v8a/"+name)).hexdigest()
                                    for name in ("libpacksanity_lua_jni.so", "libpacksanity_python.so", "libpython3.13.so")},
            }
        if args.upgrade_from:
            args.upgrade_from = args.upgrade_from.expanduser().resolve()
            result["upgradeFrom"] = {"apk": str(args.upgrade_from), "sha256": hashlib.sha256(args.upgrade_from.read_bytes()).hexdigest()}
            if args.upgrade_test_from:
                result["upgradeFrom"]["testApkSha256"] = hashlib.sha256(args.upgrade_test_from.read_bytes()).hexdigest()
        image = "system-images;android-34;default;" + ("arm64-v8a" if platform.machine() in ("arm64", "aarch64") else "x86_64")
        with tempfile.TemporaryDirectory(prefix="waystone-regressions-avd-") as avd:
            try:
                print("Starting disposable regression emulator…", flush=True)
                runner.boot(Path(avd), image)
                result.update(androidApi=runner.device_api, serial=runner.serial, systemImage=image)
                runner.install(args.upgrade_from or apk)
                result.update(package=runner.package, adbServerPort=runner.adb_server_port)
                runner.adb("shell", "am", "force-stop", runner.package)
                runner.adb("install", "-g", args.upgrade_test_from or test_apk, timeout=180)
                def instrument(classes, name, **arguments):
                    extra = [part for key, value in arguments.items() for part in ("-e", key, value)]
                    output = runner.adb("shell", "am", "instrument", "-w", "-r", "-e", "class", classes,
                                        *extra, runner.package + ".test/androidx.test.runner.AndroidJUnitRunner", timeout=900).decode(errors="replace")
                    (report/name).write_text(output)
                    assert_instrumentation_passed(output)
                    return output
                if args.upgrade_from:
                    upgrade_class = "dev.nattle.waystone.UniversalTrackerUpgradeInstrumentedTest"
                    instrument(upgrade_class + "#seedBeforeUpgrade", "upgrade-seed.log", upgradePhase="seed")
                    runner.upgrade(apk)
                    if args.upgrade_test_from:
                        runner.adb("install", "-r", "-g", test_apk, timeout=180)
                    instrument(upgrade_class + "#verifyAfterUpgrade", "upgrade-verify.log", upgradePhase="verify")
                output = instrument(",".join(result["classes"]), "instrumentation.log")
                if args.pack_archive:
                    # Stage bytes in the debug app's private storage on this run's emulator.
                    archive = args.pack_archive.read_bytes()
                    result["packArchive"] = {"name": args.pack_archive.name,
                                             "sha256": hashlib.sha256(archive).hexdigest(),
                                             "variant": args.pack_variant}
                    path = runner.adb("shell", "run-as", runner.package, "pwd").decode().strip()
                    device_archive = path + "/release-probe.zip"
                    runner.adb("shell", "-T", f"run-as {runner.package} sh -c 'cat > release-probe.zip'",
                               input=archive, timeout=180)
                    arguments = {"packArchive": device_archive}
                    if args.pack_variant:
                        arguments["variantUid"] = smoke.shlex.quote(args.pack_variant)
                    instrument("dev.nattle.waystone.PackLoadProbeInstrumentedTest", "pack-archive.log", **arguments)
                runner.assert_apk_unchanged()
                if runner.fatals:
                    raise RuntimeError(runner.fatals[0])
                result["status"] = "passed"
                print(output[-3000:], flush=True)
            finally:
                runner.close()
    except (Exception, KeyboardInterrupt) as error:
        result["error"] = str(error) or type(error).__name__
        print("FAIL " + result["error"], flush=True)
    finally:
        if runner.fatals:
            result.update(status="failed", error=runner.fatals[0])
        result["fatalLogs"] = runner.fatals
        (report/"report.json").write_text(json.dumps(result, indent=2)+"\n")
        print(f"Evidence: {report}", flush=True)
    return 0 if result["status"] == "passed" else 1


if __name__ == "__main__":
    raise SystemExit(main())
