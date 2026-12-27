package dev.nattle.waystone.feature.universaltracker.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerServerStateAccumulator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonPrimitive

class UniversalTrackerServerStateAccumulatorTest {
    @Test
    fun `retains complete received items and accumulates location progress`() {
        val accumulator = UniversalTrackerServerStateAccumulator(NoOpPopLogger)

        accumulator.apply(
            ArchipelagoEvent.Connected(
                playerNumber = 1,
                teamNumber = 0,
                seed = "seed",
                slotData = JsonPrimitive("slot-data"),
                missingLocationIds = setOf(10L, 11L),
                checkedLocationIds = setOf(9L),
            )
        )
        accumulator.apply(ArchipelagoEvent.ReceivedItemsSync(startIndex = 0, itemCount = 1))
        val state =
            accumulator.apply(
                ArchipelagoEvent.ItemReceived(
                    index = 0,
                    itemId = 100L,
                    itemName = "Hookshot",
                    player = 2,
                    locationId = 200L,
                    flags = 5,
                )
            )
        val updated = accumulator.apply(ArchipelagoEvent.LocationChecked(10L, "Check"))

        assertEquals(listOf(100L), state.receivedItems.map { it.itemId })
        assertEquals(200L, state.receivedItems.single().locationId)
        assertEquals(5, state.receivedItems.single().flags)
        assertEquals(setOf(9L, 10L), updated.checkedLocationIds)
        assertEquals(setOf(11L), updated.missingLocationIds)
        val complete = accumulator.apply(ArchipelagoEvent.LocationChecked(11L, "Last check"))
        assertEquals(emptySet(), complete.missingLocationIds)
        assertEquals(setOf(9L, 10L, 11L), complete.checkedLocationIds)
        assertEquals(null, accumulator.clear().missingLocationIds)
    }

    @Test
    fun `replaces the received item snapshot on full sync and retains storage`() {
        val accumulator = UniversalTrackerServerStateAccumulator(NoOpPopLogger)
        accumulator.apply(
            ArchipelagoEvent.ItemReceived(
                index = 0,
                itemId = 1L,
                itemName = "Old",
                player = 1,
            )
        )
        accumulator.apply(ArchipelagoEvent.Retrieved("map-key", JsonPrimitive("crypt")))
        accumulator.apply(ArchipelagoEvent.ReceivedItemsSync(startIndex = 0, itemCount = 1))
        val state =
            accumulator.apply(
                ArchipelagoEvent.ItemReceived(
                    index = 0,
                    itemId = 2L,
                    itemName = "New",
                    player = 1,
                )
            )

        assertEquals(listOf(2L), state.receivedItems.map { it.itemId })
        assertEquals("\"crypt\"", state.storedDataJsonByKey["map-key"])
    }
}
