# Archipelago 0.6.8 compatibility audit

Audit date: 2026-10-05. The [0.6.8 release](https://github.com/ArchipelagoMW/Archipelago/releases/tag/0.6.8)
was published on 2026-10-04. The network client already advertised 0.6.8, while the embedded
Universal Tracker core remained pinned to 0.6.7. This audit found protocol and runtime gaps
and implements corrections in shared code and the common Python payload. Native/mobile
validation is still pending; these results do not establish compatibility with every world,
seed, or third-party APWorld.

## Source coverage

Compared release tags `0.6.7` (`debe4cf035c7c15efe6fb95f72343af0d420c68c`) and
`0.6.8` (`54803be064fc7e80c4628777ed0b46a9390f255f`), covering 185 commits.
The [comparison](https://github.com/ArchipelagoMW/Archipelago/compare/0.6.7...0.6.8)
API truncates its file list at 300 entries. Comparing complete recursive trees instead found
361 added/changed blobs and 19 deleted paths. The review examined shared protocol/core
changes and staged dependencies, then used the actual changed inputs for bundled-world checks.
This was not a line-by-line audit of every game's generation code.

For executable verification, an existing 0.6.7 source view was updated with all 119 changed
files consumed by Waystone's staging configuration and 36 bundled worlds. Every downloaded
file was checked against its 0.6.8 Git blob SHA. Files outside the staging inputs were not
all downloaded, so this view is not represented as a complete 0.6.8 checkout.

## Network client findings

| Change or concern | Waystone behavior and outcome |
| --- | --- |
| Connect version checks | Validation is unchanged between these releases. The global minimum remains 0.5.0; a nonempty game can impose its own minimum. Compatibility policy `0` requires exact version equality. No version spoofing or automatic downgrade was added. |
| DataPackage requests | 0.6.8 returns only explicitly requested games; omitted games no longer request everything, and legacy exclusions are removed. Waystone already sends an explicit game list. A regression covers the reduced response without item/location group metadata. |
| Bounce routing | New `teams` and `operator` semantics distinguish omitted filters from explicitly empty lists. Waystone had these command fields but discarded empty sets. Nullable filters now preserve both meanings. |
| Bounced callbacks | The adapter previously discarded routing metadata by emitting only `data`. It now retains the complete envelope for Lua callbacks. Movement tracking unwraps `data` separately; a regression ensures routing tags do not choose a map. |
| Hint economy RoomUpdate | The server sends updated per-slot hint points when hint cost/check points change. Partial packets remain decodable. Waystone currently has no hint-economy UI, so those fields are not presented. |
| JSON decoding depth | Server inbound packet nesting is now bounded at 16 levels. Ordinary Waystone commands fit. Arbitrarily nested custom Set/Bounce values can exceed the server limit; unrestricted depth is not a supported protocol guarantee. |
| CommonClient session reset | Upstream resets progress on seed/team/slot changes. Waystone uses its own Ktor client and already clears progress on connection/slot and seed changes. No live end-to-end session-switch test was run in this audit. |
| DeathLink validation | CommonClient hardens malformed payload handling. Waystone does not import CommonClient; preserving full Bounced envelopes lets pack handlers inspect tags and data. This does not certify every pack's DeathLink implementation. |

Primary sources: [MultiServer.py](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/MultiServer.py),
[NetUtils.py](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/NetUtils.py),
[network protocol](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/docs/network%20protocol.md),
and [CommonClient.py](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/CommonClient.py).

### Reported Pseudoregalia version refusal

The [0.6.8 server](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/MultiServer.py#L1970-L1986)
and [main at a4f14e03](https://github.com/ArchipelagoMW/Archipelago/blob/a4f14e03/MultiServer.py#L1971-L1987)
use the slot minimum for a named game. Both the catalog's
[0.10.2](https://github.com/pseudoregalia-modding/pseudoregalia-archipelago/releases/tag/0.10.2)
and [0.11.0](https://github.com/pseudoregalia-modding/pseudoregalia-archipelago/releases/tag/0.11.0)
Pseudoregalia APWorld archives declare `required_client_version = (0, 7, 0)`.
With that minimum, the server validation code rejects a named 0.6.8 connection and accepts a
null game with `Tracker` under normal policy (global minimum 0.5.0). Policy 0 still rejects
a 0.6.8 tracker on a 0.6.9 server. The affected room was unavailable, so its policy and
generated minimum remain unknown. See the [current handshake](archipelago-client-approach.md).

The missing `can_reach`/`can_glitch` errors have a separate established cause: unsupported
PopTracker `*all` file reads interrupted Pseudoregalia's logic script initialization. That fix
and its original-archive validation are recorded in the
[pack parity audit](poptracker-pack-parity-audit.md).

## Embedded Universal Tracker findings

The runtime lock and shared reported version now select 0.6.8 at the exact tag commit; the
runtime identifier advances to `waystone-ut-runtime-12` so cached payloads cannot retain the
older core under the same identifier. License attribution also reports the selected version.

| Core or packaging change | Outcome |
| --- | --- |
| New `AtLeast` rule and rule/cache corrections | Adopt the original 0.6.8 implementation. Focused checks execute `AtLeast`, empty `And`, and zero-count inventory/list/group rules in the staged core. |
| World manifest registration | The scoped APWorld loader now attaches the manifest and parsed world version after import, matching upstream registration. Tests cover both package-local and root manifests; legacy archives without manifests keep existing behavior. |
| LauncherComponents imports Launcher | A shared integration boundary permits component registration imports and explicitly rejects desktop process launching. Mobile does not launch external clients. |
| Emerald resource imports | Provide the two read-only deprecated resource queries used by world metadata, backed by `importlib.resources` and tested against zipped resources. Full setuptools APIs remain outside mobile support. |
| Existing runtime templates missing from staging | Stage all root integration templates, including the existing requests/orjson/bsdiff4 boundaries. The previous host-enabled import check masked these missing payload files. Verification now uses `-S` to exclude host site-packages. |
| Fixed dependency gate differed from payload | Correct typing-extensions from the claimed 4.16.0 to shipped 4.15.0 and include shipped pathspec 1.0.4. A regression compares the gate with the runtime lock and rejects the unshipped newer version. |
| Other shared API changes | Adopt upstream removal of DeprecateDict, the worlds.generic.PlandoItem export, and per_slot_randoms with the pinned core. Third-party archives depending on those removed APIs may need upstream updates. |
| World changes | Gauntlet Legends is added upstream; DKC3 is removed. The catalog already marks DKC3 unavailable. Tunic, Witness, StarCraft and other world-specific UT changes require their own relevant seeds/slot data; import success alone does not validate reconstruction. Existing `disable_ut` handling remains in effect. |

Sources: [BaseClasses.py](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/BaseClasses.py),
[rule builder](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/rule_builder/rules.py),
[world registration](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/worlds/__init__.py),
and [LauncherComponents.py](https://github.com/ArchipelagoMW/Archipelago/blob/0.6.8/worlds/LauncherComponents.py).
The [runtime contract](universal-tracker-runtime.md) describes the intentional mobile boundaries.

## Release-note recheck and manual test priorities

Re-read the published release notes after the focused JVM checks. No additional general
network blocker was identified. The notes still describe themselves as a work in progress;
this recheck supplements the source comparison rather than replacing it.

Before mobile testing, rebuild/stage the payload selected by runtime lock 12. Changing the
reported version alone does not establish that the installed interpreter contains the new core.
Prioritize the following with genuine server slot data and the relevant APWorld/pack versions:

- Connect and reconnect Pseudoregalia, checking both item/check updates and absence of the
  earlier missing Lua callback errors. Switch rooms/slots and confirm prior progress clears.
- Exercise tagged Bounce/DeathLink callbacks and movement tracking; routing metadata must
  reach pack handlers without selecting maps.
- TUNIC: deferred entrance discovery/storage updates, fuse checks and companion maps.
- Emerald: dexsanity reachability with disabled encounter types, plus normal inventory and maps.
- Witness: reconstruction from 0.6.8 slot data and progressive symbol options.
- Messenger: server shop prices, unlocked portals and shuffled transitions.
- Timespinner: renamed lantern items and affected reachability. Super Mario Land 2: reconstruction
  using the newly supplied logic-affecting slot-data options. Jak and Daxter's new YAML-less
  path warrants its own check if that APWorld is under test.

StarCraft 2's upstream UT support is explicitly disabled in this release; the existing adapter
honors `disable_ut`. Treat that refusal as an upstream support boundary. DKC3 removal and
Gauntlet Legends addition do not establish a mobile tracker implementation for either game.
Desktop launchers, emulator/game-client changes, seed-generation changes, and web-host changes
do not themselves require matching features in Waystone's tracker client.

## Verification and remaining work

- Python regression suite: 38 tests passed, including staging isolation, manifest registration,
  zipped resource access, and dependency-lock consistency.
- Staged original 0.6.8 core: focused rule semantics passed with host site-packages disabled.
- All 36 bundled APWorld archives imported using the staged payload with `python -B -S`.
  This establishes import dependencies, not seed compatibility.
- Real local Death's Door development 0.3.0 archive: default-slot-data reconstruction produced
  267 locations and 305 regions; reachability updates, one received item, and a checked-location
  update completed. This was not the lock's stable 0.2.1 fixture or a production multiplayer seed.
- Eight cases using extracted original 0.6.8 server validation/routing code passed: four version
  policies and four Bounce target combinations. This is an isolated logic check, not a live server.
- Focused JVM checks: 54 tests passed across protocol, movement, connection lifecycle,
  error presentation, and license suites using the existing Gradle-compiled classes and cached
  runtime classpath. These include the new DataPackage/RoomUpdate and Bounce regressions.
  Cached ktfmt formatted the changed Kotlin files; whitespace checks pass.
- The focused entrance-pack corpus scenario passed against the Wind Waker and La-Mulana 2
  archives after recompiling its corrected assertion. The old assertion incorrectly required
  Reveal Entrances to precede ordinary entrance items. It now verifies that the control is in
  the pack settings group with toggle behavior and that ordinary inventory precedes settings.
- Required Gradle formatting and top-level tests cannot run in this sandbox because Gradle's
  wrapper cache lock is outside its writable roots. Android/iOS builds and native Python 3.13
  execution against the updated payload remain unverified. The isolated Python checks used
  the host interpreter; they do not substitute for those checks.

The complete excluded local-pack corpus suite was not run by this audit. No claim is made that all third-party packs
or all world reconstruction paths are compatible. Before committing, run `./gradlew spotlessApply`
and `./gradlew test -PexcludeLocalPacksCorpus=true` in an environment with the required cache
access, then rebuild the mobile payloads against the new lock.
