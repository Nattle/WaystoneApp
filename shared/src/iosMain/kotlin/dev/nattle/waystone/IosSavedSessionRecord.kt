package dev.nattle.waystone

import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import kotlinx.serialization.Serializable

@Serializable
internal data class IosSavedSessionRecord(
    val id: String,
    val displayName: String,
    val customName: Boolean,
    val lastUsedEpochMillis: Long,
    val serverProtocol: String,
    val server: String,
    val port: String,
    val username: String,
    val password: String,
    val trackerMode: String,
    val packagePath: String? = null,
    val packageName: String? = null,
    val packageVariant: String? = null,
    val packageDownloadSource: String? = null,
    val gameName: String? = null,
    val groupName: String? = null,
) {
    fun toSummary() =
        SavedTrackerSession(
            id = id,
            displayName = displayName,
            server = server,
            port = port,
            username = username,
            trackerMode =
                TrackerMode.entries.firstOrNull { it.name == trackerMode }
                    ?: TrackerMode.PopTracker,
            gameName = gameName,
            packageName = packageName,
            lastUsedEpochMillis = lastUsedEpochMillis,
            groupName = groupName,
        )
}
