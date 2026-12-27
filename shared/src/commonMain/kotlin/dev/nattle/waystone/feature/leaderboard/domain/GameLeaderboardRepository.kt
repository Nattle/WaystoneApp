package dev.nattle.waystone.feature.leaderboard.domain

data class GameLeaderboardRecord(val gameId: String, val plays: Long)

data class GameLeaderboardSnapshot(
    val updatedAtMillis: Long?,
    val games: List<GameLeaderboardRecord>,
)

interface GameLeaderboardRepository {
    /** Records an already-anonymized, stable Archipelago run key for a curated game. */
    fun recordGameStarted(gameId: String, runKey: String)

    suspend fun loadLeaderboard(): GameLeaderboardSnapshot
}
