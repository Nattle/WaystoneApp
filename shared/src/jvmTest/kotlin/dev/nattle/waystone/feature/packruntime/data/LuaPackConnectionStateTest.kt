package dev.nattle.waystone.feature.packruntime.data

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaPackConnectionStateTest {
    @Test
    fun methodCallsObserveConnectDisconnectAndUnsupportedBackends() = runTest {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            assertPopTrackerConnectionStates(runtime)
        } finally {
            runtime.close()
        }
    }
}
