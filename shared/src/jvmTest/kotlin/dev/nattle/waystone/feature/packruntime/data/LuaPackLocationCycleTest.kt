package dev.nattle.waystone.feature.packruntime.data

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaPackLocationCycleTest {
    @Test
    fun callbackFanoutStopsBeforeNativeWorkExceedsAllowance() = runTest {
        assertCallbackFanoutStopsBeforeNativeWork {
            NativeBridgeLuaPackRuntime()
        }
    }

    @Test
    fun callbackDependenciesSettleInOneRefresh() = runTest {
        assertCallbackDependenciesSettle {
            NativeBridgeLuaPackRuntime()
        }
    }

    @Test
    fun regionDependenciesRefreshAndCannotSustainRemovedAccess() = runTest {
        assertPopTrackerLocationCycles {
            NativeBridgeLuaPackRuntime()
        }
    }
}
