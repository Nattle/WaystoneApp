package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerOrientation
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.waystone.feature.tracker.ui.markerVertices
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PopTracker036UpstreamOracleTest {
    @Test
    fun matchesTheActualTaggedRendererVerticesAcrossShapesOrientationsAndBorders() {
        val rows =
            checkNotNull(javaClass.getResource("/fixtures/poptracker-036-marker-oracle.csv"))
                .readText()
                .lineSequence()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .toList()
        assertEquals(72, rows.size)
        for (row in rows) {
            val cells = row.split(',')
            val actual =
                markerVertices(
                    MapMarkerShape.valueOf(cells[0]),
                    cells[2].toFloat(),
                    cells[3].toFloat(),
                    MapMarkerOrientation.valueOf(cells[1]),
                )
            val expected =
                cells.drop(4).chunked(2).map { (x, y) ->
                    androidx.compose.ui.geometry.Offset(x.toFloat(), y.toFloat())
                }
            assertEquals(expected.size, actual.size, row)
            expected.forEach { point ->
                assertTrue(
                    actual.any { abs(it.x - point.x) < 0.00002f && abs(it.y - point.y) < 0.00002f },
                    "$row missing $point; got $actual",
                )
            }
        }
    }
}
