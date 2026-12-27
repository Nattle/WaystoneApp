package dev.nattle.waystone

import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import org.json.JSONArray
import org.json.JSONObject

internal fun TrackerSessionSnapshot.toJson(): JSONObject =
    JSONObject()
        .put("receivedItemCodes", receivedItemCodes.toStringJsonArray())
        .put("receivedItemCounts", receivedItemCounts.toStringIntJsonObject())
        .put("receivedItemIndexes", receivedItemIndexes.toIntJsonArray())
        .put("serverItemNamesById", serverItemNamesById.toLongStringJsonObject())
        .put("serverLocationNamesById", serverLocationNamesById.toLongStringJsonObject())
        .put("checkedLocationKeys", checkedLocationKeys.toStringJsonArray())
        .put("pendingLocationKeys", pendingLocationKeys.toStringJsonArray())
        .put("selectedMapName", selectedMapName)
        .put("selectedMarkerId", selectedMarkerId)

internal fun JSONObject.toTrackerSessionSnapshot(): TrackerSessionSnapshot =
    TrackerSessionSnapshot(
        receivedItemCodes = optStringSet("receivedItemCodes"),
        receivedItemCounts = optStringIntMap("receivedItemCounts"),
        receivedItemIndexes = optIntSet("receivedItemIndexes"),
        serverItemNamesById = optLongStringMap("serverItemNamesById"),
        serverLocationNamesById = optLongStringMap("serverLocationNamesById"),
        checkedLocationKeys = optStringSet("checkedLocationKeys"),
        pendingLocationKeys = optStringSet("pendingLocationKeys"),
        selectedMapName =
            optString("selectedMapName").takeIf {
                it.isNotBlank() && !isNull("selectedMapName")
            },
        selectedMarkerId =
            optString("selectedMarkerId").takeIf {
                it.isNotBlank() && !isNull("selectedMarkerId")
            },
    )

private fun Set<String>.toStringJsonArray(): JSONArray =
    JSONArray().also { array -> forEach(array::put) }

private fun Set<Int>.toIntJsonArray(): JSONArray = JSONArray().also { array -> forEach(array::put) }

private fun Map<String, Int>.toStringIntJsonObject(): JSONObject =
    JSONObject().also { json -> forEach { (key, value) -> json.put(key, value) } }

private fun Map<Long, String>.toLongStringJsonObject(): JSONObject =
    JSONObject().also { json -> forEach { (key, value) -> json.put(key.toString(), value) } }

private fun JSONObject.optStringSet(key: String): Set<String> {
    val array = optJSONArray(key) ?: return emptySet()
    return buildSet { for (index in 0 until array.length()) add(array.optString(index)) }
        .filterTo(mutableSetOf()) { it.isNotBlank() }
}

private fun JSONObject.optIntSet(key: String): Set<Int> {
    val array = optJSONArray(key) ?: return emptySet()
    return buildSet { for (index in 0 until array.length()) add(array.optInt(index)) }
}

private fun JSONObject.optStringIntMap(key: String): Map<String, Int> {
    val json = optJSONObject(key) ?: return emptyMap()
    return buildMap {
        val names = json.keys()
        while (names.hasNext()) {
            val name = names.next()
            put(name, json.optInt(name))
        }
    }
}

private fun JSONObject.optLongStringMap(key: String): Map<Long, String> {
    val json = optJSONObject(key) ?: return emptyMap()
    return buildMap {
        val names = json.keys()
        while (names.hasNext()) {
            val name = names.next()
            name.toLongOrNull()?.let { put(it, json.optString(name)) }
        }
    }
}
