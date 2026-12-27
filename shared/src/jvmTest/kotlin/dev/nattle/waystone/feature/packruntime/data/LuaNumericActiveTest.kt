package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaNumericActiveTest {
    @Test
    fun integerActiveAssignmentsMatchPopTrackerWithoutChangingLuaTruthinessForOtherValues() =
        runTest {
            val runtime = NativeBridgeLuaPackRuntime()
            try {
                runtime.execute(popTrackerHostBootstrap(), "@packsanity/poptracker_host.lua")
                runtime.execute(
                    """
                    PackSanityDefine('items.json', [[ [{"type":"toggle","codes":"switch"}] ]], {{'switch','switch/'}}, {})
                    assert(Tracker:AddItems('items.json'))
                    local item = assert(Tracker:FindObjectForCode('switch'))
                    item.Active = 1
                    assert(item.Active and Tracker:ProviderCountForCode('switch') == 1)
                    item.Active = 0
                    assert(not item.Active and Tracker:ProviderCountForCode('switch') == 0)
                    item.Active = -1
                    assert(not item.Active)
                    item.Active = 2
                    assert(item.Active)
                    item.Active = false
                    assert(not item.Active)
                    item.Active = 0.0
                    assert(item.Active) -- Lua float zero remains truthy in upstream lua_toboolean.
                    item.Active = ''
                    assert(item.Active)
                    item.Active = nil
                    assert(not item.Active)
                    """
                        .trimIndent(),
                    "@verification/numeric_active.lua",
                )
            } finally {
                runtime.close()
            }
        }
}
