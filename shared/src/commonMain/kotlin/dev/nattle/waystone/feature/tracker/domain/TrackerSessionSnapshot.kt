package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.matchArchipelagoItemCodes
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlinx.serialization.Serializable

@Serializable
data class TrackerSessionSnapshot(
    val receivedItemCodes: Set<String> = emptySet(),
    val receivedItemCounts: Map<String, Int> = emptyMap(),
    val receivedItemIndexes: Set<Int> = emptySet(),
    val serverItemNamesById: Map<Long, String> = emptyMap(),
    val serverLocationNamesById: Map<Long, String> = emptyMap(),
    val checkedLocationKeys: Set<String> = emptySet(),
    val pendingLocationKeys: Set<String> = emptySet(),
    val selectedMapName: String? = null,
    val selectedMarkerId: String? = null,
)

fun TrackerSessionSnapshot.applyArchipelagoEvent(
    event: ArchipelagoEvent,
    loadedPackage: LoadedTrackerPackage?,
): TrackerSessionSnapshot =
    when (event) {
        is ArchipelagoEvent.DataPackage -> {
            val locationNames = serverLocationNamesById + event.locationNamesById
            copy(
                serverItemNamesById = serverItemNamesById + event.itemNamesById,
                serverLocationNamesById = locationNames,
                checkedLocationKeys = checkedLocationKeys.withServerNames(locationNames),
                pendingLocationKeys = pendingLocationKeys.withServerNames(locationNames),
            )
        }
        is ArchipelagoEvent.ItemReceived -> {
            val snapshot =
                if (event.index == 0 && receivedItemIndexes.isNotEmpty()) {
                    copy(
                        receivedItemCodes = emptySet(),
                        receivedItemCounts = emptyMap(),
                        receivedItemIndexes = emptySet(),
                    )
                } else {
                    this
                }
            if (event.index in snapshot.receivedItemIndexes) {
                snapshot
            } else {
                val itemName = snapshot.serverItemNamesById[event.itemId] ?: event.itemName
                val itemCodes = loadedPackage.matchArchipelagoItemCodes(event.itemId, itemName)
                snapshot.copy(
                    receivedItemCodes = snapshot.receivedItemCodes + itemCodes,
                    receivedItemCounts = snapshot.receivedItemCounts.incrementAll(itemCodes),
                    receivedItemIndexes = snapshot.receivedItemIndexes + event.index,
                )
            }
        }
        is ArchipelagoEvent.ReceivedItemsSync ->
            if (event.startIndex == 0) {
                copy(
                    receivedItemCodes = emptySet(),
                    receivedItemCounts = emptyMap(),
                    receivedItemIndexes = emptySet(),
                )
            } else {
                this
            }
        is ArchipelagoEvent.LocationChecked -> {
            val locationName = serverLocationNamesById[event.locationId] ?: event.locationName
            copy(
                checkedLocationKeys =
                    checkedLocationKeys +
                        locationKeys(event.locationId, event.locationName, locationName)
            )
        }
        is ArchipelagoEvent.LocationScouted -> {
            val locationName = serverLocationNamesById[event.locationId] ?: event.locationName
            copy(
                pendingLocationKeys =
                    pendingLocationKeys +
                        locationKeys(event.locationId, event.locationName, locationName)
            )
        }
        else -> this
    }

private fun Set<String>.withServerNames(locationNamesById: Map<Long, String>): Set<String> =
    this + mapNotNull { key -> key.toLongOrNull()?.let(locationNamesById::get) }

private fun Map<String, Int>.incrementAll(codes: Set<String>): Map<String, Int> =
    codes.fold(this) { counts, code -> counts + (code to ((counts[code] ?: 0) + 1)) }

private fun locationKeys(locationId: Long, rawName: String, resolvedName: String): Set<String> =
    setOf(locationId.toString(), rawName, resolvedName).filterTo(mutableSetOf()) { it.isNotBlank() }

data class TrackerSessionIdentity(
    val serverUri: String,
    val game: String,
    val seed: String,
    val teamNumber: Int?,
    val playerNumber: Int,
    val savedSessionId: String? = null,
) {
    fun storageKey(): String =
        listOf(
                STORAGE_KEY_VERSION,
                savedSessionId?.let { "slot:${it.trim()}" }
                    ?: serverUri.trim().trimEnd('/').lowercase(),
                game.trim().lowercase(),
                seed.trim(),
                teamNumber?.toString().orEmpty(),
                playerNumber.toString(),
            )
            .joinToString(KEY_SEPARATOR)

    private companion object {
        const val STORAGE_KEY_VERSION = "v1"
        const val KEY_SEPARATOR = "\u001f"
    }
}
