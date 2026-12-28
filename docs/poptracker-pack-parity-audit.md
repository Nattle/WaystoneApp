# PopTracker pack-behaviour parity audit

See [the mobile contract](pack-runtime-strategy.md#intentional-boundaries) for
intentional differences and [deferred features](pack-runtime-strategy.md#deferred-host-features)
for remaining gaps. Results below describe the versions tested. Recheck behavior
against the pinned release before closing a regression.

## Archipelago tracker connections

[PopTracker](https://github.com/black-sliver/PopTracker/blob/575ee4b29be8e555b7bfa4895e4206f246b399be/src/core/autotracker.h)
supplies the game for manual clients and an empty game for regular tracking.
Waystone uses JSON null for the latter and keeps its own `Tracker` tag and protocol version.
The Pseudoregalia 0.2.0 standard variant declares `ap`. Its game name remains available
for [slot validation and data-package lookup](archipelago-client-approach.md).

## Variant changes in a running tracker

For a fresh import, Waystone preselects `standard` when available and otherwise
uses the first variant in manifest order. This is a Waystone setup choice.
[PopTracker's picker](https://github.com/black-sliver/PopTracker/blob/v0.36.0/src/ui/loadpackwidget.cpp#L269-L293)
lets the player choose a layout. A saved selection takes precedence when reopening a slot.

The [TTYD 1.1.3 manifest](https://github.com/ZobeePlays/TTYD-Randomizer-AP-Tracker/blob/1.1.3/manifest.json#L8-L40)
lists `var_Default` (Items Only - OG Sprites) first. In a Linux JVM replay with PackSanity
0.2.1, this layout registered maps but exposed no Map tab. Both Map Tracker layouts
exposed maps with their respective world images and the Rogueport town image.
The archive SHA-256 was `6cd755e85e6c7d16fd6ddef055deb44b86ac08e247cd208d18ae09261ec1a8d8`.

The shared tracker validates a requested variant and keeps the current layout visible
until the replacement loads. iOS now reopens the cached archive with the requested UID
and retains its catalog source. A variant switch does not advance the setup wizard.

With PackSanity 0.2.1 on Linux, the JVM loader reported the expected active UID and
`IS_HORIZONTAL` value for both layouts of the Pikmin 2 archive identified below.
The desktop smoke test switches a fixture to its alternate layout, opens it offline
and checks the alternate content again after restart. Mobile execution of this
switching flow remains unverified.

## PackSanity 0.2.1 mobile bindings

Waystone uses the [released Kotlin runtime adapters](https://github.com/Nattle/PackSanity/releases/tag/v0.2.1)
and public loader APIs for application and test code. The change preserves the
PopTracker 0.36.0 mobile contract.

## PackSanity 0.2.0 fallback inventory

For packs without item callbacks, the native region rules and Lua provider lookups
both use mapped server counts. The session preserves previous section levels for
callback delivery. The paired-door regression passed on Linux x86-64 using the published 0.2.1
JVM loader and JNI host. It covered same-refresh propagation, native key toggles,
loss of access, callback limits and reset. Mobile runs remain separate.

## PackSanity 0.1.7 native core migration

The [0.1.7 release](https://github.com/Nattle/PackSanity/releases/tag/v0.1.7) integrates
PopTracker's headless core. JVM probes use its JNI bridge. Previous results from the
standalone Lua process describe the older implementation. Native registration now requires
pack definitions and explicit `Tracker:Add*` calls. The demo registers its items from JSON.
Use the canonical full location/section reference for shared checks. An explicit parent
supplies inherited rules without changing the registered path. Compare section FullID or
shared observable state across lookups. A progressive item without a disabled stage may
provide its current stage while Active is false. Grouped checks clear together by default.
The native host only exposes the clock, date, difftime and time functions from Lua's os library.

## PackSanity 0.1.6 module lookup and item registration

PackSanity resolves Lua `require` and `ScriptHost:LoadScript` paths with ASCII case matching
and active variant precedence. `require` caches each requested name, and each `LoadScript`
call runs its selected archive script. JSON item arrays retain valid items when a sibling
record is invalid. Unsupported item field shapes use defaults. PackSanity's Kotlin and native
checker regressions cover module resolution and registration diagnostics. The standalone checker
preserves distinct ZIP entries on case-insensitive hosts, and the Signal Station fixture
exercises both pack variants with callback replay.
[PackSanity 0.1.6](https://github.com/Nattle/PackSanity/releases/tag/v0.1.6)

PackSanity replayed Pikmin 2 PopTracker 0.2.1 in the `standard` and `var_horizontal` variants
using slot data and an item callback. Both variants registered 451 items and 19 maps, reported
no diagnostics or missing images, and set the received item's provider count to one. The
archive SHA-256 was `633fd4f38586a8ae599f4b675324fffb43ec700da17d07cc12c3753bab2536bd`.
The Android API 34 debug APK also opened the horizontal variant through the production loader
and completed the first tracker refresh. The offline relay fixture passed all 12 smoke checks.

## PackSanity 0.1.4 location references and variant flags

PackSanity resolves section references after Lua registers a location under an earlier parent.
Its location-only shorthand also works for a relocated location with one section. Waystone’s
JVM and iOS regression exercises the full location path and leaf name and checks that both
aliases map to the same model ID and Lua highlight. The regression failed with 0.1.3.

The standalone native checker applies the selected variant’s flags before running pack scripts.
The pack-checker regression exercises the standard `ap` mode, `ap` with `aphintgame`, and
`apmanual`. The checks compare startup permissions for status updates, location checks, and
scouts. The native checker also opens the published Yoku 0.7.0 archive with its hint-enabled
variant. [PopTracker’s variant permissions](https://github.com/black-sliver/PopTracker/blob/575ee4b29be8e555b7bfa4895e4206f246b399be/src/core/autotracker.h)

Waystone downloaded and verified all four bundles from the release at source commit `2b7ba66`.
PackSanity replayed all three Emerald 2.1.1 variants and both hosted-item states for the TUNIC
2.2.3 Scavenger Queen check. [PackSanity 0.1.4](https://github.com/Nattle/PackSanity/releases/tag/v0.1.4)

On the Android API 34 emulator, the installed Waystone APK ran the relocated-reference
fixture through the package loader and tracker refresh with the saved `standard` variant.
The fixture has no declared variants, so this also covers restoring the implicit default.

## PackSanity 0.1.3 registration and module behavior

Pack modules use PopTracker’s file-before-directory search order under `scripts/` and then the
archive root. Each requested name is passed to the module’s first execution and caches its
own result, including `false`. [PopTracker 0.36.0 module loader](https://github.com/black-sliver/PopTracker/blob/575ee4b29be8e555b7bfa4895e4206f246b399be/src/luasandbox/require.h)

The Lua session and parsed model use the successful registration list. A failed optional
file probe leaves no entry. Location records retain their authored names when their files
contain custom fields. Declared parents resolve against earlier registrations, including when
files are added by a live callback. Shared-code providers keep independent item state and model
IDs across files. [PopTracker 0.36.0 tracker](https://github.com/black-sliver/PopTracker/blob/575ee4b29be8e555b7bfa4895e4206f246b399be/src/core/tracker.cpp)

The Waystone JVM and iOS simulator regression checks the same module aliases, optional
layout fallback, location highlight identity, and independent manual item state. Emerald
2.1.1 replayed on all three variants in PackSanity and on the standard variant through
Waystone’s JVM native host. Waystone’s Android package also opened the original Emerald
archive through its production loader and first tracker refresh. The TUNIC 2.2.3 archive replay
checked both the Scavenger Queen server check and the hosted item flag through Waystone’s
tracker state and reducer.

Waystone’s iOS bridge uses the release’s length-aware Lua calls. The simulator regression
verifies UTF-8 arguments and results containing embedded nulls, matching the Android and JVM
JNI bridge.

The bundles published for `v0.1.3` come from commit `066ab75`. A build from its parent,
`9bf1453`, failed the Waystone JVM and iOS registration regression because a pack-relative
`require` could not find its module. Both suites passed with the checksum-verified release.

| PopTracker archive | SHA-256 |
| --- | --- |
| Emerald 2.1.1 | `8303f1f697af28bcbf3333376752556d1c94f71d73bd1401336907a431c4879f` |
| TUNIC 2.2.3 | `1bfb8aeb5e2adfdd4c0f95cb327ac740157130ccb2f117cfc8c5677d3fc203d9` |

## PackSanity 0.1.0 migration validation

The published Lua 5.4.9 JNI bridge and host CLI ran the Waystone JVM regression suite with
the original TUNIC 2.2.3 and Celeste (Open World) 2.1.0 archives. TUNIC also completed the
initial refresh in the installed Android debug APK on a 16 KiB emulator. The iOS simulator
suite exercised the released static Lua library with the shared host regression fixtures.

| Archive | SHA-256 |
| --- | --- |
| TUNIC 2.2.3 | `1bfb8aeb5e2adfdd4c0f95cb327ac740157130ccb2f117cfc8c5677d3fc203d9` |
| Celeste (Open World) 2.1.0 | `4660837ebabcaa4cb4755357211170e013d5145d254347f94cc423b5a47faeb7` |

## Pack state in map and check projections

The map and Checks panels preserve the numeric provider counts returned by the Lua rule
snapshot, including zero. A boolean toggle or hosted-item indicator previously could
replace a shared provider count with one. A common reducer regression covers a
two-provider requirement with an active toggle that shares the same code. A measured
zero also takes precedence over fallback inventory in hosted-item completion.

A section containing both chest checks and hosted items now requires both for
completion, as in PopTracker 0.36. The shared regression covers an open chest with
the hosted item active, a checked chest with the item inactive, and both cleared.
An original TUNIC 2.3.0 standard archive replay used the production JNI bridge
with pinned Lua 5.4.9. For the Scavenger Queen section, the pack's storage callback
activates `scavboss` before the chest is checked. Archipelago location `509342635`
then clears the chest, and a subsequent storage update removes the hosted flag.
Only the middle state is complete. Archive SHA-256
`1a54f7b9da5cbc46bd3feb1d9a2371370277f578655376c2f4cd20ad7e1e1b01`.
The opt-in `TunicHostedCheckArchiveTest` reads the archive path from
`WAYSTONE_TUNIC_ARCHIVE`.

## Live Archipelago provider counts

PopTracker reads provider counts from the pack's item objects. Waystone previously
overlaid raw server counts for all mapped codes while connected, including zeroes for
missing items. This hid the dash directions the Celeste Open World pack activates
when Dash Shuffle is None. Logic Difficulty still reached the pack through slot data.

Packs with both Archipelago clear and item handlers now provide their own live counts.
Mapped server counts remain the fallback for packs without both handlers. The connection
removes prior fallback counts before the pack's clear handler runs. Partial slot-data
updates replay checked locations and delivered items after clear. Replacement full
item syncs replay checked locations and rebuild inventory from the incoming list.

The Celeste Open World v2.1.2 regression uses Vanilla Movement, Roomsanity, unshuffled
climb and unsplit interactables. The server-shaped inventory supplies Dash Refills
and Traffic Blocks. The production C/JNI bridge with pinned Lua 5.4.9 executes the
original pack, and the shared tracker projects Available for the Forsaken City A
Crystal Heart and rooms s0 and s1. Switching to Unified dash shuffle closes the
Heart route, receiving Dash opens it, a replacement full sync removes Dash and
closes it again, and switching back to None restores the route. The v2.1.2 ZIP
was built from tag commit `c63af3f34d25bb174bf06fee2acda9e8067ed032` and had SHA-256
`c93ff2e6c7cfdc8f2626b99a166c587d0abfb15e6d5027bb6342e5492c248c6d`. Both map variants
passed. The replay also passed for v2.1.1 Map Tracker
(`28a525a8375e30f9403b37de4961b018bc8e263f5d02cf27dbe3930bdd2d04c3`) and both map variants
from checkout `30a8aea`, which declares v2.1.3
(`e142b9fb661db0df69c7bf6001602757fdc172902e83de1a833c09be23a6cb45`).
Coverage uses a deterministic fixture with server-shaped events. The reporter's
seed and Android/iOS device execution remain unverified.

Run the focused replay with an explicit archive and variant.

```sh
WAYSTONE_CELESTE_ARCHIVE=/path/to/celeste.zip WAYSTONE_CELESTE_VARIANT=map_tracker \
  ./gradlew --no-configuration-cache :shared:jvmTest \
  --tests '*CelesteArchiveReachabilityTest' --rerun -PexcludeLocalPacksCorpus=true
```

## Release review: region suffixes and native callback protection (2026-11-19)

Parsed `@` rules again resolve multi-component region suffixes, selecting an exact region
before the first suffix region and trying sections only when no region matches. This is
separate from Lua object/section lookup: sectionless exact/first parents still stop section
fallback, and later regions cannot lend accessibility to the selected identity. The indexed
lookup retains the fixed graph-work guard. A common parser/resolver regression exercises
region/section collisions, competing region suffixes, exact and leaf references, and item
grant/removal/reopen transitions. The original code fails the regression.

Native per-call instruction exhaustion outside an accessibility refresh now raises the same
typed protective failure as cumulative refresh exhaustion. AP callback and batch-frame failures
therefore close the runtime, stop queued work and show the existing shared warning without
accepting the failed batch for persistence. Ordinary callback error handling is unchanged.
The routed common regression uses the native error text rather than an already-typed exception;
a JVM integration test compiles the unmodified production Java/JNI/C bridge and pinned Lua to
exercise actual runaway callbacks and batch frames through the combiner. The callback test
failed against the original classifier. Native execution is host evidence, not Android/iOS
device or packaged-artifact validation.

## Emerald initial refresh protection (2026-11-19)

Initial location accessibility notifications use the overall graph work allowance. The smaller
replay allowance starts only after callbacks trigger another snapshot; both phases remain bounded.
The original Pokémon Emerald AP Tracker v2.1.1 archive (SHA-256
`8303f1f697af28bcbf3333376752556d1c94f71d73bd1401336907a431c4879f`) now loads and
its offline Terra Cave setting interactions and inventory/Pokédex layout pass the JVM Lua archive
regression. This is host evidence, not mobile device validation.

Release readiness follow-up also loaded the same ZIP and `standard` variant on a disposable
Android API 34 emulator through the packaged debug Lua runtime and production loader. The
initial refresh retained the pack and projected tracker content. The shared large-fanout
regression now verifies that all initial notifications are delivered and that follow-up replay
stops before exceeding its allowance. It passes on JVM and iOS simulator. The Terra Cave
interaction assertions remain JVM evidence.
