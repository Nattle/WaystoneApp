package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent

internal fun ArchipelagoConnectRequest.resolveRoomGame(
    roomInfo: ArchipelagoRoomInfo? = null
): ArchipelagoConnectRequest {
    val packGame = game ?: return this
    val roomGames = roomInfo?.games.orEmpty()
    if (roomGames.isEmpty()) return this
    return copy(game = roomGames.firstOrNull { it.equals(packGame, ignoreCase = true) })
}

internal fun ArchipelagoEvent.Connected.localGameName(): String? = playerGamesById[playerNumber]

internal fun ArchipelagoEvent.withSeedFallback(seedName: String?): ArchipelagoEvent =
    if (this is ArchipelagoEvent.Connected && seed.isNullOrBlank() && !seedName.isNullOrBlank()) {
        copy(seed = seedName)
    } else {
        this
    }

internal fun ArchipelagoEvent.Message.resolveNames(
    itemNamesById: Map<Long, String>,
    locationNamesById: Map<Long, String>,
    itemNamesByGame: Map<String, Map<Long, String>> = emptyMap(),
    locationNamesByGame: Map<String, Map<Long, String>> = emptyMap(),
    playerNamesById: Map<Int, String>,
    playerGamesById: Map<Int, String> = emptyMap(),
): ArchipelagoEvent.Message {
    if (parts.isEmpty()) return this
    return copy(
        text =
            parts
                .joinToString("") { part ->
                    val playerGame = part.player?.let(playerGamesById::get)
                    when (part.type?.lowercase()) {
                        "item_id" ->
                            part.text.toLongOrNull()?.let { itemId ->
                                playerGame?.let {
                                    itemNamesByGame.caseInsensitiveValue(it)?.get(itemId)
                                } ?: itemNamesById[itemId]
                            } ?: part.text
                        "location_id" ->
                            part.text.toLongOrNull()?.let { locationId ->
                                playerGame?.let {
                                    locationNamesByGame.caseInsensitiveValue(it)?.get(locationId)
                                } ?: locationNamesById[locationId]
                            } ?: part.text
                        "player_id" ->
                            part.text.toIntOrNull()?.let(playerNamesById::get) ?: part.text
                        else -> part.text
                    }
                }
                .ifBlank { text }
    )
}

internal fun ArchipelagoEvent.Message.requiredDataPackageGames(
    playerGamesById: Map<Int, String>,
    fallbackGame: String?,
): Set<String> =
    parts
        .filter { it.type?.lowercase() in setOf("item_id", "location_id") }
        .mapNotNull { part -> part.player?.let(playerGamesById::get) ?: fallbackGame }
        .toSet()

internal fun <Value> Map<String, Value>.caseInsensitiveValue(key: String): Value? =
    entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
