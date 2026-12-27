package dev.nattle.waystone.feature.leaderboard.domain

import okio.ByteString.Companion.encodeUtf8

/**
 * Produces a stable, non-reversible identifier for one Archipelago slot in one generated seed.
 *
 * Archipelago does not expose a globally unique room UUID. Its RoomInfo/Connected seed name is the
 * stable generated-world identifier available to every client in the room. A player number is only
 * unique inside a team, so both values are included before hashing.
 */
fun anonymousRunKey(seedName: String?, teamNumber: Int?, playerNumber: Int): String? {
    val normalizedSeedName = seedName?.trim()?.takeIf(String::isNotEmpty) ?: return null
    return "waystone-run-v1\u001F$normalizedSeedName\u001F${teamNumber ?: 0}\u001F$playerNumber"
        .encodeUtf8()
        .sha256()
        .hex()
}
