package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import kotlin.math.abs
import kotlin.math.floor

private val MAP_MARKER_DIAMETER = 12.dp
private val SELECTED_MAP_MARKER_DIAMETER = 18.dp
internal val MAP_MARKER_TOUCH_RADIUS = 24.dp

internal data class MapMarkerGroup(
    val center: Offset,
    val markers: List<TrackerMarkerViewState>,
) {
    private val selectedMarker = markers.firstOrNull { it.isSelected }
    val firstMarker = markers.first()
    val selected = selectedMarker != null
    val selectionId = (selectedMarker ?: firstMarker).id
    val drawsPie = markers.size > 1 || firstMarker.checkCount > 1
    val highlight = markers.maxBy { it.highlight.ordinal }.highlight
    val pieWeights: Map<TrackerCheckStateViewState, Int> =
        if (drawsPie) {
            markers
                .flatMap { it.segments }
                .groupingBy { it.state }
                .fold(0) { weight, segment -> weight + segment.weight }
                .filterValues { it > 0 }
        } else {
            emptyMap()
        }
    val pieTotalWeight = pieWeights.values.sum().coerceAtLeast(1)

    fun radiusPx(density: Density): Float =
        with(density) {
            (if (selected) SELECTED_MAP_MARKER_DIAMETER else MAP_MARKER_DIAMETER).toPx() / 2f
        }
}

internal fun layoutMapMarkers(
    markers: List<TrackerMarkerViewState>,
    imageSize: IntSize,
    viewportSize: IntSize,
    zoom: Float,
    density: Density,
    groupOverlaps: Boolean,
): List<MapMarkerGroup> {
    if (viewportSize.width <= 0 || viewportSize.height <= 0) return emptyList()

    val imageWidth = imageSize.width.coerceAtLeast(1)
    val imageHeight = imageSize.height.coerceAtLeast(1)
    val scale =
        minOf(
            viewportSize.width.toFloat() / imageWidth,
            viewportSize.height.toFloat() / imageHeight,
        ) * zoom
    val viewportCenter = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
    val diameter = with(density) { MAP_MARKER_DIAMETER.toPx() }
    val groups = mutableListOf<Pair<Offset, MutableList<TrackerMarkerViewState>>>()
    val anchorsByCell = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()
    markers.forEach { marker ->
        val center =
            viewportCenter +
                Offset(
                    (marker.xPx - imageWidth / 2f) * scale,
                    (marker.yPx - imageHeight / 2f) * scale,
                )
        if (!groupOverlaps || marker.isMapOnly || marker.segments.isEmpty()) {
            groups.add(center to mutableListOf(marker))
            return@forEach
        }

        // Only displayed centers can absorb a check. Following chains of overlapping
        // checks can collapse an entire trail into one group far from most of its members.
        val cellX = floor(center.x / diameter).toInt()
        val cellY = floor(center.y / diameter).toInt()
        var closestAnchor: Int? = null
        var closestDistance = Float.POSITIVE_INFINITY
        for (x in cellX - 1..cellX + 1) {
            for (y in cellY - 1..cellY + 1) {
                anchorsByCell[x to y]?.forEach { index ->
                    val delta = groups[index].first - center
                    if (abs(delta.x) < diameter && abs(delta.y) < diameter) {
                        val distance = delta.getDistanceSquared()
                        if (distance < closestDistance) {
                            closestAnchor = index
                            closestDistance = distance
                        }
                    }
                }
            }
        }
        val anchor = closestAnchor
        if (anchor == null) {
            anchorsByCell.getOrPut(cellX to cellY) { mutableListOf() }.add(groups.size)
            groups.add(center to mutableListOf(marker))
        } else {
            groups[anchor].second.add(marker)
        }
    }
    return groups.map { (center, members) -> MapMarkerGroup(center, members.distinctBy { it.id }) }
}

internal fun List<MapMarkerGroup>.hitMapMarker(
    point: Offset,
    pan: Offset,
    touchRadiusPx: Float,
): MapMarkerGroup? {
    val mapPoint = point - pan
    return minByOrNull { (it.center - mapPoint).getDistanceSquared() }
        ?.takeIf { (it.center - mapPoint).getDistanceSquared() <= touchRadiusPx * touchRadiusPx }
}
