package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.popTrackerHostBootstrap
import dev.nattle.packsanity.runtime.IosLuaPackRuntime
import dev.nattle.waystone.feature.tracker.domain.assertPopTrackerProviderAuthority
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class IosLuaPackCallbackTest {
    @Test
    fun packOwnsProviderValuesAfterConnectAndFullSyncCanRetractAnItem() = runTest {
        assertPopTrackerProviderAuthority { IosLuaPackRuntime() }
    }

    @Test
    fun callbackFanoutStopsBeforeNativeWorkExceedsAllowance() = runTest {
        assertCallbackFanoutStopsBeforeNativeWork { IosLuaPackRuntime() }
    }

    @Test
    fun mirrorsCanonicalLocationWithoutBorrowingSuffixAccess() = runTest {
        assertPopTrackerLocationAliasPriority { IosLuaPackRuntime() }
    }

    @Test
    fun methodCallsObserveConnectDisconnectAndUnsupportedBackends() = runTest {
        IosLuaPackRuntime().use { runtime -> assertPopTrackerConnectionStates(runtime) }
    }

    @Test
    fun regionDependenciesRefreshAndCannotSustainRemovedAccess() = runTest {
        assertPopTrackerLocationCycles { IosLuaPackRuntime() }
    }

    @Test
    fun frameCallbacksReceiveElapsedSeconds() = runTest {
        IosLuaPackRuntime().use { runtime -> assertPopTrackerFrameElapsedSeconds(runtime) }
    }

    @Test
    fun elapsedTimersSettleBeforeLiveChecksAndRestartOnClear() = runTest {
        IosLuaPackRuntime().use { runtime -> assertPopTrackerFrameTimerOrdering(runtime) }
    }

    @Test
    fun batchesArchipelagoFramesAndRuleSnapshotsInTheNativeRuntime() = runTest {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                "frame_count=0; " +
                    "ScriptHost:AddOnFrameHandler('test', function() frame_count=frame_count+1 end); " +
                    "function frameCount(_) return frame_count end; " +
                    "function CanAccess(room) return room == 'Room' and 2 or 0 end",
                "batch-test",
            )
            val session = LuaPackSession(runtime)
            session.setProviderCounts(mapOf("TreesTotal" to 3))

            session.beginArchipelagoEventBatch()
            session.dispatchClear(JsonObject(emptyMap()))
            session.dispatchClear(JsonObject(emptyMap()))

            assertEquals(0, runtime.callInteger("frameCount", ""))
            session.finishArchipelagoEventBatch()
            assertEquals(1, runtime.callInteger("frameCount", ""))
            assertEquals(
                mapOf($$"$CanAccess|Room" to 2, "TreesTotal" to 3),
                session.ruleValues(setOf($$"$CanAccess|Room"), setOf("TreesTotal")),
            )
        }
    }

    @Test
    fun isolatesCustomItemPropertyChangedFailures() = runTest {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                """
                custom_item = ScriptHost:CreateLuaItem()
                custom_item.ItemState = {}
                custom_item.PropertyChangedFunc = function(item, _, _)
                    if item:Get("count_max") == nil then error("count_max is not set") end
                end
                custom_item:Set("CurrentStage", 0)
                custom_item:Set("count_max", 5)

                function custom_item_count(_) return custom_item:Get("count_max") end
                function custom_item_callback_errors(_) return PackSanityDrainCallbackErrors() end
                """
                    .trimIndent(),
                "custom-item-property-changed-test",
            )

            assertEquals(5, runtime.callInteger("custom_item_count", ""))
            assertTrue(runtime.callString("custom_item_callback_errors", "").contains("count_max"))
        }
    }

    @Test
    fun fallsBackToZeroForFailedRulesAndKeepsMissingObjectsNil() = runTest {
        IosLuaPackRuntime().use { runtime ->
            runtime.execute(popTrackerHostBootstrap(), "poptracker-host-test")
            runtime.execute(
                """
                function broken_rule(_) error("rule failed") end
                function missing_object(_) return Tracker:FindObjectForCode("missing") == nil and 1 or 0 end
                """
                    .trimIndent(),
                "rule-fallback-test",
            )

            val session = LuaPackSession(runtime)
            val brokenRule = $$"$broken_rule"
            assertEquals(0, session.evaluateAccessRuleValue(brokenRule))
            assertEquals(mapOf(brokenRule to 0), session.ruleValues(setOf(brokenRule), emptySet()))
            assertEquals(1, runtime.callInteger("missing_object", ""))
            assertTrue(
                runtime.callString("PackSanityDrainCallbackErrors", "").contains("rule failed")
            )
        }
    }
}
