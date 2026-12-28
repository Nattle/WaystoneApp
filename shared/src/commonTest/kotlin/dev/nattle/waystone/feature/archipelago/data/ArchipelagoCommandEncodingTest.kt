package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ArchipelagoCommandEncodingTest {
    private val adapter = ArchipelagoProtocolAdapter(NoOpPopLogger)

    @Test
    fun encodesSupportedCommands() {
        val scout =
            adapter.encodeCommand(ArchipelagoCommand.LocationScouts(setOf(1, 2), createAsHint = 2))
        val checks = adapter.encodeCommand(ArchipelagoCommand.LocationChecks(setOf(3, 4)))
        val status = adapter.encodeCommand(ArchipelagoCommand.StatusUpdate(30))
        val connectUpdate =
            adapter.encodeCommand(ArchipelagoCommand.ConnectUpdate(7, setOf("Tracker")))
        val createHints = adapter.encodeCommand(ArchipelagoCommand.CreateHints(setOf(6), 2, 30))
        val updateHint = adapter.encodeCommand(ArchipelagoCommand.UpdateHint(2, 6, 20))
        val bounce =
            adapter.encodeCommand(
                ArchipelagoCommand.Bounce(
                    slots = setOf(2),
                    tags = setOf("DeathLink"),
                    data = JsonObject(mapOf("cause" to JsonPrimitive("fall"))),
                )
            )
        val set =
            adapter.encodeCommand(
                ArchipelagoCommand.Set(
                    key = "slot:value",
                    default = JsonPrimitive(0),
                    wantReply = true,
                    operations =
                        listOf(
                            JsonObject(
                                mapOf(
                                    "operation" to JsonPrimitive("add"),
                                    "value" to JsonPrimitive(1),
                                )
                            )
                        ),
                )
            )
        val get = adapter.encodeCommand(ArchipelagoCommand.Get(setOf("slot:item")))
        val notify = adapter.encodeCommand(ArchipelagoCommand.SetNotify(setOf("slot:item")))
        val sync = adapter.encodeCommand(ArchipelagoCommand.Sync)
        val say = adapter.encodeCommand(ArchipelagoCommand.Say("!hint Laurels"))
        val dataPackage = adapter.encodeCommand(ArchipelagoCommand.GetDataPackage(setOf("TUNIC")))

        assertEquals("LocationScouts", scout.getValue("cmd").jsonPrimitive.content)
        assertEquals(2, scout.getValue("locations").jsonArray.size)
        assertEquals("2", scout.getValue("create_as_hint").jsonPrimitive.content)
        assertEquals("LocationChecks", checks.getValue("cmd").jsonPrimitive.content)
        assertEquals(2, checks.getValue("locations").jsonArray.size)
        assertEquals("StatusUpdate", status.getValue("cmd").jsonPrimitive.content)
        assertEquals("30", status.getValue("status").jsonPrimitive.content)
        assertEquals("ConnectUpdate", connectUpdate.getValue("cmd").jsonPrimitive.content)
        assertEquals("CreateHints", createHints.getValue("cmd").jsonPrimitive.content)
        assertEquals("UpdateHint", updateHint.getValue("cmd").jsonPrimitive.content)
        assertEquals("Bounce", bounce.getValue("cmd").jsonPrimitive.content)
        assertEquals(
            "fall",
            bounce.getValue("data").jsonObject.getValue("cause").jsonPrimitive.content,
        )
        assertEquals("Set", set.getValue("cmd").jsonPrimitive.content)
        assertEquals(
            "add",
            set.getValue("operations")
                .jsonArray
                .single()
                .jsonObject
                .getValue("operation")
                .jsonPrimitive
                .content,
        )
        assertEquals("Get", get.getValue("cmd").jsonPrimitive.content)
        assertEquals("SetNotify", notify.getValue("cmd").jsonPrimitive.content)
        assertEquals("Sync", sync.getValue("cmd").jsonPrimitive.content)
        assertEquals("Say", say.getValue("cmd").jsonPrimitive.content)
        assertEquals("!hint Laurels", say.getValue("text").jsonPrimitive.content)
        assertEquals("GetDataPackage", dataPackage.getValue("cmd").jsonPrimitive.content)
        assertEquals(
            "TUNIC",
            dataPackage.getValue("games").jsonArray.single().jsonPrimitive.content,
        )
    }

    @Test
    fun manualClientPreservesNamedGameInConnectPacket() {
        val packet =
            adapter.encodeConnectText(
                ArchipelagoConnectRequest(
                    serverUri = "localhost:38281",
                    slotName = "Player1",
                    password = "secret",
                    game = "Tunic",
                    manualClient = true,
                    tags = setOf("Tracker"),
                ),
                uuid = "waystone-localhost-player1",
            )

        val connect =
            kotlinx.serialization.json.Json.parseToJsonElement(packet).jsonArray.single().jsonObject
        assertEquals("Connect", connect.getValue("cmd").jsonPrimitive.content)
        assertEquals("Player1", connect.getValue("name").jsonPrimitive.content)
        assertEquals("Tunic", connect.getValue("game").jsonPrimitive.content)
        assertEquals("7", connect.getValue("items_handling").jsonPrimitive.content)
        assertEquals(
            "8",
            connect.getValue("version").jsonObject.getValue("build").jsonPrimitive.content,
        )
    }

    @Test
    fun matchedTrackerKeepsSlotDataAndUsesGlobalTrackerNegotiation() {
        val request =
            ArchipelagoConnectRequest("localhost", "Slot", null, "pseudoregalia", setOf("Tracker"))
                .resolveRoomGame(ArchipelagoRoomInfo(listOf("Pseudoregalia"), null, "0.7.0"))
        assertEquals("Pseudoregalia", request.game)
        val connect =
            kotlinx.serialization.json.Json.parseToJsonElement(
                    adapter.encodeConnectText(request, "uuid")
                )
                .jsonArray
                .single()
                .jsonObject
        assertEquals(JsonNull, connect["game"])
        assertEquals(JsonPrimitive("Tracker"), connect.getValue("tags").jsonArray.single())
        assertEquals(JsonPrimitive(true), connect["slot_data"])
        assertEquals(JsonPrimitive(7), connect["items_handling"])
        assertEquals(
            listOf("0", "6", "8"),
            listOf("major", "minor", "build").map {
                connect.getValue("version").jsonObject.getValue(it).jsonPrimitive.content
            },
        )
        assertEquals("Pseudoregalia", request.copy(manualClient = true).handshakeGame)
        assertEquals("Pseudoregalia", request.copy(tags = emptySet()).handshakeGame)
        val slot =
            adapter
                .decodeEvents(
                    """{"cmd":"Connected","slot":2,"slot_info":{"1":{"game":"Other"},"2":{"game":"Pseudoregalia"}},"slot_data":{"option":3}}"""
                )
                .single() as ArchipelagoEvent.Connected
        assertTrue(slot.matchesExpectedGame(request.game))
        assertTrue(!slot.matchesExpectedGame("Other"))
        assertTrue(!slot.copy(playerGamesById = emptyMap()).matchesExpectedGame(request.game))
        assertTrue(slot.matchesExpectedGame(null))
        assertEquals(JsonPrimitive(3), slot.slotData.jsonObject["option"])
    }

    @Test
    fun sendsNullGameFromGenericTrackerConnectPacket() {
        val packet =
            adapter.encodeConnectText(
                ArchipelagoConnectRequest(
                    serverUri = "localhost:38281",
                    slotName = "Player1",
                    password = null,
                    game = null,
                    tags = setOf("Tracker"),
                ),
                uuid = "waystone-localhost-player1",
            )

        val connect =
            kotlinx.serialization.json.Json.parseToJsonElement(packet).jsonArray.single().jsonObject
        assertTrue("game" in connect)
        assertEquals(JsonNull, connect["game"])
    }
}
