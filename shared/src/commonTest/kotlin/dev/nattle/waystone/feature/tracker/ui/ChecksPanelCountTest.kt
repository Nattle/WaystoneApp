package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.feature.tracker.domain.TrackerCheckGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksFilter
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksView
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksViewState
import kotlin.test.Test
import kotlin.test.assertEquals

class ChecksPanelCountTest {
    @Test
    fun listAndHistoryCountLogicalChecksAcrossRepeatedMapPlacements() {
        val check =
            TrackerCheckViewState(
                id = "10",
                label = "Shared check",
                mapLabel = "West",
                state = TrackerCheckStateViewState.Complete,
            )
        val groups =
            listOf(
                TrackerCheckGroupViewState("west", "West", listOf(check)),
                TrackerCheckGroupViewState("east", "East", listOf(check.copy(mapLabel = "East"))),
            )
        val list = TrackerChecksViewState(mapGroups = groups)
        val history =
            list.copy(
                filter = TrackerChecksFilter(view = TrackerChecksView.History),
                completedChecks = groups.flatMap { it.checks },
            )

        assertEquals(1, list.visibleCheckCount())
        assertEquals(1, history.visibleCheckCount())
    }
}
