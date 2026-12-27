package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class PopTrackerHostRegressionTest {
    @Test
    fun countsLateConfiguredProvidersWithoutAnObjectLookupAndReindexesReplacements() = runTest {
        withHost { runtime ->
            runtime.execute(
                """
                late = ScriptHost:CreateLuaItem()
                late.Name = 'Late item'
                late.PotentialCodes = {'late'}
                late.ProvidesCodeFunc = function() return 2 end
                dynamic = ScriptHost:CreateLuaItem()
                dynamic.CanProvideCodeFunc = function(_, code) return code == 'dynamic' end
                dynamic.ProvidesCodeFunc = function() return 3 end
                """
                    .trimIndent(),
                "@test/providers.lua",
            )
            val session = LuaPackSession(runtime)
            assertEquals(2, session.providerCountForCode("late"))
            assertEquals(3, session.providerCountForCode("dynamic"))
            runtime.execute(
                "late.PotentialCodes = {'replacement'}; late:Set('revision', 1)",
                "@test/replace.lua",
            )
            assertEquals(0, session.providerCountForCode("late"))
            assertEquals(2, session.providerCountForCode("replacement"))
            runtime.execute(
                "dynamic.CanProvideCodeFunc = function(_, code) return code == 'changed' end; dynamic:Set('revision', 1)",
                "@test/change.lua",
            )
            assertEquals(0, session.providerCountForCode("dynamic"))
            assertEquals(3, session.providerCountForCode("changed"))
            runtime.execute(
                """
                second = ScriptHost:CreateLuaItem({Name = 'Second', PotentialCodes = {'replacement'}})
                second.ProvidesCodeFunc = function() return 1 end
                late.PotentialCodes = {'replacement'}
                function TestFirstProvider(_) return Tracker:FindObjectForCode('replacement').Name end
                """
                    .trimIndent(),
                "@test/order.lua",
            )
            assertEquals(3, session.providerCountForCode("replacement"))
            assertEquals("Late item", runtime.callString("TestFirstProvider", ""))
        }
    }

    @Test
    fun notifiesOnlyChangedAccessibilityAndPreservesNativeValues() = runTest {
        withHost { runtime ->
            runtime.execute(
                """
                PackSanityDefine('locations.json', [[
                    [{"name":"Room","sections":[{"name":"first","access_rules":["missing"]},
                    {"name":"second","access_rules":["missing"]},{"name":"owned"}]}]
                ]], {}, {'first','second','owned'})
                assert(Tracker:AddLocations('locations.json'))
                assert(not pcall(function() Tracker:FindObjectForCode('@Room/owned').AccessibilityLevel = 3 end))
                notifications = {}
                ScriptHost:AddOnLocationSectionChangedHandler('test', function(location)
                    table.insert(notifications, location.FullID)
                    assert(Tracker:FindObjectForCode('@Room/second').AccessibilityLevel == 6)
                end)
                function TestNotifications(_) return table.concat(notifications, ',') end
                """
                    .trimIndent(),
                "@test/locations.lua",
            )
            val session = LuaPackSession(runtime)
            session.setLocationAccessibility(linkedMapOf("first" to 6, "second" to 6))
            assertEquals("Room/first,Room/second", runtime.callString("TestNotifications", ""))
            session.setLocationAccessibility(mapOf("first" to 6, "second" to 6))
            assertEquals("Room/first,Room/second", runtime.callString("TestNotifications", ""))
            assertEquals(
                6,
                session.locationStates(setOf("owned")).getValue("owned").accessibilityLevel,
            )
            assertEquals(emptyList(), session.drainCallbackErrors())
        }
    }

    @Test
    fun loadsNestedLogicUsingPopTrackerLongReadModes() = runTest {
        withHost(bootstrap = false) { runtime -> assertPopTrackerLongReadModes(runtime) }
    }

    @Test
    fun resolvesLocationSuffixesWithoutLosingExactPathsOrSharedState() = runTest {
        withHost { runtime ->
            runtime.execute(
                """
                PackSanityDefine('first.json', [[
                    [{"name":"Root","children":[{"name":"Region","children":[{"name":"Group","sections":[{"name":"Checks","item_count":3}]}]}]}]
                ]], {}, {'first'})
                assert(Tracker:AddLocations('first.json'))
                PackSanityDefine('second.json', [[
                    [{"name":"Other","children":[{"name":"Region","children":[{"name":"Group","sections":[{"name":"Checks","item_count":2}]}]}]}]
                ]], {}, {'second'})
                assert(Tracker:AddLocations('second.json'))
                local full = Tracker:FindObjectForCode('@Root/Region/Group/Checks')
                assert(Tracker:FindObjectForCode('@Region/Group/Checks').FullID == full.FullID)
                assert(Tracker:FindObjectForCode('@Group/Checks').FullID == full.FullID)
                assert(Tracker:FindObjectForCode('@oup/Checks') == nil)
                assert(Tracker:FindObjectForCode('@Checks') == nil)
                Tracker:FindObjectForCode('@Group/Checks').AvailableChestCount = 1
                assert(full.AvailableChestCount == 1)
                PackSanityDefine('exact.json', [[
                    [{"name":"Group","sections":[{"name":"Checks","item_count":4}]}]
                ]], {}, {'exact'})
                assert(Tracker:AddLocations('exact.json'))
                assert(Tracker:FindObjectForCode('@Group/Checks').ChestCount == 4)
                assert(Tracker:FindObjectForCode('@Region/Group/Checks').FullID == full.FullID)
                PackSanityDefine('first.json', [[
                    [{"name":"Root","children":[{"name":"Region","children":[{"name":"Group","sections":[{"name":"Checks","item_count":5}]}]}]}]
                ]], {}, {'first'})
                assert(Tracker:AddLocations('first.json'))
                assert(Tracker:FindObjectForCode('@Region/Group/Checks').ChestCount == 3)
                assert(Tracker:FindObjectForCode('@Root/Region/Group[1]/Checks').ChestCount == 5)
                """
                    .trimIndent(),
                "@test/location_suffixes.lua",
            )
        }
    }

    @Test
    fun stagedSectionsResolveSuffixesOnlyAfterRegistration() = runTest {
        withHost { runtime ->
            runtime.execute(
                """
                PackSanityDefine('locations/test.json', [[
                    [{"name":"Root","children":[{"name":"Group","sections":[{"name":"Checks","item_count":3}]}]}]
                ]], {}, {'real'})
                assert(Tracker:FindObjectForCode('@Group/Checks') == nil)
                assert(Tracker:AddLocations('locations/test.json'))
                local full = Tracker:FindObjectForCode('@Root/Group/Checks')
                local abbreviated = Tracker:FindObjectForCode('@Group/Checks')
                assert(abbreviated.FullID == full.FullID)
                abbreviated.AvailableChestCount = 1
                assert(full.AvailableChestCount == 1)
                """
                    .trimIndent(),
                "@test/staged_location_suffixes.lua",
            )
        }
    }

    @Test
    fun suffixLookupDoesNotBorrowSectionsFromAnotherParent() = runTest {
        withHost { runtime ->
            runtime.execute(
                """
                PackSanityDefine('exact-parent.json', [[
                    [{"name":"Region","children":[{"name":"Group","sections":[{"name":"Other","item_count":1}]}]}]
                ]], {}, {'exact-parent'})
                assert(Tracker:AddLocations('exact-parent.json'))
                PackSanityDefine('nested-parent.json', [[
                    [{"name":"Root","children":[{"name":"Region","children":[{"name":"Group","sections":[{"name":"Checks","item_count":3}]}]}]}]
                ]], {}, {'nested-parent'})
                assert(Tracker:AddLocations('nested-parent.json'))
                assert(Tracker:FindObjectForCode('@Region/Group/Checks') == nil)
                PackSanityDefine('first-parent.json', [[
                    [{"name":"First","children":[{"name":"Distinct","sections":[{"name":"Other","item_count":2}]}]}]
                ]], {}, {'first-parent'})
                assert(Tracker:AddLocations('first-parent.json'))
                PackSanityDefine('later-parent.json', [[
                    [{"name":"Later","children":[{"name":"Distinct","sections":[{"name":"Checks","item_count":4}]}]}]
                ]], {}, {'later-parent'})
                assert(Tracker:AddLocations('later-parent.json'))
                assert(Tracker:FindObjectForCode('@Distinct/Checks') == nil)
                """
                    .trimIndent(),
                "@test/location_parent_precedence.lua",
            )
        }
    }

    @Test
    fun sectionlessParentsStillWinBeforeSectionsAreResolved() = runTest {
        withHost(bootstrap = false) { runtime -> assertSectionlessParentLookup(runtime) }
    }

    private suspend fun withHost(
        bootstrap: Boolean = true,
        test: suspend (NativeBridgeLuaPackRuntime) -> Unit,
    ) {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            if (bootstrap) runtime.execute(popTrackerHostBootstrap(), "@packsanity/host.lua")
            test(runtime)
        } finally {
            runtime.close()
        }
    }
}
