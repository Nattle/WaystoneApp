package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class ArchipelagoProtocolAdapterTest {
    @Test
    fun refusalKeepsOnlyCodesAndReportedServerVersion() {
        val adapter = ArchipelagoProtocolAdapter(NoOpPopLogger)
        val room =
            adapter.decodeRoomInfo(
                """{"cmd":"RoomInfo","version":{"major":0,"minor":6,"build":7},"generator_version":{"major":0,"minor":7,"build":1}}"""
            )
        val request =
            ArchipelagoConnectRequest(
                "localhost",
                "MySlot",
                "secret",
                null,
                setOf("Tracker"),
            )
        val refused =
            adapter
                .decodeEvents(
                    """{"cmd":"ConnectionRefused","errors":["InvalidPassword","IncompatibleVersion","secret","MySlot","password=secret"],"reasons":["CustomCode"],"password":"secret"}"""
                )
                .single() as ArchipelagoEvent.ConnectionRefused
        assertEquals(
            ArchipelagoEvent.ConnectionRefused(
                listOf("InvalidPassword", "IncompatibleVersion", "CustomCode"),
                "0.6.7",
            ),
            refused.forRoom(request, room),
        )
        assertEquals(
            null,
            adapter
                .decodeRoomInfo("""{"cmd":"RoomInfo","version":{"major":0,"minor":6}}""")
                ?.version,
        )
        assertEquals(null, refused.forRoom(request, null).serverVersion)
    }

    private val adapter = ArchipelagoProtocolAdapter(NoOpPopLogger)

    @Test
    fun decodesConnectionAndRefusalPackets() {
        val connected =
            adapter
                .decodeEvents(
                    """{"cmd":"Connected","slot":2,"team":1,"seed_name":"Seed","slot_data":{}}"""
                )
                .single()
        val refused =
            adapter
                .decodeEvents("""{"cmd":"ConnectionRefused","errors":["InvalidSlot"]}""")
                .single()
        val roomInfo =
            adapter.decodeEvents(
                """[{"cmd":"RoomInfo","version":{"major":0,"minor":6,"build":2}}]"""
            )

        assertEquals(2, assertIs<ArchipelagoEvent.Connected>(connected).playerNumber)
        assertEquals(null, connected.seedLocationIds)
        assertEquals(
            listOf("InvalidSlot"),
            assertIs<ArchipelagoEvent.ConnectionRefused>(refused).reasons,
        )
        assertTrue(roomInfo.isEmpty())
    }

    @Test
    fun distinguishesCompletedSlotFromOmittedLocationMembership() {
        val complete =
            adapter
                .decodeEvents(
                    """{"cmd":"Connected","slot":1,"team":0,"missing_locations":[],"checked_locations":[100],"slot_data":{}}"""
                )
                .filterIsInstance<ArchipelagoEvent.Connected>()
                .single()
        val omitted =
            adapter
                .decodeEvents("""{"cmd":"Connected","slot":1,"team":0,"slot_data":{}}""")
                .filterIsInstance<ArchipelagoEvent.Connected>()
                .single()

        assertEquals(emptySet(), complete.missingLocationIds)
        assertEquals(setOf(100L), complete.checkedLocationIds)
        assertEquals(setOf(100L), complete.seedLocationIds)
        assertEquals(null, omitted.missingLocationIds)
    }

    @Test
    fun decodesConnectedCheckedLocations() {
        val events =
            adapter.decodeEvents(
                """{"cmd":"Connected","slot":2,"team":1,"missing_locations":[102,103],"checked_locations":[100,101],"slot_data":{}}"""
            )

        val connected = events.filterIsInstance<ArchipelagoEvent.Connected>().single()
        assertEquals(2, connected.playerNumber)
        assertEquals(setOf(100L, 101L, 102L, 103L), connected.seedLocationIds)
        assertEquals(setOf(102L, 103L), connected.missingLocationIds)
        assertEquals(setOf(100L, 101L), connected.checkedLocationIds)
        assertTrue(events.any { it is ArchipelagoEvent.LocationChecked && it.locationId == 100L })
        assertTrue(events.any { it is ArchipelagoEvent.LocationChecked && it.locationId == 101L })
    }

    @Test
    fun ignoresItemsCheckedForLocationProgress() {
        val events =
            adapter.decodeEvents(
                """{"cmd":"Connected","slot":2,"team":1,"items_checked":[100,101],"slot_data":{}}"""
            )

        assertEquals(1, events.size)
        assertIs<ArchipelagoEvent.Connected>(events.single())
        assertTrue(events.none { it is ArchipelagoEvent.LocationChecked })
    }

    @Test
    fun preservesCompleteReceivedItemRecords() {
        val event =
            assertIs<ArchipelagoEvent.ItemReceived>(
                adapter
                    .decodeEvents(
                        """{"cmd":"ReceivedItems","index":4,"items":[{"item":123,"location":456,"player":2,"flags":5}]}"""
                    )
                    .last()
            )

        assertEquals(4, event.index)
        assertEquals(123L, event.itemId)
        assertEquals(456L, event.locationId)
        assertEquals(2, event.player)
        assertEquals(5, event.flags)
    }

    @Test
    fun decodesRoomInfoMetadata() {
        val roomInfo =
            adapter.decodeRoomInfo(
                """[{"cmd":"RoomInfo","games":["Outer Wilds","TUNIC"],"seed_name":"Seed"}]"""
            )

        assertEquals(listOf("Outer Wilds", "TUNIC"), roomInfo?.games)
        assertEquals("Seed", roomInfo?.seedName)
    }

    @Test
    fun decodesPrintPacketsAsTextMessages() {
        val events =
            adapter.decodeEvents(
                """
                [
                  {"cmd":"Print","text":"Connected as Player1"},
                  {"cmd":"PrintJSON","type":"CommandResult","data":[{"text":"Now tracking "},{"text":"TUNIC"}]}
                ]
                """
                    .trimIndent()
            )

        assertEquals("Connected as Player1", assertIs<ArchipelagoEvent.Message>(events[0]).text)
        assertEquals("Now tracking TUNIC", assertIs<ArchipelagoEvent.Message>(events[1]).text)
        assertEquals("CommandResult", assertIs<ArchipelagoEvent.Message>(events[1]).type)
    }

    @Test
    fun preservesAndResolvesTypedPrintJsonNames() {
        val message =
            assertIs<ArchipelagoEvent.Message>(
                adapter
                    .decodeEvents(
                        """{"cmd":"PrintJSON","type":"Hint","data":[{"text":"10","type":"item_id","player":1},{"text":" is in "},{"text":"2","type":"player_id"},{"text":"'s world"}]}"""
                    )
                    .single()
            )

        assertEquals(listOf("item_id", null, "player_id", null), message.parts.map { it.type })
        assertEquals(1, message.parts.first().player)
        assertEquals(
            "Hero's Laurels is in Joe's world",
            message
                .resolveNames(
                    itemNamesById = mapOf(10L to "Hero's Laurels"),
                    locationNamesById = emptyMap(),
                    playerNamesById = mapOf(2 to "Joe"),
                )
                .text,
        )
    }

    @Test
    fun resolvesRemoteLocationFromOwningPlayersGame() {
        val message =
            assertIs<ArchipelagoEvent.Message>(
                adapter
                    .decodeEvents(
                        """{"cmd":"PrintJSON","type":"Hint","data":[{"text":"10","type":"item_id","player":1},{"text":" is at "},{"text":"211877932","type":"location_id","player":2},{"text":" in "},{"text":"2","type":"player_id"},{"text":"'s World. (found)"}]}"""
                    )
                    .single()
            )

        assertEquals(
            setOf("TUNIC", "Outer Wilds"),
            message.requiredDataPackageGames(
                playerGamesById = mapOf(1 to "TUNIC", 2 to "Outer Wilds"),
                fallbackGame = "TUNIC",
            ),
        )
        assertEquals(
            "Pages 24-25 (Prayer) is at Tower of Quantum Knowledge in Joe's World. (found)",
            message
                .resolveNames(
                    itemNamesById = mapOf(10L to "Pages 24-25 (Prayer)"),
                    locationNamesById = mapOf(211877932L to "Wrong local location"),
                    itemNamesByGame = mapOf("TUNIC" to mapOf(10L to "Pages 24-25 (Prayer)")),
                    locationNamesByGame =
                        mapOf(
                            "TUNIC" to mapOf(211877932L to "Wrong local location"),
                            "Outer Wilds" to mapOf(211877932L to "Tower of Quantum Knowledge"),
                        ),
                    playerNamesById = mapOf(1 to "Natalie", 2 to "Joe"),
                    playerGamesById = mapOf(1 to "TUNIC", 2 to "Outer Wilds"),
                )
                .text,
        )
    }

    @Test
    fun decodesConnectedPlayerAliasesForMessageRendering() {
        val connected =
            assertIs<ArchipelagoEvent.Connected>(
                adapter
                    .decodeEvents(
                        """{"cmd":"Connected","slot":1,"team":0,"slot_data":{},"slot_info":{"1":{"name":"Lauren","game":"TUNIC","type":1},"2":{"name":"Joseph","game":"TUNIC","type":1}},"players":[{"team":0,"slot":1,"alias":"Lauren","name":"Lauren"},{"team":0,"slot":2,"alias":"Joe","name":"Joseph"}]}"""
                    )
                    .single()
            )

        assertEquals(mapOf(1 to "Lauren", 2 to "Joe"), connected.playerNamesById)
        assertEquals(mapOf(1 to "TUNIC", 2 to "TUNIC"), connected.playerGamesById)
    }

    @Test
    fun decodesItemLocationScoutAndStoragePackets() {
        val events =
            adapter.decodeEvents(
                """
                [
                  {"cmd":"ReceivedItems","index":4,"items":[{"item":10,"item_name":"Sword","player":1},{"item":11,"item_name":"Shield","player":1}]},
                  {"cmd":"RoomUpdate","checked_locations":[100,101]},
                  {"cmd":"LocationInfo","locations":[{"location":100,"location_name":"Chest","item":10,"item_name":"Sword","player":1}]},
                  {"cmd":"Retrieved","keys":{"slot:item":"value"}},
                  {"cmd":"SetReply","key":"slot:item","value":2,"original_value":1}
                ]
                """
                    .trimIndent()
            )

        assertTrue(
            events.any {
                it is ArchipelagoEvent.ItemReceived && it.itemName == "Sword" && it.index == 4
            }
        )
        assertTrue(
            events.any {
                it is ArchipelagoEvent.ItemReceived && it.itemName == "Shield" && it.index == 5
            }
        )
        assertTrue(events.any { it is ArchipelagoEvent.LocationChecked && it.locationId == 101L })
        assertTrue(
            events.any { it is ArchipelagoEvent.LocationScouted && it.locationName == "Chest" }
        )
        assertTrue(events.any { it is ArchipelagoEvent.Retrieved && it.key == "slot:item" })
        assertTrue(
            events.any {
                it is ArchipelagoEvent.SetReply &&
                    it.key == "slot:item" &&
                    it.oldValue?.jsonPrimitive?.content == "1"
            }
        )
    }

    @Test
    fun decodesMixedCaseServerCommands() {
        val events =
            adapter.decodeEvents(
                """
                [
                  {"cmd":"Connected","slot":1,"team":0,"slot_data":{}},
                  {"cmd":"Receiveditems","index":0,"items":[{"item":10,"item_name":"Sword","player":1}]}
                ]
                """
                    .trimIndent()
            )

        assertTrue(events.any { it is ArchipelagoEvent.Connected })
        assertTrue(events.any { it is ArchipelagoEvent.ItemReceived && it.itemName == "Sword" })
        assertTrue(events.none { it is ArchipelagoEvent.Error })
    }

    @Test
    fun decodesConnectedAndReceivedItemsFromSameServerFrame() {
        val events =
            adapter.decodeEvents(
                """
                [
                  {"cmd":"Connected","slot":1,"team":0,"seed_name":"Seed","slot_data":{}},
                  {"cmd":"Receiveditems","index":0,"items":[{"item":10,"item_name":"Sword","player":1}]}
                ]
                """
                    .trimIndent()
            )

        assertTrue(events.any { it is ArchipelagoEvent.Connected && it.seed == "Seed" })
        assertTrue(
            events.any {
                it is ArchipelagoEvent.ItemReceived && it.index == 0 && it.itemName == "Sword"
            }
        )
        assertTrue(events.none { it is ArchipelagoEvent.Error })
    }

    @Test
    fun decodesDataPackageNameMappings() {
        val event =
            adapter
                .decodeEvents(
                    """
                    {
                      "cmd": "DataPackage",
                      "data": {
                        "games": {
                          "TUNIC": {
                            "item_name_to_id": {"Hero's Laurels": 10},
                            "location_name_to_id": {"Secret Chest": 100}
                          }
                        }
                      }
                    }
                    """
                        .trimIndent()
                )
                .single()

        val dataPackage = assertIs<ArchipelagoEvent.DataPackage>(event)
        assertEquals("Hero's Laurels", dataPackage.itemNamesById.getValue(10))
        assertEquals("Secret Chest", dataPackage.locationNamesById.getValue(100))
        assertEquals("Hero's Laurels", dataPackage.itemNamesByGame.getValue("TUNIC").getValue(10))
        assertEquals(setOf("TUNIC"), dataPackage.games)
    }

    @Test
    fun preservesEmptyFullInventoryAndRoomMetadataPackets() {
        val events =
            adapter.decodeEvents(
                """
                [
                  {"cmd":"ReceivedItems","index":0,"items":[]},
                  {"cmd":"RoomUpdate","slot":1,"team":0,"seed_name":"New Seed","slot_data":{"mode":2},"players":[{"team":0,"slot":1,"alias":"New Name","name":"Old Name"}],"slot_info":{"1":{"name":"Old Name","game":"Satisfactory","type":1}}}
                ]
                """
                    .trimIndent()
            )

        assertEquals(ArchipelagoEvent.ReceivedItemsSync(0, 0), events.first())
        val roomUpdate = assertIs<ArchipelagoEvent.RoomUpdated>(events[1])
        assertEquals("New Name", roomUpdate.playerNamesById[1])
        assertEquals("Satisfactory", roomUpdate.playerGamesById[1])
        assertEquals(1, roomUpdate.playerNumber)
        assertEquals(0, roomUpdate.teamNumber)
        assertEquals("New Seed", roomUpdate.seed)
        assertEquals("2", roomUpdate.slotData?.jsonObject?.get("mode")?.jsonPrimitive?.content)
    }

    @Test
    fun keepsInvalidAndUnknownPacketsNonFatal() {
        val events =
            adapter.decodeEvents(
                """[{"cmd":"InvalidPacket","text":"Missing game"},{"cmd":"FuturePacket"}]"""
            )

        assertEquals("InvalidPacket", assertIs<ArchipelagoEvent.Message>(events[0]).type)
        assertIs<ArchipelagoEvent.DebugLog>(events[1])
    }

    @Test
    fun acceptsReducedDataPackagesAndPartialRoomUpdatesFrom068() {
        val events =
            adapter.decodeEvents(
                """[{"cmd":"DataPackage","data":{"games":{"Pseudoregalia":{"item_name_to_id":{"Dream Breaker":10},"location_name_to_id":{"Check":100},"checksum":"example"}}}},
            {"cmd":"RoomUpdate","hint_cost":20,"location_check_points":2,"hint_points":6}]"""
            )
        val dataPackage = assertIs<ArchipelagoEvent.DataPackage>(events.first())
        assertEquals("Dream Breaker", dataPackage.itemNamesByGame.getValue("Pseudoregalia")[10L])
        assertIs<ArchipelagoEvent.RoomUpdated>(events.last())
        val request =
            adapter.encodeCommand(ArchipelagoCommand.GetDataPackage(setOf("Pseudoregalia")))
        assertEquals(JsonArray(listOf(JsonPrimitive("Pseudoregalia"))), request["games"])
    }

    @Test
    fun preservesEmptyBounceTargetsAndIncomingRoutingMetadata() {
        val outgoing =
            adapter.encodeCommand(
                ArchipelagoCommand.Bounce(
                    tags = setOf("DeathLink"),
                    slots = emptySet(),
                    operator = "and",
                )
            )
        assertEquals(JsonArray(emptyList()), outgoing["slots"])
        assertEquals(null, outgoing["teams"])
        assertEquals(null, outgoing["games"])
        val packet =
            """{"cmd":"Bounced","teams":[0],"tags":["DeathLink"],"operator":"and","data":{"time":123,"cause":"test"}}"""
        val event = assertIs<ArchipelagoEvent.Bounced>(adapter.decodeEvents(packet).single())
        assertEquals(JsonArray(listOf(JsonPrimitive(0))), event.packet.jsonObject["teams"])
        assertEquals("and", event.packet.jsonObject.getValue("operator").jsonPrimitive.content)
        assertEquals(
            "test",
            event.packet.jsonObject
                .getValue("data")
                .jsonObject
                .getValue("cause")
                .jsonPrimitive
                .content,
        )
    }
}
