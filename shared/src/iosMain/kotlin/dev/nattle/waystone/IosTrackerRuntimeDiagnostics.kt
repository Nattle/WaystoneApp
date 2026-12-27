package dev.nattle.waystone

import dev.nattle.waystone.feature.tracker.domain.LuaCallbackOutcome
import dev.nattle.waystone.feature.tracker.domain.TrackerRuntimeDiagnostics
import platform.Foundation.NSLog

internal object IosTrackerRuntimeDiagnostics : TrackerRuntimeDiagnostics {
    override fun luaCallbackStarted(packName: String, eventName: String) = Unit

    override fun luaCallbackFinished(
        packName: String,
        eventName: String,
        durationMillis: Long,
        outcome: LuaCallbackOutcome,
    ) {
        if (durationMillis >= SLOW_CALLBACK_MILLIS || outcome != LuaCallbackOutcome.Success) {
            NSLog(
                "Waystone: Lua callback pack=$packName event=$eventName " +
                    "durationMs=$durationMillis outcome=${outcome.name}"
            )
        }
    }

    private const val SLOW_CALLBACK_MILLIS = 100L
}
