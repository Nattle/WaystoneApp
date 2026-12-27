package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

abstract class NativeLuaStateContract {
    protected abstract fun createRuntime(): LuaPackRuntime

    private suspend fun withNativeRuntime(block: suspend (LuaPackRuntime) -> Unit) {
        val runtime = createRuntime()
        try {
            block(runtime)
        } finally {
            runtime.close()
        }
    }

    @Test
    fun hintNamesUseTheSameUtf8BytesFromLuaSourceAndPackFiles() = runTest {
        withNativeRuntime { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "@host.lua")
            runtime.registerPackFile("data.txt", "🚀".encodeToByteArray())
            runtime.execute(
                """
                Archipelago.__connected = true
                assert(Archipelago:HintItem('🚀'))
                assert(Archipelago:HintItem(io.open('data.txt'):read('*all')))
                """
                    .trimIndent(),
                "@hints.lua",
            )
            val command = "hint_item\u001ef09f9a80"
            assertEquals(
                "$command\u001f$command",
                runtime.callString("PackSanityDrainArchipelagoCommands", ""),
            )
        }
    }

    @Test
    fun matchesPopTrackerRuntimeStateTransitions() = runTest {
        withNativeRuntime { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                """
                PackSanityDefine('items.json', [[
                    [
                      {"type":"toggle","codes":"host"},
                      {"type":"toggle","codes":"base"},
                      {"type":"consumable","codes":"ammo","max_quantity":9,"initial_quantity":2},
                      {"type":"progressive","codes":"cycle","loop":true,"allow_disabled":false,
                       "stages":[{"codes":"one"},{"codes":"two"}]},
                      {"type":"composite_toggle","item_left":"host","item_right":"base",
                       "images":[{},{"left":true},{"right":true},{"left":true,"right":true}]},
                      {"type":"toggle_badged","codes":"badge","base_item":"base"}
                    ]
                ]], {{'host'},{'base'},{'ammo'},{'cycle'},{'both'},{'badge'}}, {})
                assert(Tracker:AddItems('items.json'))
                PackSanityDefine('locations.json', [[
                    [{"name":"Room","sections":[{"name":"Multi","item_count":3,"hosted_item":"host"}]}]
                ]], {}, {'multi'})
                assert(Tracker:AddLocations('locations.json'))
                exact_watch_arg = nil
                wildcard_watch_arg = nil
                ScriptHost:AddWatchForCode('exact', 'host', function(code) exact_watch_arg = code end)
                ScriptHost:AddWatchForCode('wildcard', '*', function(code) wildcard_watch_arg = code end)

                custom_item = ScriptHost:CreateLuaItem()
                custom_item.Name = 'late_named_custom'
                custom_item.PotentialCodes = {'late_named_custom'}
                custom_item.ItemState = {}
                custom_item.OnLeftClickFunc = function(self) self.ItemState.clicked = true end

                function test_item_state(id)
                    return PackSanityItemStates(id)
                end
                function test_location_state(id)
                    return PackSanityLocationStates(id)
                end
                function test_value(name)
                    if name == 'exact' then return exact_watch_arg or '' end
                    if name == 'wildcard' then return wildcard_watch_arg or '' end
                    if name == 'custom' then return custom_item.ItemState.clicked and '1' or '0' end
                    return ''
                end
                """
                    .trimIndent(),
                "runtime-state-test",
            )

            assertTrue(
                runtime.callString("test_item_state", "ammo").contains("ammo\u001E1\u001E0\u001E2")
            )

            // Non-disableable progressive items expose their raw toggle bit separately
            // from the active stage. Test provider behavior as well as the wire state.
            runtime.execute("PackSanityChangeItemState('cycle', 'primary')", "cycle-next")
            assertEquals(1, runtime.callInteger("PackSanityProviderCountForRule", "two"))
            assertTrue(
                runtime.callString("test_item_state", "cycle").contains("cycle\u001E0\u001E1")
            )
            runtime.execute("PackSanityChangeItemState('cycle', 'primary')", "cycle-loop")
            assertTrue(
                runtime.callString("test_item_state", "cycle").contains("cycle\u001E0\u001E0")
            )

            runtime.execute("PackSanityChangeItemState('both', 'primary')", "composite-left")
            assertTrue(runtime.callString("test_item_state", "host").contains("host\u001E1"))
            assertTrue(runtime.callString("test_item_state", "both").contains("both\u001E1\u001E1"))

            runtime.execute("PackSanityChangeItemState('badge', 'primary')", "badge-base")
            assertTrue(runtime.callString("test_item_state", "base").contains("base\u001E1"))
            runtime.execute("PackSanityChangeItemState('badge', 'secondary')", "badge-toggle")
            assertTrue(runtime.callString("test_item_state", "badge").contains("badge\u001E1"))

            runtime.execute(
                "PackSanityChangeItemState('late_named_custom', 'primary')",
                "custom-click",
            )
            assertEquals("1", runtime.callString("test_value", "custom"))

            runtime.execute(
                "PackSanityChangeItemState('host', 'secondary'); exact_watch_arg=nil; wildcard_watch_arg=nil; " +
                    "PackSanityChangeLocationSectionState('multi', 'primary')",
                "location-clear",
            )
            assertTrue(
                runtime.callString("test_location_state", "multi").contains("multi\u001E3\u001E0")
            )
            assertEquals("host", runtime.callString("test_value", "exact"))
            assertTrue(runtime.callString("test_value", "wildcard").contains("host"))
        }
    }

    @Test
    fun handlesLocationMappingsWithLocationAndHostedItemTargets() = runTest {
        withNativeRuntime { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                """
                PackSanityDefine('items.json', [[
                    [
                      {"type":"toggle","codes":"toggle"},
                      {"type":"progressive","codes":"disabled_progressive","allow_disabled":true,
                       "stages":[{"codes":"stage1"},{"codes":"stage2"}]},
                      {"type":"progressive","codes":"always_enabled_progressive","allow_disabled":false,
                       "stages":[{"codes":"stage1"},{"codes":"stage2"}]}
                    ]
                ]], {{'toggle'},{'disabled_progressive'},{'always_enabled_progressive'}}, {})
                assert(Tracker:AddItems('items.json'))
                PackSanityDefine('locations.json', [[
                    [{"name":"Trigger","sections":[{"name":"Trigger Fake Coin"},{"name":"Trigger Toggle"}]}]
                ]], {}, {'trigger','trigger_toggle'})
                assert(Tracker:AddLocations('locations.json'))

                LOCATION_MAPPING = {
                    [200001] = {'@Trigger/Trigger Fake Coin', 'always_enabled_progressive'},
                    [200002] = {'@Trigger/Trigger Toggle', 'toggle'},
                    [200003] = {'@Trigger/Trigger Missing', 'disabled_progressive'},
                }

                function OnLocation(location_id, location_name)
                    local location_array = LOCATION_MAPPING[location_id]
                    if not location_array or not location_array[1] then return end
                    for _, location in pairs(location_array) do
                        local location_obj = Tracker:FindObjectForCode(location)
                        if location_obj then
                            if location:sub(1, 1) == '@' then
                                location_obj.AvailableChestCount = location_obj.AvailableChestCount - 1
                            elseif location_obj.Type == 'toggle' then
                                location_obj.Active = true
                            elseif location_obj.Type == 'progressive' then
                                if location_obj.Active == true or location == 'always_enabled_progressive' then
                                    location_obj.CurrentStage = location_obj.CurrentStage + 1
                                else
                                    location_obj.Active = true
                                end
                            end
                        end
                    end
                end
                Archipelago:AddLocationHandler('location handler', OnLocation)
                function itemState(id) return PackSanityItemStates(id) end
                function locationState(id) return PackSanityLocationStates(id) end
                """
                    .trimIndent(),
                "cloverpit-location-mapping-test",
            )

            runtime.execute(
                "PackSanityDispatchLocation(200001, 'Trigger Fake Coin')",
                "cloverpit-location-progressive",
            )
            assertTrue(
                runtime
                    .callString("itemState", "always_enabled_progressive")
                    .contains("always_enabled_progressive\u001E0\u001E1")
            )
            assertTrue(
                runtime.callString("locationState", "trigger").contains("trigger\u001E1\u001E0")
            )

            runtime.execute(
                "PackSanityDispatchLocation(200002, 'Trigger Toggle')",
                "cloverpit-location-toggle",
            )
            assertTrue(runtime.callString("itemState", "toggle").contains("toggle\u001E1"))
            assertTrue(
                runtime
                    .callString("locationState", "trigger_toggle")
                    .contains("trigger_toggle\u001E1\u001E0")
            )

            runtime.execute(
                "PackSanityDispatchLocation(200003, 'Trigger Missing')",
                "cloverpit-location-allow-disabled-false",
            )
            assertTrue(
                runtime
                    .callString("itemState", "disabled_progressive")
                    .contains("disabled_progressive\u001E1\u001E1")
            )
        }
    }

    @Test
    fun runsCloverPitProgressiveSkeletonAndDrawerSyncWatches() = runTest {
        withNativeRuntime { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                """
                local definitions, ids = {}, {}
                for _, group in ipairs({{'skeleton', 5}, {'drawer', 4}}) do
                    local name, count = group[1], group[2]
                    local code = 'progressive' .. name
                    local stages = {}
                    for index = 1, count do
                        table.insert(stages, '{"codes":"' .. code .. '"}')
                        table.insert(definitions, '{"type":"toggle","codes":"' .. code .. '_stage' .. index .. '_item"}')
                        table.insert(ids, {name .. index})
                    end
                    table.insert(definitions, '{"type":"progressive","codes":"' .. code .. '","stages":[' .. table.concat(stages, ',') .. ']}')
                    table.insert(ids, {code})
                end
                PackSanityDefine('items.json', '[' .. table.concat(definitions, ',') .. ']', ids, {})
                assert(Tracker:AddItems('items.json'))

                local function skeletonSync(code, value)
                    local prog = Tracker:FindObjectForCode('progressiveskeleton')
                    local vis = {}
                    for index = 1, 5 do
                        vis[index] = Tracker:FindObjectForCode('progressiveskeleton_stage' .. index .. '_item')
                    end
                    if not prog then return end
                    for index = 1, 5 do if not vis[index] then return end end
                    local stage = tonumber(prog.CurrentStage) or 0
                    if not prog.Active or stage <= 0 then
                        for index = 1, 5 do vis[index].Active = false end
                        return
                    end
                    for index = 1, 5 do vis[index].Active = index <= math.min(stage, 5) end
                end

                local function drawerSync(code, value)
                    local prog = Tracker:FindObjectForCode('progressivedrawer')
                    local vis = {}
                    for index = 1, 4 do
                        vis[index] = Tracker:FindObjectForCode('progressivedrawer_stage' .. index .. '_item')
                    end
                    if not prog then return end
                    for index = 1, 4 do if not vis[index] then return end end
                    local stage = tonumber(prog.CurrentStage) or 0
                    if not prog.Active or stage <= 0 then
                        for index = 1, 4 do vis[index].Active = false end
                        return
                    end
                    for index = 1, 4 do vis[index].Active = index <= math.min(stage, 4) end
                end

                ScriptHost:AddWatchForCode('prog skeleton sync', 'progressiveskeleton', skeletonSync)
                ScriptHost:AddWatchForCode('prog drawer sync', 'progressivedrawer', drawerSync)
                function cloverPitItemStates(ids) return PackSanityItemStates(ids) end
                """
                    .trimIndent(),
                "cloverpit-progressive-sync-test",
            )

            runtime.execute(
                "Tracker:FindObjectForCode('progressiveskeleton').Active = true",
                "cloverpit-skeleton-first-item",
            )
            assertTrue(
                runtime
                    .callString("cloverPitItemStates", "skeleton1\u001Fskeleton2")
                    .contains("skeleton1\u001E1\u001E0\u001E0")
            )
            assertTrue(
                runtime
                    .callString("cloverPitItemStates", "skeleton1\u001Fskeleton2")
                    .contains("skeleton2\u001E0\u001E0\u001E0")
            )

            runtime.execute(
                "Tracker:FindObjectForCode('progressiveskeleton').CurrentStage = 3",
                "cloverpit-skeleton-third-item",
            )
            assertTrue(
                runtime
                    .callString(
                        "cloverPitItemStates",
                        "skeleton1\u001Fskeleton2\u001Fskeleton3\u001Fskeleton4",
                    )
                    .contains("skeleton3\u001E1\u001E0\u001E0")
            )
            assertTrue(
                runtime
                    .callString(
                        "cloverPitItemStates",
                        "skeleton1\u001Fskeleton2\u001Fskeleton3\u001Fskeleton4",
                    )
                    .contains("skeleton4\u001E0\u001E0\u001E0")
            )

            runtime.execute(
                "Tracker:FindObjectForCode('progressivedrawer').CurrentStage = 4",
                "cloverpit-drawer-fourth-item",
            )
            assertTrue(
                runtime
                    .callString(
                        "cloverPitItemStates",
                        "drawer1\u001Fdrawer2\u001Fdrawer3\u001Fdrawer4",
                    )
                    .contains("drawer4\u001E1\u001E0\u001E0")
            )

            runtime.execute(
                "Tracker:FindObjectForCode('progressiveskeleton').CurrentStage = 0",
                "cloverpit-skeleton-reset",
            )
            assertTrue(
                runtime
                    .callString("cloverPitItemStates", "skeleton1\u001Fskeleton2\u001Fskeleton3")
                    .contains("skeleton1\u001E0\u001E0\u001E0")
            )
            assertTrue(
                runtime
                    .callString("cloverPitItemStates", "skeleton1\u001Fskeleton2\u001Fskeleton3")
                    .contains("skeleton3\u001E0\u001E0\u001E0")
            )
        }
    }
}
