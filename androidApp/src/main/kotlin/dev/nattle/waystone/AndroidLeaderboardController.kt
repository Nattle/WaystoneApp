package dev.nattle.waystone

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardInteractor
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardReducer
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.leaderboard.domain.anonymousRunKey
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Coordinates leaderboard preferences, contributions, and UI state. */
internal class AndroidLeaderboardController(
    context: Context,
    private val scope: CoroutineScope,
) {
    private val preferences =
        context.getSharedPreferences("analytics-settings", Context.MODE_PRIVATE)
    private val interactor = GameLeaderboardInteractor(AndroidGameAnalytics(context))
    private val reducer = GameLeaderboardReducer()
    private var loggedGameSessionKey: String? = null

    var contributionsEnabled = true
        private set

    var state by mutableStateOf<GameLeaderboardState>(GameLeaderboardState.Unavailable)
        private set

    fun initialize() {
        contributionsEnabled =
            BuildConfig.GOOGLE_PLAY_SERVICES &&
                preferences.getBoolean(LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY, true)
    }

    fun setContributionsEnabled(enabled: Boolean) {
        contributionsEnabled = enabled && BuildConfig.GOOGLE_PLAY_SERVICES
        preferences.edit { putBoolean(LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY, enabled) }
        Log.i(TAG, "Anonymous leaderboard contributions ${if (enabled) "enabled" else "disabled"}")
    }

    fun resetConnectedSession() {
        loggedGameSessionKey = null
    }

    fun recordGameStarted(connected: ArchipelagoEvent.Connected, source: GameTrackerSource?) {
        if (!contributionsEnabled) {
            Log.i(TAG, "Anonymous leaderboard contribution disabled by user")
            return
        }
        val runKey = anonymousRunKey(connected.seed, connected.teamNumber, connected.playerNumber)
        if (runKey == null) {
            Log.i(TAG, "Connected room did not provide a seed name; contribution omitted")
            return
        }
        if (loggedGameSessionKey == runKey) return
        if (source == null) {
            Log.i(TAG, "Connected with an uncurated pack; analytics event omitted")
            return
        }
        loggedGameSessionKey = runKey
        scope.launch {
            interactor
                .interact(
                    flowOf(
                        GameLeaderboardInteractor.Request.RecordGameStarted(source.gameId, runKey)
                    )
                )
                .collect { result ->
                    if (result is GameLeaderboardInteractor.Result.Failed) {
                        Log.w(TAG, "Game start recording failed: ${result.message}")
                    }
                }
        }
    }

    fun refresh() {
        scope.launch {
            interactor
                .interact(flowOf(GameLeaderboardInteractor.Request.LoadLeaderboard))
                .collect { result ->
                    state = reducer.reduce(result, state)
                    if (result is GameLeaderboardInteractor.Result.Failed) {
                        Log.w(TAG, "Leaderboard load failed: ${result.message}")
                    }
                }
        }
    }

    private companion object {
        const val TAG = "Waystone"
        const val LEADERBOARD_CONTRIBUTIONS_ENABLED_KEY = "leaderboard-contributions-enabled"
    }
}
