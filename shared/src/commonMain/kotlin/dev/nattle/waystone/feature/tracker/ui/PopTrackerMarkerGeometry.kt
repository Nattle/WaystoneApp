package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerOrientation
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape

/**
 * Inner and outer polygon vertices from PopTracker 0.36.0 drawhelper.cpp, around the same center.
 */
internal fun markerVertices(
    shape: MapMarkerShape,
    radius: Float,
    border: Float = 0f,
    orientation: MapMarkerOrientation = MapMarkerOrientation.North,
    legacyTrapezoid: Boolean = false,
): List<Offset> {
    val r = radius
    val b = border.coerceAtLeast(0f)
    val points =
        when (shape) {
            MapMarkerShape.Rect ->
                listOf(
                    Offset(-r - b, -r - b),
                    Offset(r + b, -r - b),
                    Offset(r + b, r + b),
                    Offset(-r - b, r + b),
                )
            MapMarkerShape.Diamond ->
                listOf(Offset(0f, -r - b), Offset(r + b, 0f), Offset(0f, r + b), Offset(-r - b, 0f))
            MapMarkerShape.Trapezoid -> {
                val top = (r + b) * if (legacyTrapezoid) 0.6f else 2f / 3f
                val height = r + 0.8471270883830366f * b
                listOf(
                    Offset(-top, -height),
                    Offset(top, -height),
                    Offset(r + b, height),
                    Offset(-r - b, height),
                )
            }
            MapMarkerShape.Triangle -> {
                val halfWidth = r + (1f + 0.4472135954999579f) * b / 2f
                listOf(
                    Offset(0f, -r - b),
                    Offset(halfWidth, r + 0.4472135954999579f * b),
                    Offset(-halfWidth, r + 0.4472135954999579f * b),
                )
            }
            MapMarkerShape.ConcaveKite -> {
                val c = 0.8827822185373188f
                listOf(
                    Offset(0f, -r - (2f * c - 1f) * b),
                    Offset(r + c * b, r + b),
                    Offset(0f, r / 3f + (1f - 2f * c / 3f) * b),
                    Offset(-r - c * b, r + b),
                )
            }
        }
    if (shape == MapMarkerShape.Rect || shape == MapMarkerShape.Diamond) return points
    return points.map { point ->
        when (orientation) {
            MapMarkerOrientation.North -> point
            MapMarkerOrientation.South -> Offset(-point.x, -point.y)
            MapMarkerOrientation.East -> Offset(-point.y, point.x)
            MapMarkerOrientation.West -> Offset(point.y, -point.x)
        }
    }
}

internal fun markerPath(
    shape: MapMarkerShape,
    radius: Float,
    center: Offset,
    border: Float,
    orientation: MapMarkerOrientation,
    legacyTrapezoid: Boolean,
): Path =
    Path().apply {
        markerVertices(shape, radius, border, orientation, legacyTrapezoid).forEachIndexed {
            index,
            point ->
            if (index == 0) moveTo(center.x + point.x, center.y + point.y)
            else lineTo(center.x + point.x, center.y + point.y)
        }
        close()
    }
