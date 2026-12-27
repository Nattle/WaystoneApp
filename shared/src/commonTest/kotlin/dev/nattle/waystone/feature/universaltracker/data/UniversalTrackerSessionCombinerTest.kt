package dev.nattle.waystone.feature.universaltracker.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.universaltracker.data.embeddedUniversalTrackerRuntimeFactory
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInitialization
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntime
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerResult
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerRuntimeFactory
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerSlot
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

class UniversalTrackerSessionCombinerTest {
    @Test
    fun `forwards complete received item records after session startup`() = runTest {
        val bridge = RecordingBridge()
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                embeddedUniversalTrackerRuntimeFactory(
                    NoOpPopLogger,
                    UniversalTrackerJsonRuntimeFactory { bridge },
                ),
            )

        assertIs<UniversalTrackerResult.Ready>(session.start(initialization()))
        assertIs<UniversalTrackerResult.Ready>(
            session.apply(
                ArchipelagoEvent.ItemReceived(
                    index = 4,
                    itemId = 1001,
                    itemName = "Key",
                    player = 2,
                    locationId = 2002,
                    flags = 5,
                )
            )
        )

        val item =
            Json.parseToJsonElement(bridge.lastState!!)
                .jsonObject["received_items"]!!
                .jsonArray
                .single()
                .jsonObject
        assertEquals("1001", item["item_id"].toString())
        assertEquals("2002", item["location_id"].toString())
        assertEquals("5", item["flags"].toString())
    }

    @Test
    fun `recomputes logic once for a protocol batch`() = runTest {
        val bridge = RecordingBridge()
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                embeddedUniversalTrackerRuntimeFactory(
                    NoOpPopLogger,
                    UniversalTrackerJsonRuntimeFactory { bridge },
                ),
            )
        session.start(initialization())
        val updatesAfterStart = bridge.updateCount

        session.apply(
            listOf(
                ArchipelagoEvent.ReceivedItemsSync(0, 2),
                ArchipelagoEvent.ItemReceived(0, 1001, "Key", 1, 2001, 1),
                ArchipelagoEvent.ItemReceived(1, 1001, "Key", 1, 2002, 1),
            )
        )

        assertEquals(updatesAfterStart + 1, bridge.updateCount)
    }

    @Test
    fun `forwards arbitrary position storage notifications without pack-specific routing`() =
        runTest {
            val bridge = RecordingBridge()
            val session =
                UniversalTrackerSessionCombiner(
                    NoOpPopLogger,
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
                )
            session.start(initialization())

            session.apply(
                ArchipelagoEvent.SetReply(
                    key = "custom-slot-position",
                    value = JsonPrimitive("12,34"),
                    oldValue = null,
                )
            )

            val storedData =
                Json.parseToJsonElement(bridge.lastState!!).jsonObject["stored_data"]!!.jsonObject
            assertEquals("\"12,34\"", storedData["custom-slot-position"].toString())
        }

    @Test
    fun `forwards merged RoomUpdate slot data to an active session`() = runTest {
        val bridge = RecordingBridge()
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                embeddedUniversalTrackerRuntimeFactory(
                    NoOpPopLogger,
                    UniversalTrackerJsonRuntimeFactory { bridge },
                ),
            )
        session.apply(
            ArchipelagoEvent.Connected(
                playerNumber = 1,
                teamNumber = 0,
                seed = "seed",
                slotData = Json.parseToJsonElement("""{"entrance_pairings":{"A":"B"},"keep":7}"""),
            )
        )
        session.start(initialization())
        val updatesAfterStart = bridge.updateCount

        session.apply(
            ArchipelagoEvent.RoomUpdated(
                slotData = Json.parseToJsonElement("""{"entrance_pairings":{"A":"C"}}""")
            )
        )

        assertEquals(updatesAfterStart + 1, bridge.updateCount)
        val slotData =
            Json.parseToJsonElement(bridge.lastState!!).jsonObject["slot_data"]!!.jsonObject
        assertEquals(JsonPrimitive(7), slotData["keep"])
        assertEquals(
            JsonPrimitive("C"),
            slotData["entrance_pairings"]!!.jsonObject["A"],
        )
    }

    @Test
    fun `reconnect closes the old runtime and keeps only the new server snapshot`() = runTest {
        val bridges = List(2) { RecordingBridge() }
        val runtimes = bridges.iterator()
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                embeddedUniversalTrackerRuntimeFactory(
                    NoOpPopLogger,
                    UniversalTrackerJsonRuntimeFactory { runtimes.next() },
                ),
            )
        val connected =
            ArchipelagoEvent.Connected(
                playerNumber = 1,
                teamNumber = 0,
                seed = "first",
                slotData = Json.parseToJsonElement("{}"),
                missingLocationIds = setOf(10L),
            )
        session.apply(connected)
        session.start(initialization())
        session.apply(ArchipelagoEvent.LocationChecked(10, "Old location"))
        val previousUpdates = bridges.first().updateCount

        session.apply(connected.copy(seed = "second", missingLocationIds = setOf(20L)))
        assertEquals(true, bridges.first().closed)
        assertEquals(previousUpdates, bridges.first().updateCount)
        assertEquals(false, session.isStarted)
        session.start(initialization())

        val replay = Json.parseToJsonElement(bridges.last().lastState!!).jsonObject
        assertEquals("[20]", replay["missing_locations"].toString())
        assertEquals("[]", replay["checked_locations"].toString())
        session.close()
    }

    @Test
    fun `converts runtime factory failures to diagnostics`() = runTest {
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory {
                    error("Python assets are unavailable")
                },
            )

        val result = assertIs<UniversalTrackerResult.Failed>(session.start(initialization()))

        assertEquals("Python assets are unavailable", result.diagnostic.message)
    }

    private fun initialization() =
        UniversalTrackerInitialization(
            trackerPackage =
                UniversalTrackerWorldPackage("ut", "/worlds/tracker.apworld", "tracker"),
            world =
                UniversalTrackerWorldPackage(
                    "death-door",
                    "/worlds/deaths_door.apworld",
                    "deaths_door",
                ),
            slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
        )

    private class RecordingBridge : UniversalTrackerJsonRuntime {
        var lastState: String? = null
        var updateCount: Int = 0
        var closed = false

        override fun loadTrackerPackage(requestJson: String) =
            """{"version":"${UniversalTrackerPackage.VERSION}"}"""

        override fun loadWorld(requestJson: String) = """{"games":["Death's Door"]}"""

        override fun initializeTracker(requestJson: String) = RESULT

        override fun updateState(stateJson: String): String {
            updateCount += 1
            lastState = stateJson
            return RESULT
        }

        override fun close() {
            closed = true
        }
    }

    private companion object {
        const val RESULT =
            """{"game":"Death's Door","slot":1,"slot_name":"Crow","locations":[],"inventory":[],"regions":[]}"""
    }
}
