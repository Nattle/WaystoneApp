package dev.nattle.waystone.core.logging

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class UiStateEventTest {
    @Test
    fun recordsAreVersionedSingleLineJsonWithTypedState() {
        val fields = buildJsonObject {
            put("source", "owner/pack\"name\n")
            put("cached", false)
            put("maps", 3)
        }
        val message = uiStateMessage("catalog_source", fields)
        assertFalse(message.contains('\n'))
        val record = Json.parseToJsonElement(message.removePrefix(UI_STATE_PREFIX)).jsonObject
        assertEquals("1", record.getValue("version").jsonPrimitive.content)
        assertEquals("catalog_source", record.getValue("event").jsonPrimitive.content)
        assertEquals(fields, record.getValue("state"))
    }
}
