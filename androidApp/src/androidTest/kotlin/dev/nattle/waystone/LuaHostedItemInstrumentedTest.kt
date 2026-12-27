package dev.nattle.waystone

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LuaHostedItemInstrumentedTest {
    @Test
    fun snapshotsCustomHostedItemCompletionAfterStorageAndClearCallbacks() = runBlocking {
        val files =
            mapOf(
                "manifest.json" to """{"name":"Hosted item test","package_uid":"hosted-test"}""",
                "scripts/init.lua" to
                    """
                    local item = ScriptHost:CreateLuaItem()
                    item.Name = 'Door' .. string.char(30) .. 'destination'
                    item.CanProvideCodeFunc = function(_, code) return code == 'door' end
                    item.ProvidesCodeFunc = function(self) return self:Get('paired') == true and 1 or 0 end
                    Archipelago:AddRetrievedHandler('pair', function(_, value) item:Set('paired', value) end)
                    Archipelago:AddClearHandler('reset', function(_) item:Set('paired', false) end)
                    """
                        .trimIndent(),
            )
        val archive =
            object : PackageArchive {
                override val displayName = "hosted-item-test.zip"

                override suspend fun listEntries() = files.map { (path, value) ->
                    PackageArchiveEntry(path, false, value.encodeToByteArray().size.toLong())
                }

                override suspend fun readText(path: String, variantUid: String?) = files[path]

                override suspend fun readBytes(path: String, variantUid: String?) =
                    files[path]?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) = path in files
            }
        val session = LuaPackRuntimeLoader { NativeLuaPackRuntime() }.load(archive).getOrThrow()
        try {
            assertFalse(session.hostedItems(setOf("door")).getValue("door").providesCode)
            session.dispatchRetrieved("visited", JsonPrimitive(true))
            val item = session.hostedItems(setOf("door")).getValue("door")
            assertEquals("Door destination", item.name)
            assertTrue("An assigned hosted item must provide its code", item.providesCode)
            session.dispatchClear(JsonObject(emptyMap()))
            assertFalse(session.hostedItems(setOf("door")).getValue("door").providesCode)
        } finally {
            session.close()
        }
    }
}
