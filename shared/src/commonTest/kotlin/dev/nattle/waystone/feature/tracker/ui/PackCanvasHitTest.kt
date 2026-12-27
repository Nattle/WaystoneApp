package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGridCellViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGridViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import kotlin.test.Test
import kotlin.test.assertEquals

class PackCanvasHitTest {
    @Test
    fun overlappingLayersAreReachableInDepthOrderAndRepeatedObjectsAreDeduplicated() {
        fun cell(id: String, depth: Int, x: Int = 0) =
            TrackerItemGridCellViewState(
                x = x,
                y = 0,
                width = 100,
                height = 100,
                background = null,
                depth = depth,
                item =
                    TrackerItemViewState(
                        id = id,
                        label = id,
                        status = id.asUiText(),
                        imagePath = null,
                        imageBytes = null,
                        isActive = true,
                        applyDisabledImageFilter = false,
                    ),
            )
        val grid =
            TrackerItemGridViewState(
                200,
                100,
                listOf(
                    cell("background", 0),
                    cell("a", 1),
                    cell("b", 1),
                    cell("b", 2),
                    cell("other", 3, 100),
                ),
                isCanvas = true,
            )
        assertEquals(listOf("b", "a", "background"), grid.canvasItemsAt(50f, 50f).map { it.id })
        assertEquals(listOf("other"), grid.canvasItemsAt(100f, 50f).map { it.id })
        assertEquals(emptyList(), grid.canvasItemsAt(200f, 50f))
    }
}
