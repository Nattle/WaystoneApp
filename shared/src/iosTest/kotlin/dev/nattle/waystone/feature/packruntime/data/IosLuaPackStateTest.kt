package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.runtime.IosLuaPackRuntime
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class IosLuaPackStateTest : NativeLuaStateContract() {
    override fun createRuntime() = IosLuaPackRuntime()

    @Test
    fun sectionlessParentsStillWinBeforeSectionsAreResolved() = runTest {
        IosLuaPackRuntime().use { runtime ->
            assertSectionlessParentLookup(runtime)
        }
    }

    @Test
    fun supportsPopTracker036HintLifecycle() = runTest {
        IosLuaPackRuntime().use { assertPopTracker036Hints(it, native = true) }
    }

    @Test
    fun preservesCustomHostedItemStateThroughCallbacks() = runTest {
        IosLuaPackRuntime().use { assertLuaHostedItemSnapshots(it) }
    }
}
