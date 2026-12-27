package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import kotlin.test.assertEquals

internal suspend fun assertPopTrackerConnectionStates(runtime: LuaPackRuntime) {
    runtime.execute(popTrackerHostBootstrap(), "@packsanity/poptracker_host.lua")
    runtime.execute(
        """
        assert(AutoTracker:GetConnectionState('AP') == 0)
        Archipelago.__connected = true
        assert(AutoTracker:GetConnectionState('AP') == 3, 'method ignores connected AP')
        assert(AutoTracker.GetConnectionState('AP') == 3)
        assert(AutoTracker:GetConnectionState('SNES') == 0)
        Archipelago.__connected = false
        assert(AutoTracker:GetConnectionState('AP') == 0)
        """
            .trimIndent(),
        "@verification/connection_states.lua",
    )
    assertEquals("", runtime.callString("PackSanityDrainCallbackErrors", ""))
}
