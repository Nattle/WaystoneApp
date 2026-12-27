package dev.nattle.waystone

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_ACTIVE_SAVED_SESSION
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_LEGACY_TRACKER_SNAPSHOT
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PACKAGE_DOWNLOAD_SOURCE
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PACKAGE_GAME
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PACKAGE_NAME
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PACKAGE_PATH
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PACKAGE_VARIANT
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PASSWORD
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_PORT
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SAVED_SESSIONS
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SAVED_SESSION_CUSTOM_NAME
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SAVED_SESSION_GROUP
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SAVED_SESSION_LAST_USED
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SAVED_SESSION_NAME
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SERVER
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SERVER_PROTOCOL
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SLOT
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_TRACKER_MODE
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_TRACKER_SNAPSHOTS
import dev.nattle.waystone.SavedTrackerSessionKeys.LOG_TAG
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ARCHIPELAGO_SERVER_PROTOCOLS
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_PROTOCOL
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_SERVER
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionStore
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import java.io.File
import java.util.UUID
import org.json.JSONObject

internal class SavedTrackerSessionStore(
    private val preferences: SharedPreferences,
    private val passwordPreferences: SharedPreferences? = null,
) : TrackerSessionStore {
    private val migration = SavedTrackerSessionMigration(preferences, passwordPreferences)
    private val snapshots = SavedTrackerSnapshotStore(preferences, migration)

    fun restoreFieldEvents(): List<TrackerViewEvent> {
        ensureStorageVersion()
        return listOfNotNull(
            restoreTrackerModeEvent(),
            restoreServerProtocolEvent(),
            restoreServerEvent(),
            restorePortEvent(),
            preferences.getString(KEY_SLOT, null)?.let(TrackerViewEvent::SlotChanged),
            restorePassword()?.let(TrackerViewEvent::PasswordChanged),
        )
    }

    private fun restoreTrackerModeEvent(): TrackerViewEvent.TrackerModeRestored? =
        preferences
            .getString(KEY_TRACKER_MODE, null)
            ?.let { stored -> TrackerMode.entries.firstOrNull { it.name == stored } }
            ?.let(TrackerViewEvent::TrackerModeRestored)

    private fun restoreServerProtocolEvent(): TrackerViewEvent.ServerProtocolChanged? =
        preferences
            .getString(KEY_SERVER_PROTOCOL, null)
            ?.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS }
            ?.let(TrackerViewEvent::ServerProtocolChanged)

    private fun restoreServerEvent(): TrackerViewEvent.ServerChanged? {
        val savedServer = preferences.getString(KEY_SERVER, null) ?: return null
        return TrackerViewEvent.ServerChanged(savedServer.splitSavedServerAndPort().server)
    }

    private fun restorePortEvent(): TrackerViewEvent.PortChanged? {
        val savedPort = preferences.getString(KEY_PORT, null)
        if (!savedPort.isNullOrBlank()) return TrackerViewEvent.PortChanged(savedPort)
        val savedServer = preferences.getString(KEY_SERVER, null) ?: return null
        return savedServer.splitSavedServerAndPort().port?.let(TrackerViewEvent::PortChanged)
    }

    fun restorePackageRef(): AppFileRef? {
        ensureStorageVersion()
        val path = preferences.getString(KEY_PACKAGE_PATH, null) ?: return null
        val displayName = preferences.getString(KEY_PACKAGE_NAME, null) ?: File(path).name
        return AppFileRef(id = File(path).name, displayName = displayName, platformPath = path)
    }

    fun restoreVariantUid(): String? {
        ensureStorageVersion()
        return preferences.getString(KEY_PACKAGE_VARIANT, null)
    }

    fun savedSessions(): List<SavedTrackerSession> {
        ensureStorageVersion()
        migrateLegacySessionIfNeeded()
        val sessions = restoreSavedSessions()
        return sessions
            .keys()
            .asSequence()
            .mapNotNull { id ->
                sessions.optJSONObject(id)?.toSavedTrackerSession(id)
            }
            .sortedByDescending(SavedTrackerSession::lastUsedEpochMillis)
            .toList()
    }

    fun activeSavedSessionId(): String? {
        ensureStorageVersion()
        return preferences.getString(KEY_ACTIVE_SAVED_SESSION, null)
    }

    fun beginNewSession(): List<TrackerViewEvent> {
        ensureStorageVersion()
        preferences.edit {
            remove(KEY_ACTIVE_SAVED_SESSION)
            remove(KEY_SERVER)
            remove(KEY_SERVER_PROTOCOL)
            remove(KEY_PORT)
            remove(KEY_SLOT)
            remove(KEY_PACKAGE_NAME)
            remove(KEY_PACKAGE_PATH)
            remove(KEY_PACKAGE_VARIANT)
            remove(KEY_PACKAGE_DOWNLOAD_SOURCE)
            remove(KEY_PACKAGE_GAME)
            remove(KEY_TRACKER_MODE)
        }
        passwordPreferences?.edit { remove(KEY_PASSWORD) }
        return listOf(TrackerViewEvent.SavedSessionWorkspaceReset)
    }

    fun selectSavedSession(id: String, port: String? = null): List<TrackerViewEvent>? {
        ensureStorageVersion()
        val sessions = restoreSavedSessions()
        val stored = sessions.optJSONObject(id) ?: return null
        port?.let { stored.put(KEY_PORT, it.trim()) }
        preferences.edit {
            putString(KEY_ACTIVE_SAVED_SESSION, id)
            port?.let { putString(KEY_SAVED_SESSIONS, sessions.toString()) }
            copyString(stored, KEY_SERVER)
            copyString(stored, KEY_SERVER_PROTOCOL)
            copyString(stored, KEY_PORT)
            copyString(stored, KEY_SLOT)
            copyString(stored, KEY_PACKAGE_NAME)
            copyString(stored, KEY_PACKAGE_PATH)
            copyString(stored, KEY_PACKAGE_VARIANT)
            copyString(stored, KEY_PACKAGE_DOWNLOAD_SOURCE)
            copyString(stored, KEY_PACKAGE_GAME)
            copyString(stored, KEY_TRACKER_MODE)
        }
        val password = passwordPreferences?.getString(passwordKey(id), null).orEmpty()
        savePassword(password)
        return listOf(TrackerViewEvent.SavedSessionWorkspaceReset) + restoreFieldEvents()
    }

    override fun saveActiveSession(
        gameName: String?,
        connection: SavedTrackerConnection?,
        groupName: String?,
    ): String {
        ensureStorageVersion()
        val sessions = restoreSavedSessions()
        val id = activeSavedSessionId() ?: UUID.randomUUID().toString()
        val previous = sessions.optJSONObject(id)
        val username =
            connection?.username?.trim() ?: preferences.getString(KEY_SLOT, null).orEmpty().trim()
        val server =
            connection?.server?.trim() ?: preferences.getString(KEY_SERVER, null).orEmpty().trim()
        val port = connection?.port?.trim() ?: preferences.getString(KEY_PORT, null).orEmpty()
        val protocol =
            connection?.serverProtocol
                ?: preferences.getString(
                    KEY_SERVER_PROTOCOL,
                    DEFAULT_ARCHIPELAGO_PROTOCOL,
                )
        val password = connection?.password ?: restorePassword().orEmpty()
        val packageName = preferences.getString(KEY_PACKAGE_NAME, null)
        val resolvedGame =
            gameName?.takeIf(String::isNotBlank)
                ?: preferences.getString(KEY_PACKAGE_GAME, null)
                ?: packageName?.substringBeforeLast('.')
        val customName = previous?.optBoolean(KEY_SAVED_SESSION_CUSTOM_NAME, false) == true
        val displayName =
            previous?.optString(KEY_SAVED_SESSION_NAME)?.takeIf { customName && it.isNotBlank() }
                ?: autoSessionName(username, resolvedGame, server)
        val stored =
            JSONObject()
                .put(KEY_SAVED_SESSION_NAME, displayName)
                .put(KEY_SAVED_SESSION_CUSTOM_NAME, customName)
                .putNullable(
                    KEY_SAVED_SESSION_GROUP,
                    (groupName ?: previous?.optString(KEY_SAVED_SESSION_GROUP))
                        ?.trim()
                        ?.takeIf(String::isNotBlank),
                )
                .put(KEY_SAVED_SESSION_LAST_USED, System.currentTimeMillis())
                .put(KEY_SERVER, server)
                .put(
                    KEY_SERVER_PROTOCOL,
                    protocol,
                )
                .put(KEY_PORT, port)
                .put(KEY_SLOT, username)
                .put(
                    KEY_TRACKER_MODE,
                    preferences.getString(KEY_TRACKER_MODE, TrackerMode.PopTracker.name),
                )
                .putNullable(KEY_PACKAGE_NAME, packageName)
                .putNullable(KEY_PACKAGE_PATH, preferences.getString(KEY_PACKAGE_PATH, null))
                .putNullable(
                    KEY_PACKAGE_VARIANT,
                    preferences.getString(KEY_PACKAGE_VARIANT, null),
                )
                .putNullable(
                    KEY_PACKAGE_DOWNLOAD_SOURCE,
                    preferences.getString(KEY_PACKAGE_DOWNLOAD_SOURCE, null),
                )
                .putNullable(KEY_PACKAGE_GAME, resolvedGame)
        sessions.put(id, stored)
        preferences.edit {
            putString(KEY_SAVED_SESSIONS, sessions.toString())
            putString(KEY_ACTIVE_SAVED_SESSION, id)
            putString(KEY_SERVER, server)
            putString(KEY_SERVER_PROTOCOL, protocol)
            putString(KEY_PORT, port)
            putString(KEY_SLOT, username)
            resolvedGame?.let { putString(KEY_PACKAGE_GAME, it) }
        }
        passwordPreferences?.edit {
            putString(KEY_PASSWORD, password)
            putString(passwordKey(id), password)
        }
        Log.i(LOG_TAG, "Saved tracker session $id")
        return id
    }

    fun renameSavedSession(id: String, displayName: String): Boolean {
        val name = displayName.trim()
        if (name.isBlank()) return false
        val sessions = restoreSavedSessions()
        val stored = sessions.optJSONObject(id) ?: return false
        stored.put(KEY_SAVED_SESSION_NAME, name)
        stored.put(KEY_SAVED_SESSION_CUSTOM_NAME, true)
        preferences.edit { putString(KEY_SAVED_SESSIONS, sessions.toString()) }
        return true
    }

    fun deleteSavedSession(id: String): Boolean {
        val sessions = restoreSavedSessions()
        if (!sessions.has(id)) return false
        sessions.remove(id)
        preferences.edit {
            putString(KEY_SAVED_SESSIONS, sessions.toString())
            if (preferences.getString(KEY_ACTIVE_SAVED_SESSION, null) == id) {
                remove(KEY_ACTIVE_SAVED_SESSION)
            }
        }
        passwordPreferences?.edit { remove(passwordKey(id)) }
        return true
    }

    override fun restoreSnapshot(sessionKey: String): TrackerSessionSnapshot =
        snapshots.restoreSnapshot(sessionKey)

    override fun saveServer(value: String) {
        ensureStorageVersion()
        val parts = value.splitSavedServerAndPort()
        preferences.edit {
            putString(KEY_SERVER, parts.server)
            parts.protocol
                ?.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS }
                ?.let { putString(KEY_SERVER_PROTOCOL, it) }
            parts.port?.let { port -> putString(KEY_PORT, port) }
        }
    }

    override fun saveServerProtocol(value: String) {
        ensureStorageVersion()
        val protocol =
            value.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS } ?: DEFAULT_ARCHIPELAGO_PROTOCOL
        preferences.edit { putString(KEY_SERVER_PROTOCOL, protocol) }
    }

    override fun savePort(value: String) {
        ensureStorageVersion()
        preferences.edit { putString(KEY_PORT, value) }
    }

    override fun saveSlot(value: String) {
        ensureStorageVersion()
        preferences.edit { putString(KEY_SLOT, value) }
    }

    override fun savePassword(value: String) {
        ensureStorageVersion()
        passwordPreferences?.edit {
            if (value.isBlank()) remove(KEY_PASSWORD) else putString(KEY_PASSWORD, value)
        }
        preferences.edit { remove(KEY_PASSWORD) }
    }

    override fun savePackage(
        file: AppFileRef,
        variantUid: String?,
        gameName: String?,
        downloadSourceId: String?,
    ): Boolean {
        ensureStorageVersion()
        val previousPath = preferences.getString(KEY_PACKAGE_PATH, null)
        preferences.edit {
            putString(KEY_PACKAGE_NAME, file.displayName)
                .putString(KEY_PACKAGE_PATH, file.platformPath)
                .putString(KEY_PACKAGE_VARIANT, variantUid)
                .putString(KEY_PACKAGE_GAME, gameName)
                .putString(KEY_PACKAGE_DOWNLOAD_SOURCE, downloadSourceId)
        }
        return previousPath != null && previousPath != file.platformPath
    }

    override fun saveTrackerMode(mode: TrackerMode) {
        ensureStorageVersion()
        preferences.edit { putString(KEY_TRACKER_MODE, mode.name) }
    }

    override fun saveSnapshot(sessionKey: String, snapshot: TrackerSessionSnapshot) =
        snapshots.saveSnapshot(sessionKey, snapshot)

    fun clearSnapshots() = snapshots.clearSnapshots()

    /** Removes an unusable saved pack while preserving the user's connection settings. */
    fun clearPackageAndSnapshots() {
        ensureStorageVersion()
        preferences.edit {
            remove(KEY_PACKAGE_NAME)
                .remove(KEY_PACKAGE_PATH)
                .remove(KEY_PACKAGE_VARIANT)
                .remove(KEY_PACKAGE_DOWNLOAD_SOURCE)
                .remove(KEY_TRACKER_SNAPSHOTS)
                .remove(KEY_LEGACY_TRACKER_SNAPSHOT)
        }
    }

    /** Unselects the saved pack without deleting progress that may be reused later. */
    override fun clearPackage() {
        ensureStorageVersion()
        preferences.edit {
            remove(KEY_PACKAGE_NAME)
                .remove(KEY_PACKAGE_PATH)
                .remove(KEY_PACKAGE_VARIANT)
                .remove(KEY_PACKAGE_DOWNLOAD_SOURCE)
        }
    }

    fun restorePackageDownloadSourceId(): String? {
        ensureStorageVersion()
        return preferences.getString(KEY_PACKAGE_DOWNLOAD_SOURCE, null)
    }

    fun restorePackageGameName(): String? {
        ensureStorageVersion()
        return preferences.getString(KEY_PACKAGE_GAME, null)
    }

    override fun restoreConnectionServerUri(): String {
        ensureStorageVersion()
        val savedServer =
            preferences
                .getString(KEY_SERVER, null)
                .orEmpty()
                .ifBlank { DEFAULT_ARCHIPELAGO_SERVER }
                .trim()
                .trimEnd('/')
        val parts = savedServer.splitSavedServerAndPort()
        val protocol =
            preferences.getString(KEY_SERVER_PROTOCOL, null)?.takeIf {
                it in ARCHIPELAGO_SERVER_PROTOCOLS
            } ?: parts.protocol ?: DEFAULT_ARCHIPELAGO_PROTOCOL
        val host = parts.server.ifBlank { DEFAULT_ARCHIPELAGO_SERVER }
        val savedPort = preferences.getString(KEY_PORT, null).orEmpty().trim()
        val effectivePort = savedPort.ifBlank { parts.port.orEmpty() }
        return if (effectivePort.isBlank() || host.substringBefore('/').contains(':')) {
            "$protocol$host"
        } else {
            "$protocol$host:$effectivePort"
        }
    }

    private fun ensureStorageVersion() = migration.ensureStorageVersion()

    private fun restoreSavedSessions(): JSONObject {
        val encoded = preferences.getString(KEY_SAVED_SESSIONS, null) ?: return JSONObject()
        return runCatching { JSONObject(encoded) }
            .getOrElse {
                Log.w(LOG_TAG, "Discarded corrupt saved-session index")
                JSONObject()
            }
    }

    private fun migrateLegacySessionIfNeeded() {
        if (preferences.contains(KEY_SAVED_SESSIONS)) return
        val hasLegacySession =
            preferences.contains(KEY_SERVER) ||
                preferences.contains(KEY_SLOT) ||
                preferences.contains(KEY_PACKAGE_PATH) ||
                preferences.contains(KEY_TRACKER_MODE)
        if (hasLegacySession) saveActiveSession()
        else preferences.edit { putString(KEY_SAVED_SESSIONS, JSONObject().toString()) }
    }

    private fun restorePassword(): String? {
        passwordPreferences?.getString(KEY_PASSWORD, null)?.let {
            return it
        }
        val legacyPassword = preferences.getString(KEY_PASSWORD, null) ?: return null
        if (passwordPreferences != null) {
            passwordPreferences.edit { putString(KEY_PASSWORD, legacyPassword) }
            preferences.edit { remove(KEY_PASSWORD) }
        }
        return legacyPassword
    }
}
