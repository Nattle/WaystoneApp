# Archipelago Client Approach

Waystone uses Ktor Client WebSockets as the transport layer and keeps protocol behavior behind an app-owned adapter.

Selected approach:

- `ArchipelagoRepository` exposes connect, disconnect, command send, and typed event stream contracts.
- `ArchipelagoProtocolAdapter` decodes raw JSON packets and delegates outbound commands to the
  stateless `ArchipelagoCommandEncoder`, preserving the existing adapter API.
- `KtorArchipelagoClient` owns the production WebSocket lifecycle.
- `FakeArchipelagoRepository` provides deterministic connection, item, location, scout, storage, error, and disconnect events for state tests.

Connect advertises Archipelago 0.6.8. Normal server policy accepts clients meeting the global
and applicable slot minimum; exact-version server policy can reject a different server version.
Waystone does not copy a server's version into Connect to bypass that policy. Version refusals
have a separate localized diagnostic from slot-name and password failures.

Data-package requests explicitly name games. Bounce commands preserve the distinction between
omitted and explicitly empty target filters, and inbound Bounced events retain the full packet
for pack callbacks. Movement tracking examines the packet's data payload.

The [0.6.8 compatibility audit](archipelago-0.6.8-compatibility-audit.md) records the upstream
comparison, fixes, verification, and platform validation limits.
