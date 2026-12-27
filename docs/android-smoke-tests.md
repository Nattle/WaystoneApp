# Android release smoke tests

## Automatic release checks

[`scripts/release.sh`](releasing.md) runs debug instrumentation first. It then runs the
following cases with the staged signed APKs. Both upgrades run first so a migration failure
is caught before the longer offline and fresh-install checks. Each round runs the two variants
concurrently on separate disposable emulators. The next round requires both reports to pass
and match their artifacts. Each PASS line identifies the run and elapsed seconds.
If a smoke process fails, the runner finishes the pair and lists the failing variant, case,
reported error and evidence path. The last PASS line can belong to the other emulator.

The matrix builds the [AndroidX UI Automator driver](../smokeDriver/src/androidTest/kotlin/dev/nattle/smoke/SmokeDriver.kt)
once. Standalone runs build it automatically. An empty debug host and its instrumentation APK
run only on the disposable device. Neither is bundled with Waystone. The host survives tracker
force-stops and upgrades, keeping one UI Automator session per emulator. The runner connects
through a private adb forward and records instrumentation output in `driver.log`.
Keep the real Android system image for release checks, including package replacement, native
libraries, the system file picker and the on-screen keyboard.

Allow at least 16 GiB free on the temporary volume for the pair, plus space for builds.
Set `WAYSTONE_SMOKE_JOBS=1` on a resource-constrained host to run the same six cases
one at a time. This setting leaves instrumentation and both iOS runs unchanged.

| Case | Google Play | No Google |
| --- | --- | --- |
| Fresh install | Baseline and layout regressions | Baseline |
| Offline | Local pack import and interaction | Local pack import and interaction |
| Upgrade | Previous Google Play APK → candidate | Previous no-Google APK → candidate |

The previous APKs come from the latest stable public `Nattle/WaystoneApp` release.
The script verifies GitHub’s SHA-256 digest even when reusing files in `build/upgrade-apks`.
Each upgrade seeds state in the old version and installs the new APK without clearing data.
Inspect `dist/<tag>/android-regressions/` and `dist/<tag>/smoke-<variant>-<case>/report.json`
for evidence. Run individual cases below to investigate failures.

## Google Play memory and DEX checks

Before releasing, review the Google Play Console Android vitals overview for daily P90
**Memory usage (Anonymous RSS + Swap)** and **Bitmap memory usage** on mobile and tablet.
Check the applicable app-state and device-RAM breakdowns against the current
[Play thresholds](https://developer.android.com/google/play/vitals). These are field metrics
for versions with data on Android 16 and later; a local smoke test cannot establish the P90.
Record the date, app versions, device/RAM and state breakdowns, metric values, and any missing
data. Investigate any threshold breach with a memory profile, including a loaded image-heavy
tracker, navigation between maps and items, and backgrounding and returning to the app.

In Play Console's App bundle explorer, inspect the actual uploaded candidate's DEX size and
optimization, shrinking, and obfuscation percentages. For apps over 10 MB of DEX, each available
metric must be at least 25%. Record the version code, DEX size and all available percentages;
R8 being enabled in Gradle does not prove the uploaded bundle meets Play's measured thresholds.
See [Google's requirement and enforcement details](https://support.google.com/googleplay/android-developer/answer/18852573).
The requirements take effect February 15, 2027. Missing Play data or a local build alone is not
evidence of compliance.

The goal is to catch broken everyday navigation, download/storage integration, offline pack
loading, and settings before a release. This is a small confidence check against the real app,
not exhaustive pack compatibility or an Archipelago protocol test. Production observation
lives in shared Compose UI, so Android and iOS describe the same state; Android logcat is the
first automated consumer.

## Run it

From the repository root:

```sh
scripts/android-smoke.py
```

This builds a debug APK, creates a fresh temporary emulator, installs the app, runs the flows,
and stops/removes that emulator. It never selects an existing emulator or phone. No app data on
an existing device is cleared. AndroidX instrumentation runs in a separate host app.
The signed tracker stays intact during the test. Gradle UTP is outside this flow.

For a release check, test the **actual candidate APK** (including its signing and R8 output):

```sh
scripts/android-smoke.py --apk /absolute/path/to/waystone-vX.Y.Z.apk
```

Run the candidate smoke separately for `waystone-vX.Y.Z.apk` and
`waystone-vX.Y.Z-no-google.apk`. For the no-Google build, use the default emulator image without
Google services and confirm About never reveals Play tips. Run
`python3 scripts/verify-no-google-apk.py /path/to/waystone-vX.Y.Z-no-google.apk` too.

A debug pass is development evidence; it is not a pass for a different release artifact. The
report records the APK path and SHA-256, application ID, source commit/worktree status, emulator
API, checks and event evidence. Network, SDK or build failures produce a failed run, never a
silent skip or fake pass. Exit code is 0 only when all checks pass.

Requirements: Python 3.9+, a working JDK/Gradle build environment for the default command,
Android SDK command-line tools (`latest/bin/avdmanager`), build-tools (`aapt`), platform-tools
(`adb`), emulator, and an installed API 34 default image for the host ABI. On Apple Silicon:

```sh
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" 'system-images;android-34;default;arm64-v8a'
```

Use `x86_64` instead on an Intel host. The runner finds the SDK from `ANDROID_SDK_ROOT`,
`ANDROID_HOME`, or the standard macOS path; `--sdk PATH` overrides it. `--system-image PACKAGE`
selects another installed image. API 34 is the reproducible baseline; this run does not replace
checks on the oldest supported and current Android versions. A headless emulator needs hardware
virtualization and at least 8 GiB free on the temporary-directory volume before boot, plus
space for the build. The AVD uses a 6 GiB userdata disk (the minimum enforced by
[the emulator](https://android.googlesource.com/platform/external/qemu/+/emu-master-dev/android-qemu2-glue/main.cpp)),
rather than avdmanager's larger default. The catalog and layout flows require access to GitHub.

## Agent procedure and pass criteria

1. Use the [standalone command](#run-it) for a baseline check. Supply the exact APK
   when available. To reproduce a release failure, match the variant and case, including
   `--offline-pack` for the [local pack check](#local-pack-runtime-smoke).
2. Read the matching `report.json`. Report the APK, result, case and evidence directory.
   A passing build, screenshot or parallel run for another variant cannot establish a pass.
3. On failure, compare `last-ui.xml` with the expected controls and values. Check
   `driver.log` for instrumentation failures and `logcat.log` for state changes and
   crashes. Use `failure.png` for visual context. Fix the cause and repeat the failed case
   in a new output directory. The full matrix is still required for release.
4. Keep instrumentation on disposable devices. Gradle UTP cleanup can uninstall the app
   and erase its data.

The baseline run checks these outcomes.

| Check | Required outcome |
| --- | --- |
| Fresh launch | Saved slots renders ready; onboarding dismisses and stays dismissed after restart. |
| About and licenses | About displays the installed APK's version and build, and the Privacy Policy action; Open source licenses opens the notice. |
| Home settings | Menu → Settings opens; choosing Dark updates rendered appearance. |
| Real download | New slot → search Pseudoregalia → Download PopTracker pack → dismiss the license review → reopen and confirm Download from GitHub. The download completes without error, reaches connection setup, and inventory contains one downloaded archive. |
| Offline runtime | Start offline saves a slot and opens PopTracker with an actual map image and item content; Items opens. No server is contacted. |
| Runtime settings | Settings opens and Back to saved slots returns to the saved-slot list. |
| Persistence and direct reopen | Force-stop and relaunch preserve the slot, archive, and Dark mode. Rename the slot and verify its new name after another relaunch. Open the renamed slot and verify the map restores directly without showing tracker selection or connection setup. |
| Saved-slot deletion | Cancel deletion and verify the slot and its Open slot action remain visible. Confirm deletion and verify the slot count drops to zero with the downloaded pack still present. After relaunch, the slot count stays at zero. |
| Cached pack reuse | Open the downloaded pack from the game catalog. Connection setup shows a loaded PopTracker pack, the archive count stays at one, and no slot is created. |
| Delete stored pack | New slot → same game shows a cached/downloaded source; Delete opens confirmation, then clears both source cache and downloaded inventory. Restart/revisit still shows it uncached. |
| Crashes | No fatal Java/native crash appears in captured logcat. Every action must complete within its timeout. |

Pseudoregalia (`highrow623/pseudoregalia_brooty`) is a public, small catalog test fixture with
maps and items. It is downloaded through the real UI/network/storage path; no fake, seeded
archive, backend, credentials, or game-specific production behavior is used. The latest public
release can change. Record its current identity from the catalog and investigate upstream
changes/network limits if the download fails; do not weaken the pass criteria. Changing this
fixture requires verifying the new pack has maps/items and running the whole suite.

Evidence is under `build/android-smoke/<timestamp>/` by default (`--output PATH` selects a new
folder). `report.json` includes the state events used by each assertion; `logcat.log` preserves
ordered events and crash output; `emulator.log`, `build.log` when built, and `last-ui.xml` aid
reproduction. The runner locks its emulator port pair through shutdown. It owns a private adb server with scanning and USB discovery
disabled; ordinary installs through the shared adb server cannot target it. Cleanup stops only
that private server. It also verifies that the installed APK path stays unchanged; an explicit
external reinstall invalidates the run even if later UI events look healthy. The emulator and its local data are disposable
even on a failed run. A process
killed with SIGKILL cannot clean itself up; stop only the serial recorded in that run's logs,
then remove its `waystone-smoke-avd-*` temporary directory. Do not stop unrelated devices.

The About and license checks inspect enabled UI text in a fresh UIAutomator dump. In an upgrade run
these checks use the newly installed candidate's version metadata. Open the external policy and
review disclosures and dependency notices separately for each release.

## UI event contract

`UiStateEvent` emits after composition via `LaunchedEffect`, on relevant state transitions,
not on every recomposition and not merely when a command is requested. Android uses
`com.orhanobut.logger` with the `WaystoneUi` tag and a single-line format:

```text
WAYSTONE_UI {"version":1,"event":"runtime","state":{"panel":"Map","mode":"PopTracker","connected":false,"loading":false,"error":false,"generation":1,"maps":1,"mapImageReady":true,"hasItems":true,"checks":42}}
```

Version 1 event names and fields:

- `workspace`: rendered screen (`SavedSlots`, `Tracker`, `Connection`, `Runtime`), app readiness,
  loading/restoring-slot flags, package-loaded flag, mode, offline flag, error flag, workspace
  generation, saved-slot/downloaded-package counts, theme mode and onboarding visibility.
- `item_presentation`: total and visible group counts, visible supplemental page count, active
  selector count, card/grid/canvas cell counts and canvas-image-byte readiness. Counts describe
  the selected presentation; they do not impose production inventory limits.
- `runtime`: selected panel, mode, connection/loading/error flags, workspace generation, map
  count, map-image-byte readiness, item availability and check count.
- `catalog`: game-selection/loading flags and deletion-confirmation visibility.
- `catalog_review`: public catalog source ID and review readiness before confirmation.
- `catalog_source`: public catalog source ID, cached/downloaded/available/bundled flags.
- `settings`: home settings scope. Runtime settings uses `runtime.panel=Settings`.
- `appearance`: selected theme and color mode for a composed appearance control.

These are local diagnostics, not analytics. Do not include server addresses, ports, passwords,
slot names, session IDs/names, search queries, chat text, filenames, user-entered text or raw
errors. Use enums, booleans, counts and public catalog IDs. Preserve typed JSON and increment the
version for incompatible contract changes. Multiple composed sources can emit `catalog_source`;
consumers must match the source ID. Observers can start/remount and re-emit the current state.
The runner marks the event position before an action/restart and waits for matching events after
that mark, preventing old success events from satisfying a new check. AndroidX selects live
buttons and fields. Hierarchy snapshots verify visible text, rotation and layout, distinguish
duplicate download actions and provide coordinates for the deliberately rapid navigation burst. The disposable image uses English labels.

For manual observation on a selected test emulator:

```sh
adb -s emulator-5556 logcat -v threadtime WaystoneUi:I AndroidRuntime:E '*:S'
```

These events verify rendered state and image data availability, not pixel correctness, touch
accuracy throughout a pack, or Lua rules for every game. Keep existing unit, instrumented,
screenshot, lint and real-pack validation, plus device/iOS release checks. Initial exclusions:
live server connections/recovery, UT/APWorld execution, progress correctness for every pack,
accessibility/locales, tablet/rotation/background matrix, store/billing, analytics and privacy
link acceptance. Add a smoke case only when it protects a common flow or a real regression.

Harness regression checks (no emulator required):

```sh
python3 -m unittest discover -s scripts -p 'test_android_smoke.py'
```

Shared tests cover the single-line, versioned JSON encoding; harness tests cover explicit adb
serial selection, stale-event rejection, malformed logs and crash precedence.

## Local pack runtime smoke

Run on an ARM64 emulator with an already-built APK. Use the same Python environment for
the local test dependency and the smoke scripts.

```sh
python3 -m pip install -r scripts/requirements-smoke.txt
python3 scripts/android-smoke.py --offline-pack --apk /absolute/path/candidate.apk
```

The Android runner imports ZIPs through the system picker on a disposable emulator with
airplane mode enabled and Wi-Fi off. The iOS UI test target builds the same ZIPs into its
test bundle. Launch defaults supply saved slots for the app's normal loader. Run both
iPhone configurations from the repository root with Xcode installed.

```sh
PYTHONPATH=scripts python3 - <<'PY'
from pathlib import Path
import tempfile
from mobile_smoke import ios_smoke

report = Path(tempfile.mkdtemp(prefix="waystone-ios-"))
print(report)
ios_smoke(report)
PY
```

[Relay Cabinet](../scripts/fixtures/pack-runtime-smoke) has two maps, a centered marker,
a switch and a Lua check. Its items-only variant removes the maps and check.
[Clock Tower](../scripts/fixtures/clock-tower) has a separate package ID and a Brass Key.
Both suites exercise these transitions.

| Action | Expected result |
| --- | --- |
| Rotate with onboarding open, then dismiss it | Saved slots remain usable and dismissal survives relaunch. |
| Open a slot in each orientation, rotate and change maps | The selected map changes. Visit Items, return, rotate with the menu open, select the original map and open Checks filters. |
| Select the centered marker, rotate and change its check | The check can be completed, reset and closed. |
| Activate Relay Switch, background the tracker, rotate and resume | The acquired state remains visible and Checks opens. |
| Switch games and reopen a slot | Each pack shows its own items and map controls. Rotate immediately after opening a slot, before waiting for map readiness. |
| Rotate the delete confirmation and cancel, then rotate during setup and change variants | The slot remains usable. Items Only opens without Map or Checks and its switch responds. |
| Repeatedly change maps and tabs | Each map can be selected, the original map returns and Items remains usable. |
| Use a compact screen and enlarged text | Change an item and navigate through Checks and Map. Android uses 900×1600 with a 1.5 font scale. A separate compact iPhone uses accessibility-medium. |
| Drop a session in the background and reconnect | The real client sends exactly two Connect packets including the initial connection, and the tracker responds after reconnecting. |

The [local room](../scripts/fixtures/smoke-room.json) implements a minimal handshake on
a dynamically assigned loopback port. Android forwards it to the owned emulator with
`adb reverse`. The iOS test hosts it with Network.framework. Neither requires an external
room, credentials or catalog downloads.

Android also checks keyboard search, navigation minimization, Lua reachability before and
after activation, Reset progress and reopening Help. The report includes the Relay Cabinet
ZIP checksum and UI event evidence. The iOS launch case checks the native document picker,
backgrounding and restore. XCTest uses taps relative to the menu button when a Compose
popup exposes no row labels, then verifies the selection.

Load times vary. Rotating immediately after opening a slot exercises the transition but
cannot guarantee overlap with a particular image decode. Keep physical-device and broader
layout checks.

## Optional item-layout regression smoke

When changing item-layout parsing or presentation, run the additional real-pack flows:

```sh
python3 scripts/android-smoke.py --layout-regressions
# Or check an exact candidate APK:
python3 scripts/android-smoke.py --layout-regressions --apk /absolute/path/candidate.apk
# Targeted retry after the baseline already passed for that APK:
python3 scripts/android-smoke.py --layout-regressions-only --apk /absolute/path/candidate.apk
# Retry one case independently:
python3 scripts/android-smoke.py --layout-case celeste --apk /absolute/path/candidate.apk
```

The extension runs after the ordinary Pseudoregalia smoke; `--layout-regressions-only` runs
onboarding, appearance and the three layout cases without that baseline. `--layout-case`
selects only `celeste`, `ffxii` or `starfox`, starting from an empty workspace. It downloads Final Fantasy 12 Open
World (`silasary/ffxii-poptracker`), Star Fox 64 (`fouton/starfox64tracker`) and Celeste (Open World)
(`zeeveez/celesteopenworldpoptracker`) from the public catalog. It starts each offline and opens
Items. FFXII must retain 13 canvas cells with image bytes; Star Fox must retain 25. Celeste selects
Map Tracker with Logic Directory, opens Logic Directory if it is not already selected, and must display one supplemental leaf
page with at least four ancestor selectors and bounded ordinary/reference contents. These counts
are fixture-specific assertions, not production limits. Source titles disambiguate duplicate
Download buttons; the logic-variant locator accepts its pack-authored parenthetical display note.
Variant changes wait for a fresh package-ready event before starting offline, including large
logic directories whose rebuild exceeds the ordinary action-locator timeout. Celeste uses the
fresh Items presentation even when its directory is already selected, then scrolls to Prologue
to verify that navigation is reachable. Layout screenshots are saved alongside the report.

The `item_presentation` assertion complements `hasItems`: decoration floods and missing Esper
controls can both pass `hasItems`. Original-file unit fixtures guard map helpers, scroll wrappers,
canvas geometry and duplicate/nested page titles. The API 34 run checks Android delivery; shared
production behavior and tests serve both mobile targets. Pixel correctness, every touch target,
iOS device behavior, and all Lua/game logic still require their respective checks.

For manual release review, verify Celeste's movement items and Pack Settings remain present,
without Berry Farm cards, and reopen its saved slot. Inspect the Esper circle and Star Fox route
diagram and open an overlapping layer's chooser. Record the candidate APK and pack release/variant.
The public releases can change; investigate upstream changes or network failures rather than
weakening these checks.

## Packaged regression suite and upgrades

Run the focused native, interaction, billing lifecycle, and saved-slot suite on its own fresh
API 34 emulator:

```sh
python3 scripts/android-regressions.py
```

The runner builds the Gradle debug app and instrumentation APK, owns a private adb server,
invokes instrumentation directly (without Gradle UTP), then removes only its temporary emulator.
`build/android-regressions/<timestamp>/report.json` records both APK hashes, source status, selected
classes, API and crash evidence; `instrumentation.log` records each assertion. Empty, skipped,
failed and crashed instrumentation runs cannot establish a pass. `--class` selects a test class
and may be repeated. The default suite covers:

- Installed CPython assets and actual JNI worker: Celeste 64 → DLCQuest → Celeste 64 in one
  process, non-default YAML generation options, exact Celeste location membership, checked/inventory
  replay after a slot-data rebuild, a completed server subset with zero checks remaining, and a
  server-only check with unknown reachability. The suite also exercises clean reconnect, failed
  initialization, simultaneous runtime isolation, idempotent close and rejected calls after close.
- Production Android asset extraction with a previous-runtime cache, incomplete extraction and current
  cache reuse, followed by native initialization from the installed files.
- Shared Compose pointer input through overlapping canvas layers, chooser and item controls;
  ancestor navigation must replace the leaf while retaining ordinary inventory and pack settings.
- The bundled Google approval pack loads through the production Lua bridge. The Android UI test
  toggles Lantern, changes Difficulty to Expert, and checks the Small Key Cache state. Shared JVM
  and iOS tests cover item quantity bounds, reachable and open filters, check history, and reset.
- Billing controller callback lifecycle with a recording platform boundary: close, delayed callbacks,
  connection retry, pending/cancelled/unrelated purchases, duplicate delivery and consumption retry.
  These do not exercise Play checkout; retain the license-tester workflow in `google-play-tips.md`.
- Saved visual-slot restoration with empty, partial and complete connection details, plus cancellation
  and failed restoration. Visual slots retain Open slot independently of Connect.
- Saved-session storage, including legacy snapshot and password migration, run groups and
  continued slot saving when Android Keystore is unavailable.

For a pack affected by a runtime change, add the original ZIP to the same disposable debug run:

```sh
python3 scripts/android-regressions.py --pack-archive packs/Archipelago-Emerald-AP-Tracker-v.2.1.1.zip --pack-variant standard
```

The archive probe requires the production Android loader and Lua runtime to finish the initial
refresh, retain the package and project items or checks. The report records the archive hash, and
`pack-archive.log` contains the test result. Use the behavior-specific host probes for pack rules.

For an actual native-cache/app-data upgrade, supply a previously built **debug-signed `.dev` APK**
with the same signing key and compatible production store/native API:

```sh
python3 scripts/android-regressions.py --upgrade-from /absolute/path/previous-debug.apk
```

When upgrading from a build that predates PackSanity, pass its matching debug instrumentation
APK with `--upgrade-test-from` so the seed phase can call the previous runtime API.

The two upgrade instrumentation phases initialize the previous packaged runtime and persist an
imported archive, saved slot and RTL progress, then update with `adb install -r` and verify the
candidate's runtime identity, reconstruction and retained data. They are opt-in and skipped by
ordinary instrumentation discovery. The runner explicitly selects each phase and rejects skipped
phases. No uninstall, data clear, signature bypass or downgrade is allowed. This supplements the
signed-release UI upgrade check; debug instrumentation is not evidence for R8 output.

For a real signed-release UI upgrade (same package ID/key, increasing version code):

```sh
python3 scripts/android-smoke.py --upgrade-from /absolute/path/previous-release.apk \
  --apk /absolute/path/candidate-release.apk --layout-regressions
```

This seeds onboarding, appearance and an offline downloaded slot on the previous APK.
A runtime slot count can appear while Android is still writing preferences. The runner exits
through Settings, force-stops and relaunches the previous APK and requires one saved slot,
Dark mode, dismissed onboarding and one download before updating. It checks those values
again on the candidate after an in-place update. A missing slot on the first restart identifies
a seed failure. A missing slot on the second identifies an upgrade failure. Check each launch
in `logcat.log` before assuming a longer timeout would help.

If New slot restores a game detail page, the runner returns to All games and replaces the
search query. Cache checks require a source event from the new selection.
For search, rename and connection fields AndroidX replaces the focused field's text and reads
it back. The keyboard-specific search test still sends individual keystrokes. Rename also requires
the exact replacement text before Save and verifies it again after restarting.

The candidate must also pass direct reopening with map and item
content, runtime settings, deletion and the candidate's layout cases. The report records both APK
identities. Run the ordinary fresh-install candidate smoke separately too.

Celeste's layout case additionally force-stops/relaunches the app and directly reopens its saved
logic variant, requiring nested selectors and one supplemental page again. Synthetic Compose
interaction tests complement this real-pack persistence check and the original-file parser tests.
Neither replaces pixel review or iOS device checks.

Harness regressions:

```sh
python3 -m unittest discover -s scripts -p 'test_android*.py'
```

## Adaptive layout release checks

For edge-to-edge changes, test the signed candidate on Android 14 and Android 15 or newer,
with gesture and three-button navigation, light and dark themes, portrait and landscape,
and a display cutout. Check saved slots, setup, dialogs, the keyboard, and a loaded tracker:
controls and text must remain visible and tappable, and system-bar icons must contrast with
their backgrounds. Check the Play Console warning details for SDK call stacks after rollout;
third-party activities may need separate updates. An APK build or inset code alone does not
establish that these cases render correctly.

For the April 2027 Google Play baseline, verify full-window rendering and continuity on
folded and unfolded displays, in both orientations, and in split-screen. The shared tracker
uses two panes when there is at least 720 dp of available width. Exercise both sides of that
threshold on Android and iOS. [Android adaptive ready guidelines](https://developer.android.com/docs/quality-guidelines/adaptive-app-quality/tier-3)

| Flow | What to verify while folding, rotating, or resizing |
| --- | --- |
| Saved slots | The grid reflows. The expanded slot and pending port entry remain usable. Menu and Settings work as a right-side pane at wide widths. |
| Setup | New slot shows Saved Slots beside Tracker. Loading a package shows the selected tracker beside Connection. Search and draft connection text survive the transition to compact and back. |
| Runtime | Items, Checks, Entrances, Text Client, and Settings open over the right half when a map is available. The map remains usable on the left. Check map position, the active panel, list scroll, and unsent text after resizing. |
| Input and multi-window | Complete the primary flows with touch, keyboard, and mouse or trackpad. Check stylus gestures and handwriting where supported. Check that a running load or connection continues updating when the other window gains focus. |

Capture three dedicated foldable screenshots for Play Console alongside the two phone
screenshots. Use an unfolded 1:1 inner display, an unfolded 4:3 inner display, and a folded
10:16 outer display in portrait. Waystone already targets API 37 for the August 2027
milestone. [Google Play adaptive quality announcement](https://developer.android.com/blog/posts/google-play-adaptive-quality-standards)

## PopTracker 0.36 native checks

`PopTracker036InstrumentedTest` is included in the regression runner. It checks the compiled Lua
5.4.9 release string, initialization while disconnected, hint queue arguments containing Unicode
and control bytes, normal variants without hint/scout flags, and discard on disconnect. Run the
class alone with `python3 scripts/android-regressions.py --class dev.nattle.waystone.PopTracker036InstrumentedTest`
when validating the Lua runtime on an owned emulator. Host ctypes/C-bridge tests and instrumentation
compilation are separate evidence and cannot replace this device check. Linux requires access to
`/dev/kvm` for the normal accelerated emulator workflow.
