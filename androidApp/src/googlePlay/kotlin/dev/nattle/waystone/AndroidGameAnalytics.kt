package dev.nattle.waystone

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.firestore.FirebaseFirestore
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardRecord
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardRepository
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardSnapshot
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/** Android-only Firebase boundary. The shared UI remains usable without Firebase configuration. */
internal class AndroidGameAnalytics(private val context: Context) : GameLeaderboardRepository {
    private val isConfigured: Boolean by lazy {
        context.resources.getIdentifier("google_app_id", "string", context.packageName) != 0 &&
            FirebaseApp.initializeApp(context) != null
    }

    override fun recordGameStarted(gameId: String, runKey: String) {
        if (!isConfigured) {
            Log.i(TAG, "Firebase is not configured; game analytics disabled")
            return
        }
        FirebaseAnalytics.getInstance(context)
            .logEvent(
                "game_started",
                android.os.Bundle().apply {
                    putString("game_id", gameId)
                    putString("run_key", runKey)
                },
            )
        Log.i(TAG, "Recorded anonymous game run for curated game $gameId")
    }

    override suspend fun loadLeaderboard(): GameLeaderboardSnapshot {
        if (!isConfigured) {
            error("Firebase is not configured")
        }
        return suspendCoroutine { continuation ->
            FirebaseFirestore.getInstance()
                .collection("leaderboards")
                .document("current")
                .get()
                .addOnSuccessListener { document ->
                    val games =
                        (document.get("games") as? List<*>).orEmpty().mapNotNull { value ->
                            val game = value as? Map<*, *> ?: return@mapNotNull null
                            val gameId = game["game_id"] as? String ?: return@mapNotNull null
                            val plays =
                                (game["plays"] as? Number)?.toLong() ?: return@mapNotNull null
                            GameLeaderboardRecord(gameId = gameId, plays = plays)
                        }
                    continuation.resume(
                        GameLeaderboardSnapshot(
                            updatedAtMillis = document.getTimestamp("updated_at")?.toDate()?.time,
                            games = games,
                        )
                    )
                }
                .addOnFailureListener { error ->
                    Log.w(TAG, "Could not load leaderboard", error)
                    continuation.resumeWithException(error)
                }
        }
    }

    private companion object {
        const val TAG = "WaystoneAnalytics"
    }
}
