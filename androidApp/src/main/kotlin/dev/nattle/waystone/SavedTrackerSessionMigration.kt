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
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SERVER
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SERVER_PROTOCOL
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SLOT
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_STORAGE_VERSION
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_TRACKER_SNAPSHOTS
import dev.nattle.waystone.SavedTrackerSessionKeys.LOG_TAG
import dev.nattle.waystone.SavedTrackerSessionKeys.STORAGE_VERSION
import dev.nattle.waystone.feature.tracker.domain.ARCHIPELAGO_SERVER_PROTOCOLS
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_PROTOCOL

/** Version migration is shared by workspace and snapshot persistence. */
internal class SavedTrackerSessionMigration(
    private val preferences: SharedPreferences,
    private val passwordPreferences: SharedPreferences?,
) {
    fun ensureStorageVersion() {
        when (preferences.all[KEY_STORAGE_VERSION]) {
            null,
            1 -> migrateConnectionStorage()
            2 -> preferences.edit { putInt(KEY_STORAGE_VERSION, STORAGE_VERSION) }
            STORAGE_VERSION -> Unit
            else -> {
                preferences.edit {
                    remove(KEY_SERVER)
                    remove(KEY_SERVER_PROTOCOL)
                    remove(KEY_PORT)
                    remove(KEY_SLOT)
                    remove(KEY_PASSWORD)
                    remove(KEY_PACKAGE_NAME)
                    remove(KEY_PACKAGE_PATH)
                    remove(KEY_PACKAGE_VARIANT)
                    remove(KEY_PACKAGE_DOWNLOAD_SOURCE)
                    remove(KEY_PACKAGE_GAME)
                    remove(KEY_TRACKER_SNAPSHOTS)
                    remove(KEY_LEGACY_TRACKER_SNAPSHOT)
                    remove(KEY_SAVED_SESSIONS)
                    remove(KEY_ACTIVE_SAVED_SESSION)
                    putInt(KEY_STORAGE_VERSION, STORAGE_VERSION)
                }
                passwordPreferences?.edit { remove(KEY_PASSWORD) }
                Log.w(LOG_TAG, "Discarded obsolete tracker session storage")
            }
        }
    }

    private fun migrateConnectionStorage() {
        val saved = preferences.getString(KEY_SERVER, null)?.splitSavedServerAndPort()
        preferences.edit {
            saved?.let {
                putString(KEY_SERVER, it.server)
                it.port?.let { port ->
                    if (preferences.getString(KEY_PORT, null).isNullOrBlank()) {
                        putString(KEY_PORT, port)
                    }
                }
            }
            putString(
                KEY_SERVER_PROTOCOL,
                saved?.protocol?.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS }
                    ?: DEFAULT_ARCHIPELAGO_PROTOCOL,
            )
            putInt(KEY_STORAGE_VERSION, STORAGE_VERSION)
            remove(KEY_LEGACY_TRACKER_SNAPSHOT)
        }
        Log.i(LOG_TAG, "Migrated tracker connection protocol storage")
    }
}
