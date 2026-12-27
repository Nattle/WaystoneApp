package dev.nattle.waystone.feature.packruntime.data

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaPackFrameElapsedTest {
    @Test
    fun frameCallbacksReceiveElapsedSeconds() = runTest {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            assertPopTrackerFrameElapsedSeconds(runtime)
        } finally {
            runtime.close()
        }
    }

    @Test
    fun elapsedTimersSettleBeforeLiveChecksAndRestartOnClear() = runTest {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            assertPopTrackerFrameTimerOrdering(runtime)
        } finally {
            runtime.close()
        }
    }
}
