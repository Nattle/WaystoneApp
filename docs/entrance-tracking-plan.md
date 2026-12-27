# Entrance tracking plan

Archipelago's generic entrance randomizer is a world-generation API, not a network packet. A
game may put its completed pairings in `Connected.slot_data`, store discovered exits through
Archipelago data storage, or expose neither. PopTracker packs also use different item, location,
and Lua conventions for entrance tables. Waystone must therefore normalize package-supplied data
and never infer a seed layout from an unrelated random seed.

The product scope is a connected Archipelago slot. Waystone reads the exit catalog supplied by an
APWorld or the existing presentation in a PopTracker pack, plus facts delivered by the server or
derived by that package's tracker rules. It
does not import a local game's tracker file, generate entrance choices, or infer a destination from
a completed location check. Archipelago has no standard entrance pairing or discovery packet;
the package must declare where those values appear in slot data or data storage. A checked
location ID alone cannot identify a destination.

## Shared contract

Represent each directed entrance with a stable package-owned ID, display name, source region,
optional paired entrance and destination region, direction (one-way or coupled), and three
independent facts:

- **Placement:** unlinked, linked but hidden, or known from server data.
- **Discovery:** unseen, seen, or confirmed. Seed data must not automatically reveal spoilers.
- **Access:** reachable, blocked, or unknown. Access is a result from the APWorld's rules or the
  PopTracker pack's rules, never guessed from item names or a displayed region alone.

The shared display model now keeps eligibility, pairing visibility, discovery, access, and
direction separate. Client work should preserve the server snapshot and let existing pack/world
logic produce these facts. Waystone must not add a local entrance-data parser or randomization
setting to fill a missing server or package contract.

## Inputs

1. **APWorld:** keep the existing fake reconstruction path for rules. Display pairings only from
   the connected slot's declared slot-data mapping; a reconstructed world pairing may confirm an
   access rule but may not create or override a displayed link. Existing world/UT hooks may supply
   exit identities, display labels, and discovery storage keys.
   The local unreleased Death's Door 0.3.0 archive is the first entrance fixture. The first slice
   reads a string-to-string slot-data pairing object and the world's declared found-entrance
   storage key. It reports unknown access unless the reconstructed world pairing agrees with the
   server and exactly one graph edge matches. A world that does not expose enough tracker data
   cannot be shown as a complete entrance map by the client alone.
2. **PopTracker:** preserve each pack's entrance layouts, hosted items, and Lua logic. Packs use
   their own maps and item views; Waystone does not synthesize a generic entrance table from
   filenames, layout labels, arbitrary Lua tables, or a Waystone-specific configuration file.
3. **Archipelago:** use the existing `Connected`, `RoomUpdate`, `Retrieved`, and `SetReply` events
   for authoritative slot data and storage updates. APWorld found-entrance keys already subscribe
   through the Universal Tracker session. PopTracker packs can request `Get` and `SetNotify`
   through their existing Lua host. A checked entrance location changes completion status only; a
   destination appears only when server data interpreted by the existing package logic provides
   it. A room without a pairing source shows unknown destinations; ordinary items and checks
   remain available.

## UI

Show **Entrances** in the connected navigation only when the package supplies entrance IDs.
Use a searchable list grouped by source area; each row has the exit name, discovery status,
destination or a specific unknown/hidden status, and separate reachable/blocked/unknown access
status.
The current panel shows one row per declared directed exit, groups by source area, supports search,
reachable/undiscovered filters, and an explicit seed-reveal switch. It distinguishes no pairing
report, an explicitly unlinked exit, a hidden pairing, and a known destination in its view model;
no current source reports explicitly unlinked exits yet. It shows access, discovery, and declared
one-way/coupled direction separately. Map/check navigation still requires stable IDs from the
package.
The connected run opens on the map when one exists; the Entrances tab is available on demand and
does not replace map-marker check details. A missing companion map pack is explained inline in
the scrollable Checks and Entrances panels rather than overlaid on the run screen.
The inspected TUNIC APWorld supplies portal identities and map/check metadata, but no generic
portal coordinates. Waystone therefore opens the link list from navigation; it does not place
speculative exit markers over the map.
The Checks panel retains reconstructed checks that have no map placement under their region, and
counts one logical check once even when its marker appears on multiple maps or the user chooses
to show every placement. History follows the same rule.

## Delivery and validation

1. Validate the existing APWorld client path against real randomized slots, including `Get` and
   `SetNotify` discovery updates, disconnect, and reconnect. The SHA-verified Death's Door 0.2.1 release
   reconstructs 267 locations and 173 regions, but has no entrance randomization. The local
   unreleased 0.3.0 archive reconstructs 267 locations and 305 regions; a synthetic one-link
   slot-data fixture replayed that link and its discovery storage update. Validate a full real
   randomized seed and the native bridge before claiming complete 0.3.0 compatibility.
2. Validate PopTracker packs with entrance randomization through their own Lua UI and server
   callbacks, including a real entrance-heavy pack such as La-Mulana 2 or Wind Waker.
   Focused local tests boot the unmodified La-Mulana 2 1.5.2 `0er` and Wind Waker 1.3.0 entrance
   variants. Wind Waker's map shows all 44 Lua-created hosted entrance items; replaying its
   Archipelago clear and visited-stage callbacks updates a discovered destination in the map
   popup. A live randomized server session remains for tester validation.
3. Add graph-to-map and graph-to-check navigation when existing package data supplies stable IDs. Verify
   Android/iOS presentation and session restore with a connected randomized seed.
4. Run `spotlessApply`, the top-level tests, and focused real-archive validation before commit.

The generic ER algorithm's grouping and placement constraints stay in Archipelago. Waystone
tracks the finished seed and player discoveries; it does not generate or mutate a world.

## Local archive survey (2026-09-26)

The [Archipelago entrance-randomizer implementation category](https://archipelago.miraheze.org/wiki/Category:Implementations_with_Entrance_Randomizer)
lists 40 games. Its membership identifies games to inspect, not a shared network schema. The
local archives show these materially different tracker contracts:

| Archive | Pairing source | Discovery or completion source | Shape to normalize |
| --- | --- | --- | --- |
| `tunic.apworld` | `slot_data["Entrance Rando"]` | Per-portal `Slot:{player}:...` storage booleans | Opaque portal IDs; pairing table and separate keys |
| `deaths_door.apworld` (local 0.3.0) | `slot_data["entrance_pairings"]` | One found-entrances storage list | Region-name string map and list |
| `ww-poptracker-1.3.0.zip` | `slot_data["entrances"]` | Visited-stage storage set; the pack reverses the mapping and resolves stage to exit | Pairing direction differs from discovery identity |
| `LaMulana2AP-PopTracker.v1.5.2.zip` | `slot_data.entrance_pairs` list; pack also supports manual pairing | Pack-owned Lua item states | Tuple/list pairing shape and seed-dependent vanilla categories |
| `alttp-ap-tracker-v0.5.2-beta.zip` | Pack-owned Lua entrance tables and local notes | Pack-owned item states | No general server pairing feed established by the inspected scripts |

These packs demonstrate why reading arbitrary Lua tables or layout names is unsafe as a generic
contract. Their own presentation remains available. The shared panel uses APWorld tracker data;
PopTracker links stay in the pack's existing maps and items.

TUNIC's found-portal storage keys are registered only under a deferred reconstruction. Waystone
now probes that mode only when the immediate graph has no entrance contract, and selects it only
when declared storage keys uniquely match a server pairing object. Death's Door keeps its
immediate pairing replay. The local TUNIC APWorld produced the expected coupled and decoupled
portal rows, per-portal discovery updates, and 17 external PopTracker maps; a live randomized
server session remains the final integration check. This setting affects tracker reconstruction,
not game generation by Waystone.

## Remaining normalized data model

One directed exit has a stable package-owned `id`, label, source region, optional map/check IDs,
and optional one-way/coupled relationship. The active seed has independent facts:

- **Eligibility:** active, inactive, or unknown for the connected settings. Only an active exit
  appears as a valid exit; missing option data is not proof of inactivity.
- **Pairing:** no server report, explicitly unlinked, or paired to a target exit ID. A destination
  may be hidden by discovery policy. A missing key is not automatically an unlinked exit.
- **Discovery/completion:** unknown, not yet completed, or observed from server checks, storage,
  or a pack/world callback. This never fabricates a target.
- **Access:** reachable, blocked, or unknown from pack/APWorld logic. This is independent of
  discovery and pairing.
- **Source:** slot-data field, data-storage field, checked location, or pack/world callback for
  each fact. The source has a declared value shape and seed/slot scope.

The existing pack/world runtime can produce exit IDs and optional eligibility, access, discovery,
pairing, and direction facts. The client should retain their provenance and seed/slot scope as it
routes server events. A package that supplies no such contract remains usable through its own
tracker UI and normal checks; Waystone must not search arbitrary slot-data objects for likely
pairings.

The current APWorld adapter handles a declared top-level string pairing map. APWorld discovery
supports both list-valued storage and per-exit booleans declared by the world. PopTracker packs
interpret their own slot data and Lua codes. Other shapes require an existing package/world
tracker contract; the UI does not assume them.

The client now retains the `Connected.slot_data` snapshot across partial `RoomUpdate.slot_data`
events. Pack Lua and the Universal Tracker bridge receive the merged server snapshot, so an
APWorld's displayed links refresh when the server updates pairings. This work adds no
entrance parser or local randomization setting. Further client work should consume only server
events and existing pack/world logic; a new locally inferred pairing shape is outside this scope.

## UI after normalization

The shared panel should group active exits by source region and show distinct labels for no
server report, explicitly unlinked, hidden pairing, and known destination. It should show
discovery and access separately, identify one-way links when declared, support search and filters,
and link to a corresponding map/check only when the package gives a stable target. It must never
derive a destination from a checked-location event alone.
