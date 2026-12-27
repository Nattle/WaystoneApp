package dev.nattle.waystone.feature.tracker.domain

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

internal fun JsonElement.enabledCodes(): Set<String> {
    val values = this as? JsonObject ?: return emptySet()
    return values.entries
        .asSequence()
        .filter { (_, value) -> value.isEnabledSlotOption() }
        .flatMap { (key, _) ->
            sequenceOf(key, key.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_'))
        }
        .filter { it.isNotBlank() }
        .toSet()
}

internal fun JsonElement.primitiveValues(): Map<String, String> {
    val values = this as? JsonObject ?: return emptyMap()
    return values
        .mapNotNull { (key, value) ->
            (value as? JsonPrimitive)?.contentOrNull?.let { key to it }
        }
        .toMap()
}

internal fun JsonElement.isEnabledSlotOption(): Boolean {
    val primitive = this as? JsonPrimitive ?: return false
    primitive.booleanOrNull?.let {
        return it
    }
    primitive.doubleOrNull?.let {
        return it != 0.0
    }
    return primitive.contentOrNull?.equals("true", ignoreCase = true) == true
}

/** RoomUpdate may provide only changed slot-data fields; preserve the Connected snapshot. */
internal fun JsonElement.mergeSlotData(update: JsonElement?): JsonElement {
    if (update == null) return this
    val previous = this as? JsonObject ?: return update
    val changes = update as? JsonObject ?: return update
    return JsonObject(previous + changes)
}
