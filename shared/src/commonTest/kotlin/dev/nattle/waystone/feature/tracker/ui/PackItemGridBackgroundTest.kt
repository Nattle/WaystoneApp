package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemGridBackground
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGridCellViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGridViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PackItemGridBackgroundTest {
    @Test
    fun translucentWidgetBackgroundIsNotRepaintedUnderOrdinaryCells() {
        val cell = TrackerItemGridCellViewState(5, 5, 32, 32, "80FF0000", null)
        val grid =
            TrackerItemGridViewState(
                width = 84,
                height = 42,
                cells = listOf(cell),
                backgrounds = listOf(TrackerItemGridBackground(0, 0, 84, 42, "80FF0000")),
            )
        assertNull(grid.pinnedCellBackground(cell))
        // Negative margins do not make a cell pinned.
        assertNull(grid.pinnedCellBackground(cell.copy(x = -2, y = -2)))
    }

    @Test
    fun pinnedCellsRepaintTheirBackgroundOverTheOpaqueBands() {
        val cell = TrackerItemGridCellViewState(5, 5, 32, 32, "80FF0000", null)
        val grid = TrackerItemGridViewState(width = 84, height = 84, cells = listOf(cell))
        for (pinned in
            listOf(
                grid.copy(frozenColumnsWidth = 42),
                grid.copy(frozenRowsHeight = 42),
                grid.copy(frozenColumnsWidth = 42, frozenRowsHeight = 42),
            )) {
            assertEquals("80FF0000".toPackColor(), pinned.pinnedCellBackground(cell))
            assertNull(pinned.pinnedCellBackground(cell.copy(x = 47, y = 47)))
        }
    }
}
