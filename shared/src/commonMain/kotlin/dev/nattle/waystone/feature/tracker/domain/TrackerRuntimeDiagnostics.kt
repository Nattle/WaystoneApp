package dev.nattle.waystone.feature.tracker.domain

interface TrackerRuntimeDiagnostics {
    fun luaCallbackStarted(packName: String, eventName: String)

    fun luaCallbackFinished(
        packName: String,
        eventName: String,
        durationMillis: Long,
        outcome: LuaCallbackOutcome,
    )
}

enum class LuaCallbackOutcome {
    Success,
    Failed,
    Cancelled,
}

object NoOpTrackerRuntimeDiagnostics : TrackerRuntimeDiagnostics {
    override fun luaCallbackStarted(packName: String, eventName: String) = Unit

    override fun luaCallbackFinished(
        packName: String,
        eventName: String,
        durationMillis: Long,
        outcome: LuaCallbackOutcome,
    ) = Unit
}
