# Universal Tracker runtime contract

Waystone's Universal Tracker backend is a tracker-only embedded CPython runtime. The native
Archipelago client remains the sole source of networking and provides a complete accumulated
server snapshot to Python.

The application links the PackSanity 0.2.1 CPython bridge and stages its payload
with runtime ID `packsanity-ut-runtime-15` and adapter 19. Android loads the AAR assets, while
iOS embeds the framework, standard library, and modules from the selected iOS
slice. Waystone stages its bundled APWorlds separately as catalog assets. The
`universalTrackerRuntime` Gradle project packages the catalog and verifies the
released adapter. PackSanity owns runtime builds and native verification. Waystone creates the
published `AndroidUniversalTrackerJsonRuntime` from assets and the published
`IosUniversalTrackerJsonRuntime` from the main bundle. It still selects and embeds
the iOS framework and resources and supplies the shared session state.

PackSanity stages the headless reconstruction and inventory routines from
the pinned Universal Tracker 0.3.10. It also projects entrance and event markers
from the reconstructed graph. The runtime ID selects the matching Android asset cache.

## Universal Tracker 0.3.10 and EldenRing 0.2.0

The [PackSanity 0.2.1 release](https://github.com/Nattle/PackSanity/releases/tag/v0.2.1)
supplies the tracker modules directly. Android and desktop use the AAR payload,
and each iOS slice includes the same modules. The tracker package exports the
version constants. The headless map projection passes `glitches_state=None`
so UT can classify unreachable entrances and events.

The [0.3.10 release](https://github.com/FarisTheAncient/Archipelago/releases/tag/Tracker_v0.3.10)
has SHA-256 `6708aebe6f2dc5ef1660ade1b19876cb33301dcbadadd024d6a96e204122f95a`.
The staged code exposes its version constants during generation. The original payload
failed at the import of `worlds.tracker`. Mobile projects normal reachability and omits
desktop path highlighting and alternate glitch states.

The [EldenRing release](https://github.com/thefifthmatt/SoulsRandomizers/releases/tag/eldenring-ap-0.2.0)
was tested with these SHA-256 digests.

| Archive | SHA-256 |
| --- | --- |
| eldenring.apworld | `ef0dc1586d6e0a9be717005d3987ada9408822208d97a6d1373b290a4e9e253b` |
| ERMaps_v0.2.0_2f456c33.zip | `e4ec57591f6e955ff0ee72a801793360b7e475e8431c8b3c122d43700094059a` |

PackSanity's host C bridge passed ten pinned cases against the staged adapter 19
modules on CPython 3.13.15 and Archipelago 0.6.8. With `enemy_rando=0` and
`important_at_priority_only=0`, the APWorld's own pre-fill slot data reconstructed
all 4,918 expected IDs. The replay advanced from 4,850 to 4,851 checked locations
and three to four receipts. With the companion supplied directly, all 52 maps loaded
and position `[1800, 0, 3200, 4000]` placed the player at (66, 387) on Limgrave Dungeons.
The suite covered rebuilds, reconnects, game and version changes, failure recovery,
overlapping handles and serialized thread changes. The verifier compared inventory counts by item ID and checked IDs for
each fixture and verified the position subscription for EldenRing.

The 0.2.1 replay used the 110 Python modules extracted from the Android AAR.
They matched both published iOS slices byte for byte. The Android installer JAR
and payload ZIP are unchanged from 0.2.0. The AAR contains the arm64 Lua and Python
JNI libraries. Its runtime ZIP has SHA-256
`fd7893ce816edb3ef5fe21bcf9be98c2f5fdf86177c8f26bb779be82cd8ede48`.

On the JVM, the 0.2.1 AAR installer and runtime ZIP passed cache upgrade from
runtime 14, interrupted extraction, retry and current cache reuse using filesystem-backed
Android APIs. The installed adapter matched the one used for the host replay.

The earlier 0.2.0 verification also exercised the CPython 3.13.15 host adapter
without ERMaps. It matched all 4,918 IDs, the exact checked sets and receipt
counts before and after the update.

The staged Linux x86_64 worker replayed the same EldenRing slot data with and without
ERMaps. Both sessions matched every location and checked ID and counted three receipts.
The map session reproduced the Limgrave Dungeons marker. The desktop smoke suite also
loads a synthetic APWorld through the Kotlin importer and checks the tracker version
inside its generation hook.

The catalog downloads the APWorld alone. The ERMaps tests passed the ZIP directly to
the runtime. In-app companion acquisition, filled seeds, live servers, APK and iOS app
execution, and physical devices remain unverified.

## Desktop runtime

The Gradle desktop image contains the pure-Python modules and license notices from the same
PackSanity release as Android and iOS, plus the same bundled APWorld archives. Desktop runs the
fixed JSON adapter in a dedicated CPython process for each tracker session. This gives each
reconnection, world change, or archive replacement a fresh module registry. Archipelago traffic
continues through the shared Kotlin client. The desktop CPython distributions are pinned by
platform and SHA-256 in [ut-python.lock.json](../desktopApp/ut-python.lock.json).

The packaged installer identifies its Python cache by the PackSanity runtime ID, target, and
CPython archive digest. It publishes a complete interpreter directory atomically and restores
the executable permission lost when app-image resources are copied. The worker and adapter
remain in the app image. The smoke suite exercises cache reuse, stale caches, and interrupted
installs, as well as bundled and downloaded APWorlds and saved-source recovery.

On macOS arm64, the desktop smoke replays Celeste 64 from Archipelago core 0.6.8 with signs
enabled and friends, cars, and checkpoints disabled. It checks all 45 reconstructed IDs, then
asserts the smaller server-provided membership, the exact checked ID, and the received item count.
It also opens DLCQuest in an overlapping worker, retries after invalid slot data, and reconnects to
Celeste 64. Separate host C-bridge verification against the same desktop-packaged modules and
CPython 3.13.15 passed all nine SHA-pinned Librarian and TTYD cases from
[the fixture manifest](https://github.com/Nattle/PackSanity/blob/v0.2.1/python/src/test/fixtures/reconstruction-archives.json).
This includes the Librarian `floor_1` and three-series options and TTYD cooksanity. The desktop
CI workflow exercises the packaged runtime on Linux, macOS, and Windows.

## Reconstruction inputs

Every initialization receives the selected APWorld, the connected slot identity, its `slot_data`,
and optionally the original player YAML.

- Worlds declaring `ut_can_gen_without_yaml` may reconstruct from `slot_data` through the
  Universal Tracker `interpret_slot_data` / `re_gen_passthrough` convention.
  A static/class hook interprets the data before reconstruction. Otherwise raw slot data is
  passed to the first fake generation, and an instance hook may request another reconstruction.
  Worlds without an interpretation hook still receive server data; this matches UT 0.3.10.
- Other worlds require the original YAML. YAML option parsing is part of the first runtime
  implementation, not a deferred feature.
- Loading an APWorld reports `requires_yaml_by_game` before fake generation begins. The current
  mobile slice supports worlds that reconstruct from slot data; YAML selection remains an explicit
  mobile-scope difference and produces a user-visible `MISSING_YAML` diagnostic.
- The runtime runs only UT's fake-generation stages: `generate_early`, `create_regions`,
  `create_items`, `set_rules`, `connect_entrances`, and `generate_basic`. It does not fill a
  multiworld, write outputs, host a server, or run TrackerClient networking/UI code.

## APWorld package gate

The staged tracker-only payload exposes Archipelago's `CommonClient.logger` using Python's
`logging.getLogger("Client")`. Some worlds import that logger inside generation hooks; staging
the complete desktop `CommonClient` would also load networking and UI dependencies that this
runtime does not use. The shim supports only the logger import, and worlds requiring other
`CommonClient` APIs still report an import failure.

Before Python imports a package, the shared inspector validates the lowercase `.apworld` name,
matching package root, and `__init__.py`. A modern `archipelago.json` manifest is validated for
container and AP-core version compatibility when present.

Legacy APWorlds without `archipelago.json` remain supported because real released worlds still
use that layout. Their game/core compatibility is deferred until their world class is imported.

## Live state contract

The runtime receives complete ReceivedItems records (`item`, `location`, `player`, `flags`),
checked/missing location IDs, and subscribed storage values. The state accumulator replaces item
history only on a full `ReceivedItems` sync and preserves numeric records for UT's
`NetworkItem`-compatible collection handling.

The server's checked and missing lists define live check membership. An empty missing list
means there are zero outstanding checks. An omitted list in a pre-connection or legacy
snapshot permits reconstructed locations. A server location missing from the graph keeps its
ID and checked state and shows unknown reachability. Waystone uses the server's DataPackage
name when available. A companion map placement matches the same ID. Other checks remain in
the Checks panel. [Archipelago Connected and RoomUpdate contracts](https://github.com/ArchipelagoMW/Archipelago/blob/54803be064fc7e80c4628777ed0b46a9390f255f/docs/network%20protocol.md#connected)

The accumulator also retains the complete `Connected.slot_data` object and merges partial
`RoomUpdate.slot_data` objects into it. Each relevant update crosses the native bridge as a
complete snapshot. When that snapshot changes, the adapter rebuilds the graph through the
same APWorld hooks used at initialization, using the parsed original YAML when supplied.
It replays checked locations, received items and stored data against the replacement graph
before publishing it. An identical snapshot can reuse the current graph. Failed rebuilds
surface a diagnostic and can be retried with a later snapshot. The graph remains the source
of access rules. [Universal Tracker 0.3.10 reconstruction hooks](https://github.com/FarisTheAncient/Archipelago/blob/Tracker_v0.3.10/worlds/tracker/docs/re-gen-passthrough.md)

The runtime returns required data-storage keys with each result. The tracker combiner subscribes
with `SetNotify`, performs an initial `Get`, and sends values back on future batched updates.

Internal-map worlds may declare UT's generic `map_page_setting_key` / `map_page_index` and
`location_setting_key` / `location_icon_coords` contracts. Waystone treats the keys and stored
values as opaque pack data: no game, scene, coordinate field, or transform is known to native
code. The APWorld callback receives the active map index and stored value and may return either a
legacy single marker tuple or UT's list of marker tuples. The adapter normalizes finite,
non-negative coordinates, pack-relative optional icon paths, the active map identity, and the
map's `location_icon_size` into JSON-only shared state. Negative coordinates and `None` hide a
marker. No Python callable crosses the bridge.

Player-marker icons are loaded from the same selected APWorld archive as the map and rendered by
shared Compose code on Android and iOS. They are non-interactive overlays, remain distinct from
check markers, and are shown only on their associated active map. UT coordinates use PopTracker's
top-left image space and identify the marker center; icons remain a fixed on-screen size while the
map zooms. If an older callback returns only coordinates, Waystone renders a generic position
indicator.

Static map JSON and the latest logic result are cached within the serialized Python session.
Updates that change only map-selection or position storage still recompute the APWorld callbacks,
but reuse inventory, reachability, and location results. Received items, checked/missing locations,
and deferred-entrance storage values invalidate that logic cache.

Universal Tracker map diamonds use the reconstructed graph. Sections can match entrance names
directly or through `poptracker_entrance_mapping`, and code-less events match by exact name.
The APWorld's map visibility lists and storage callbacks control which diamonds appear and
whether they are available, blocked, or complete. Waystone uses declared map or placement
sizes for the numbered squares and diamonds, with its existing mobile size as the fallback.
Map diamonds show their section names and states when tapped and do not add entries to Checks
or to the server-backed Entrance tab.
[Universal Tracker 0.3.10 map integration](https://github.com/FarisTheAncient/Archipelago/blob/Tracker_v0.3.10/worlds/tracker/docs/map-integration.md)

Location and region reachability now run even when the APWorld has no internal map. The adapter
groups those mapless checks by their reconstructed region in the shared Checks panel. The adapter
displays pairings only from the connected slot's pairing object. It may use a matching reconstructed
world `entrance_pairings` entry to evaluate access, but a reconstructed pairing cannot create or
override a displayed link. The default slot-data key is `entrance_pairings`; an APWorld may declare
another key through `tracker_world.entrance_pairings_slot_data_key`. Older worlds with per-portal
discovery keys can also use a unique server mapping whose source keys match those declared keys.
Ambiguous mappings are ignored. The world's `found_entrances_datastorage_key` values drive
discovery: both lists and individual portal booleans are supported. A server-reported coupled
option exposes the reverse directed exit from the same server pairing; a decoupled option does
not. The native UI initially hides undiscovered destinations and provides an explicit reveal
switch.

The adapter first reconstructs the established immediate graph. If it exposes no entrance
contract, it tries the APWorld's deferred graph and keeps that graph only when it declares
storage keys matching a unique server pairing object. This lets TUNIC register its per-portal
keys while leaving Death's Door's immediate pairing replay in place. A deferred graph permits
disconnected exits during reachability scans; server storage updates call the world's own
`reconnect_found_entrances` hook. Access is evaluated from an exact matching graph exit or an
exit actually reconnected by that hook. Before the world identifies an exit precisely, access
remains unknown. No game-name switch, local pairing table, or generated pairing is used.

Deferred exits observed through a storage callback retain the server pairing snapshot that was
current when they connected. If that pairing snapshot changes, those old observations cannot
supply reachability for the newly displayed destinations. Region names need not equal portal IDs;
the adapter preserves the APWorld's declared identity contract instead of comparing those labels.

The local Death's Door 0.3.0 archive also replayed a synthetic valid cross-region pairing in
immediate mode and changed discovery when its declared storage list was updated. The local TUNIC
5.0.2 APWorld was exercised with its own slot-data shape: a coupled fixture
produced 220 directed portal rows from 110 server pairings; a decoupled fixture produced 220
rows from 220 pairings. The adapter subscribed to 220 per-portal keys plus map selection,
observed a portal's storage update, and handled the shop-key spelling through the world's
declared key order. ER-off produced no entrance rows. These are local reconstruction checks, not
a live Archipelago session. Raw portal IDs remain the available labels because this APWorld does
not expose a generic display-name hook; undiscovered access stays unknown.

The same local TUNIC archive and `TunicTracker.zip` were rerun after the `RoomUpdate` bridge change.
For both coupled and decoupled fixtures, the current adapter produced 220 directed links, 17 maps,
and 221 subscribed storage keys; a portal storage update changed discovery, and a replacement
server slot-data pairing changed the displayed target without treating the old reconstructed
graph as authority for that target. The first map image path was verified against the ZIP. An
ER-off fixture produced zero links while retaining its maps. This test constructs server-shaped
fixture data with the APWorld's own `fill_slot_data` only for validation; Waystone's product path
does not generate a seed.
In the coupled fixture, the companion pack supplied 1,430 raw map placements. Of those, 767
placements resolved to the 302 reconstructed checks, and all 302 checks had at least one map
placement. Waystone filters placements whose location IDs are absent from the connected slot.
For APWorlds with only partial map metadata, the remaining server-backed checks stay in the
Checks panel under their reconstructed regions.

`UniversalTrackerSessionCombiner` is the shared AP-client integration boundary. A Tracker MVI
combiner owns one instance, starts it after an explicit UT backend selection, and forwards only
state-affecting protocol events. It accumulates those events into a complete snapshot before each
Python update; no network implementation exists in the Python runtime.

`TrackerCombiner` accepts the platform runtime factory and retains normalized UT state/diagnostics
in `TrackerDomainState`. Importing an `.apworld` selects the UT backend. After Archipelago confirms
the slot's game, the combiner initializes the runtime from the complete accumulated packet batch.
If the build omits its native Python payload, initialization emits an explicit runtime-unavailable
diagnostic instead of terminating the tracker flow.

## Lifecycle

Run one serialized Universal Tracker session for the active APWorld. Switching APWorlds creates
a fresh CPython interpreter, not merely a fresh Python session object: APWorld imports and
`LogicMixin` registration mutate global Archipelago/Python state and must not be mixed between
live sessions. Each native runtime owns a subinterpreter; closing that runtime destroys it.
CPython's main interpreter remains alive only to manage process startup. Reconnecting through
a new runtime also creates a fresh interpreter. Repeated loads inside an existing runtime may
reuse the exact same registered archive. The adapter enforces one loaded APWorld archive per
interpreter.

## Verification

Gradle uses the system Python 3 (3.9 or newer) for catalog staging and downloads.
For the adapter tests and bundled imports it stages the exact CPython version in
`gradle/packsanity.lock.json` under `universalTrackerRuntime/build/verification-runtime`.
The desktop build shares the checksum-verified archive in `build/desktop-python-archives`.
When changing CPython versions, update the release and checksums in
`desktopApp/ut-python.lock.json` alongside the PackSanity lock.

```sh
./gradlew :universalTrackerRuntime:testUniversalTrackerPython :universalTrackerRuntime:verifyBundledApWorlds
```

The catalog task reads the pinned Archipelago commit from `gradle/packsanity.lock.json`.
Use `-PutArchipelagoSource=/absolute/path/to/checkout` to reuse a local Git repository
containing that object. Check imports separately from server reconstruction.

Trace a reported UI diagnostic to the failing operation. Add a regression that fails
on the original defect and check mock expectations against the pinned adapter. Run
the pinned real-archive cases when available, separately from the optional local corpus.
Report missing affected seeds and platforms explicitly.

For runtime changes, run [PackSanity’s C bridge verifier](https://github.com/Nattle/PackSanity/blob/v0.2.1/docs/testing.md#verify-the-c-bridge-with-real-archives)
from a matching PackSanity checkout using `python/tools/verify_native_reconstruction.py`.
Exercise the production C bridge with the staged payload. Mock responses and separate
Python processes cannot verify native session isolation. In one process with pinned
CPython, cover load, update, close, reconnect, archive switches, failure recovery and
serialized calls across threads. Keep overlapping sessions isolated. Test static,
instance and absent `interpret_slot_data` hooks with non-default server options. Supply
instance hooks with server data before the first generation. Assert exact location IDs,
checked state and inventory updates. Derive cache identity from the lock. Exercise the
production installer with old, current and interrupted asset caches and inspect
the packaged adapter, runtime ID and native libraries. Record hashes, options, versions,
device and affected-seed coverage separately for adapter, bridge and app runs.
