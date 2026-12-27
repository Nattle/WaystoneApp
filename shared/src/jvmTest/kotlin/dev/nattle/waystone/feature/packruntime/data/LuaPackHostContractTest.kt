package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import kotlin.test.Test

class LuaPackHostContractTest {
    @Test
    fun exposesRequiredKnownPackHostApiContracts() =
        kotlinx.coroutines.test.runTest {
            val runtime = NativeBridgeLuaPackRuntime()
            try {
                runtime.execute(popTrackerHostBootstrap(), "@packsanity/poptracker_host.lua")
                runtime.execute(
                    """
                    local function methods(owner, names)
                        for method in names:gmatch("%S+") do
                            assert(type(owner[method]) == 'function', method)
                        end
                    end
                    assert(PopVersion == '0.36.0')
                    local item = ScriptHost:CreateLuaItem()
                    methods(Tracker, "AddItems AddMaps AddLocations AddLayouts AddClasses ProviderCountForCode FindObjectForCode UiHint OpenLink")
                    methods(ScriptHost, "LoadScript AddMemoryWatch RemoveMemoryWatch AddVariableWatch RemoveVariableWatch AddWatchForCode RemoveWatchForCode CreateLuaItem AddOnFrameHandler RemoveOnFrameHandler AddOnLocationSectionChangedHandler RemoveOnLocationSectionChangedHandler RemoveOnLocationSectionHandler RunScriptAsync RunStringAsync AsyncProgress")
                    methods(Archipelago, "AddClearHandler AddItemHandler AddLocationHandler AddScoutHandler AddBouncedHandler AddRetrievedHandler AddSetReplyHandler Get SetNotify LocationChecks LocationScouts StatusUpdate GetPlayerAlias GetPlayerGame GetItemName GetLocationName")
                    methods(item, "SetOverlay SetOverlayColor SetOverlayBackground SetOverlayFontSize SetOverlayAlign")
                    methods(AutoTracker, "ReadU8 ReadU16 ReadU24 ReadU32 ReadVariable GetConnectionState")
                    assert(not Tracker.BulkUpdate and not Tracker.AllowDeferredLogicUpdate)
                    item:Set("property", 42)
                    assert(item:Get("property") == 42)
                    assert(type(os.time()) == 'number')
                    assert(os.date('!%Y-%m-%d', 0) == '1970-01-01')
                    """
                        .trimIndent(),
                    "@test/host_contract.lua",
                )
            } finally {
                runtime.close()
            }
        }
}
