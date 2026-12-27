package dev.nattle.waystone.feature.packruntime.data

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class PopTracker036HostTest {
    @Test
    fun preservesHintArgumentsAndEphemeralLifecycle() = runTest {
        val runtime = NativeBridgeLuaPackRuntime()
        try {
            assertPopTracker036Hints(runtime)
        } finally {
            runtime.close()
        }
    }
}
