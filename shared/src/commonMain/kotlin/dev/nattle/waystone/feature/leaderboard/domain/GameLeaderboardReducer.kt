package dev.nattle.waystone.feature.leaderboard.domain

import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerCatalog

class GameLeaderboardReducer {
    fun reduce(
        result: GameLeaderboardInteractor.Result,
        previous: GameLeaderboardState = GameLeaderboardState.Unavailable,
    ): GameLeaderboardState =
        when (result) {
            GameLeaderboardInteractor.Result.Loading -> GameLeaderboardState.Loading
            is GameLeaderboardInteractor.Result.Loaded -> result.snapshot.toViewState()
            is GameLeaderboardInteractor.Result.Failed -> GameLeaderboardState.Unavailable
            GameLeaderboardInteractor.Result.RecordingCompleted -> previous
        }

    private fun GameLeaderboardSnapshot.toViewState(): GameLeaderboardState.Available {
        val catalogById = GameTrackerCatalog.entries.associateBy { it.gameId }
        return GameLeaderboardState.Available(
            updatedAtMillis = updatedAtMillis,
            entries =
                games.map { game ->
                    val source = catalogById[game.gameId]
                    GameLeaderboardEntry(
                        gameId = game.gameId,
                        displayName = source?.gameName ?: game.gameId,
                        plays = game.plays,
                    )
                },
        )
    }
}
