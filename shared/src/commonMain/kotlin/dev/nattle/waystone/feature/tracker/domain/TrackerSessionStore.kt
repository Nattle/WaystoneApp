package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.files.AppFileRef

interface TrackerSessionStore {
    fun saveServer(value: String)

    fun saveServerProtocol(value: String)

    fun savePort(value: String)

    fun saveSlot(value: String)

    fun savePassword(value: String)

    fun restoreConnectionServerUri(): String

    fun saveTrackerMode(mode: TrackerMode)

    fun clearPackage()

    /** Returns true when the archive replaces a different saved file. */
    fun savePackage(
        file: AppFileRef,
        variantUid: String? = null,
        gameName: String? = null,
        downloadSourceId: String? = null,
    ): Boolean

    fun saveActiveSession(
        gameName: String? = null,
        connection: SavedTrackerConnection? = null,
        groupName: String? = connection?.groupName,
    ): String

    fun restoreSnapshot(sessionKey: String): TrackerSessionSnapshot

    fun saveSnapshot(sessionKey: String, snapshot: TrackerSessionSnapshot)
}
