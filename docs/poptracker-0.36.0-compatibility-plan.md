# PopTracker 0.36.0 compatibility plan

Reviewed 2026-10-25 against Waystone `b69a83d`. This is a source-based assessment and
original implementation plan. Its baseline findings describe the pre-implementation state;
the file names and ownership below reflect that snapshot. For current behavior and
validation, use the [mobile contract](pack-runtime-strategy.md) and
[parity audit](poptracker-pack-parity-audit.md).

## Baseline and evidence

- [Release](https://github.com/black-sliver/PopTracker/releases/tag/v0.36.0), published
  2026-10-25 at 12:35:24 UTC.
- Previous release: `v0.35.4`, commit `492845889f0a7cd6ec36496feffc20d7a5ed5f6c`.
- Reviewed release: `v0.36.0`, commit `575ee4b29be8e555b7bfa4895e4206f246b399be`.
- [Tagged changelog](https://github.com/black-sliver/PopTracker/blob/v0.36.0/CHANGELOG.md)
  and [complete comparison](https://github.com/black-sliver/PopTracker/compare/v0.35.4...v0.36.0).
- [AP client dependency diff](https://github.com/black-sliver/apclientpp/compare/79621690a3e845645f43888b0fe234a99c74892e...6b28cc1781006deae0e28c61752d11a83819585a).
- Inspected the Lua API, AP hint implementation, map/location schemas and parsers, map renderer,
  border/rotation helpers, tooltip configuration, pack cache fixes, progressive-item regression,
  and Lua/AP client dependency changes. Desktop build/packaging changes were classified separately.

At the assessment baseline, Waystone exposed `PopVersion = '0.35.4'` and embedded Lua 5.4.8 on Android/iOS.
`PackCompatibility.CURRENT_LEVEL` is an independent Waystone contract, currently 1. Standard
PopTracker minimum/target versions are preserved as metadata; they do not enforce a PopTracker
feature ceiling. Historical sections of the parity audit contain superseded gaps; this assessment
uses the current implementation and supported mobile contract.

## Compatibility findings at the assessment baseline

| Upstream change | Current Waystone behavior | Planned treatment |
| --- | --- | --- |
| `Archipelago:HintItem` / `HintLocation` | Neither Lua method exists. The typed native `Say` command already exists. | High priority: add both methods and route their requests through the shared AP interactor. |
| `triangle`, `concave_kite` marker shapes | Schema accepts a shape string, but only rect/diamond/trapezoid have models and rendering. Unknown shapes lose their identity through fallback. | High priority: implement parsing, projection, drawing and appropriate touch handling together. |
| Map `location_orientation`; marker `orientation` | Neither field is retained. | Implement map inheritance and marker overrides for all four named directions. |
| Map `location_border_strength`; marker `border_strength` | Neither field is retained; thickness is an integer and the renderer draws the border inward. | Implement upstream precedence and fractional geometry without prematurely rounding. Characterize existing appearance before changing it. |
| Shape glow and viewport clipping | Waystone already renders independent highlight halos, using its mobile renderer. | Extend halos to the new geometry; cover rotated markers at viewport edges. Exact SDL glow appearance is a separate presentation decision. |
| Lua dependency moves to 5.4.9 | Native mobile runtimes remain pinned to 5.4.8; some existing host tests already use system Lua 5.4.9. | High priority, separate native-runtime change with explicit Android/iOS validation. Host Lua results alone cannot validate the vendored runtime. |
| Progressive `inherit_codes` clarification and new upstream test | `TrackerItem.codesProvidedAtStage` and `TrackerItemTest` already cover the same six-stage example. | Retain existing behavior; include the regression in the compatibility checks. No speculative rewrite. |
| apclientpp 0.6.6 | Waystone uses Ktor, not apclientpp. Its Connect encoder already requests `slot_data = true`. | No library migration or advertised AP version change. Preserve data-package-before-callback behavior in regressions. |
| Pack-browser search/open-folder, vsync, portable/system search paths, Meson and desktop packaging | Different application/platform infrastructure. | No pack-runtime requirement. Keep mobile imports, sandboxing, Gradle and existing platform behavior. |
| `colors.json` tooltip opacity | Upstream application styling, not a new location/map pack field. Waystone uses themed touch popups. | Document a mobile presentation difference; do not add a misleading pack parser field. |
| C++/SDL memory, hardened-library and image-cache fixes; clearer missing-layout messages | Different host implementation. | Do not transplant C++ fixes. Review equivalent symptoms where applicable; preserve useful localized diagnostics and safe concurrent image loading. |

## 1. Add the hint bridge

The tagged implementation sends `Say` text with the prefixes `!hint ` and `!hint_location `.
It does not send `LocationScouts`, and these methods do not have the `apmanual`/`aphintgame`
authorization checks used by location checks/scouts. See
[Archipelago methods](https://github.com/black-sliver/PopTracker/blob/v0.36.0/src/ap/archipelago.cpp)
and [AP tracker](https://github.com/black-sliver/PopTracker/blob/v0.36.0/src/ap/aptracker.h).

Implementation owners:

- `poptracker_host/archipelago.lua`: send-readiness checks and named hint requests.
- `LuaPackSessionModels.kt` / `LuaPackSession.kt`: typed requests and safe queue decoding.
- `TrackerLuaEventOperations.kt`: send through `ArchipelagoInteractor` using the existing
  `ArchipelagoCommand.Say`; keep asynchronous work outside reducers and Compose.

Preserve names, spaces, Unicode and ID strings. Verify upstream Lua binding coercion before
promising support for numeric Lua arguments: the documented parameter is a string. The Lua
annotations say “since 0.35.5”, but the released baseline comparison is 0.35.4 to 0.36.0.
Do not infer a separate released capability level from that annotation.

Tests must cover both methods without special variant flags, disconnected and pre-slot states,
rejected arguments, exact outgoing JSON/text, multiple requests in order, and queue clearing at workspace
replacement/disconnect. Exercise record/field separator characters so a name cannot corrupt the
existing delimited host queue. Do not treat paid hint requests as durable progress, deduplicate
them into sets, or automatically replay old requests after reconnect. A fresh callback requesting
a hint after reconnect is a new request.

Upstream `APClient::Say` permits sending from `ROOM_INFO`, before slot authentication, and
returns false below that state. Waystone's Lua `__connected` flag represents slot connection;
using that flag alone would impose a stricter policy. Characterize the pre-slot path and expose
the appropriate readiness, or explicitly document/test an intentional mobile restriction.
Upstream Boolean success means the send was accepted, not that the server awarded a hint.
Waystone's synchronous Lua host queues work for a later asynchronous native send. Specify and
test that queue-acceptance difference and native send-failure handling; do not promise synchronous
delivery acknowledgment. Server permissions, costs and hint responses remain server-owned.

## 2. Implement marker geometry as one shared change

Extend `RawMap`, `RawMapLocation`, `TrackerMap`, `TrackerMapLocation`, marker view state,
`PopTrackerMarkerProjection`, and `MarkerOverlay`. Keep orientation/shape/border resolution pure;
use shared geometry for the solid-color and brush drawing paths so the two do not drift.
Keep mobile touch targets usable while drawing the intended marker and halo at its pack coordinates.

The source of truth for precedence is
[`Location::MapLocation`](https://github.com/black-sliver/PopTracker/blob/v0.36.0/src/core/location.h):

1. Nonnegative marker `border_strength`.
2. Nonnegative marker `border_thickness`.
3. Nonnegative map `location_border_strength`.
4. Map `location_border_thickness`.

Strength is converted using the **resolved shape**, after any marker shape override. The
thickness/strength coefficients are rect 1; trapezoid `(sqrt(37)+1)/6`; diamond `sqrt(2)`;
triangle `sqrt(5)`; concave kite `(sqrt(5)+sqrt(13))/2`.
The tagged prose incorrectly describes trapezoid strength as equivalent to thickness; preserve
the implementation and record the discrepancy rather than following that sentence.

Negative strength/thickness fields are inheritance sentinels, not widths to clamp to zero.
Mirror upstream numeric/string conversion before resolving precedence. Absent/unknown orientation
parses as unspecified and inherits the map; unresolved orientation draws north. Rect/diamond do
not gain a direction-dependent shape. Rotation also affects split-color placement in upstream's
renderer, so compare the visible result rather than rotating an arbitrary path in isolation.

Retain fractional widths until the appropriate drawing stage. Upstream's viewport rounds scaled
widths and preserves at least one pixel for positive borders, while allowing a zero border. Its
size denotes the inner marker extent and borders extend outside it. Waystone currently subtracts
the border from its marker radius, forces a minimum stroke, and uses mobile group circles. These
are existing presentation differences: characterize them, decide which geometry to align, and
document any retained mobile difference. Do not silently change all existing maps while merely
adding enum values. Review the existing trapezoid proportions against upstream as well.

Use a focused fixture matrix: all five shapes; four orientations; map defaults and marker
overrides; omitted/invalid values; conflicting strength/thickness; negative and zero values;
noninteger computed widths; mixed/complete/highlight states; selection, zoom, clipping and touch
selection. Include explicit old-pack cases with none of the new fields.

## 3. Review and upgrade the native Lua pin

The release selects Lua commit `312b9efaa1061c2c4cad08554dbc1351c3270eef`; its
[header](https://github.com/lua/lua/blob/312b9efaa1061c2c4cad08554dbc1351c3270eef/lua.h) identifies 5.4.9. Review the official 5.4.9 distribution and checksum before vendoring unmodified sources.
The [official Lua bug list](https://www.lua.org/bugs.html#5.4.8) records fixes affecting weak-table
GC, parser constructor limits and finalizers; the CLI-only fix is outside Waystone's embedded build.
This is a runtime maintenance change as well as a compatibility alignment, not a reason to move
automatically to Lua 5.5.

Update the vendor selection, C includes, Android CMake, iOS Gradle compilation inputs, source
provenance/notices, and affected documentation. Update any overlapping Toolchain descriptors or
record an unsupported difference in its trial document. Keep the same permitted libraries,
text-only loading, memory/instruction budgets and ZIP-only file access. Do not expand the sandbox.

Run the existing native error/budget/I/O/provider/callback and lifecycle cases on both mobile
targets. Add focused Lua-fix regressions where reachable through the embedded public API; do not
expose Lua's internal test library merely to reproduce an upstream test. Record compiled/runtime
version evidence from Android JNI and iOS interop, separately from system-Lua JVM runs.

## 4. Advertise support only after verification

Land focused hint, geometry and Lua changes separately where practical, then finish compatibility
metadata/documentation. Keep `PopVersion` at 0.35.4 during planning. Change its advertised surface
only after both new methods and marker behavior are implemented and verified; explicitly retain
documented mobile exclusions. Do not equate `CURRENT_LEVEL = 1` with a desktop version or bump
the Waystone contract integer solely because upstream released a new version.

Plan a localized diagnostic for packs requiring newer/unsupported behavior, with the minimum and
target metadata retained. The present metadata-only behavior can otherwise make a 0.36-only pack
appear to load while dropping visual information or failing on a missing Lua method. Avoid a
blanket rejection based only on a desktop version while Waystone's supported feature set remains
partial. Capability diagnostics need their own tested policy.

Update `docs/pack-runtime-strategy.md` and the parity audit with actual supported behavior,
intentional differences and measured evidence. Host source additions must preserve the ordered
single Lua chunk and intentionally update its pinned source hash/contract assertions.

## Verification and release gates

- Focused shared parser/model/reducer/geometry/host-command tests first. Include the existing
  `TrackerItemTest`, `MarkerOverlayTest`, Lua host/session tests and AP command/transport tests.
- Run `./gradlew spotlessApply` and `./gradlew test -PexcludeLocalPacksCorpus=true`.
  Also explicitly run `./gradlew :shared:jvmTest :shared:testAndroidHostTest
  -PexcludeLocalPacksCorpus=true`: root `test` does not select the shared KMP suites.
- Run `:shared:iosSimulatorArm64Test` on macOS and native Android Lua instrumentation. Include
  the new hint contracts and version/budget checks on both native runtimes; JVM Lua alone is not
  equivalent evidence.
- Compare a small deterministic geometry pack in tagged PopTracker 0.36.0 and Waystone, with
  saved screenshots and exact resolved values. Use synthetic fixtures for exhaustive precedence
  combinations, then validate original relevant released ZIPs through the production loader and
  callback/projection path. Record archive version, SHA-256, variant, options and server events.
  If no released pack yet exercises new features, record that gap and use the deterministic pack
  without claiming real-pack coverage for those features.
- Use a controlled AP session for end-to-end hint delivery/response and reconnect behavior.
  Keep synthetic protocol assertions distinct from a live-server result.
- Build/lint both Android distributions using the release staging flow. Smoke the actual signed
  candidates independently, and check iOS separately. Keep the no-Google SDK/permission check.
- Do not run `test-integration.sh --packs` or the local-pack corpus as part of this plan without an explicit
  request. Focused original-archive verification is separate from the excluded corpus.

Review evidence so far: tagged source/schema comparisons and Waystone source/test inspection.
No pack execution, PopTracker binary comparison, native runtime upgrade, live server, device,
simulator, signed artifact or new compatibility-test execution was performed for this assessment.

## Reproducing the pinned host and archive checks

Gradle and the native Python tests stage the checksum-pinned PackSanity host.

```sh
WAYSTONE_POPTRACKER_ARCHIVE=/absolute/path/to/ww-poptracker-v1.3.0.zip \
./gradlew :shared:jvmTest --rerun -PexcludeLocalPacksCorpus=true
python3 -m unittest discover -s scripts -p 'test_native_lua_runtime.py'
python3 scripts/generate-poptracker-marker-oracle.py --upstream /path/to/PopTracker \
  --output shared/src/jvmTest/resources/fixtures/poptracker-036-marker-oracle.csv
```

`ExternalPopTracker036ArchiveTest` is an explicit original-archive scenario, skipped unless its
archive path is supplied. It does not discover or run the local corpus. Use `--rerun` when changing
an external interpreter/archive so Gradle does not reuse a prior test result. The original-archive
path must contain the unmodified release source ZIP; the loader handles its common root directory.
