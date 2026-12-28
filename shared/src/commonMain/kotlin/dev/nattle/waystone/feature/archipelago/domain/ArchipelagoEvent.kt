package dev.nattle.waystone.feature.archipelago.domain

import kotlinx.serialization.json.JsonElement

sealed interface ArchipelagoEvent {
    data object Connecting : ArchipelagoEvent

    data class DebugLog(val message: String) : ArchipelagoEvent

    data class Message(
        val text: String,
        val type: String? = null,
        val parts: List<ArchipelagoMessagePart> = emptyList(),
    ) : ArchipelagoEvent

    data class Connected(
        val playerNumber: Int,
        val teamNumber: Int?,
        val seed: String?,
        val slotData: JsonElement,
        val seedLocationIds: Set<Long>? = null,
        val missingLocationIds: Set<Long>? = null,
        val checkedLocationIds: Set<Long>? = null,
        val playerNamesById: Map<Int, String> = emptyMap(),
        val playerGamesById: Map<Int, String> = emptyMap(),
    ) : ArchipelagoEvent

    data class ConnectionRefused(val reasons: List<String>, val serverVersion: String? = null) :
        ArchipelagoEvent

    data object Disconnected : ArchipelagoEvent

    data class Error(
        val message: String,
        val retryable: Boolean,
        val gameMismatch: Boolean = false,
    ) : ArchipelagoEvent

    data class DataPackage(
        val itemNamesById: Map<Long, String>,
        val locationNamesById: Map<Long, String>,
        val itemNamesByGame: Map<String, Map<Long, String>> = emptyMap(),
        val locationNamesByGame: Map<String, Map<Long, String>> = emptyMap(),
        val games: Set<String> = emptySet(),
    ) : ArchipelagoEvent

    data class ReceivedItemsSync(val startIndex: Int, val itemCount: Int) : ArchipelagoEvent

    data class RoomUpdated(
        val playerNumber: Int? = null,
        val teamNumber: Int? = null,
        val seed: String? = null,
        val slotData: JsonElement? = null,
        val playerNamesById: Map<Int, String> = emptyMap(),
        val playerGamesById: Map<Int, String> = emptyMap(),
    ) : ArchipelagoEvent

    data class Clear(val slotData: JsonElement) : ArchipelagoEvent

    data class ItemReceived(
        val index: Int,
        val itemId: Long,
        val itemName: String,
        val player: Int,
        /** The location that sent this item, or -1 for server-created/non-location items. */
        val locationId: Long = -1,
        /** Archipelago item classification flags from the ReceivedItems network record. */
        val flags: Int = 0,
    ) : ArchipelagoEvent

    data class LocationChecked(val locationId: Long, val locationName: String) : ArchipelagoEvent

    data class LocationScouted(
        val locationId: Long,
        val locationName: String,
        val itemId: Long,
        val itemName: String,
        val player: Int,
    ) : ArchipelagoEvent

    data class Retrieved(val key: String, val value: JsonElement) : ArchipelagoEvent

    data class SetReply(val key: String, val value: JsonElement, val oldValue: JsonElement?) :
        ArchipelagoEvent

    data class Bounced(val packet: JsonElement) : ArchipelagoEvent
}

data class ArchipelagoMessagePart(
    val text: String,
    val type: String? = null,
    val player: Int? = null,
)
