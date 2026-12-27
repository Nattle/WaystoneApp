package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class LuaRefreshScopeTest {
    @Test
    fun recordingRuntimeEnforcesScopeOrdering() {
        val runtime = RecordingLuaPackRuntime()
        checkOrdering(runtime)
        assertEquals(listOf("begin:20000", "end", "begin:20000"), runtime.refreshEvents)
    }

    @Test
    fun nativeRuntimeEnforcesScopeOrderingAndBudgetAcrossCalls() {
        val runtime = NativeBridgeLuaPackRuntime()
        runtime.beginRefresh(12000)
        assertFailsWith<IllegalStateException> {
            repeat(50) { runtime.execute("for i=1,2000 do local x=i end", "@budget") }
        }
        assertFailsWith<IllegalStateException> { runtime.execute("a=1", "@exhausted") }
        runtime.endRefresh()
        runtime.execute("a=1", "@recovered")
        checkOrdering(runtime)
    }

    private fun checkOrdering(runtime: LuaPackRuntime) {
        assertFailsWith<IllegalStateException> { runtime.endRefresh() }
        assertFailsWith<IllegalArgumentException> { runtime.beginRefresh(0) }
        runtime.beginRefresh(20000)
        assertFailsWith<IllegalStateException> { runtime.beginRefresh(20000) }
        runtime.endRefresh()
        runtime.beginRefresh(20000)
        runtime.close()
        assertFailsWith<IllegalStateException> { runtime.endRefresh() }
        assertFailsWith<IllegalStateException> { runtime.beginRefresh(20000) }
    }
}
