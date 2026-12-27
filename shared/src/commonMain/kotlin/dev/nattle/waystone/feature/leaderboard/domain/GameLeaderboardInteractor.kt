package dev.nattle.waystone.feature.leaderboard.domain

import dev.nattle.waystone.core.mvi.FlowInteractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transform

class GameLeaderboardInteractor(private val repository: GameLeaderboardRepository) :
    FlowInteractor<GameLeaderboardInteractor.Request, GameLeaderboardInteractor.Result> {
    sealed interface Request {
        data class RecordGameStarted(val gameId: String, val runKey: String) : Request

        data object LoadLeaderboard : Request
    }

    sealed interface Result {
        data object RecordingCompleted : Result

        data object Loading : Result

        data class Loaded(val snapshot: GameLeaderboardSnapshot) : Result

        data class Failed(val message: String) : Result
    }

    override fun interact(upstream: Flow<Request>): Flow<Result> = upstream.transform { request ->
        when (request) {
            is Request.RecordGameStarted -> {
                emit(
                    runCatching { repository.recordGameStarted(request.gameId, request.runKey) }
                        .fold(
                            onSuccess = { Result.RecordingCompleted },
                            onFailure = { error -> Result.Failed(error.displayMessage()) },
                        )
                )
            }
            Request.LoadLeaderboard -> {
                emit(Result.Loading)
                emit(
                    try {
                        Result.Loaded(repository.loadLeaderboard())
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        Result.Failed(error.displayMessage())
                    }
                )
            }
        }
    }

    private fun Throwable.displayMessage(): String =
        message ?: this::class.simpleName ?: "Unknown leaderboard error"
}
