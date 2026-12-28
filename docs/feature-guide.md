# Waystone feature guide

Use this guide to locate the code for a change. See the [repository conventions](../AGENTS.md)
and [contribution checks](../CONTRIBUTING.md#checks) for the shared workflow.

## Documentation map

| Task | Start here |
| --- | --- |
| Change UI or saved sessions | [Tracker MVI](../ARCH.md) and [screenshot tests](screenshot-testing.md) |
| Change connection behavior | [Archipelago client](archipelago-client-approach.md) |
| Support a pack or world | [PopTracker contract](pack-runtime-strategy.md), [parity audit](poptracker-pack-parity-audit.md) and [Universal Tracker runtime](universal-tracker-runtime.md) |
| Change Google integrations | [Leaderboard and analytics](firebase-leaderboard.md) and [Play tips](google-play-tips.md) |
| Change builds or test an APK | [Kotlin Toolchain trial](kotlin-toolchain-trial.md) and [Android smoke tests](android-smoke-tests.md) |
| Publish a release | [Maintainer release workflow](releasing.md) |

The [entrance plan](entrance-tracking-plan.md), [layout research](pack-layout-risk-research.md),
[PopTracker 0.36.0 plan](poptracker-0.36.0-compatibility-plan.md) and
[Archipelago 0.6.8 audit](archipelago-0.6.8-compatibility-audit.md) record earlier
designs and validation. Check current contracts and the [runtime lock](../gradle/packsanity.lock.json)
before relying on old paths, versions or test results.

## Product map

Waystone is a mobile-first, cross-platform tracker for an existing Archipelago server. A user can
choose a game, use or download a matching curated tracker package, import a local archive, or
continue with text client mode. After a package loads, setup advances to server details, where a
PopTracker variant can be selected before connecting to a slot. The live experience includes item
tracking, maps and markers, text commands, connection diagnostics/recovery, saved sessions, and
package updates. APWorld tracker data can populate a shared Entrances panel with reachability,
discovery, and server-supplied pairings; PopTracker packs retain their own entrance maps and items.

For a local UI preview, connect with slot `google-test` and password `google-?-test-42` using any
server and port. This opens the bundled test session without contacting a server. Its Entrances
view shows static examples of a discovered link, a hidden destination, and an unknown link. The
Overworld map also has a North trail gate check whose popup names the sample destination.

There are two tracker backends:

- **PopTracker packs** — ZIP packages parsed as JSON/JSONC and executed through the shared Lua
  5.4.9 host. Packs supply items, locations, layouts, maps, rules, settings, and Archipelago
  callbacks. Their shared runtime behavior is production-supported on Android and iOS.
- **Universal Tracker worlds** — game-specific `.apworld` packages reconstructed by an embedded,
  tracker-only CPython adapter. The native Archipelago client is still the only network client.
  This supports inventory, checks, internal maps, installed companion PopTracker map packs, and
  storage-driven state, not a desktop UT launcher or game client.

The curated catalog can download supported tracker ZIPs and game-specific UT APWorld releases;
users can also import local archives. Catalog sources have stable IDs for cache, analytics, and
the optional popular-games leaderboard. Imported packages do not contribute to that leaderboard.

## Source ownership

| Concern | Primary locations |
| --- | --- |
| App entry, Android persistence/download integration | `androidApp/` |
| Shared app UI and Tracker MVI | `feature/tracker/` |
| Archipelago wire protocol and transport | `feature/archipelago/` |
| Package catalog/import/archive safety | `packs.json`, `worlds.json`, `imports.json`, `feature/packagecatalog/`, `feature/packageimport/` |
| PopTracker parser, models, Lua host | PackSanity loader and native core pinned by `gradle/packsanity.lock.json`, app integration in `feature/packruntime/` |
| UT package inspection and shared session bridge | `feature/universaltracker/` |
| Embedded CPython adapter, runtime staging, native bridge | PackSanity owns the mobile Kotlin bindings, native bridge and payload. Waystone stages the bundled catalog in `universalTrackerRuntime/`. |
| iOS app boundary/runtime integration | `iosApp/`, `shared/src/iosMain/` |
| Android Play support tips | `androidApp/src/googlePlay/`, `androidApp/src/noGoogle/`, `docs/google-play-tips.md` |
| Desktop development launcher | `desktopApp/` |
| Firebase functions, rules, analytics-backed leaderboard | `functions/`, `firestore.rules`, `docs/firebase-leaderboard.md` |

Paths in the table under `feature/` are rooted at
`shared/src/commonMain/kotlin/dev/nattle/waystone/feature/`.

## Task routing and guardrails

### Tracker UI, state, or connection flow

Start with [the tracker MVI contract](../ARCH.md). Trace a user action from
`TrackerViewEvent` through `TrackerViewModel`, `TrackerActionMapper` and `TrackerCombiner`.
`TrackerActionRouting` delegates to operations for connection events, package loading,
Lua callbacks, Universal Tracker results and workspace changes.

`TrackerReducer` projects the current domain state into display data. For inventory and
settings, `TrackerItemStateResolution` resolves counts, overrides and stages before
`TrackerItemProjection` chooses labels, images and controls. Image-only changes go through
`TrackerItemImageProjection`. Keep the full reduction path for changes to rules or progress.

`TrackerScreenNavigation` tracks setup and runtime destinations. `TrackerPackageCoordinator`
routes file picker, download and variant results back through events. A pending variant
belongs to `TrackerPackageLoad` until the replacement succeeds or the request ends.
`TrackerImageCoordinator` cancels reads when the workspace, package or variant changes.
`RuntimeContentAvailability` determines which panels the connected screen can display.
`EntrancesPanel` handles local filtering and grouping. Android screenshot declarations
live in `WaystoneScreenshotTests.kt` to keep reference identities stable.

For a new slot, show the game list first and offer the tracker types available for the
selected game. Match accented and unaccented Latin spellings in search. Keep the original
names for display, downloads and protocol messages. Use the same catalog title in
`packs.json` and `worlds.json` for sources that share a picker entry, as with Pokémon
HeartGold & SoulSilver. Keep the archive and repository identifiers unchanged.

Load cached packages directly. Before downloading an uncached package, show the license,
link the GitHub `owner/repo` once and identify the version or commit when known. Require
confirmation before downloading. After a successful download or import, open server setup
with variant selection there. Text client mode goes straight to server setup.

The optional run group
organizes saved slots for both Connect and Start offline. Enter a new name or pick an existing
group. Edit a slot's setup and save with the field empty to return it to the ungrouped list.

Opening a saved slot must wait for the shared workspace reset and package refresh to
complete before entering the runtime screen. Keep saved slots behind a loading dialog from the
opening click until restoration completes; do not expose tracker selection during this handoff.
Opening a saved PopTracker slot previews the tracker directly, including slots with saved server
or port details; its separate Connect action still reconnects to the server.
An unavailable archive must end restoration and return to tracker selection with an error.
Use the workspace generation to distinguish the new selection from the previously loaded pack, including slots that use the same archive. Image
requests from an earlier workspace must not populate the newly selected slot.
Offline runtime eligibility is determined from the package that actually finishes loading.
If a missing offline PopTracker ZIP is replaced with an APWorld, return to server setup;
the replacement must not inherit the saved slot's offline runtime state. Saved APWorld slots
without connection details also return to server setup rather than opening an empty runtime.

### PopTracker package support

Read the [mobile runtime contract](pack-runtime-strategy.md) and the
[parity audit](poptracker-pack-parity-audit.md). Archipelago supplies live data. Keep device
files, native modules, emulator memory and arbitrary external links outside the pack sandbox.

PackSanity owns archive resolution, parsing, item layouts and the native PopTracker and Lua
runtime. Its release is pinned in `gradle/packsanity.lock.json`. Waystone configures the parser
and image transparency check in `WaystonePackParserFactory.kt`. The Android and iOS package
loaders supply `NativeLuaPackRuntime` and `IosLuaPackRuntime` respectively. Shared tracker
code applies Archipelago events and projects the results onto maps, checks and items.

Put parser and runtime fixes and their regression tests in PackSanity. Test Waystone integration
on both mobile platforms and exercise relevant pack ZIPs when available. Run the full local
corpus with `./test-integration.sh --packs` only when explicitly requested.

### iOS integration owners

`MainViewController.kt` is the composition root: it retains app state, callback lifetime, package
load jobs and startup/reconnect event ordering. `IosAppPreferences`, `IosTrackerSessionStore` and
`IosSavedSessionRecord` own Foundation preferences and session JSON. The shared
`TrackerSessionController` handles persistence effects around tracker events. The picker, app metadata/links and runtime
logging have separate native files. `IosPackageLoader` owns the active archive/variant/runtime
handoff and serialized map-image work; `IosGithubPackageDownloader` owns release/download handling,
and `IosPackageStorage` owns native document copying, overrides, cache keys and downloaded files.
These native files reuse the existing shared parser, Lua/APWorld loaders and tracker models.
Fixed native error/version wording is localized by the shared presentation layer, preserving
English strings and all domain payloads. Persisted session names remain user data.

### Universal Tracker support

Read the [runtime contract](universal-tracker-runtime.md) before editing. This is a maintained compatibility
layer, not automatic APWorld forward compatibility. Do not use game-specific native logic or import
desktop `TrackerCore.py`. Preserve one serialized session/interpreter per active APWorld and the
complete Archipelago-state handoff. Contract changes require coordinated updates to the adapter,
runtime staging/build inputs, validation, documentation, and Android/iOS payloads. Follow the
[verification procedure](universal-tracker-runtime.md#verification) with relevant real archives.
Run the full local APWorld corpus with `./test-integration.sh --worlds` only on explicit request.

PackSanity owns `packsanity_ut_adapter`, package import, dependency checks, reconstruction,
maps and logic. Waystone tests the catalog against the pinned release adapter.

### Archipelago protocol

Follow the [client contract](archipelago-client-approach.md). Keep raw packets at the adapter boundary and expose
typed app-owned commands/events. Waystone is a client, never a server. Test reconnect behavior and
state replay when changing events that affect items, checks, scouts, storage, or text messages.

### Catalog, import, saved packages, or updates

Preserve archive/path safety and stable package identity. A curated source must select an exact
expected release asset when a repository publishes multiple assets. An APWorld must pass package,
AP-core, dependency, and reconstruction checks before it is considered usable. Test the platform
persistence/download boundary as well as the shared import behavior when it changes.

`GithubReleaseArchive` in the shared catalog domain owns release URL validation and pure
release/asset selection for Android and iOS. Its typed result preserves exact asset matching,
priority ties, pinned-release semantics and the restricted ZIP-source fallback. Platform downloaders
retain HTTP, checksum verification, persistence and package import. AndroidPackageTransport owns
the Ktor client, persisted redirect trust and HTTPS validation; AndroidPackageHttpClient coordinates
bounded archive writing and update/download policy. Fixed network diagnostics are translated at
the shared presentation boundary, including package-update dialogs; raw failure/retry data remain
unchanged.

`WaystoneAppCoordinator` owns Android activity callbacks. All hosts send lifecycle and setup
events through `TrackerEventQueue` and use `PackageLoadJob` to replace or cancel active loads.
`AndroidSavedSessionNavigation` owns saved-slot restore/redownload/reconnect and new-session
sequencing through explicit event-batch, cancellation and load callbacks. It reads current saved
sessions through a callback so later selections never capture a stale list.
`SavedTrackerSessionStore` owns the selected workspace and saved-session index.
`SavedTrackerSessionMigration` owns storage upgrades; `SavedTrackerSnapshotStore` owns versioned
progress envelopes and corruption recovery. Snapshot/record JSON codecs, endpoint parsing and
persisted keys are separate files. Keep the existing storage schemas and platform migration
behavior intact. The instrumented store suite exercises real `SharedPreferences` and `org.json`.

### Analytics and popular games

Follow the [leaderboard guide](firebase-leaderboard.md). Analytics are opt-out.
After a successful connection, the event includes a curated catalog ID and a derived
run key for deduplication. Exclude manually imported packages and raw session details.

### Android release smoke checks and UI observability

Follow the [Android smoke guide](android-smoke-tests.md). The runner installs a debug
build or a supplied APK on a disposable emulator. The AndroidX driver operates the UI
and shared `UiStateEvent` logs describe the resulting state. Keep credentials and
user-supplied text out of logs.

## Validation baseline

Run focused regressions and the [standard checks](../CONTRIBUTING.md#checks).
For Android changes, run `./gradlew :androidApp:lintDebug`. Use
`python3 scripts/android-regressions.py` for the packaged debug instrumentation suite.
Only run `connectedDebugAndroidTest` on a disposable emulator because cleanup can erase app data.

For iOS changes, run `./gradlew :shared:iosSimulatorArm64Test` on macOS with Xcode
and exercise the app in Xcode. For native changes, follow the platform checks in the
[PopTracker](pack-runtime-strategy.md) and [Universal Tracker](universal-tracker-runtime.md)
guides. Record host and device results separately.
