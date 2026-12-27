package dev.nattle.waystone

import com.orhanobut.logger.AndroidLogAdapter
import com.orhanobut.logger.FormatStrategy
import com.orhanobut.logger.Logger
import com.orhanobut.logger.PrettyFormatStrategy
import dev.nattle.waystone.feature.tracker.domain.LuaCallbackOutcome
import dev.nattle.waystone.feature.tracker.domain.TrackerRuntimeDiagnostics
import java.util.concurrent.atomic.AtomicBoolean

/** Local diagnostics only; this distribution contains no Crashlytics SDK. */
internal class AndroidTrackerRuntimeDiagnostics : TrackerRuntimeDiagnostics {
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
    }

    private companion object {
        const val TAG = "TrackerRuntime"
        val loggerConfigured = AtomicBoolean(false)
    }
}
