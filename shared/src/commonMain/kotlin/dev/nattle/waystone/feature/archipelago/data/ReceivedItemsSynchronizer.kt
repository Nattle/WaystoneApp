package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent

internal data class ReceivedItemsSyncResult(
    val events: List<ArchipelagoEvent>,
    val requiresSync: Boolean,
)

internal class ReceivedItemsSynchronizer {
    private var expectedIndex = 0
    private var awaitingFullSync = false

    fun filter(events: List<ArchipelagoEvent>): ReceivedItemsSyncResult {
        var requiresSync = false
        var droppedItems = 0
        val accepted = buildList {
            events.forEach { event ->
                when (event) {
                    is ArchipelagoEvent.ReceivedItemsSync -> {
                        droppedItems = 0
                        if (event.startIndex == 0) {
                            expectedIndex = 0
                            awaitingFullSync = false
                            add(event)
                        } else if (awaitingFullSync || event.startIndex != expectedIndex) {
                            awaitingFullSync = true
                            requiresSync = true
                            droppedItems = event.itemCount
                        } else {
                            add(event)
                        }
                    }
                    is ArchipelagoEvent.ItemReceived -> {
                        if (droppedItems > 0) {
                            droppedItems -= 1
                        } else if (!awaitingFullSync && event.index == expectedIndex) {
                            add(event)
                            expectedIndex += 1
                        }
                    }
                    else -> add(event)
                }
            }
        }
        return ReceivedItemsSyncResult(accepted, requiresSync)
    }
}
