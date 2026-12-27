package dev.nattle.waystone.feature.universaltracker.domain

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerReceivedItem
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerServerState
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Reduces Archipelago protocol events into the complete snapshot consumed by a UT runtime.
 *
 * This is intentionally separate from tracker UI state: Universal Tracker needs original numeric
 * item records, while the PopTracker path primarily needs resolved item codes and display names.
 */
class UniversalTrackerServerStateAccumulator(private val logger: PopLogger) {
    private var receivedItemsByIndex: Map<Int, UniversalTrackerReceivedItem> = emptyMap()
    private var checkedLocationIds: Set<Long> = emptySet()
    private var missingLocationIds: Set<Long>? = null
    private var storedDataJsonByKey: Map<String, String> = emptyMap()
    private var slotData: JsonElement? = null

    fun apply(event: ArchipelagoEvent): UniversalTrackerServerState {
        when (event) {
            is ArchipelagoEvent.Connected -> {
                logger.info("Initializing UT server snapshot from Connected packet")
                receivedItemsByIndex = emptyMap()
                checkedLocationIds = event.checkedLocationIds.orEmpty()
                missingLocationIds = event.missingLocationIds
                storedDataJsonByKey = emptyMap()
                slotData = event.slotData
            }
            is ArchipelagoEvent.RoomUpdated -> {
                event.slotData?.let { update ->
                    val previous = slotData as? JsonObject
                    val changes = update as? JsonObject
                    slotData =
                        if (previous != null && changes != null) JsonObject(previous + changes)
                        else update
                }
            }
            is ArchipelagoEvent.ReceivedItemsSync ->
                if (event.startIndex == 0) {
                    logger.info("Replacing UT received-item snapshot from server sync")
                    receivedItemsByIndex = emptyMap()
                }
            is ArchipelagoEvent.ItemReceived -> {
                receivedItemsByIndex =
                    receivedItemsByIndex +
                        (event.index to
                            UniversalTrackerReceivedItem(
                                index = event.index,
                                itemId = event.itemId,
                                locationId = event.locationId,
                                player = event.player,
                                flags = event.flags,
                            ))
            }
            is ArchipelagoEvent.LocationChecked -> {
                checkedLocationIds = checkedLocationIds + event.locationId
                missingLocationIds = missingLocationIds?.minus(event.locationId)
            }
            is ArchipelagoEvent.Retrieved -> store(event.key, event.value)
            is ArchipelagoEvent.SetReply -> store(event.key, event.value)
            else -> Unit
        }
        return snapshot()
    }

    fun apply(events: Iterable<ArchipelagoEvent>): UniversalTrackerServerState {
        events.forEach(::apply)
        return snapshot()
    }

    fun snapshot(): UniversalTrackerServerState =
        UniversalTrackerServerState(
            receivedItems =
                receivedItemsByIndex.values.sortedBy(UniversalTrackerReceivedItem::index),
            checkedLocationIds = checkedLocationIds,
            missingLocationIds = missingLocationIds,
            storedDataJsonByKey = storedDataJsonByKey,
            slotDataJson = slotData?.let { PopJson.encodeToString(JsonElement.serializer(), it) },
        )

    fun clear(): UniversalTrackerServerState {
        logger.info("Clearing UT server snapshot")
        receivedItemsByIndex = emptyMap()
        checkedLocationIds = emptySet()
        missingLocationIds = null
        storedDataJsonByKey = emptyMap()
        slotData = null
        return snapshot()
    }

    private fun store(key: String, value: JsonElement) {
        storedDataJsonByKey =
            storedDataJsonByKey + (key to PopJson.encodeToString(JsonElement.serializer(), value))
    }
}
