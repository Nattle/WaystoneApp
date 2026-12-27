package dev.nattle.waystone.feature.tracker.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class TrackerCombinerTest : TrackerCombinerTestFixture() {
    @Test
    fun emitsInitialAndStartedState() = runTest {
        val states = combiner.interact(flowOf(TrackerAction.AppStarted)).toList()

        assertEquals(2, states.size)
        assertTrue(states.last().started)
        assertNull(states.last().visibleError)
    }
}
