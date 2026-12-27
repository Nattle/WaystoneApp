package dev.nattle.waystone

/** Persisted keys and versions are an on-device compatibility contract. */
internal object SavedTrackerSessionKeys {

    const val KEY_SERVER = "server"
    const val KEY_SERVER_PROTOCOL = "serverProtocol"
    const val KEY_PORT = "port"
    const val KEY_SLOT = "slot"
    const val KEY_PASSWORD = "password"
    const val KEY_PACKAGE_NAME = "packageName"
    const val KEY_PACKAGE_PATH = "packagePath"
    const val KEY_PACKAGE_VARIANT = "packageVariant"
    const val KEY_PACKAGE_DOWNLOAD_SOURCE = "packageDownloadSource"
    const val KEY_PACKAGE_GAME = "packageGame"
    const val KEY_TRACKER_MODE = "trackerMode"
    const val KEY_TRACKER_SNAPSHOTS = "trackerSnapshotsBySession"
    const val KEY_LEGACY_TRACKER_SNAPSHOT = "trackerSnapshot"
    const val KEY_STORAGE_VERSION = "storage-version"
    const val KEY_SAVED_SESSIONS = "savedSessions"
    const val KEY_ACTIVE_SAVED_SESSION = "activeSavedSession"
    const val KEY_SAVED_SESSION_NAME = "name"
    const val KEY_SAVED_SESSION_GROUP = "groupName"
    const val KEY_SAVED_SESSION_CUSTOM_NAME = "customName"
    const val KEY_SAVED_SESSION_LAST_USED = "lastUsed"
    const val STORAGE_VERSION = 3
    const val KEY_SNAPSHOT_FORMAT_VERSION = "version"
    const val KEY_SNAPSHOT_PAYLOAD = "snapshot"
    const val SNAPSHOT_FORMAT_VERSION = 1
    const val LOG_TAG = "Waystone"
}
