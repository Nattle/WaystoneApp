package dev.nattle.waystone.feature.leaderboard.domain

data class GameLeaderboardEntry(val gameId: String, val displayName: String, val plays: Long)

sealed interface GameLeaderboardState {
    data object Loading : GameLeaderboardState

    data object Unavailable : GameLeaderboardState

    data class Available(val updatedAtMillis: Long?, val entries: List<GameLeaderboardEntry>) :
        GameLeaderboardState
}
