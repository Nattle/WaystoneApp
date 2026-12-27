package dev.nattle.waystone

import android.content.Context
import com.orhanobut.logger.Logger
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardRepository
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardSnapshot

/**
 * Production boundary for distributions without Google services. No telemetry leaves the device.
 */
internal class AndroidGameAnalytics(context: Context) : GameLeaderboardRepository {
    override fun recordGameStarted(gameId: String, runKey: String) {
        Logger.t("WaystoneAnalytics").d("Google services excluded; analytics disabled")
    }

    override suspend fun loadLeaderboard() = GameLeaderboardSnapshot(null, emptyList())
}
