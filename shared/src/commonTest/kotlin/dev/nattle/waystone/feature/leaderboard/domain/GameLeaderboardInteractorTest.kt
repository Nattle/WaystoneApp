package dev.nattle.waystone.feature.leaderboard.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class GameLeaderboardInteractorTest {
    @Test
    fun loadsAndReducesTheSharedLeaderboardSnapshot() = runTest {
        val repository = FakeGameLeaderboardRepository()
        val results =
            GameLeaderboardInteractor(repository)
                .interact(flowOf(GameLeaderboardInteractor.Request.LoadLeaderboard))
                .toList()

        assertEquals(GameLeaderboardInteractor.Result.Loading, results.first())
        assertEquals(
            GameLeaderboardState.Available(
                updatedAtMillis = 1234L,
                entries =
                    listOf(
                        GameLeaderboardEntry(
                            gameId = "unknown-game",
                            displayName = "unknown-game",
                            plays = 7,
                        )
                    ),
            ),
            GameLeaderboardReducer().reduce(results.last()),
        )
    }

    @Test
    fun emitsFailuresInsteadOfThrowing() = runTest {
        val repository = FakeGameLeaderboardRepository(loadError = IllegalStateException("offline"))

        val results =
            GameLeaderboardInteractor(repository)
                .interact(flowOf(GameLeaderboardInteractor.Request.LoadLeaderboard))
                .toList()

        assertEquals(
            GameLeaderboardInteractor.Result.Failed("offline"),
            results.last(),
        )
        assertEquals(
            GameLeaderboardState.Unavailable,
            GameLeaderboardReducer().reduce(results.last()),
        )
    }
}

private class FakeGameLeaderboardRepository(private val loadError: Throwable? = null) :
    GameLeaderboardRepository {
    override fun recordGameStarted(gameId: String, runKey: String) = Unit

    override suspend fun loadLeaderboard(): GameLeaderboardSnapshot {
        loadError?.let { throw it }
        return GameLeaderboardSnapshot(
            updatedAtMillis = 1234L,
            games = listOf(GameLeaderboardRecord(gameId = "unknown-game", plays = 7)),
        )
    }
}
