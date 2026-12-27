# Releasing Waystone

The release checkout identifies the authorized GitHub repository in
`private-validation/release-repository`. The exporter excludes this file.
Local builds do not need it. The public [WaystoneApp repository](https://github.com/Nattle/WaystoneApp)
receives a source snapshot and signed APKs for each successful release.

## Public handoff

Run `scripts/release.sh` from a clean checkout of the default branch.
The script stages a private draft and dispatches the **iOS release** workflow.
That workflow checks the repository identity, calls **Android release**, verifies both platforms, uploads to
App Store Connect and publishes the private release. The final **Publish source and
signed APKs to WaystoneApp** job runs on a separate runner after those steps succeed.
The local script returns after dispatch. Check the last job for the public result.

Keep `WAYSTONE_APP_RELEASE_TOKEN` in GitHub Actions secrets.
It needs Contents read and write access to `Nattle/WaystoneApp`, including permission
to push directly to `main`, create version tags and publish releases. No signing
credentials or release workflows need to be installed in WaystoneApp.

The publisher checks both APKs against the tested manifest and exports the exact
tagged commit through `scripts/export-public-source.py`. Ignored local files never
enter the export. The `export-ignore` rule excludes `private-validation/`. The
exporter checks the file set and rejects symlinks, release repository references,
hardcoded Apple team IDs, Firebase app IDs and common credential patterns.

- A fresh clone of WaystoneApp receives the checked source. The new commit has
  only the public `main` tip as its parent. The branch and its version tag are
  pushed together without force. An existing tag can only be reused for matching source.
- WaystoneApp owns its `.github/` directory. Its funding settings and other public-only
  files survive each update. The source snapshot owns matching paths, including
  `README.md`. The generated `.waystone-source.json` lists those paths so deleted
  source files disappear on the next release. Make source edits in the development checkout.
- The public release contains both signed APKs, the full checked source ZIP
  (including the workflow definitions) and all three SHA-256 files. The job checks
  GitHub's asset digests before publishing the draft. The AAB, IPA, dSYMs and
  release manifest stay private.

If the public job fails, fix the cause and rerun **only the failed job** in the
original workflow run. A successful Git push may already be visible. The retry
uses the same public tag, repairs an incomplete draft and verifies any already
published assets. It never moves a tag or overwrites published assets. A conflicting
tag or newer public version needs investigation before proceeding.

To inspect the source locally without pushing anything, run
`python3 scripts/export-public-source.py dist/waystone-review.zip` from the intended
commit. Use a new output filename each time.

## Before publication

1. Review [component sources and notices](../THIRD_PARTY_NOTICES.md). Verify the
   pinned sources and build inputs remain available to recipients, including native
   libraries, Python dependencies and bundled worlds. Test a build from a clean export.
2. Review rights for art, fonts, screenshots, fixtures and bundled archives. Check
   license compatibility separately for each distribution, including linked SDKs,
   store terms, signing, installation requirements and imported executable code.
   Document any unresolved issues before deciding which builds to ship.
3. Run `python3 scripts/check-public-source.py --history` in a full public clone.
   This checks filenames in the index and all local refs, including deleted paths.
   Scan the history and source archive separately for credentials. Review detected
   files locally and rotate any compromised credentials.
4. Check that the [Firebase client configurations](firebase-leaderboard.md) are current.
   The local release script uses `iosApp/iosApp/GoogleService-Info.plist` first, then
   `GOOGLE_SERVICE_INFO_PLIST_BASE64`, then the last copy tracked in the
   release commit’s history. It checks the iOS bundle ID and Firebase project against
   the Android configuration before building. It removes temporary plists on exit.
   If history is unavailable or the Firebase app has changed, download the current
   plist and save it at the ignored path above.

Review [GPLv3 sections 5, 6 and 10](https://www.gnu.org/licenses/gpl-3.0.html),
[Apple’s review guidelines](https://developer.apple.com/app-store/review/guidelines/#software-requirements),
[Apple’s developer agreement](https://developer.apple.com/support/terms/apple-developer-program-license-agreement/)
and [Google Play’s device and network abuse policy](https://support.google.com/googleplay/android-developer/answer/9888379).
The automated checks do not certify compliance.

## Release assets

Release files are stored as GitHub Release assets. The Android and iOS workflows reuse those
assets directly; they do not retain duplicate Actions artifacts against the Actions storage quota.

The **Actions storage cleanup** workflow runs daily and after successful release workflows.
It deletes only recognized release-artifact copies older than one day, after every ZIP member
matches an uploaded asset on the corresponding published Release by size and SHA-256. Copies
with missing, changed, draft, or unverifiable Release counterparts are retained. The job rechecks Release identities
before deletion and records its results in the run log and summary, without uploading another
Actions artifact. Release assets and build caches are never deleted by this cleanup.

Manual runs default to dry-run; clear the `dry_run` input to delete verified copies. Locally:

```shell
python3 scripts/cleanup-actions-artifacts.py --repo "$(cat private-validation/release-repository)"
# Add --delete to apply the verified cleanup.
```

The tag is the only release-version source. For a tag such as `v1.4.0`:

```text
versionName = 1.4.0
versionCode = 1,004,000
```

`versionCode` is calculated as `major × 1,000,000 + minor × 1,000 + patch`. Minor and patch components must each be less than 1000, and every release tag must be newer than the existing stable tags. Release builds fail when version metadata or signing credentials are missing; ordinary local builds use the visibly non-release version `0.0.0-dev`.

### Publish a release

Run from a clean checkout of the pushed release commit on an Apple Silicon Mac. Install
the project JDK, Python 3.13, GitHub CLI (authenticated), jq, Xcode with an available iPhone
simulator and the Android SDK. Install the loopback test dependency with
`python3 -m pip install -r scripts/requirements-smoke.txt`. Include Android SDK Platform-Tools, Emulator, latest
Command-line Tools and the API 34 default ARM64 image
(`system-images;android-34;default;arm64-v8a`). Xcode must support
`xcresulttool get test-results summary` and `xcresulttool get test-results tests`. Keep `APP_STORE_CONNECT_ISSUER_ID`,
`APP_STORE_CONNECT_KEY_ID` and `APP_STORE_CONNECT_PRIVATE_KEY` in GitHub Actions secrets for the final upload. Only the build and signing inputs in the
[release template](../scripts/release.env.example) are needed locally.

```shell
# First setup only. Fill in the ignored file before releasing.
cp -n scripts/release.env.example scripts/release.env
scripts/release.sh --dry-run
scripts/release.sh
```

The script proposes a patch bump or accepts `--tag vX.Y.Z`. The dry run checks the local
commit and tag plan only. A real run always completes these checks locally before pushing
the tag or creating a draft, including with `--yes`.

1. Run formatting checks, the top-level tests, explicit shared JVM and Android host tests,
   Python script tests, PackSanity catalog packaging and bundled-world imports. The large
   optional local pack corpus is excluded. Run pinned archive probes for changed pack behavior.
2. Run Android instrumentation on a disposable emulator, lint and verify both signed
   distributions, and stage the AAB and APKs. Run the Kotlin iOS simulator suite and export
   the signed IPA and dSYMs.
3. Check the final APKs, AAB and IPA against the locked PackSanity runtime, adapter and staged
   worlds. Run the [Android smoke matrix](android-smoke-tests.md) using the exact signed APKs.
   Both APK variants run in parallel, starting with the upgrades. Set `WAYSTONE_SMOKE_JOBS=1`
   before launching the release script to use one emulator at a time with identical coverage.
   This requires network access to the catalog and latest stable public WaystoneApp release.
4. Run WaystoneUITests in Debug on a new iPhone simulator. Verify that every required
   [mobile smoke case](android-smoke-tests.md#local-pack-runtime-smoke) passed. Repeat the
   large-text case on a compact iPhone with accessibility text enabled. Inspect
   `dist/<tag>/ios-smoke.xcresult` and `dist/<tag>/ios-compact.xcresult` in Xcode.
   The script deletes each simulator even after a failed test.

The simulator runs a separate build. Before store rollout, install over the previous version
on a physical iPhone through TestFlight and check saved slots, settings, imported packs and
a real file import. Check a live Archipelago connection manually on both platforms.

After the checks pass, the script records the commit and five file hashes in
`dist/<tag>/release-manifest.json`, stages the files on a private draft and dispatches
the release workflow. Invalid or missing staged files stop publication. The iOS finalizer verifies
the original manifest again, attaches checked source from the tag and uploads to App Store
Connect. The [public handoff](#public-handoff) follows private publication.
Keep the local debug symbols and reports. Copy any diagnostics you need before a retry,
as the script recreates the tag’s staging directory.

Local iOS releases require at least 10 GiB free on both the repository and temporary-file
volumes before building. This minimum is a preflight check; a clean build may need more.
Run Android and iOS artifact builds in sequence when sharing one checkout because they use the
same Gradle build outputs. The local release script already runs them in this order.
Archive output is retained in `dist/<tag>/ios-archive.log` and is not uploaded to the release.
If Xcode reports `Compile Kotlin Framework` failed, inspect that log for the earlier Gradle
or linker error. A `libtool` write failure with `errno=28` means the disk ran out of space;
the script-phase dependency-analysis notes do not cause the archive failure.

Upload `dist/v1.4.0/waystone-v1.4.0.aab` to Google Play. The signed, R8-obfuscated `dist/v1.4.0/waystone-v1.4.0.apk` is available for direct distribution. Do not build or upload release artifacts from `androidApp/release`; generated release files are intentionally excluded from Git.

Use `WaystoneLinks.PRIVACY_POLICY` for both the in-app Privacy Policy button and the Google Play
Console and App Store Connect privacy-policy fields. Before each mobile release, open the
button from a fresh install, then review Data safety against the release: user-selected
Archipelago connections, GitHub tracker downloads, local-only persisted data, and the final
dependency tree for SDK data collection. Keep any analytics opt-in or additional-disclosure
work separate from this baseline.

Do not move or recreate a published tag. Make the next semantic-version release instead.

### Android release resilience checklist

The release script runs shared tests and lint. It uses a disposable emulator for
debug instrumentation. To repeat the shared and instrumented tests with debug lint,
run the following commands.

```shell
./gradlew :shared:jvmTest :shared:testAndroidHostTest :androidApp:lintDebug -PexcludeLocalPacksCorpus=true
python3 scripts/android-regressions.py
```

The instrumented suite verifies that a recreated Android session preserves loaded-pack, server,
port, slot, and tracker identifiers, including RTL/non-English values. On devices, manually verify
the following small matrix with a loaded pack and again while connected to a server:

| Coverage | Device-only check |
| --- | --- |
| Form factor | Small phone, large phone, and tablet |
| Display | Portrait and landscape; a display cutout if the device has one; dark mode |
| Android version | API 27 and the current Android release |
| Lifecycle | Rotate, enable **Don't keep activities** to recreate the process, then background and return under memory pressure |
| Locale | One RTL locale and one non-English LTR locale; confirm pack name, server, slot, and protocol identifiers remain exact |

Record the devices and Android versions used with the release notes. This is a smoke matrix, not a
localization acceptance test.

### Signing setup

The workflow requires these GitHub Actions secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`
- `GOOGLE_SERVICES_JSON_BASE64`

To create the keystore once:

```shell
keytool -genkeypair -v \
  -keystore waystone-release.jks \
  -alias waystone \
  -keyalg RSA -keysize 2048 -validity 10000
```

Encode it for `ANDROID_KEYSTORE_BASE64`:

```shell
base64 < waystone-release.jks | tr -d '\n'
```

Encode the Firebase Android configuration downloaded from the Firebase console for
`GOOGLE_SERVICES_JSON_BASE64`:

```shell
base64 < androidApp/google-services.json | tr -d '\n'
```

Store the output of each encoding command as the secret value, not the command itself.

Keep a secure backup of the keystore and credentials outside the repository. All future Play updates must use the same signing key.
