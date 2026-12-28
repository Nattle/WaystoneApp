package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject

class KtorArchipelagoClientTest {
    @Test
    fun normalizesOfficialArchipelagoHostToSecureWebSocket() {
        assertEquals("wss://archipelago.gg:60636", "archipelago.gg:60636".toWebSocketUrl())
        assertEquals("wss://archipelago.gg:60636", "ws://archipelago.gg:60636".toWebSocketUrl())
        assertEquals("wss://archipelago.gg:60636", "http://archipelago.gg:60636".toWebSocketUrl())
    }

    @Test
    fun preservesLocalAndExplicitSecureUrls() {
        assertEquals("ws://localhost:38281", "localhost:38281".toWebSocketUrl())
        assertEquals("ws://192.168.1.20:38281", "ws://192.168.1.20:38281".toWebSocketUrl())
        assertEquals("wss://example.com:38281", "wss://example.com:38281".toWebSocketUrl())
    }

    @Test
    fun connectedEventUsesRoomSeedWhenPacketOmitsIt() {
        val connected = ArchipelagoEvent.Connected(2, 1, null, JsonObject(emptyMap()))

        assertEquals(
            "Seed-123",
            (connected.withSeedFallback("Seed-123") as ArchipelagoEvent.Connected).seed,
        )
    }

    @Test
    fun usesCanonicalRoomGameWhenItDiffersOnlyByCase() {
        val matched =
            ArchipelagoConnectRequest(
                    serverUri = "archipelago.gg:38281",
                    slotName = "Nattle",
                    password = null,
                    game = "Tunic",
                    tags = setOf("Tracker"),
                )
                .resolveRoomGame(ArchipelagoRoomInfo(games = listOf("TUNIC"), seedName = null))

        assertEquals("TUNIC", matched.game)
    }

    @Test
    fun omitsUnmatchedPackAliasFromConnectRequest() {
        val matched =
            ArchipelagoConnectRequest(
                    serverUri = "archipelago.gg:38281",
                    slotName = "nickham13",
                    password = null,
                    game = "TTYD",
                    tags = setOf("Tracker"),
                )
                .resolveRoomGame(
                    ArchipelagoRoomInfo(
                        games = listOf("Paper Mario: The Thousand-Year Door"),
                        seedName = null,
                    )
                )

        assertNull(matched.handshakeGame)
        assertEquals("Paper Mario: The Thousand-Year Door", matched.game)
    }

    @Test
    fun missingRoomMatchNeverDisablesSlotValidationOrDowngradesManualClients() {
        val tracker =
            ArchipelagoConnectRequest("localhost", "slot", null, "Pseudoregalia", setOf("Tracker"))
        val other =
            ArchipelagoEvent.Connected(
                1,
                0,
                null,
                JsonObject(emptyMap()),
                playerGamesById = mapOf(1 to "Other"),
            )
        for (room in
            listOf(
                null,
                ArchipelagoRoomInfo(emptyList(), null),
                ArchipelagoRoomInfo(listOf("Other"), null),
            )) {
            val expected = tracker.resolveRoomGame(room)
            assertNull(expected.handshakeGame)
            assertFalse(other.matchesExpectedGame(expected.game))
            val manual = tracker.copy(manualClient = true).resolveRoomGame(room)
            assertEquals("Pseudoregalia", manual.handshakeGame)
            assertFalse(other.matchesExpectedGame(manual.game))
            assertTrue(
                other.matchesExpectedGame(tracker.copy(game = null).resolveRoomGame(room).game)
            )
        }
    }

    @Test
    fun manualClientCannotFallBackToGenericModeWithoutAGame() {
        val generic = ArchipelagoConnectRequest("localhost", "slot", null, null, setOf("Tracker"))
        assertTrue(generic.hasRequiredGame())
        assertFalse(generic.copy(manualClient = true).hasRequiredGame())
        assertFalse(generic.copy(manualClient = true, game = " ").hasRequiredGame())
    }

    @Test
    fun ambiguousInitialsDoNotSelectAnotherGame() {
        val tracker = ArchipelagoConnectRequest("localhost", "slot", null, "ABC", setOf("Tracker"))
        val room = ArchipelagoRoomInfo(listOf("One: A Big Castle", "Two: A Big City"), null)
        assertEquals("ABC", tracker.resolveRoomGame(room).game)
        assertEquals(
            "ABC",
            tracker
                .copy(manualClient = true)
                .resolveRoomGame(room.copy(games = room.games.take(1)))
                .game,
        )
    }

    @Test
    fun usesAuthenticatedSlotGameAfterGenericTrackerConnect() {
        val connected =
            ArchipelagoEvent.Connected(
                playerNumber = 4,
                teamNumber = 0,
                seed = "TTYD seed",
                slotData = JsonObject(emptyMap()),
                playerGamesById = mapOf(4 to "Paper Mario: The Thousand-Year Door"),
            )

        assertEquals("Paper Mario: The Thousand-Year Door", connected.localGameName())
    }

    @Test
    fun resynchronizesReceivedItemsAfterAnIndexGap() {
        val synchronizer = ReceivedItemsSynchronizer()
        val initial =
            synchronizer.filter(
                listOf(
                    ArchipelagoEvent.ReceivedItemsSync(0, 2),
                    ArchipelagoEvent.ItemReceived(0, 10, "A", 1),
                    ArchipelagoEvent.ItemReceived(1, 11, "B", 1),
                )
            )
        val gap =
            synchronizer.filter(
                listOf(
                    ArchipelagoEvent.ReceivedItemsSync(4, 1),
                    ArchipelagoEvent.ItemReceived(4, 14, "E", 1),
                )
            )
        val replacement =
            synchronizer.filter(
                listOf(
                    ArchipelagoEvent.ReceivedItemsSync(0, 1),
                    ArchipelagoEvent.ItemReceived(0, 20, "Replacement", 1),
                )
            )

        assertFalse(initial.requiresSync)
        assertTrue(gap.requiresSync)
        assertTrue(gap.events.isEmpty())
        assertFalse(replacement.requiresSync)
        assertEquals(
            listOf(0),
            replacement.events.filterIsInstance<ArchipelagoEvent.ItemReceived>().map { it.index },
        )
    }
}
