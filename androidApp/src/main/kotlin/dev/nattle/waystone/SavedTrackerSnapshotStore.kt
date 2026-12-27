package dev.nattle.waystone

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_LEGACY_TRACKER_SNAPSHOT
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SNAPSHOT_FORMAT_VERSION
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SNAPSHOT_PAYLOAD
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_TRACKER_SNAPSHOTS
import dev.nattle.waystone.SavedTrackerSessionKeys.LOG_TAG
import dev.nattle.waystone.SavedTrackerSessionKeys.SNAPSHOT_FORMAT_VERSION
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import org.json.JSONObject

/** Versioned progress payloads; corrupt entries are discarded without losing other sessions. */
internal class SavedTrackerSnapshotStore(
    private val preferences: SharedPreferences,
    private val migration: SavedTrackerSessionMigration,
) {
    fun restoreSnapshot(sessionKey: String): TrackerSessionSnapshot {
        migration.ensureStorageVersion()
        val snapshots = restoreSnapshots() ?: return TrackerSessionSnapshot()
        val storedSnapshot =
            snapshots.opt(sessionKey) as? JSONObject
                ?: run {
                    if (snapshots.has(sessionKey)) discardSnapshot(sessionKey, snapshots)
                    return TrackerSessionSnapshot()
                }
        val snapshotJson =
            if (storedSnapshot.has(KEY_SNAPSHOT_FORMAT_VERSION)) {
                val version = storedSnapshot.opt(KEY_SNAPSHOT_FORMAT_VERSION) as? Number
                if (version?.toInt() != SNAPSHOT_FORMAT_VERSION) {
                    discardSnapshot(sessionKey, snapshots)
                    return TrackerSessionSnapshot()
                }
                storedSnapshot.opt(KEY_SNAPSHOT_PAYLOAD) as? JSONObject
                    ?: run {
                        discardSnapshot(sessionKey, snapshots)
                        return TrackerSessionSnapshot()
                    }
            } else {
                storedSnapshot
            }
        return runCatching { snapshotJson.toTrackerSessionSnapshot() }
            .onSuccess {
                if (!storedSnapshot.has(KEY_SNAPSHOT_FORMAT_VERSION)) saveSnapshot(sessionKey, it)
            }
            .getOrElse {
                discardSnapshot(sessionKey, snapshots)
                TrackerSessionSnapshot()
            }
    }

    fun saveSnapshot(sessionKey: String, snapshot: TrackerSessionSnapshot) {
        migration.ensureStorageVersion()
        val snapshots = restoreSnapshots() ?: JSONObject()
        snapshots.put(
            sessionKey,
            JSONObject()
                .put(KEY_SNAPSHOT_FORMAT_VERSION, SNAPSHOT_FORMAT_VERSION)
                .put(KEY_SNAPSHOT_PAYLOAD, snapshot.toJson()),
        )
        preferences.edit {
            putString(KEY_TRACKER_SNAPSHOTS, snapshots.toString())
                .remove(KEY_LEGACY_TRACKER_SNAPSHOT)
        }
    }

    fun clearSnapshots() {
        migration.ensureStorageVersion()
        preferences.edit { remove(KEY_TRACKER_SNAPSHOTS).remove(KEY_LEGACY_TRACKER_SNAPSHOT) }
    }

    private fun restoreSnapshots(): JSONObject? {
        val json = preferences.getString(KEY_TRACKER_SNAPSHOTS, null) ?: return JSONObject()
        return runCatching { JSONObject(json) }
            .getOrElse {
                preferences.edit { remove(KEY_TRACKER_SNAPSHOTS) }
                Log.w(LOG_TAG, "Discarded corrupt tracker snapshots")
                null
            }
    }

    private fun discardSnapshot(sessionKey: String, snapshots: JSONObject) {
        snapshots.remove(sessionKey)
        preferences.edit { putString(KEY_TRACKER_SNAPSHOTS, snapshots.toString()) }
        Log.w(LOG_TAG, "Discarded unusable tracker snapshot")
    }
}
