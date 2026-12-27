package dev.nattle.waystone.feature.packruntime.data

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaHostedItemSnapshotTest {
    @Test
    fun preservesCustomHostedItemStateThroughCallbacks() = runTest {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            assertLuaHostedItemSnapshots(runtime)
        } finally {
            runtime.close()
        }
    }
}
