package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.json.PopJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

internal sealed interface LuaMapMarkerUpdate {
    data class Set(val marker: LuaMapMarker) : LuaMapMarkerUpdate

    data class Remove(val key: String) : LuaMapMarkerUpdate
}

/**
 * Parses PopTracker 0.36's transient JSON MapMarker UI hint without requiring a game-specific pack.
 */
internal fun parseLuaMapMarkerHint(hint: String, value: String): LuaMapMarkerUpdate? {
    val rawMapName = hint.removePrefix(MAP_MARKER_HINT_PREFIX)
    if (rawMapName == hint || rawMapName.isBlank()) return null
    val mapName = rawMapName.replace(NUMBERED_MAP_SUFFIX, "").trim()
    if (mapName.isBlank()) return null

    val json =
        runCatching { PopJson.parseToJsonElement(value) as? JsonObject }.getOrNull() ?: return null
    val markerId = json.string("id")?.takeIf(String::isNotEmpty) ?: return null
    if ("remove" in json) {
        if (
            json.boolean("remove") != true ||
                listOf("x", "y", "appearance", "label").any { it in json }
        )
            return null
        return LuaMapMarkerUpdate.Remove(luaMapMarkerKey(mapName, markerId))
    }
    val x = json.finiteCoordinate("x") ?: return null
    val y = json.finiteCoordinate("y") ?: return null
    val label = json.string("label") ?: if ("label" in json) return null else ""
    val appearance = json.mapMarkerAppearance() ?: return null
    return LuaMapMarkerUpdate.Set(
        LuaMapMarker(
            mapName = mapName,
            markerId = markerId,
            xPx = x,
            yPx = y,
            appearance = appearance,
            label = label,
        )
    )
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun JsonObject.boolean(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

private fun JsonObject.finiteCoordinate(key: String): Double? =
    (this[key] as? JsonPrimitive)
        ?.takeIf { !it.isString }
        ?.doubleOrNull
        ?.takeIf { it.isFinite() && it in -Float.MAX_VALUE.toDouble()..Float.MAX_VALUE.toDouble() }

private fun JsonObject.mapMarkerAppearance(): LuaMapMarkerAppearance? {
    val raw = this["appearance"] ?: return LuaMapMarkerAppearance.Diamond()
    val appearance = raw as? JsonObject ?: return null
    return when (appearance.string("type")) {
        "diamond" -> {
            val color =
                appearance.string("color") ?: if ("color" in appearance) return null else null
            parseMapMarkerColor(color)?.let(LuaMapMarkerAppearance::Diamond)
        }
        "icon" -> {
            if ("color" in appearance) return null
            val path = appearance.string("path")?.takeIf(String::isNotEmpty) ?: return null
            val size =
                (appearance["size"] as? JsonPrimitive)
                    ?.takeIf { !it.isString }
                    ?.longOrNull
                    ?.takeIf { it in 1L..4096L }
                    ?.toInt() ?: if ("size" in appearance) return null else 16
            LuaMapMarkerAppearance.Icon(path, size)
        }
        else -> null
    }
}

private fun parseMapMarkerColor(value: String?): Long? {
    if (value == null) return 0xFFFF_FFFFL
    if (!MAP_MARKER_COLOR.matches(value)) return null
    val rgbOrArgb = value.drop(1).toLongOrNull(16) ?: return null
    return if (value.length == 7) 0xFF00_0000L or rgbOrArgb else rgbOrArgb
}

internal fun luaMapMarkerKey(mapName: String, markerId: String): String = "$mapName\u001f$markerId"

private const val MAP_MARKER_HINT_PREFIX = "MapMarker "

private val NUMBERED_MAP_SUFFIX = Regex("\\[\\d+]$")

private val MAP_MARKER_COLOR = Regex("#[0-9A-Fa-f]{6}(?:[0-9A-Fa-f]{2})?")
