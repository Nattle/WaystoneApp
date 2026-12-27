package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal suspend fun assertLuaHostedItemSnapshots(runtime: LuaPackRuntime) {
    runtime.execute(popTrackerHostBootstrap(), "@hosted-item-test/host.lua")
    runtime.execute(
        """
        local item = ScriptHost:CreateLuaItem()
        item.Name = 'Door' .. string.char(30) .. 'destination'
        item.CanProvideCodeFunc = function(_, code) return code == 'door' end
        item.ProvidesCodeFunc = function(self) return self:Get('paired') == true and 1 or 0 end
        Archipelago:AddRetrievedHandler('pair', function(_, value) item:Set('paired', value) end)
        Archipelago:AddClearHandler('reset', function(_) item:Set('paired', false) end)
        """
            .trimIndent(),
        "@hosted-item-test/item.lua",
    )
    val session = LuaPackSession(runtime)
    assertFalse(session.hostedItems(setOf("door")).getValue("door").providesCode)
    session.dispatchRetrieved("visited", JsonPrimitive(true))
    // Lua gsub returns both the cleaned string and a replacement count. Only the cleaned
    // string belongs in the six-field wire record, including when it is the final field.
    val fields = runtime.callString("PackSanityHostedItems", "door").split('\u001e')
    assertEquals(6, fields.size)
    assertEquals("1", fields.last())
    val item = session.hostedItems(setOf("door")).getValue("door")
    assertEquals("Door destination", item.name)
    assertTrue(item.providesCode)
    session.dispatchClear(JsonObject(emptyMap()))
    assertFalse(session.hostedItems(setOf("door")).getValue("door").providesCode)
}
