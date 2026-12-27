package dev.nattle.waystone.core.logging

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Local diagnostics of rendered state, never commands or user-supplied text. */
@Composable
internal fun UiStateEvent(event: String, fields: JsonObject) {
    val logger = remember { createPlatformLogger() }
    LaunchedEffect(event, fields) { logger.info(uiStateMessage(event, fields)) }
}

internal const val UI_STATE_PREFIX = "WAYSTONE_UI "

internal fun uiStateMessage(event: String, fields: JsonObject): String =
    UI_STATE_PREFIX +
        buildJsonObject {
            put("version", 1)
            put("event", event)
            put("state", fields)
        }
