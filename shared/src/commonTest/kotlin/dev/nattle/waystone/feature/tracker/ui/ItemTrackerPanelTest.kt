package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerImageModifier
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ItemTrackerPanelTest {
    @Test
    fun negativeMarginsDoNotFreezeCellsWithoutEnabledBands() {
        val cell =
            dev.nattle.waystone.feature.tracker.domain.TrackerItemGridCellViewState(
                x = -2,
                y = -2,
                width = 44,
                height = 44,
                background = null,
                item = null,
            )
        val grid =
            dev.nattle.waystone.feature.tracker.domain.TrackerItemGridViewState(
                width = 440,
                height = 440,
                cells = listOf(cell),
            )
        assertFalse(grid.isColumnFrozen(cell))
        assertFalse(grid.isRowFrozen(cell))
        assertEquals(1, grid.visibleCells(0f, 0f, 100f, 100f).size)
        assertTrue(grid.visibleCells(100f, 0f, 100f, 100f).isEmpty())
        assertTrue(grid.visibleCells(0f, 100f, 100f, 100f).isEmpty())
        assertTrue(grid.copy(frozenColumnsWidth = 36).isColumnFrozen(cell))
        assertFalse(grid.copy(frozenColumnsWidth = 36).isRowFrozen(cell))
        assertTrue(grid.copy(frozenRowsHeight = 36).isRowFrozen(cell))
        assertFalse(grid.copy(frozenRowsHeight = 36).isColumnFrozen(cell))
    }

    @Test
    fun virtualGridRetainsFrozenLabelsAndCullsOffscreenCells() {
        val cells =
            (0 until 100).flatMap { row ->
                (0 until 100).map { col ->
                    dev.nattle.waystone.feature.tracker.domain.TrackerItemGridCellViewState(
                        x = col * 36,
                        y = row * 36,
                        width = 26,
                        height = 26,
                        background = null,
                        item = null,
                    )
                }
            }
        val grid =
            dev.nattle.waystone.feature.tracker.domain.TrackerItemGridViewState(
                width = 3600,
                height = 3600,
                cells = cells,
                frozenColumnsWidth = 108,
                frozenRowsHeight = 36,
            )
        val visible = grid.visibleCells(360f, 360f, 360f, 360f).map { it.value }
        assertTrue(visible.size <= 100)
        assertTrue(visible.any { it.x == 0 && it.y == 0 })
        assertTrue(visible.any { it.x == 0 && it.y == 396 })
        assertTrue(visible.any { it.y == 0 && it.x == 504 })
        assertFalse(visible.any { it.x == 360 && it.y == 360 })
        assertFalse(visible.any { it.x == 3500 || it.y == 3500 })
    }

    @Test
    fun saturationHonorsAverageAndBt601ColorSpaces() {
        val average = TrackerImageModifier.Filter("saturation", listOf("0")).toColorMatrix()!!
        val bt601 =
            TrackerImageModifier.Filter("saturation", listOf("0", "bt601")).toColorMatrix()!!

        assertEquals(1f / 3f, average[0, 0], absoluteTolerance = 0.0001f)
        assertEquals(1f / 3f, average[0, 1], absoluteTolerance = 0.0001f)
        assertEquals(0.21f, bt601[0, 0], absoluteTolerance = 0.0001f)
        assertEquals(0.72f, bt601[0, 1], absoluteTolerance = 0.0001f)
        assertEquals(0.07f, bt601[0, 2], absoluteTolerance = 0.0001f)
    }

    @Test
    fun missingFilterAmountsUsePopTrackerDefaults() {
        val brightness = TrackerImageModifier.Filter("brightness").toColorMatrix()!!
        val saturation = TrackerImageModifier.Filter("saturation").toColorMatrix()!!

        assertEquals(0.5f, brightness[0, 0], absoluteTolerance = 0.0001f)
        assertEquals(2f / 3f, saturation[0, 0], absoluteTolerance = 0.0001f)
        assertEquals(1f / 6f, saturation[0, 1], absoluteTolerance = 0.0001f)
    }

    @Test
    fun parsesPopTrackerRgbAndArgbOverlayBackgrounds() {
        assertEquals(Color(0x11, 0x22, 0x33, 0xff), "#112233".toPackColor())
        assertEquals(Color(0x11, 0x22, 0x33, 0x80), "#80112233".toPackColor())
        assertEquals(null, "".toPackColor())
    }

    @Test
    fun mapsOverlayAlignmentWithRightAsTheDefault() {
        assertEquals(Alignment.BottomStart, item(overlayAlign = "left").overlayAlignment())
        assertEquals(Alignment.BottomCenter, item(overlayAlign = "center").overlayAlignment())
        assertEquals(Alignment.BottomEnd, item(overlayAlign = "right").overlayAlignment())
        assertEquals(Alignment.BottomEnd, item(overlayAlign = null).overlayAlignment())
    }

    @Test
    fun appliesPopTrackerMagentaColorKeyOnlyWhenAMagentaCornerIsPresent() {
        assertTrue(
            appliesPopTrackerMagentaColorKey(
                pixels = intArrayOf(0xFFFF00FF.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt(), 0),
                width = 2,
                height = 2,
            )
        )
        assertFalse(
            appliesPopTrackerMagentaColorKey(
                pixels =
                    intArrayOf(
                        0xFF000000.toInt(),
                        0xFF000000.toInt(),
                        0xFF000000.toInt(),
                        0xFF000000.toInt(),
                        0xFFFF00FF.toInt(),
                        0xFF000000.toInt(),
                        0xFF000000.toInt(),
                        0xFF000000.toInt(),
                        0xFF000000.toInt(),
                    ),
                width = 3,
                height = 3,
            )
        )
    }

    private fun item(overlayAlign: String?) =
        TrackerItemViewState(
            id = "item",
            label = "Item",
            status = "Item".asUiText(),
            imagePath = null,
            imageBytes = null,
            isActive = true,
            applyDisabledImageFilter = false,
            overlayAlign = overlayAlign,
        )
}
