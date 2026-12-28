package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent

internal fun ArchipelagoConnectRequest.resolveRoomGame(
    roomInfo: ArchipelagoRoomInfo? = null
): ArchipelagoConnectRequest {
    val packGame = game ?: return this
    val roomGames = roomInfo?.games.orEmpty()
    if (roomGames.isEmpty()) return this
    val matched =
        roomGames.firstOrNull { it == packGame }
            ?: roomGames.singleOrNull { it.equals(packGame, ignoreCase = true) }
    // An absent RoomInfo match must not turn a named request into a wildcard.
    // Some packs use the initials of a subtitle (e.g. TTYD). Only accept a unique expansion.
    if (matched != null) return copy(game = matched)
    if (manualClient || packGame.length < 3 || !packGame.all(Char::isUpperCase)) return this
    val expanded = roomGames.singleOrNull { title ->
        val subtitle = title.substringAfterLast(':', "").trim()
        subtitle.split(' ', '-').mapNotNull { it.firstOrNull() }.joinToString("") == packGame
    }
    return expanded?.let { copy(game = it) } ?: this
}

internal fun ArchipelagoConnectRequest.hasRequiredGame(): Boolean =
    !manualClient || !game.isNullOrBlank()

// Keep the resolved game for validation and package lookup. A tracker does not play the game.
internal val ArchipelagoConnectRequest.handshakeGame: String?
    get() = if (!manualClient && tags == setOf("Tracker")) null else game

internal fun ArchipelagoEvent.ConnectionRefused.forRoom(
    request: ArchipelagoConnectRequest,
    room: ArchipelagoRoomInfo?,
): ArchipelagoEvent.ConnectionRefused =
    copy(
        reasons =
            reasons.filterNot {
                it == request.password ||
                    it == request.slotName ||
                    it == request.serverUri ||
                    it == request.stableUuid()
            },
        serverVersion = room?.version,
    )

internal fun ArchipelagoEvent.Connected.matchesExpectedGame(expected: String?): Boolean =
    expected == null || localGameName() == expected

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
