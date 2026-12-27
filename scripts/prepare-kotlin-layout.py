#!/usr/bin/env python3
"""Stage Toolchain's conventional layout without moving Gradle-owned sources.

Only changed files are copied and deleted source files are removed from the mirror.
The staged directories are disposable; module descriptors remain checked in.
"""
import os
from pathlib import Path
import shutil
import subprocess
import sys

ROOT = Path(__file__).resolve().parent.parent
ADAPTERS = ROOT / "kotlin-build"


def mirror(source: Path, destination: Path, keep: tuple[str, ...] = ()) -> None:
    if destination.is_symlink():
        destination.unlink()
    destination.mkdir(parents=True, exist_ok=True)
    for link in destination.rglob("*"):
        if link.is_symlink():
            link.unlink()
    expected = set()
    if source.is_dir():
        for item in source.rglob("*"):
            relative = item.relative_to(source)
            expected.add(relative)
            target = destination / relative
            if item.is_dir():
                if target.is_file():
                    target.unlink()
                target.mkdir(parents=True, exist_ok=True)
            else:
                if target.is_dir():
                    shutil.rmtree(target)
                if not target.is_file() or item.read_bytes() != target.read_bytes():
                    target.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copy2(item, target)
    for target in sorted(destination.rglob("*"), reverse=True):
        relative = target.relative_to(destination)
        if any(relative == Path(entry) or Path(entry) in relative.parents for entry in keep):
            continue
        if relative not in expected:
            if target.is_dir():
                target.rmdir()
            else:
                target.unlink()


def prepare() -> None:
    for source_set in ["commonMain", "androidMain", "iosMain", "jvmMain", "commonTest", "jvmTest", "iosTest"]:
        platform = source_set.replace("Main", "").replace("Test", "")
        folder = "test" if source_set.endswith("Test") else "src"
        if platform != "common":
            folder += "@" + platform
        mirror(ROOT / "shared/src" / source_set / "kotlin", ADAPTERS / "shared" / folder)
    mirror(ROOT / "shared/src/commonMain/composeResources", ADAPTERS / "shared/composeResources")
    mirror(ROOT / "shared/src/jvmTest/resources", ADAPTERS / "shared/testResources@jvm")
    # PackSanity ships its bindings. Retire the mirrors left by older trial builds.
    for target in ("ios", "iosArm64", "iosSimulatorArm64"):
        interop = ADAPTERS / "shared" / ("cinterop@" + target)
        if interop.is_symlink():
            interop.unlink()
        elif interop.is_dir():
            shutil.rmtree(interop)
    mirror(ROOT / "desktopApp/src", ADAPTERS / "desktopApp/src")
    for name in ["androidApp"]:
        # Copy only main sources: androidTest must never enter a production artifact.
        mirror(ROOT / name / "src/main", ADAPTERS / name / "src", keep=("buildConfig",) if name == "androidApp" else ())
        mirror(ROOT / name / "src/main/res", ADAPTERS / name / "res", keep=("raw", "values/com_google_firebase_crashlytics_mappingfileid.xml") if name == "androidApp" else ())

    mirror(ROOT / "androidApp/src/googlePlay/kotlin", ADAPTERS / "androidApp/src/googlePlay")


def values(arguments: list[str], short: str, long: str) -> list[str]:
    result = []
    for index, argument in enumerate(arguments):
        if argument in [short, long] and index + 1 < len(arguments):
            result.append(arguments[index + 1])
        elif argument.startswith(long + "="):
            result.append(argument.split("=", 1)[1])
    return result


def prepare_android_app(arguments: list[str]) -> None:
    if not any(command in arguments for command in ["build", "package", "test", "run"]) or any(flag in arguments for flag in ["--help", "-h"]):
        return
    platforms = values(arguments, "-p", "--platform")
    modules = values(arguments, "-m", "--module") + values(arguments, "-m", "--include-module")
    if platforms and "android" not in platforms:
        return
    if modules and "androidApp" not in modules:
        return
    tasks = [":androidApp:generateDebugBuildConfig", ":androidApp:debugOssLicensesTask"]
    if (ROOT / "androidApp/google-services.json").is_file():
        tasks.extend([
            ":androidApp:processDebugGoogleServices",
            ":androidApp:injectCrashlyticsMappingFileIdDebug",
        ])
    # Toolchain artifacts are development builds; production versions/signing remain in Gradle.
    environment = os.environ.copy()
    for name in ["RELEASE_VERSION_NAME", "RELEASE_VERSION_CODE"]:
        environment.pop(name, None)
    subprocess.run([str(ROOT / "gradlew"), *tasks], cwd=ROOT, env=environment, check=True)
    mirror(ROOT / "androidApp/build/generated/source/buildConfig/debug", ADAPTERS / "androidApp/src/buildConfig")
    mirror(ROOT / "androidApp/build/generated/res/debugOssLicensesTask/raw", ADAPTERS / "androidApp/res/raw")
    if (ROOT / "androidApp/google-services.json").is_file():
        # Let the Toolchain's own Google Services integration consume the same configuration.
        shutil.copy2(ROOT / "androidApp/google-services.json", ADAPTERS / "androidApp/google-services.json")
        generated = ROOT / "androidApp/build/generated/res/injectCrashlyticsMappingFileIdDebug/values"
        for resource in generated.glob("*.xml"):
            destination = ADAPTERS / "androidApp/res/values" / resource.name
            destination.parent.mkdir(parents=True, exist_ok=True)
            if not destination.exists() or destination.read_bytes() != resource.read_bytes():
                shutil.copy2(resource, destination)
    else:
        (ADAPTERS / "androidApp/google-services.json").unlink(missing_ok=True)
        (ADAPTERS / "androidApp/res/values/com_google_firebase_crashlytics_mappingfileid.xml").unlink(missing_ok=True)


def prepare_ios_runtime(arguments: list[str]) -> None:
    if not any(command in arguments for command in ["build", "test", "package"]) or any(flag in arguments for flag in ["--help", "-h"]):
        return
    platforms = values(arguments, "-p", "--platform")
    modules = values(arguments, "-m", "--module") + values(arguments, "-m", "--include-module")
    targets = [target for target in ["iosArm64", "iosSimulatorArm64"] if not platforms or target in platforms]
    if not targets or (modules and "shared" not in modules):
        return
    subprocess.run([str(ROOT / "gradlew"), ":shared:stageIosTrackerPayload"], cwd=ROOT, check=True)


if __name__ == "__main__":
    prepare_ios_runtime(sys.argv[1:])
    prepare()
    prepare_android_app(sys.argv[1:])
