"""Exercise local mobile release candidates before a tag or draft is created."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import io
import json
import os
from pathlib import Path
import plistlib
import re
import subprocess
import sys
import uuid
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PUBLIC = "Nattle/WaystoneApp"
LOCK = json.loads((ROOT / "gradle/packsanity.lock.json").read_text())
PYTHON = ".".join(LOCK["cpythonVersion"].split(".")[:2])
ADAPTER = "packsanity_ut_adapter.py"
WORLD_DIR = ROOT / "universalTrackerRuntime/build/staged-python/bundled-apworlds"


def digest(path):
    result = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            result.update(chunk)
    return result.hexdigest()


def run(*args):
    print("+", *args, flush=True)
    subprocess.run(args, cwd=ROOT, check=True)


def output(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True).strip()


def verify_bundle(path, version, build):
    """Check the installed runtime inputs in the final APK, AAB or exported IPA."""
    with zipfile.ZipFile(path) as bundle:
        if path.suffix == ".ipa":
            root, = [name[:-len("Info.plist")] for name in bundle.namelist()
                     if re.fullmatch(r"Payload/[^/]+\.app/Info\.plist", name)]
            info = plistlib.loads(bundle.read(root + "Info.plist"))
            if (info["CFBundleIdentifier"], info["CFBundleShortVersionString"], info["CFBundleVersion"]) != (
                    "dev.nattle.waystone", version, build):
                raise ValueError(f"Wrong iOS release identity in {path}")
            for file in ("Frameworks/Python.framework/Python", "GoogleService-Info.plist",
                         f"UTRuntime/lib/python{PYTHON}/zipfile/_path/__init__.py"):
                if not bundle.getinfo(root + file).file_size:
                    raise ValueError(f"Empty iOS resource {file}")
            modules = root + "UTRuntime/modules/"
            runtime_id = bundle.read(modules + "packsanity-runtime-id.txt")
            adapter = bundle.read(modules + ADAPTER)
            worlds = modules + "bundled-apworlds/"
        else:
            prefix = "base/" if path.suffix == ".aab" else ""
            for file in ("libpacksanity_lua_jni.so", "libpacksanity_python.so", f"libpython{PYTHON}.so"):
                if not bundle.getinfo(prefix + "lib/arm64-v8a/" + file).file_size:
                    raise ValueError(f"Empty Android library {file}")
            assets = prefix + "assets/"
            runtime_id = bundle.read(assets + "packsanity/packsanity-runtime-id.txt")
            with zipfile.ZipFile(io.BytesIO(bundle.read(assets + "packsanity/runtime.zip"))) as runtime:
                adapter = runtime.read("modules/" + ADAPTER)
            worlds = assets + "bundled-apworlds/"
        if runtime_id.decode().strip() != LOCK["runtimeId"] or adapter != (WORLD_DIR.parent / ADAPTER).read_bytes():
            raise ValueError(f"Runtime mismatch in {path}")
        expected = {p.name for p in WORLD_DIR.glob("*.apworld")}
        actual = {n[len(worlds):] for n in bundle.namelist() if n.startswith(worlds) and n.endswith(".apworld")}
        if not expected or actual != expected:
            raise ValueError(f"Bundled world list mismatch in {path}")
        for name in expected:
            if bundle.read(worlds + name) != (WORLD_DIR / name).read_bytes():
                raise ValueError(f"Bundled world mismatch in {path}: {name}")
    return digest(path)


def release_number(tag):
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", tag):
        raise ValueError(f"Unexpected version tag {tag}")
    return tuple(map(int, tag[1:].split(".")))


def previous_apk(release, suffix, directory):
    tag = release["tag_name"]
    release_number(tag)
    name = f"waystone-{tag}{suffix}.apk"
    asset, = [a for a in release["assets"] if a["name"] == name]
    path = directory / name
    if not path.exists() or "sha256:" + digest(path) != asset["digest"]:
        run("gh", "release", "download", tag, "--repo", PUBLIC, "--pattern", name,
            "--dir", directory, "--clobber")
    if "sha256:" + digest(path) != asset["digest"]:
        raise ValueError(f"Previous release APK failed verification: {name}")
    return path


def android(directory, tag, build, sha):
    release = json.loads(output("gh", "api", f"repos/{PUBLIC}/releases/latest"))
    if release_number(release["tag_name"]) >= release_number(tag):
        raise ValueError("The candidate must be newer than the latest public release")
    cache = ROOT / "build/upgrade-apks"
    cache.mkdir(exist_ok=True, parents=True)
    hashes = {}
    bundle = directory / f"waystone-{tag}.aab"
    hashes[bundle.name] = verify_bundle(bundle, tag[1:], build)
    variants = {}
    for suffix, variant in (("", "google"), ("-no-google", "no-google")):
        apk = directory / f"waystone-{tag}{suffix}.apk"
        hashes[apk.name] = verify_bundle(apk, tag[1:], build)
        variants[variant] = (apk, previous_apk(release, suffix, cache))

    run("./gradlew", ":smokeDriver:assembleDebug", ":smokeDriver:assembleDebugAndroidTest")

    def exercise(variant, case):
        apk, previous = variants[variant]
        flags = {"upgrade": ["--upgrade-from", previous], "offline": ["--offline-pack"],
                 "fresh": ["--layout-regressions"] if variant == "google" else []}[case]
        report = directory / f"smoke-{variant}-{case}"
        run(sys.executable, "scripts/android-smoke.py", "--driver-built", "--apk", apk, "--output", report, *flags)
        evidence = json.loads((report / "report.json").read_text())
        if (evidence["status"] != "passed" or not evidence["checks"]
                or evidence["apkSha256"] != hashes[apk.name] or evidence["gitCommit"] != sha
                or (case == "upgrade" and evidence.get("upgradeFrom", {}).get("sha256") != digest(previous))):
            raise RuntimeError(f"Missing or mismatched Android smoke evidence in {report}")

    # Catch migration failures before spending time on either long offline flow.
    # Each subprocess owns its own emulator, private adb server and evidence.
    workers = int(os.environ.get("WAYSTONE_SMOKE_JOBS", "2"))
    if workers not in (1, 2):
        raise ValueError("WAYSTONE_SMOKE_JOBS must be 1 or 2")
    with ThreadPoolExecutor(max_workers=workers) as pool:
        for case in ("upgrade", "offline", "fresh"):
            runs = {variant: pool.submit(exercise, variant, case) for variant in variants}
            failures = []
            for variant, future in runs.items():
                try:
                    future.result()
                except subprocess.CalledProcessError as error:
                    report = directory / f"smoke-{variant}-{case}" / "report.json"
                    reason = f"process exited with status {error.returncode}"
                    try:
                        evidence = json.loads(report.read_text())
                        if isinstance(evidence, dict) and evidence.get("error"):
                            reason = evidence["error"]
                    except (OSError, ValueError):
                        pass  # The process may have failed before writing its report.
                    failures.append(f"{variant} {case}: {reason} ({report})")
            if failures:
                raise RuntimeError("Android smoke failed:\n" + "\n".join(failures))
    return hashes


def iphone(devices):
    choices = []
    for runtime, models in devices.items():
        match = re.search(r"\.iOS-([0-9-]+)$", runtime)
        if not match:
            continue
        version = tuple(map(int, match[1].split("-")))
        for model in models:
            identifier = model.get("deviceTypeIdentifier", "")
            if version >= (16,) and model.get("isAvailable") and ".iPhone-" in identifier:
                choices.append((version, runtime, identifier))
    if not choices:
        raise RuntimeError("Install an iOS simulator runtime with an available iPhone in Xcode")
    return max(choices)[1:]


IOS_CASES = {
    "testLaunchPickerAndRestore", "testMapRotation", "testMarkerAndBackground",
    "testRapidNavigation", "testReconnect", "testSlotDialogAndVariant",
    "testSlotSwitchAndLoadingRotation", "testSmallScreenLargeText",
}


def passed_cases(nodes):
    for node in nodes:
        if node["nodeType"] == "Test Case" and node["result"] == "Passed":
            yield node["nodeIdentifier"].split("/")[-1].removesuffix("()")
        yield from passed_cases(node.get("children", []))


def ios_run(directory, runtime, model, *, compact=False):
    device = output("xcrun", "simctl", "create", "Waystone Release Smoke", model, runtime)
    uuid.UUID(device)  # Never pass a group selector to simctl delete.
    result = directory / ("ios-compact.xcresult" if compact else "ios-smoke.xcresult")
    suite = "WaystoneUITests"
    required = IOS_CASES
    try:
        if compact:
            run("xcrun", "simctl", "bootstatus", device, "-b")
            run("xcrun", "simctl", "ui", device, "content_size", "accessibility-medium")
            if output("xcrun", "simctl", "ui", device, "content_size") != "accessibility-medium":
                raise RuntimeError("Could not enable accessibility text size on the compact iPhone")
            suite += "/WaystoneSmokeTests/testSmallScreenLargeText"
            required = {"testSmallScreenLargeText"}
        run("xcodebuild", "test", "-project", "iosApp/iosApp.xcodeproj", "-scheme", "iosApp",
            "-destination", f"platform=iOS Simulator,id={device}", "-parallel-testing-enabled", "NO",
            f"-only-testing:{suite}", "-resultBundlePath", result)
        summary = json.loads(output("xcrun", "xcresulttool", "get", "test-results", "summary", "--path", result))
        if not summary["passedTests"] or summary["failedTests"] or summary["skippedTests"]:
            raise RuntimeError(f"Missing, skipped or failed iOS smoke tests in {result}")
        tests = json.loads(output("xcrun", "xcresulttool", "get", "test-results", "tests", "--path", result))
        missing = required.difference(passed_cases(tests["testNodes"]))
        if missing:
            raise RuntimeError(f"Missing iOS smoke cases in {result}: {sorted(missing)}")
    finally:
        run("xcrun", "simctl", "delete", device)


def ios_smoke(directory):
    runtime, model = iphone(json.loads(output("xcrun", "simctl", "list", "devices", "available", "--json"))["devices"])
    ios_run(directory, runtime, model)
    runtimes = json.loads(output("xcrun", "simctl", "list", "runtimes", "--json"))["runtimes"]
    supported = next(r["supportedDeviceTypes"] for r in runtimes if r["identifier"] == runtime)
    for suffix in ("iPhone-SE-3rd-generation", "iPhone-13-mini", "iPhone-12-mini", "iPhone-17e"):
        compact = f"com.apple.CoreSimulator.SimDeviceType.{suffix}"
        if any(d["identifier"] == compact for d in supported):
            ios_run(directory, runtime, compact, compact=True)
            return
    raise RuntimeError(f"No supported compact iPhone model on {runtime}")


def manifest(directory, tag, sha):
    items = []
    for platform, suffixes in (("android", (".aab", ".apk", "-no-google.apk")),
                               ("ios", (".ipa", "-dSYMs.zip"))):
        for suffix in suffixes:
            name = f"waystone-{tag}{suffix}"
            items.append({"platform": platform, "name": name, "sha256": digest(directory / name)})
    return {"git_sha": sha, "tag": tag, "artifacts": items, "local_checks": "mobile-v1"}


def verify_manifest(directory, tag, sha):
    tested = json.loads((directory / "release-manifest.json").read_text())
    if tested != manifest(directory, tag, sha):
        raise ValueError("Release files differ from the locally tested build. Run scripts/release.sh.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tag")
    parser.add_argument("directory", type=Path)
    parser.add_argument("--verify-manifest", metavar="SHA", help="Check downloaded drafts against the tested commit")
    args = parser.parse_args()
    directory = args.directory.resolve()
    major, minor, patch = release_number(args.tag)
    if args.verify_manifest:
        verify_manifest(directory, args.tag, args.verify_manifest)
        return
    sha = output("git", "rev-parse", "HEAD")
    build = str(major * 1000000 + minor * 1000 + patch)
    ipa = directory / f"waystone-{args.tag}.ipa"
    hashes = {ipa.name: verify_bundle(ipa, args.tag[1:], build)}
    hashes.update(android(directory, args.tag, build, sha))
    ios_smoke(directory)
    tested = manifest(directory, args.tag, sha)
    for item in tested["artifacts"]:
        if not item["name"].endswith("-dSYMs.zip") and hashes.get(item["name"]) != item["sha256"]:
            raise RuntimeError(f"Artifact changed during smoke testing: {item['name']}")
    (directory / "release-manifest.json").write_text(json.dumps(tested, indent=2) + "\n")


if __name__ == "__main__":
    main()
