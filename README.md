# Waystone

Waystone is a mobile tracker for Archipelago. Connect to a multiworld, import a
PopTracker pack or an APWorld, and follow checks, inventory and maps on Android or iOS.

## Download Waystone

### [Get it on Google Play](https://play.google.com/store/apps/details?id=dev.nattle.waystone) · [Download on the App Store](https://apps.apple.com/us/app/waystone-tracker/id6800840058)

You can also [download the Android APK from GitHub](https://github.com/Nattle/WaystoneApp/releases/latest).

<p align="center">
  <img src="assets/ss-games.png" alt="Game selection" width="30%">
  <img src="assets/ss-connect-dark.png" alt="Archipelago connection settings" width="30%">
  <img src="assets/ss-map.png" alt="Tracker map" width="30%">
</p>

## Closed beta

### Android

1. Join the [Waystone testing group](https://groups.google.com/g/waystone-testing) with the Google account you use for Google Play.
2. Follow the links in the group to install Waystone from Google Play. Access may take a few minutes to activate.

### iOS

1. Install [TestFlight from the App Store](https://apps.apple.com/us/app/testflight/id899247664).
2. Open the [Waystone beta invitation](https://testflight.apple.com/join/hW9BzJfB) on your device, accept the invitation and install Waystone.

## Development

Shared Kotlin and Compose code lives in `shared`. Android and iOS are production
targets. Desktop supports development and smoke testing. Gradle downloads the
checksum-pinned [PackSanity 0.2.1](https://github.com/Nattle/PackSanity/tree/v0.2.1)
parser and native runtimes. A separate PackSanity checkout is optional.

See the [feature guide](docs/feature-guide.md) for code ownership and the
[repository instructions](AGENTS.md) for coding conventions. Maintainers use the
[release guide](docs/releasing.md) to sign builds and publish source snapshots.

## Run locally

Build scripts need Python 3.9 or newer on PATH (`python3` on macOS and Linux,
`python` on Windows). Gradle downloads and verifies the exact CPython version
for Universal Tracker tests and desktop packaging on first use.

```shell
# Android debug APK without Google configuration
./gradlew :androidApp:assembleDebug -PgooglePlayServices=false

# Desktop
./gradlew :desktopApp:run

# Desktop with Compose hot reload
./gradlew :desktopApp:hotRun --auto
```

For iOS, open `iosApp/iosApp.xcodeproj` in Xcode. For a physical device, select
your own signing team and a bundle identifier you can register.

Neither platform needs Firebase configuration for local development. To enable
analytics and the leaderboard, [configure your own Firebase project](docs/firebase-leaderboard.md).

Build a native desktop distribution with `./gradlew :desktopApp:packageDistributionForCurrentOS`.
Use Gradle for development and releases. The experimental [Kotlin Toolchain integration](docs/kotlin-toolchain-trial.md)
still needs PackSanity dependency resolution.

## Desktop smoke tests

GitHub Actions runs the desktop smoke matrix when a `vX.Y.Z` tag is pushed.

```shell
./gradlew :desktopApp:test --tests '*Desktop*SmokeTest'
./gradlew :desktopApp:createDistributable
# macOS app bundle
python3 scripts/desktop-smoke.py --require-universal-tracker desktopApp/build/compose/binaries/main/app/dev.nattle.waystone.app/Contents/MacOS/dev.nattle.waystone
# Linux app image, from a graphical session or under xvfb-run
python3 scripts/desktop-smoke.py --require-universal-tracker desktopApp/build/compose/binaries/main/app/dev.nattle.waystone/bin/dev.nattle.waystone
```

The desktop suite covers PopTracker downloads and offline slot restoration, opening an included
APWorld, and replaying Archipelago check and inventory updates through the desktop UT runtime.
The launcher smoke uses a disposable profile and waits for the packaged app to render Saved slots.
Set `WAYSTONE_DESKTOP_VERIFICATION_RUNTIME` to the packaged app image's `UTRuntime` directory to
run the UT suite against the exact packaged Python and adapter. Set `WAYSTONE_DESKTOP_LIVE_DOWNLOAD=1`
to also verify the real Pseudoregalia PopTracker and APWorld downloads, cache reuse, and deletion.

Gradle packages Universal Tracker for macOS, Linux, and Windows on x86_64 and arm64, using
checksum-pinned CPython and the same PackSanity adapter and bundled APWorlds as mobile.
Desktop supports local APWorld import, catalog downloads, bundled worlds, and installed companion
maps. Slots that use Universal Tracker require an Archipelago connection. Desktop saves slot setup
and appearance locally. Enter passwords again when reconnecting to password-protected rooms.

The pinned native Lua bridge is available on macOS arm64 and Linux x86_64. Other desktop builds
can open static PopTracker ZIPs. Pack-authored PopTracker update feeds remain available in the
mobile builds.

## Tests

Gradle downloads the checksum-pinned PackSanity release into `build/packsanity/`.
The shared JVM suite runs packs with PackSanity’s native PopTracker core and Lua 5.4.9
through JNI. Gradle stages the matching host bundle on macOS arm64 and Linux x86_64.
A standalone Lua interpreter cannot run the native tracker bindings.

Use [PackSanity](https://github.com/Nattle/PackSanity#readme) for standalone pack
and APWorld compatibility checks. To test Waystone integration with local archives
in `packs/`, run `./test-integration.sh` on explicit request. Pass `--packs` for ZIPs
or `--worlds` for APWorlds. Set `PACK_CORPUS_DIR` to use another directory.
Missing archives are skipped. The JVM tests exercise shared tracker state and,
for selected pack versions, inventory controls, tables and map markers. They
do not render Compose or run on a device.

To check the catalog, run `python3 tools/test-catalog-packs.py` with Python 3.11+,
an authenticated GitHub CLI, zsh and curl. This downloads supported releases and copies
bundled worlds into the ignored `packs/` directory. It respects catalog pins and keeps
older files intact. Only archives from the current manifest enter the test run.
APWorld imports require the original asset name. The test harness removes the
storage prefix for inspection. Restore the original name before manual import.
Each archive gets one `import` result. Waystone must retain the package and variant
and select the appropriate tracker mode. ZIP imports start Lua. APWorld imports
stop before Python reconstruction. The catalog run skips version-specific scenarios.

Use `--fallbacks` to also test prereleases, unreleased ZIP snapshots or earlier
matching assets when the app cannot select a release. These remain catalog errors.
Use `--reuse` to retest the saved files after verifying their hashes. See
`build/catalog/manifest.jsonl` for versions, hashes and exclusions, `checks.tsv`
for individual results and `errors.tsv` for failures. The command exits nonzero
for selection, download or test failures.

```shell
# Primary shared/JVM suite
./gradlew :shared:jvmTest -PexcludeLocalPacksCorpus=true

# Android host tests
./gradlew :shared:testAndroidHostTest

# iOS simulator tests (requires full Xcode and pinned native runtime inputs)
./gradlew :shared:iosSimulatorArm64Test

# Android lint
./gradlew :androidApp:lintDebug

# Generate approved Compose preview screenshot references (Android only)
./gradlew :androidApp:updateDebugScreenshotTest

# Compare Compose previews with their approved references
./gradlew :androidApp:validateDebugScreenshotTest
```

Compose screenshot tests are Android-only because the experimental Compose Preview Screenshot
Testing plugin does not support KMP's non-Android targets. Add `@PreviewTest` composables under
`androidApp/src/screenshotTest/kotlin`; generated references live under
`androidApp/src/screenshotTestDebug/reference` and should be committed with the test.

Run `connectedDebugAndroidTest` on a disposable emulator. The Android test runner uninstalls the
app during cleanup, clearing its local data. Set `ANDROID_SERIAL` to the test emulator's serial
to keep other connected devices out of the run.

For a repeatable real-app smoke run on a fresh disposable emulator:

```shell
scripts/android-smoke.py
# Test an exact release candidate instead of building debug:
scripts/android-smoke.py --apk /path/to/waystone-vX.Y.Z.apk
# Check local ZIP import and Lua tracking with the emulator offline:
python3 -m pip install -r scripts/requirements-smoke.txt
scripts/android-smoke.py --offline-pack --apk /path/to/waystone-vX.Y.Z.apk
```

See [Android smoke tests](docs/android-smoke-tests.md) for prerequisites, pass criteria, log
state events and failure diagnosis. The runner preserves existing devices and data.

Run packaged native UT lifecycle, canvas interaction, billing callback, and saved-slot regressions
on another owned disposable emulator with `python3 scripts/android-regressions.py`. Both runners
support explicit APK-upgrade checks; see the smoke guide for commands and signing requirements.

## Android distributions

Each public `Nattle/WaystoneApp` release provides two signed APKs and SHA-256 checksums:

- `waystone-vX.Y.Z.apk` includes Firebase analytics, Crashlytics, the popular-games leaderboard,
  and Google Play Billing.
- `waystone-vX.Y.Z-no-google.apk` excludes those SDKs and services. Tracking, package downloads,
  Archipelago connections, saved sessions, and local diagnostics remain available.

Both use `dev.nattle.waystone`, the same signing key and version code. Install one at a time;
Android permits switching between equally versioned, identically signed builds without clearing
app data. The Play Store AAB remains Google-enabled.

Local Gradle builds default to Google-enabled. To build without Google SDKs or Firebase config:

```sh
./gradlew :androidApp:assembleDebug -PgooglePlayServices=false
# Signed release (requires the usual release version/signing environment variables):
./gradlew :androidApp:assembleRelease -PgooglePlayServices=false
```

No-Google outputs use `androidApp/build/noGoogle/outputs/`; default outputs remain in
`androidApp/build/outputs/`. Gradle can clean the previous distribution’s outputs when switching
builds. The local release script verifies and stages each distribution before switching,
including checks for Google SDKs and permissions in the no-Google build.

## Mobile releases

Maintainers run
[`scripts/release.sh`](docs/releasing.md) on an Apple Silicon Mac. After the mobile
checks and App Store Connect upload succeed, WaystoneApp receives a source commit
and version tag alongside both signed APKs, the complete source ZIP and checksums.
Each public tag identifies the source for that release.
