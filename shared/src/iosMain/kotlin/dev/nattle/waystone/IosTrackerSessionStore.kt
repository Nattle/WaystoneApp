package dev.nattle.waystone

import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_PROTOCOL
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionStore
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import kotlinx.serialization.json.Json
import platform.Foundation.NSLog
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults

/** Persists the state needed to resume a tracker after a normal app relaunch. */
internal class IosTrackerSessionStore(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults
) : TrackerSessionStore {
    fun restoreFieldEvents(): List<TrackerViewEvent> =
        listOfNotNull(
            restoreTrackerModeEvent(),
            defaults
                .stringForKey(SERVER_PROTOCOL_KEY)
                ?.let(TrackerViewEvent::ServerProtocolChanged),
            defaults.stringForKey(SERVER_KEY)?.let(TrackerViewEvent::ServerChanged),
            defaults.stringForKey(PORT_KEY)?.let(TrackerViewEvent::PortChanged),
            defaults.stringForKey(SLOT_KEY)?.let(TrackerViewEvent::SlotChanged),
            defaults.stringForKey(PASSWORD_KEY)?.let(TrackerViewEvent::PasswordChanged),
        )

    private fun restoreTrackerModeEvent(): TrackerViewEvent.TrackerModeRestored? =
        defaults
            .stringForKey(TRACKER_MODE_KEY)
            ?.let { stored -> TrackerMode.entries.firstOrNull { it.name == stored } }
            ?.let(TrackerViewEvent::TrackerModeRestored)

    fun restorePackageRef(): AppFileRef? {
        val path = defaults.stringForKey(PACKAGE_PATH_KEY) ?: return null
        return AppFileRef(
            id = path.substringAfterLast('/'),
            displayName = defaults.stringForKey(PACKAGE_NAME_KEY) ?: path.substringAfterLast('/'),
            platformPath = path,
        )
    }

    fun restoreVariantUid(): String? = defaults.stringForKey(PACKAGE_VARIANT_KEY)

    fun savedSessions(): List<SavedTrackerSession> {
        migrateLegacySessionIfNeeded()
        return restoreSavedSessions()
            .values
            .map(IosSavedSessionRecord::toSummary)
            .sortedByDescending(SavedTrackerSession::lastUsedEpochMillis)
    }

    fun activeSavedSessionId(): String? = defaults.stringForKey(ACTIVE_SAVED_SESSION_KEY)

    fun beginNewSession(): List<TrackerViewEvent> {
        listOf(
                ACTIVE_SAVED_SESSION_KEY,
                SERVER_KEY,
                SERVER_PROTOCOL_KEY,
                PORT_KEY,
                SLOT_KEY,
                PASSWORD_KEY,
                PACKAGE_PATH_KEY,
                PACKAGE_NAME_KEY,
                PACKAGE_VARIANT_KEY,
                PACKAGE_DOWNLOAD_SOURCE_KEY,
                PACKAGE_GAME_KEY,
                TRACKER_MODE_KEY,
            )
            .forEach(defaults::removeObjectForKey)
        return listOf(TrackerViewEvent.SavedSessionWorkspaceReset)
    }

    fun selectSavedSession(id: String, port: String? = null): List<TrackerViewEvent>? {
        val sessions = restoreSavedSessions().toMutableMap()
        val record = sessions[id] ?: return null
        val selectedRecord = port?.let { record.copy(port = it.trim()) } ?: record
        sessions[id] = selectedRecord
        if (port != null) {
            defaults.setObject(Json.encodeToString(sessions), forKey = SAVED_SESSIONS_KEY)
        }
        defaults.setObject(id, forKey = ACTIVE_SAVED_SESSION_KEY)
        defaults.setOrRemove(selectedRecord.server, SERVER_KEY)
        defaults.setOrRemove(selectedRecord.serverProtocol, SERVER_PROTOCOL_KEY)
        defaults.setOrRemove(selectedRecord.port, PORT_KEY)
        defaults.setOrRemove(selectedRecord.username, SLOT_KEY)
        defaults.setOrRemove(selectedRecord.password, PASSWORD_KEY)
        defaults.setOrRemove(selectedRecord.packagePath, PACKAGE_PATH_KEY)
        defaults.setOrRemove(selectedRecord.packageName, PACKAGE_NAME_KEY)
        defaults.setOrRemove(selectedRecord.packageVariant, PACKAGE_VARIANT_KEY)
        defaults.setOrRemove(selectedRecord.packageDownloadSource, PACKAGE_DOWNLOAD_SOURCE_KEY)
        defaults.setOrRemove(selectedRecord.gameName, PACKAGE_GAME_KEY)
        defaults.setOrRemove(selectedRecord.trackerMode, TRACKER_MODE_KEY)
        return listOf(TrackerViewEvent.SavedSessionWorkspaceReset) + restoreFieldEvents()
    }

    override fun saveActiveSession(
        gameName: String?,
        connection: SavedTrackerConnection?,
        groupName: String?,
    ): String {
        val sessions = restoreSavedSessions().toMutableMap()
        val id = activeSavedSessionId() ?: NSUUID.UUID().UUIDString
        val previous = sessions[id]
        val username =
            connection?.username?.trim() ?: defaults.stringForKey(SLOT_KEY).orEmpty().trim()
        val server =
            connection?.server?.trim() ?: defaults.stringForKey(SERVER_KEY).orEmpty().trim()
        val port = connection?.port?.trim() ?: defaults.stringForKey(PORT_KEY).orEmpty()
        val protocol =
            connection?.serverProtocol
                ?: defaults.stringForKey(SERVER_PROTOCOL_KEY)
                ?: DEFAULT_ARCHIPELAGO_PROTOCOL
        val password = connection?.password ?: defaults.stringForKey(PASSWORD_KEY).orEmpty()
        val packageName = defaults.stringForKey(PACKAGE_NAME_KEY)
        val resolvedGame =
            gameName?.takeIf(String::isNotBlank)
                ?: defaults.stringForKey(PACKAGE_GAME_KEY)
                ?: packageName?.substringBeforeLast('.')
        val customName = previous?.customName == true
        val record =
            IosSavedSessionRecord(
                id = id,
                displayName =
                    previous?.displayName?.takeIf { customName && it.isNotBlank() }
                        ?: autoSavedSessionName(username, resolvedGame, server),
                customName = customName,
                lastUsedEpochMillis = kotlin.time.Clock.System.now().toEpochMilliseconds(),
                serverProtocol = protocol,
                server = server,
                port = port,
                username = username,
                password = password,
                trackerMode =
                    defaults.stringForKey(TRACKER_MODE_KEY) ?: TrackerMode.PopTracker.name,
                packagePath = defaults.stringForKey(PACKAGE_PATH_KEY),
                packageName = packageName,
                packageVariant = defaults.stringForKey(PACKAGE_VARIANT_KEY),
                packageDownloadSource = defaults.stringForKey(PACKAGE_DOWNLOAD_SOURCE_KEY),
                gameName = resolvedGame,
                groupName = (groupName ?: previous?.groupName)?.trim()?.takeIf(String::isNotBlank),
            )
        sessions[id] = record
        defaults.setObject(Json.encodeToString(sessions), forKey = SAVED_SESSIONS_KEY)
        defaults.setObject(id, forKey = ACTIVE_SAVED_SESSION_KEY)
        defaults.setOrRemove(server, SERVER_KEY)
        defaults.setOrRemove(protocol, SERVER_PROTOCOL_KEY)
        defaults.setOrRemove(port, PORT_KEY)
        defaults.setOrRemove(username, SLOT_KEY)
        defaults.setOrRemove(password, PASSWORD_KEY)
        resolvedGame?.let { defaults.setObject(it, forKey = PACKAGE_GAME_KEY) }
        NSLog("Waystone: saved tracker session $id")
        return id
    }

    fun renameSavedSession(id: String, displayName: String): Boolean {
        val name = displayName.trim()
        if (name.isBlank()) return false
        val sessions = restoreSavedSessions().toMutableMap()
        val record = sessions[id] ?: return false
        sessions[id] = record.copy(displayName = name, customName = true)
        defaults.setObject(Json.encodeToString(sessions), forKey = SAVED_SESSIONS_KEY)
        return true
    }

    fun deleteSavedSession(id: String): Boolean {
        val sessions = restoreSavedSessions().toMutableMap()
        if (sessions.remove(id) == null) return false
        defaults.setObject(Json.encodeToString(sessions), forKey = SAVED_SESSIONS_KEY)
        if (activeSavedSessionId() == id) defaults.removeObjectForKey(ACTIVE_SAVED_SESSION_KEY)
        return true
    }

    override fun saveServer(value: String) = defaults.setObject(value, forKey = SERVER_KEY)

    override fun saveServerProtocol(value: String) =
        defaults.setObject(value, forKey = SERVER_PROTOCOL_KEY)

    override fun savePort(value: String) = defaults.setObject(value, forKey = PORT_KEY)

    override fun saveSlot(value: String) = defaults.setObject(value, forKey = SLOT_KEY)

    override fun savePassword(value: String) {
        if (value.isBlank()) defaults.removeObjectForKey(PASSWORD_KEY)
        else defaults.setObject(value, forKey = PASSWORD_KEY)
    }

    override fun savePackage(
        file: AppFileRef,
        variantUid: String?,
        gameName: String?,
        downloadSourceId: String?,
    ): Boolean {
        val previousPath = defaults.stringForKey(PACKAGE_PATH_KEY)
        defaults.setObject(file.platformPath, forKey = PACKAGE_PATH_KEY)
        defaults.setObject(file.displayName, forKey = PACKAGE_NAME_KEY)
        defaults.setOrRemove(variantUid, PACKAGE_VARIANT_KEY)
        defaults.setOrRemove(gameName, PACKAGE_GAME_KEY)
        defaults.setOrRemove(downloadSourceId, PACKAGE_DOWNLOAD_SOURCE_KEY)
        NSLog("Waystone: tracker package persisted")
        return previousPath != null && previousPath != file.platformPath
    }

    override fun saveTrackerMode(mode: TrackerMode) {
        defaults.setObject(mode.name, forKey = TRACKER_MODE_KEY)
        NSLog("Waystone: tracker mode persisted: ${mode.name}")
    }

    override fun restoreSnapshot(sessionKey: String): TrackerSessionSnapshot =
        defaults.stringForKey(TRACKER_SNAPSHOTS_KEY)?.let { encoded ->
            runCatching {
                Json.decodeFromString<Map<String, TrackerSessionSnapshot>>(encoded)[sessionKey]
            }
                .onFailure { error ->
                    NSLog("Waystone: discarded unreadable tracker snapshots: ${error.message}")
                    clearSnapshots()
                }
                .getOrNull()
        } ?: TrackerSessionSnapshot()

    override fun saveSnapshot(sessionKey: String, snapshot: TrackerSessionSnapshot) {
        val snapshots =
            defaults
                .stringForKey(TRACKER_SNAPSHOTS_KEY)
                ?.let { encoded ->
                    runCatching {
                            Json.decodeFromString<Map<String, TrackerSessionSnapshot>>(encoded)
                        }
                        .getOrDefault(emptyMap())
                }
                .orEmpty()
        defaults.setObject(
            Json.encodeToString(snapshots + (sessionKey to snapshot)),
            forKey = TRACKER_SNAPSHOTS_KEY,
        )
    }

    fun clearSnapshots() {
        defaults.removeObjectForKey(TRACKER_SNAPSHOTS_KEY)
    }

    override fun restoreConnectionServerUri(): String {
        val protocol = defaults.stringForKey(SERVER_PROTOCOL_KEY) ?: "wss://"
        val server = defaults.stringForKey(SERVER_KEY)?.trim()?.trimEnd('/').orEmpty()
        val port = defaults.stringForKey(PORT_KEY)?.trim().orEmpty()
        return buildString {
            append(protocol)
            append(server.removePrefix("wss://").removePrefix("ws://"))
            if (port.isNotBlank()) append(':').append(port)
        }
    }

    private fun restoreSavedSessions(): Map<String, IosSavedSessionRecord> =
        defaults.stringForKey(SAVED_SESSIONS_KEY)?.let { encoded ->
            runCatching { Json.decodeFromString<Map<String, IosSavedSessionRecord>>(encoded) }
                .onFailure { error ->
                    NSLog("Waystone: discarded unreadable saved sessions: ${error.message}")
                }
                .getOrNull()
        } ?: emptyMap()

    private fun migrateLegacySessionIfNeeded() {
        if (defaults.objectForKey(SAVED_SESSIONS_KEY) != null) return
        val hasLegacy =
            defaults.objectForKey(SERVER_KEY) != null ||
                defaults.objectForKey(SLOT_KEY) != null ||
                defaults.objectForKey(PACKAGE_PATH_KEY) != null ||
                defaults.objectForKey(TRACKER_MODE_KEY) != null
        if (hasLegacy) saveActiveSession()
        else
            defaults.setObject(
                Json.encodeToString(emptyMap<String, IosSavedSessionRecord>()),
                forKey = SAVED_SESSIONS_KEY,
            )
    }

    override fun clearPackage() {
        defaults.removeObjectForKey(PACKAGE_PATH_KEY)
        defaults.removeObjectForKey(PACKAGE_NAME_KEY)
        defaults.removeObjectForKey(PACKAGE_VARIANT_KEY)
        defaults.removeObjectForKey(PACKAGE_GAME_KEY)
        defaults.removeObjectForKey(PACKAGE_DOWNLOAD_SOURCE_KEY)
    }

    fun restorePackageDownloadSourceId(): String? =
        defaults.stringForKey(PACKAGE_DOWNLOAD_SOURCE_KEY)

    fun restorePackageGameName(): String? = defaults.stringForKey(PACKAGE_GAME_KEY)

    private companion object {
        const val SERVER_KEY = "tracker-session-server"
        const val SERVER_PROTOCOL_KEY = "tracker-session-server-protocol"
        const val PORT_KEY = "tracker-session-port"
        const val SLOT_KEY = "tracker-session-slot"
        const val PASSWORD_KEY = "tracker-session-password"
        const val PACKAGE_PATH_KEY = "tracker-session-package-path"
        const val PACKAGE_NAME_KEY = "tracker-session-package-name"
        const val PACKAGE_VARIANT_KEY = "tracker-session-package-variant"
        const val PACKAGE_GAME_KEY = "tracker-session-package-game"
        const val PACKAGE_DOWNLOAD_SOURCE_KEY = "tracker-session-package-download-source"
        const val TRACKER_MODE_KEY = "tracker-session-tracker-mode"
        const val TRACKER_SNAPSHOTS_KEY = "tracker-session-snapshots"
        const val SAVED_SESSIONS_KEY = "tracker-saved-sessions"
        const val ACTIVE_SAVED_SESSION_KEY = "tracker-active-saved-session"
    }
}

private fun NSUserDefaults.setOrRemove(value: String?, key: String) {
    if (value.isNullOrBlank()) removeObjectForKey(key) else setObject(value, forKey = key)
}

private fun autoSavedSessionName(username: String, gameName: String?, server: String): String {
    val owner = username.ifBlank { "Player" }
    val subject = gameName?.takeIf(String::isNotBlank) ?: server.takeIf(String::isNotBlank)
    return if (subject == null) owner else "$owner · $subject"
}
