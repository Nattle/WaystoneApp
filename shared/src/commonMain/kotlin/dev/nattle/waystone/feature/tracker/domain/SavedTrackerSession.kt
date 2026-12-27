package dev.nattle.waystone.feature.tracker.domain

/** Display-safe metadata for a locally saved tracker session. Passwords never enter this model. */
data class SavedTrackerSession(
    val id: String,
    val displayName: String,
    val server: String,
    val port: String,
    val username: String,
    val trackerMode: TrackerMode,
    val gameName: String? = null,
    val packageName: String? = null,
    val lastUsedEpochMillis: Long,
    val groupName: String? = null,
)

/** Connection fields captured from the setup UI when a session is saved. */
data class SavedTrackerConnection(
    val serverProtocol: String,
    val server: String,
    val port: String,
    val username: String,
    val password: String,
    /** Null preserves the saved group. A blank value clears it. */
    val groupName: String? = null,
)
