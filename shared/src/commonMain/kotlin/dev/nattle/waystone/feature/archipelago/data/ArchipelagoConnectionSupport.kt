package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun String.toWebSocketUrl(): String {
    val trimmed = trim()
    return when {
        trimmed.startsWith("wss://") -> trimmed
        trimmed.startsWith("ws://") && trimmed.isOfficialArchipelagoHost() ->
            trimmed.replaceFirst("ws://", "wss://")
        trimmed.startsWith("ws://") -> trimmed
        trimmed.startsWith("http://") && trimmed.isOfficialArchipelagoHost() ->
            trimmed.replaceFirst("http://", "wss://")
        trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "ws://")
        trimmed.startsWith("https://") -> trimmed.replaceFirst("https://", "wss://")
        trimmed.isOfficialArchipelagoHost() -> "wss://$trimmed"
        else -> "ws://$trimmed"
    }
}

private fun String.isOfficialArchipelagoHost(): Boolean =
    substringAfter("://")
        .substringBefore("/")
        .substringBefore(":")
        .equals("archipelago.gg", ignoreCase = true)

internal fun ArchipelagoConnectRequest.stableUuid(): String =
    "waystone-${serverUri}-${slotName}".lowercase().replace(Regex("[^a-z0-9-]+"), "-").trim('-')

internal fun ArchipelagoConnectRequest.progressIdentity(): String =
    "${serverUri.trim().lowercase()}\u001F${slotName.trim().lowercase()}"

internal fun String.packetSummary(): String = runCatching {
    when (val element = PopJson.parseToJsonElement(this)) {
        is JsonArray -> {
            val commands = element.mapNotNull { packet ->
                (packet as? JsonObject)?.get("cmd")?.jsonPrimitive?.contentOrNull
            }
            if (commands.isNotEmpty()) {
                "packet: ${commands.joinToString()}"
            } else {
                "packet (${length} bytes)"
            }
        }
        is JsonObject ->
            element["cmd"]?.jsonPrimitive?.contentOrNull?.let { "packet: $it" }
                ?: "packet (${length} bytes)"
        else -> "packet (${length} bytes)"
    }
}
    .getOrElse { "text frame (${length} bytes)" }

internal fun Throwable.connectionFailureMessage(): String =
    generateSequence(this) { it.cause }
        .map { error -> error.message ?: error::class.simpleName ?: "unknown error" }
        .distinct()
        .joinToString(" / ")
