package dev.nattle.waystone

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packruntime.data.LuaArchipelagoCommand
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PopTracker036InstrumentedTest {
    @Test
    fun nativeFramesDeliverElapsedSeconds() = runBlocking {
        val files =
            mapOf(
                "manifest.json" to """{"name":"Frame contract","package_uid":"frame_contract"}""",
                "scripts/init.lua" to
                    """
                    frame_elapsed = -1
                    ScriptHost:AddOnFrameHandler('elapsed', function(elapsed)
                        assert(type(elapsed) == 'number' and elapsed >= 0)
                        frame_elapsed = elapsed
                    end)
                    function frame_milliseconds(_) return math.floor(frame_elapsed * 1000) end
                    """
                        .trimIndent(),
            )
        val archive =
            object : PackageArchive {
                override val displayName = "frame-contract.zip"

                override suspend fun listEntries() = files.map { (path, text) ->
                    PackageArchiveEntry(path, false, text.encodeToByteArray().size.toLong())
                }

                override suspend fun readText(path: String, variantUid: String?) = files[path]

                override suspend fun readBytes(path: String, variantUid: String?) =
                    files[path]?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) = path in files
            }
        val runtime = NativeLuaPackRuntime()
        val session = LuaPackRuntimeLoader { runtime }.load(archive).getOrThrow()
        try {
            assertTrue(session.drainCallbackErrors().isEmpty())
            runtime.execute("PackSanityRunFrame(1.25)", "frame-contract")
            assertEquals(1250, runtime.callInteger("frame_milliseconds", ""))
            session.runFrame()
            assertTrue(runtime.callInteger("frame_milliseconds", "") >= 0)
            assertTrue(session.drainCallbackErrors().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun nativeLua549QueuesHintsWithoutSpecialPackFlagsAndDiscardsOnDisconnect() = runBlocking {
        val files =
            mapOf(
                "manifest.json" to """{"name":"036","package_uid":"036"}""",
                "scripts/init.lua" to
                    """
                    assert(__packsanity_lua_release == 'Lua 5.4.9')
                    assert(not Archipelago:HintItem('offline'))
                    Archipelago:AddClearHandler('036', function(_)
                        assert(Archipelago:HintItem('Moon Pearl'))
                        assert(Archipelago:HintLocation('Café🚀' .. string.char(30,31,0) .. 'Chest'))
                    end)
                    """
                        .trimIndent(),
            )
        val archive =
            object : PackageArchive {
                override val displayName = "036.zip"

                override suspend fun listEntries() = files.map { (path, text) ->
                    PackageArchiveEntry(path, false, text.encodeToByteArray().size.toLong())
                }

                override suspend fun readText(path: String, variantUid: String?) = files[path]

                override suspend fun readBytes(path: String, variantUid: String?) =
                    files[path]?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) = path in files
            }
        val session = LuaPackRuntimeLoader { NativeLuaPackRuntime() }.load(archive).getOrThrow()
        try {
            session.updateArchipelagoIdentity(
                1,
                0,
                "seed",
                emptyMap(),
                emptyMap(),
                emptySet(),
                emptySet(),
            )
            session.dispatchClear(kotlinx.serialization.json.JsonObject(emptyMap()))
            assertEquals(
                listOf(
                    LuaArchipelagoCommand.Hint("!hint Moon Pearl"),
                    LuaArchipelagoCommand.Hint("!hint_location Café🚀\u001e\u001f\u0000Chest"),
                ),
                session.drainArchipelagoCommands(),
            )
            session.dispatchClear(kotlinx.serialization.json.JsonObject(emptyMap()))
            session.clearArchipelagoIdentity()
            assertTrue(session.drainArchipelagoCommands().isEmpty())
        } finally {
            session.close()
        }
    }

    @Test
    fun nativeLocationLookupHonorsSectionlessParents() = runBlocking {
        val files =
            mapOf(
                "manifest.json" to """{"name":"Parents","package_uid":"parents"}""",
                "locations/checks.json" to
                    """[
                {"name":"Group"},
                {"name":"Root","children":[{"name":"Group","sections":[{"name":"Checks","item_count":1}]}]},
                {"name":"First","children":[{"name":"Distinct"}]},
                {"name":"Later","children":[{"name":"Distinct","sections":[{"name":"Checks","item_count":2}]}]}
            ]""",
                "scripts/init.lua" to
                    """
                    Tracker:AddLocations('locations/checks.json')
                    function parentPrecedence()
                        return Tracker:FindObjectForCode('@Group/Checks') == nil
                            and Tracker:FindObjectForCode('@Distinct/Checks') == nil
                            and Tracker:FindObjectForCode('@Root/Group/Checks').AvailableChestCount == 1
                            and Tracker:FindObjectForCode('@Later/Distinct/Checks').AvailableChestCount == 2
                    end
                    """
                        .trimIndent(),
            )
        val archive =
            object : PackageArchive {
                override val displayName = "parents.zip"

                override suspend fun listEntries() = files.map { (path, text) ->
                    PackageArchiveEntry(path, false, text.encodeToByteArray().size.toLong())
                }

                override suspend fun readText(path: String, variantUid: String?) = files[path]

                override suspend fun readBytes(path: String, variantUid: String?) =
                    files[path]?.encodeToByteArray()

                override suspend fun exists(path: String, variantUid: String?) = path in files
            }
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { NativeLuaPackRuntime() },
                )
                .load(archive, "standard")
                .getOrThrow()
        try {
            assertTrue(loaded.luaSession.evaluateAccessRule("${'$'}parentPrecedence"))
        } finally {
            loaded.luaSession.close()
        }
    }
}
