package dev.nattle.waystone

import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.orhanobut.logger.AndroidLogAdapter
import com.orhanobut.logger.FormatStrategy
import com.orhanobut.logger.Logger
import com.orhanobut.logger.PrettyFormatStrategy
import dev.nattle.waystone.feature.tracker.domain.LuaCallbackOutcome
import dev.nattle.waystone.feature.tracker.domain.TrackerRuntimeDiagnostics
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal class AndroidTrackerRuntimeDiagnostics(
    private val crashlytics: FirebaseCrashlytics? =
        runCatching(FirebaseCrashlytics::getInstance).getOrNull()
) : TrackerRuntimeDiagnostics {
    init {
        if (loggerConfigured.compareAndSet(false, true)) {
            val formatStrategy: FormatStrategy =
                PrettyFormatStrategy.newBuilder()
                    .showThreadInfo(false) // Hide thread info
                    .methodCount(0) // Hide stack trace method calls (set to 0 for clean logs)
                    .methodOffset(0) // Set method offset if needed
                    .build()
            Logger.addLogAdapter(
                object : AndroidLogAdapter(formatStrategy) {
                    override fun isLoggable(priority: Int, tag: String?): Boolean =
                        tag != "WaystoneUi"
                }
            )
        }
    }

    override fun luaCallbackStarted(packName: String, eventName: String) {
        Logger.t(TAG).d("Lua callback started: pack=%s event=%s", packName, eventName)
        withCrashlytics {
            setCustomKey(KEY_PACK, packName)
            setCustomKey(KEY_EVENT, eventName)
            setCustomKey(KEY_ACTIVE, true)
            setCustomKey(KEY_OUTCOME, OUTCOME_RUNNING)
        }
    }

    override fun luaCallbackFinished(
        packName: String,
        eventName: String,
        durationMillis: Long,
        outcome: LuaCallbackOutcome,
    ) {
        Logger.t(TAG)
            .d(
                "Lua callback finished: pack=%s event=%s durationMs=%d outcome=%s",
                packName,
                eventName,
                durationMillis,
                outcome.name,
            )
        withCrashlytics {
            setCustomKey(KEY_ACTIVE, false)
            setCustomKey(KEY_DURATION_MS, durationMillis)
            setCustomKey(KEY_OUTCOME, outcome.name)

            if (durationMillis >= SLOW_LOG_THRESHOLD_MS || outcome != LuaCallbackOutcome.Success) {
                log(
                    "Lua callback: pack=$packName event=$eventName " +
                        "durationMs=$durationMillis outcome=${outcome.name}"
                )
            }
            if (
                durationMillis >= SLOW_REPORT_THRESHOLD_MS &&
                    reportedSlowCallbacks.add("$packName|$eventName")
            ) {
                recordException(
                    SlowLuaCallbackException(packName, eventName, durationMillis, outcome)
                )
            }
        }
    }

    private fun withCrashlytics(block: FirebaseCrashlytics.() -> Unit) {
        val reporter = crashlytics ?: return
        runCatching { reporter.block() }
            .onFailure { error -> Logger.t(TAG).e(error, "Crashlytics diagnostics failed") }
    }

    private class SlowLuaCallbackException(
        packName: String,
        eventName: String,
        durationMillis: Long,
        outcome: LuaCallbackOutcome,
    ) :
        RuntimeException(
            "Slow Lua callback: pack=$packName event=$eventName " +
                "durationMs=$durationMillis outcome=${outcome.name}"
        )

    private companion object {
        const val TAG = "TrackerRuntime"
        const val KEY_PACK = "waystone_lua_pack"
        const val KEY_EVENT = "waystone_lua_event"
        const val KEY_ACTIVE = "waystone_lua_active"
        const val KEY_DURATION_MS = "waystone_lua_duration_ms"
        const val KEY_OUTCOME = "waystone_lua_outcome"
        const val OUTCOME_RUNNING = "Running"
        const val SLOW_LOG_THRESHOLD_MS = 250L
        const val SLOW_REPORT_THRESHOLD_MS = 2_000L

        val loggerConfigured = AtomicBoolean(false)
        val reportedSlowCallbacks = ConcurrentHashMap.newKeySet<String>()
    }
}
