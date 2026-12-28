package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoMessagePart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

private val refusalCode = Regex("[A-Za-z][A-Za-z0-9_]{0,63}")

class ArchipelagoProtocolAdapter(private val logger: PopLogger = createPlatformLogger()) {
    fun decodeEvents(packetText: String): List<ArchipelagoEvent> =
        decodeEvents(PopJson.parseToJsonElement(packetText))

    fun decodeEvents(element: JsonElement): List<ArchipelagoEvent> =
        when (element) {
            is JsonArray ->
                element.flatMapIndexed { index, packet ->
                    runCatching { decodeEvents(packet) }
                        .getOrElse { error ->
                            listOf(
                                ArchipelagoEvent.Error(
                                    "Could not decode Archipelago packet ${index + 1}: ${error.message ?: error::class.simpleName ?: "unknown error"}",
                                    retryable = false,
                                )
                            )
                        }
                }
            is JsonObject -> decodePacketEvents(element)
            else ->
                listOf(
                    ArchipelagoEvent.Error(
                        "Unsupported Archipelago packet shape",
                        retryable = false,
                    )
                )
        }

    fun decodeRoomInfo(packetText: String): ArchipelagoRoomInfo? =
        decodeRoomInfo(PopJson.parseToJsonElement(packetText))

    private fun decodeRoomInfo(element: JsonElement): ArchipelagoRoomInfo? =
        when (element) {
            is JsonArray -> element.firstNotNullOfOrNull(::decodeRoomInfo)
            is JsonObject ->
                element
                    .takeIf { it.string("cmd") == "RoomInfo" }
                    ?.let { packet ->
                        ArchipelagoRoomInfo(
                            games = packet.stringList("games"),
                            seedName = packet.string("seed_name"),
                            version = packet["version"]?.jsonObjectOrNull()?.versionString(),
                        )
                    }
            else -> null
        }

    fun encodeCommand(command: ArchipelagoCommand): JsonObject =
        ArchipelagoCommandEncoder.encodeCommand(command)

    fun encodeCommandText(command: ArchipelagoCommand): String =
        ArchipelagoCommandEncoder.encodeCommandText(command)

    fun encodeConnectText(request: ArchipelagoConnectRequest, uuid: String): String =
        ArchipelagoCommandEncoder.encodeConnectText(request, uuid)

    private fun decodePacketEvents(packet: JsonObject): List<ArchipelagoEvent> {
        val cmd = packet.string("cmd")
        return when (cmd?.lowercase()) {
            "roominfo" -> emptyList()
            "connected" ->
                listOf(
                    ArchipelagoEvent.Connected(
                        playerNumber = packet.int("slot") ?: packet.int("player") ?: 0,
                        teamNumber = packet.int("team"),
                        seed = packet.string("seed_name") ?: packet.string("seed"),
                        slotData = packet["slot_data"] ?: JsonObject(emptyMap()),
                        seedLocationIds = packet.seedLocationIds(),
                        missingLocationIds = packet.locationIds("missing_locations"),
                        checkedLocationIds = packet.locationIds("checked_locations"),
                        playerNamesById = packet.playerNamesById(),
                        playerGamesById = packet.playerGamesById(),
                    )
                ) + packet.checkedLocationEvents()
            "connectionrefused" ->
                listOf(
                    ArchipelagoEvent.ConnectionRefused(
                        (packet.stringList("errors") + packet.stringList("reasons")).filter(
                            refusalCode::matches
                        )
                    )
                )
            "roomupdate" ->
                listOf(
                    ArchipelagoEvent.RoomUpdated(
                        playerNumber = packet.int("slot") ?: packet.int("player"),
                        teamNumber = packet.int("team"),
                        seed = packet.string("seed_name") ?: packet.string("seed"),
                        slotData = packet["slot_data"],
                        playerNamesById = packet.playerNamesById(),
                        playerGamesById = packet.playerGamesById(),
                    )
                ) + packet.checkedLocationEvents()
            "receiveditems" -> {
                val startIndex = packet.int("index") ?: 0
                val items = packet["items"]?.jsonArrayOrNull().orEmpty()
                listOf(ArchipelagoEvent.ReceivedItemsSync(startIndex, items.size)) +
                    items.mapIndexedNotNull { offset, item ->
                        decodeItem(item, startIndex + offset)
                    }
            }
            "locationinfo" ->
                packet["locations"]?.jsonArrayOrNull()?.mapNotNull(::decodeScout)?.takeIf {
                    it.isNotEmpty()
                } ?: listOf(ArchipelagoEvent.Bounced(packet))
            "retrieved" ->
                packet["keys"]
                    ?.jsonObjectOrNull()
                    ?.entries
                    ?.map { (key, value) -> ArchipelagoEvent.Retrieved(key, value) }
                    ?.takeIf { it.isNotEmpty() } ?: listOf(ArchipelagoEvent.Bounced(packet))
            "setreply" ->
                listOf(
                    ArchipelagoEvent.SetReply(
                        key = packet.string("key") ?: "",
                        value = packet["value"] ?: JsonObject(emptyMap()),
                        oldValue = packet["original_value"] ?: packet["old_value"],
                    )
                )
            "print" ->
                listOf(
                    ArchipelagoEvent.Message(
                        text = packet.string("text") ?: "Archipelago message",
                        type = "Legacy",
                    )
                )
            "printjson" ->
                packet.jsonMessageParts().let { parts ->
                    listOf(
                        ArchipelagoEvent.Message(
                            text =
                                parts
                                    .joinToString("") { it.text }
                                    .ifBlank { "Archipelago message" },
                            type = packet.string("type"),
                            parts = parts,
                        )
                    )
                }
            "datapackage" -> listOf(packet.decodeDataPackage())
            "bounced" -> listOf(ArchipelagoEvent.Bounced(packet))
            "invalidpacket" ->
                listOf(
                    ArchipelagoEvent.Message(
                        text = packet.string("text") ?: "Archipelago rejected an invalid packet",
                        type = "InvalidPacket",
                    )
                )
            null ->
                listOf(
                    ArchipelagoEvent.Error("Archipelago packet is missing cmd", retryable = false)
                )
            else ->
                listOf(ArchipelagoEvent.DebugLog("Ignoring unsupported Archipelago packet: $cmd"))
        }
    }

    private fun decodeItem(item: JsonElement, index: Int): ArchipelagoEvent.ItemReceived? {
        val itemObject = item.jsonObjectOrNull() ?: return null
        return ArchipelagoEvent.ItemReceived(
            index = index,
            itemId = itemObject.long("item") ?: itemObject.long("item_id") ?: return null,
            itemName = itemObject.string("item_name") ?: itemObject.string("item") ?: "",
            player = itemObject.int("player") ?: 0,
            locationId = itemObject.long("location") ?: itemObject.long("location_id") ?: -1,
            flags = itemObject.int("flags") ?: 0,
        )
    }

    private fun decodeScout(location: JsonElement): ArchipelagoEvent.LocationScouted? {
        val locationObject = location.jsonObjectOrNull() ?: return null
        val locationId =
            locationObject.long("location") ?: locationObject.long("location_id") ?: return null
        return ArchipelagoEvent.LocationScouted(
            locationId = locationId,
            locationName = locationObject.string("location_name") ?: locationId.toString(),
            itemId = locationObject.long("item") ?: locationObject.long("item_id") ?: 0,
            itemName = locationObject.string("item_name") ?: "",
            player = locationObject.int("player") ?: 0,
        )
    }

    private fun JsonObject.string(key: String): String? =
        this[key]?.jsonPrimitiveOrNull()?.contentOrNull

    private fun JsonObject.versionString(): String? {
        val parts =
            listOf("major", "minor", "build").map { key ->
                int(key)?.takeIf { it >= 0 } ?: return null
            }
        return parts.joinToString(".")
    }

    private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitiveOrNull()?.intOrNull

    private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitiveOrNull()?.longOrNull

    private fun JsonObject.stringList(key: String): List<String> =
        this[key]
            ?.jsonArrayOrNull()
            ?.mapNotNull { it.jsonPrimitiveOrNull()?.contentOrNull }
            .orEmpty()

    private fun JsonObject.checkedLocationEvents(): List<ArchipelagoEvent.LocationChecked> {
        val checkedLocations = this["checked_locations"]
        if (checkedLocations == null && "items_checked" in this) {
            logger.debug("Ignoring non-protocol items_checked field for location progress")
        }
        return checkedLocations
            ?.jsonArrayOrNull()
            ?.mapNotNull { location ->
                location.jsonPrimitiveOrNull()?.longOrNull?.let {
                    ArchipelagoEvent.LocationChecked(it, it.toString())
                }
            }
            .orEmpty()
    }

    private fun JsonObject.seedLocationIds(): Set<Long>? {
        if ("missing_locations" !in this && "checked_locations" !in this) return null
        return sequenceOf("missing_locations", "checked_locations")
            .flatMap { key ->
                this[key]?.jsonArrayOrNull().orEmpty().asSequence().mapNotNull {
                    it.jsonPrimitiveOrNull()?.longOrNull
                }
            }
            .toSet()
    }

    private fun JsonObject.locationIds(key: String): Set<Long>? {
        if (key !in this) return null
        return this[key]?.jsonArrayOrNull().orEmpty().mapNotNullTo(mutableSetOf()) {
            it.jsonPrimitiveOrNull()?.longOrNull
        }
    }

    private fun JsonObject.jsonMessageParts(): List<ArchipelagoMessagePart> =
        this["data"]
            ?.jsonArrayOrNull()
            ?.map { part ->
                val partObject = part.jsonObjectOrNull()
                ArchipelagoMessagePart(
                    text =
                        partObject?.string("text")
                            ?: part.jsonPrimitiveOrNull()?.contentOrNull.orEmpty(),
                    type = partObject?.string("type"),
                    player = partObject?.int("player"),
                )
            }
            .orEmpty()

    private fun JsonObject.playerNamesById(): Map<Int, String> = buildMap {
        this@playerNamesById["slot_info"]?.jsonObjectOrNull()?.forEach { (slot, value) ->
            val slotId = slot.toIntOrNull() ?: return@forEach
            value.jsonObjectOrNull()?.string("name")?.takeIf(String::isNotBlank)?.let {
                put(slotId, it)
            }
        }
        this@playerNamesById["players"]?.jsonArrayOrNull()?.forEach { value ->
            val player = value.jsonObjectOrNull() ?: return@forEach
            val slotId = player.int("slot") ?: return@forEach
            val displayName =
                player.string("alias")?.takeIf(String::isNotBlank)
                    ?: player.string("name")?.takeIf(String::isNotBlank)
            displayName?.let { put(slotId, it) }
        }
    }

    private fun JsonObject.playerGamesById(): Map<Int, String> = buildMap {
        this@playerGamesById["slot_info"]?.jsonObjectOrNull()?.forEach { (slot, value) ->
            val slotId = slot.toIntOrNull() ?: return@forEach
            value.jsonObjectOrNull()?.string("game")?.takeIf(String::isNotBlank)?.let {
                put(slotId, it)
            }
        }
    }

    private fun JsonObject.decodeDataPackage(): ArchipelagoEvent.DataPackage {
        val data = this["data"]?.jsonObjectOrNull().orEmpty()
        val games = data["games"]?.jsonObjectOrNull() ?: data
        val itemsByGame = mutableMapOf<String, Map<Long, String>>()
        val locationsByGame = mutableMapOf<String, Map<Long, String>>()
        games.forEach { (gameName, game) ->
            val gameObject = game.jsonObjectOrNull() ?: return@forEach
            itemsByGame[gameName] = gameObject.invertNameToId("item_name_to_id")
            locationsByGame[gameName] = gameObject.invertNameToId("location_name_to_id")
        }
        return ArchipelagoEvent.DataPackage(
            itemNamesById =
                itemsByGame.values.fold(emptyMap()) { names, gameNames -> names + gameNames },
            locationNamesById =
                locationsByGame.values.fold(emptyMap()) { names, gameNames -> names + gameNames },
            itemNamesByGame = itemsByGame,
            locationNamesByGame = locationsByGame,
            games = games.keys,
        )
    }

    private fun JsonObject.invertNameToId(key: String): Map<Long, String> =
        this[key]
            ?.jsonObjectOrNull()
            ?.mapNotNull { (name, id) -> id.jsonPrimitiveOrNull()?.longOrNull?.let { it to name } }
            ?.toMap()
            .orEmpty()

    private fun JsonElement.jsonObjectOrNull(): JsonObject? = this as? JsonObject

    private fun JsonElement.jsonArrayOrNull(): JsonArray? = this as? JsonArray

    private fun JsonElement.jsonPrimitiveOrNull() = this as? JsonPrimitive
}

data class ArchipelagoRoomInfo(
    val games: List<String>,
    val seedName: String?,
    val version: String? = null,
)
