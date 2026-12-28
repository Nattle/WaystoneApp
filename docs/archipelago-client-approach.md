# Archipelago Client Approach

Waystone uses Ktor Client WebSockets as the transport layer and keeps protocol behavior behind an app-owned adapter.

Selected approach:

- `ArchipelagoRepository` exposes connect, disconnect, command send, and typed event stream contracts.
- `ArchipelagoProtocolAdapter` decodes raw JSON packets and delegates outbound commands to the
  stateless `ArchipelagoCommandEncoder`, preserving the existing adapter API.
- `KtorArchipelagoClient` owns the production WebSocket lifecycle.
- `FakeArchipelagoRepository` provides deterministic connection, item, location, scout, storage, error, and disconnect events for state tests.

Waystone advertises 0.6.8 with the `Tracker` tag, requests slot data and uses item handling 7.
Ordinary PopTracker, Universal Tracker and text connections send a null game. For a matched
pack, keep the exact RoomInfo spelling locally and require the authenticated slot's
`Connected.slot_info` game to match before replaying progress or applying the frame.
A missing room match retains the expected name. A tracker abbreviation may resolve to a
unique subtitle by initials. Only requests without a game learn it freely from the slot.
Manual client variants (`apmanual`) require a named game and retain slot requirements.

[Universal Tracker](https://github.com/FarisTheAncient/Archipelago/blob/39138abdbe75d72b303613741da40872ecdbffdd/worlds/tracker/TrackerClient.py#L1848-L1871)
also connects with an empty game and reads the authenticated game from slot information.
Normal connections, reconnects and confirmed insecure connections share one encoder.
Offline and local approval sessions do not send Connect.

The server applies its global tracker minimum to generic trackers. Exact-version policy also
applies to trackers. Waystone never copies the server version into Connect or retries with
a different version. Select the refusal banner text to copy the server codes, client version
and reported RoomInfo version. A refusal does not disclose the slot minimum.

Data-package requests explicitly name games. Bounce commands preserve the distinction between
omitted and explicitly empty target filters, and inbound Bounced events retain the full packet
for pack callbacks. Movement tracking examines the packet's data payload.

The [0.6.8 compatibility audit](archipelago-0.6.8-compatibility-audit.md) records the upstream
comparison, fixes, verification, and platform validation limits.
