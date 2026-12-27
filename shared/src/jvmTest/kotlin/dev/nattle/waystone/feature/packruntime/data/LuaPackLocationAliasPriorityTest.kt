package dev.nattle.waystone.feature.packruntime.data

import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class LuaPackLocationAliasPriorityTest {
    @Test
    fun mirrorsCanonicalLocationWithoutBorrowingSuffixAccess() = runTest {
        assertPopTrackerLocationAliasPriority {
            NativeBridgeLuaPackRuntime()
        }
    }
}
