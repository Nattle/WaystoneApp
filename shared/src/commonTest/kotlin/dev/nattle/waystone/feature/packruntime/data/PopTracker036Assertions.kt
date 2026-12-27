package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaArchipelagoCommand
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The same hint contract runs on the process host, Android JNI and iOS interop. */
internal suspend fun assertPopTracker036Hints(runtime: LuaPackRuntime, native: Boolean = false) {
    if (native)
        runtime.execute("assert(__packsanity_lua_release == 'Lua 5.4.9')", "@036/version.lua")
    runtime.execute(popTrackerHostBootstrap(), "@036/host.lua")
    runtime.execute(
        """
        assert(Archipelago:HintItem('offline') == false)
        assert(Archipelago:HintLocation('pre-slot') == false)
        Archipelago.__connected = true
        assert(Archipelago:HintItem({}) == false)
        assert(Archipelago:HintLocation(nil) == false)
        assert(Archipelago:HintItem('Moon Pearl') == true)
        assert(Archipelago:HintLocation('Café🚀' .. string.char(30,31,0) .. 'Chest') == true)
        assert(Archipelago:HintItem(1234) == true)
        assert(Archipelago:HintItem('Moon Pearl') == true)
        """
            .trimIndent(),
        "@036/hints.lua",
    )
    val session = LuaPackSession(runtime)
    assertEquals(
        listOf(
            LuaArchipelagoCommand.Hint("!hint Moon Pearl"),
            LuaArchipelagoCommand.Hint("!hint_location Café🚀\u001e\u001f\u0000Chest"),
            LuaArchipelagoCommand.Hint("!hint 1234"),
            LuaArchipelagoCommand.Hint("!hint Moon Pearl"),
        ),
        session.drainArchipelagoCommands(),
    )
    assertTrue(session.drainArchipelagoCommands().isEmpty())
    runtime.execute(
        "Archipelago:HintItem('discard'); Archipelago:Get('keep')",
        "@036/disconnect.lua",
    )
    session.clearArchipelagoIdentity()
    assertEquals(listOf(LuaArchipelagoCommand.Get("keep")), session.drainArchipelagoCommands())
    runtime.execute(
        "assert(not Archipelago:HintItem('offline')); Archipelago.__connected=true; Archipelago:HintLocation('new')",
        "@036/reconnect.lua",
    )
    assertEquals(
        listOf(LuaArchipelagoCommand.Hint("!hint_location new")),
        session.drainArchipelagoCommands(),
    )
}
