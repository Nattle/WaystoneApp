package dev.nattle.waystone

import android.content.SharedPreferences
import dev.nattle.waystone.SavedTrackerSessionKeys.KEY_SAVED_SESSION_GROUP
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import org.json.JSONObject

internal fun SharedPreferences.Editor.copyString(
    source: JSONObject,
    key: String,
) {
    val value = source.optString(key).takeIf(String::isNotBlank)
    if (value == null) remove(key) else putString(key, value)
}

internal fun JSONObject.putNullable(key: String, value: String?): JSONObject {
    if (value == null) remove(key) else put(key, value)
    return this
}

internal fun JSONObject.toSavedTrackerSession(id: String): SavedTrackerSession? {
    val mode =
        optString("trackerMode").let { stored ->
            TrackerMode.entries.firstOrNull { it.name == stored }
        } ?: TrackerMode.PopTracker
    return SavedTrackerSession(
        id = id,
        displayName = optString("name").takeIf(String::isNotBlank) ?: return null,
        server = optString("server"),
        port = optString("port"),
        username = optString("slot"),
        trackerMode = mode,
        gameName = optString("packageGame").takeIf(String::isNotBlank),
        packageName = optString("packageName").takeIf(String::isNotBlank),
        lastUsedEpochMillis = optLong("lastUsed"),
        groupName = optString(KEY_SAVED_SESSION_GROUP).trim().takeIf(String::isNotBlank),
    )
}

internal fun autoSessionName(username: String, gameName: String?, server: String): String {
    val owner = username.ifBlank { "Player" }
    val subject = gameName?.takeIf(String::isNotBlank) ?: server.takeIf(String::isNotBlank)
    return if (subject == null) owner else "$owner · $subject"
}

internal fun passwordKey(id: String) = "password:$id"
