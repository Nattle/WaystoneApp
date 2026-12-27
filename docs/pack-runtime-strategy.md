# Pack Runtime Strategy

Waystone pins PackSanity 0.2.1 for its Kotlin parser, Lua host, and Lua 5.4.9
interpreter. Android uses the release AAR, while iOS links the matching static
library through PackSanity’s published Kotlin/Native bindings. The application
constructs `NativeLuaPackRuntime` on Android and JVM and `IosLuaPackRuntime` on
iOS. Waystone retains the tracker state, Archipelago event handling and map UI.
JVM runtime tests load the released
host bundle, which the Gradle desktop distribution also uses on macOS arm64 and Linux x86_64.
The checksum pin is in `gradle/packsanity.lock.json`. The iOS bridge uses the length-aware
Lua call API introduced in the [PackSanity v0.1.3 source tag](https://github.com/Nattle/PackSanity/tree/v0.1.3).

Waystone exposes `PopVersion = '0.36.0'` for its supported mobile API subset. This is not full
desktop UI or local-emulator parity. The [compatibility plan](poptracker-0.36.0-compatibility-plan.md)
and [parity audit](poptracker-pack-parity-audit.md) record implementation, intentional differences
and validation limits. The independent Waystone compatibility level remains 1. Packs declaring a
newer PopTracker minimum or target receive a localized advisory, not an automatic version rejection.

The mobile runtime currently supports:

- Executing `scripts/init.lua`
- Pack-relative slash and dotted `require` names from in-memory ZIP contents. Module lookup
  tries a Lua file and the directory's `init.lua` under `scripts/` before trying the archive
  root. Each path lookup folds ASCII case and honors active variant overrides. Each requested
  module name has its own cached result.
- ScriptHost script names with a leading `/` or mismatched ASCII case, resolved inside the pack.
  `ScriptHost:LoadScript` executes the selected script on each call. Neither loader searches
  the device filesystem.
- `Tracker:AddMaps`
- `Tracker:AddLocations`
- `Tracker:AddItems`
- `Tracker:AddLayouts`
- `Tracker:AddClasses`
- `Tracker:ProviderCountForCode`
- `Tracker:FindObjectForCode`
  resolves section paths against the exact or first suffix-matched parent, including
  sectionless parents; it does not borrow a section from another matching parent.
- Parsed `@` rules resolve exact or first suffix-matched regions before sections, including
  multi-component shortened paths. Region suffix identity never merges access from later matches;
  section lookup still stops at its selected exact or first suffix-matched parent.
- Unnamed JSON location sections retain their empty-name Lua lookup (`@location/`), while
  their generated display names and canonical check identities remain unchanged. A named
  reference to an unnamed section keeps its authored display label and canonical identity.
- built-in and Lua-created tracker objects, including provider callbacks and overlays
- distinct JSON item objects that share lookup codes within and across registered files,
  with independent state snapshots and manual controls
- item arrays retain valid records alongside invalid entries. Unsupported field shapes use
  defaults, and skipped records produce diagnostics.
- successful registrations in load order, including optional-file fallback and location records
  with custom metadata fields. Declared location parents resolve against the earlier registrations.
  References to a relocated location’s lone section can use the location’s full path or leaf name.
  The aliases share the canonical section’s state and highlight.
- named code watches, frame handlers, and location-section handlers
- `ScriptHost:LoadScript`
- Synchronous compatibility for `ScriptHost:RunScriptAsync`
- `Tracker.ActiveVariantUID` before pack initialization
- Archipelago clear, item, location, scout, retrieved, set-reply, and bounced callbacks
- For packs with both clear and item handlers, those callbacks own live Lua provider counts.
  A connection clears fallback counts from the saved-slot preview before the pack applies slot
  data. Packs without both handlers use Waystone's mapped server-count fallback.
- Identical item callbacks at an already delivered index are suppressed within a Lua session.
  A clear or local reset starts a new delivery scope. A later changed item name or other metadata
  is still forwarded. A full item sync after prior receipts clears callback-managed state, replays
  checked locations, and delivers the replacement inventory in server order.
- A connection-scoped slot-data snapshot: partial `RoomUpdate.slot_data` objects update the
  matching top-level fields while preserving fields from `Connected`, and Lua receives the same
  merged snapshot. After a partial update clears callback-managed state, checked locations and
  previously delivered items are replayed. A new connection or clear event replaces the snapshot.
- `Archipelago:HintItem` and `Archipelago:HintLocation`, sent as ordered, ephemeral `Say` commands
- Archipelago data-storage `Get` and `SetNotify` requests from packs, plus location checks,
  scouts, status updates, player aliases/games, and item/location name resolution
- Calling pack-defined access functions with PopTracker's integer/Boolean result coercion
- Feeding Lua access results into the tracker whenever slot data or received items change
- Direct accessibility results, including sequence-break state
- Map and check rules use the Lua rule snapshot's numeric provider counts, including zero.
  Hosted item presence is used for section completion.
- Pack-owned location highlights rendered as PopTracker-style hint halos independently of
  accessibility colors
- Hosted check completion from canonical Lua toggle state, including storage-backed toggles that
  also have an Archipelago item mapping, and from Lua-created hosted items' provider snapshots.
  Sections that combine hosted items and chest checks complete once both are cleared.
- Read-only map popup presentation for Lua-created items referenced by `hosted_item`, refreshed
  after pack callbacks so their names, icons, and provider state follow the pack's current data
- `ActivateTab` UI hints and Celeste room autotracking through Archipelago storage
- Re-parsing map and item presentation when pack callbacks register replacement layouts
- Ordinary inventory/event cards remain first, with their labels, controls, image modifiers,
  overlays, and disabled filters. Item-only tabs preserve their ancestor navigation and show only
  the selected branch. Stable layout-path identities distinguish duplicate page titles. Mixed map
  navigation omits leaf map-page helpers, whether inline or referenced by name, while retaining
  inventory in tracker chrome and meaningful settings inside scroll wrappers.
- Primary inventory canvases retain absolute coordinates, explicit dimensions and stable depth
  ordering in a pannable viewport. Overlapping controls open an item chooser before the ordinary
  detail/control dialog. Supplemental navigation canvases remain omitted from mobile inventory;
  their runtime objects remain registered for Lua. This avoids turning pack-owned decorative
  canvases such as Celeste's Berry Journal into thousands of inventory cards.
- Supplemental pages preserve composed grid geometry, cell sizes, margins, blank slots, and
  repeated references and group captions. Repeated codes reuse item projections. A bounded
  two-axis viewport composes and requests images for visible cells;
  structurally composed tables retain column headers and leading row labels while panning.
  Ordinary item details and grid-cell details expose the seeded item type's primary/secondary
  touch controls while disconnected, including looping/bounded stages, quantities and independent
  toggle states; static items remain read-only. Layout-only Lua items receive icon snapshots.

PackSanity preloads pack modules from the imported ZIP. Pack scripts can read registered
in-memory files through `io.open`. They cannot access device storage or write files. Supported
formats are `*all`, `*line`, `*number` and integer byte counts. The long-form `*all` leaves the
cursor in place. Short formats such as `*a` raise an error. Only `clock`, `time`, `date` and
`difftime` are available from `os`. Pack scripts cannot use `debug`, `coroutine`, `load`,
`dofile`, `loadfile`, native module loading or filesystem module search.

The mobile Lua VM has a 512 MiB allocation budget and a 160 million instruction limit per
host call. These limits do not cover the entire C++ heap. PackSanity also bounds registration
and convergence. The host propagates budget exhaustion through protected calls so a pack
cannot catch it and continue. Ordinary Lua errors remain catchable.
Per-call exhaustion in AP callbacks and batch frames also stops the session through the shared
protective failure flow, even outside a cumulative accessibility refresh. Ordinary callback
errors retain their existing diagnostic handling.
Initial toggle and non-disableable progressive item states are loaded before `scripts/init.lua`;
assigning built-in item `Active` uses PopTracker's integer rule (`value > 0`) for Lua integers
and ordinary Lua truthiness for other values, including floating-point zero.
Later provider changes update existing tracker objects and invoke matching and wildcard code watches.
Bulk accessibility snapshots evaluate at most 64 Lua or provider rules per host call, resetting the
per-call instruction budget between batches. Hosted-item presentation snapshots use the same
64-record batching, and custom Lua items with declared `PotentialCodes` use an index for lookup and
provider counts. Dynamic `CanProvideCodeFunc` checks still run when resolving their items.
Assigning or replacing either provider declaration after custom-item creation updates the index.
Parsed accessibility mirrors apply all section values before delivering change notifications;
each changed section's callbacks run in a separate host call with a fresh instruction budget.
Unchanged values do not trigger callbacks, and pack-owned accessibility is preserved. Callback
mutations trigger another bounded graph evaluation in the same refresh. A shared refresh permits
one billion aggregate Lua instructions (over six times the per-call limit). Graph construction
has one million charged operations; evaluation and callbacks share a further fixed 100 million,
independent of pack size. The first notification batch uses that overall allowance. Once callbacks
trigger another evaluation, all subsequent work also consumes a shared 20 million operation replay
allowance. Each native call boundary is charged 4,096 operations in addition to graph traversal.
Staged location-state reads, rule-value batches, accessibility writes, and each changed-section
callback charge before native execution. Exhaustion stops the batch before another callback can
mutate pack state. There is no
fixed callback-round cutoff: the 301-transition converging fixture
settles in the same refresh, while repeating callbacks exhaust the replay allowance. Hidden Lua
state can make an apparently repeated accessibility snapshot part of a finite chain, so equality
of visible states alone is not treated as proof of a cycle. Exceeding an allowance raises a typed protective
failure rather than publishing a partial rule snapshot. The shared UI shows a localized modal
warning, disconnects the stopped session, and returns to saved slots on acknowledgement. Back
and outside dismissal do not dismiss it. The installed pack and last accepted save remain available
for an explicit later reopen; queued imports cannot restart the stopped workspace. Device performance
and calibration on additional large real packs remain separate validation.

## Frame elapsed-time contract

Frame handlers receive a nonnegative elapsed duration in **seconds**, matching tagged
PopTracker 0.36. The shared Lua session samples a monotonic time source. Existing timers
are advanced before the first live callback of an ordered Archipelago batch; one frame
after the batch projects its accumulated changes. Clear/local reset starts a new clock,
so disconnected idle time cannot expire a newly created connection-settle timer.
Startup/direct host calls without an elapsed argument deliver zero. Frame delivery remains
event-driven on mobile; this does not add a continuous desktop render loop.

The exact BG3 0.9.1 archive reproduced a missing-argument failure after valid nondefault
Act 3/containersanity slot data. The focused shared contract failed before correction;
virtual-clock tests additionally cover backlog suppression, the first live check after
settle, and reconnect after a long idle interval. Both platforms use the same session/host
implementation and common regression contract; device/simulator execution is recorded
separately from host execution.

## PopTracker 0.36 map geometry and hint boundaries

Maps and individual map locations support triangle/concave-kite shapes, north/south/east/west
orientation, and border strength. Shape and orientation inherit from the map unless overridden.
The border precedence is marker strength, marker thickness, map strength, map thickness;
negative values inherit, zero strength removes the border, and strength converts using the final
resolved shape. In particular, the upstream trapezoid coefficient is `(sqrt(37)+1)/6`, despite
its tagged prose saying strength and thickness are identical. Resolved widths retain fractions.

Locations using the new geometry fields (including inherited map settings) or new resolved shapes
use upstream outside-border polygon geometry.
Packs without them retain legacy trapezoid proportions. Waystone renders checks at 12 dp
(18 dp when selected) across map zoom levels and scales pack border widths within that size.
Overlapping checks on the displayed map share a circular marker with weighted arcs and a
location list. The groups split as zoom separates their positions. Map-only and hosted-item-only
markers keep their own entries. Halos remain translucent strokes, and tap targets are larger than
the marker. These are intentional presentation differences. Geometry has an independent 72-case
fixture generated by compiling the tagged upstream renderer functions.

Hints do not require `apmanual` or `aphintgame`; those flags still govern checks/scouts only.
Waystone accepts hints after slot authentication, whereas upstream's `Say` permits ROOM_INFO
before authentication. This stricter mobile boundary matches Waystone's native send lifecycle.
A Lua `true` means queued for the native sender, not synchronous delivery or a server-awarded hint.
Names and ID strings retain spaces, Unicode and control characters through hex-encoded queue
framing, with standard/Android modified UTF-8 normalized at the decoder; numeric Lua arguments are converted to strings. Other argument types return false.
Hints preserve order/multiplicity, are discarded on disconnect/workspace replacement, and are
never automatically replayed as durable progress. Native send failures are logged and dropped;
cancellation still propagates. Server hint costs, permissions and responses remain server-owned.

## Host source organization

PackSanity builds the trusted bootstrap from its ordered
[host fragments](https://github.com/Nattle/PackSanity/tree/v0.2.1/lua/poptracker_host).
The Kotlin loader and native runner use the same lexical chunk. Fix portable host behavior
and add the corresponding regression in PackSanity. Waystone owns app presentation,
networking, archive selection and the bounded refresh loop that combines mapped inventory,
parsed rules and Lua callbacks. Static packs can still use parsed rules without a Lua session.

## Intentional boundaries

Waystone is a remote Archipelago tracker, not a local game client. The following APIs are
present only as safe unavailable shims so packs containing optional emulator templates can load:

- `AutoTracker:ReadU8`, `ReadU16`, `ReadU24`, `ReadU32`, and `ReadVariable` return `0`.
- `AutoTracker:AddMemoryWatch` / `RemoveMemoryWatch` and
  `ScriptHost:AddMemoryWatch` / `RemoveMemoryWatch` return `false`.
- `AutoTracker:GetConnectionState` reports AP as ready while connected, but reports `0` for
  unsupported local-memory backends such as SNES and UAT.

Waystone never attaches to an emulator process or reads local game memory. Remote Archipelago
events are the production source of item, check, scout, storage, and bounce updates. Adding
emulator or Universal Autotracking support requires a separate, explicitly supported remote
connector; it must not silently weaken the package sandbox.

The sandbox also intentionally denies device-filesystem and native-module access: `io.open` can
read only registered in-memory pack files, and `dofile`, `loadfile`, `package.loadlib`, and
filesystem module search are unavailable.

## Deferred host features

These are known PopTracker-host behaviors that Waystone does not currently mirror:

- `Tracker:OpenLink` (safely returns `false`; Waystone does not launch external URLs).
- Pack-driven arbitrary layout geometry and mutation beyond `ActivateTab` hints and re-parsing
  `Tracker:AddLayouts` registrations into the mobile map and item views.
- Interactive callbacks for custom Lua items and manual location clicks.
- Variable-watch APIs (`ScriptHost:AddVariableWatch` / `RemoveVariableWatch`) and UAT.
- Desktop Lua binaries for platforms outside the published macOS arm64 and Linux x86_64 builds.

## Archipelago client contract

Waystone is a client only: it connects to an existing Archipelago server and never implements
server behavior. Its protocol layer can encode every documented client packet, while the Lua host
implements PopTracker's documented Archipelago interface: callbacks, `Get`, `SetNotify`,
`LocationChecks`, `LocationScouts`, `StatusUpdate`, player alias/game lookup, and item/location
name lookup. Raw Archipelago wire commands that are not part of PopTracker's Lua interface remain
native integration APIs, rather than unsupported Lua methods.

Location checks and scouts produced by a pack are sent only when its active manifest variant
advertises the corresponding PopTracker capability (`apmanual` or `aphintgame`). The client must
retain and replay accepted checks and scouts after reconnecting, as required by Archipelago's
client contract.

The JSON parser remains responsible for render models while Lua owns pack initialization, derived
state, access logic, and Archipelago callbacks on both mobile platforms. Small Celeste,
Subnautica, and TUNIC-style ZIP fixtures cover the runtime in CI without depending on downloaded
packs.
Earlier Lua 5.4.8 compatibility validation also booted Celeste, Tunic, Subnautica, FFTII,
Inscryption, Ori DE,
Outer Wilds, TTYD, Undertale, Hades, A Link to the Past, Paper Mario, Pokemon FireRed/LeafGreen,
Pokemon Red/Blue, Wind Waker's entrance variant, and La-Mulana 2's entrance variant.
The 0.36 update separately revalidated the original Wind Waker archive on Lua 5.4.9; see the parity audit for exact evidence and platform limits.

## Lua region accessibility refresh

Lua access helpers can read `AccessibilityLevel` from parsed regions as well as check
sections. A refresh starts host-owned parsed access at zero, resolves the parsed graph,
mirrors region and section states into the Lua objects, and repeats the rule snapshot
until the dependencies stabilize. Explicit access values owned by pack Lua remain owned
by the pack. Resetting host access before propagation prevents reciprocal door links
from sustaining access after an item is removed or a new topology is connected.

This is shared behavior. The original Portrait of Ruin 3.0 archive supplies the real
paired-door regression; a small original fixture covers a Lua cycle opening, item
removal, reopening, and reset. Device performance and arbitrary shuffled seeds require
separate validation.

`AutoTracker:GetConnectionState("AP")` observes the shared Archipelago connection
state using PopTracker's method-call syntax. The previously accepted dot-call form
also remains available. Unsupported memory backends return disconnected on mobile.
