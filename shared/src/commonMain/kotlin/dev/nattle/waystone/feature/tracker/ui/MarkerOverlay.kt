package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerOrientation
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerHighlight
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState

@Composable
fun MarkerOverlay(
    markers: List<TrackerMarkerViewState>,
    onMarkerSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mapColors = waystoneMapColors
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(mapColors.backdrop.copy(alpha = 0.72f))
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (markers.isNotEmpty()) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(220.dp)) {
                val viewportSize = IntSize(constraints.maxWidth, constraints.maxHeight)
                val density = LocalDensity.current
                val groups =
                    remember(markers, viewportSize, density) {
                        layoutMapMarkers(
                            markers = markers,
                            imageSize = IntSize(markers.maxOf { it.xPx }, markers.maxOf { it.yPx }),
                            viewportSize = viewportSize,
                            zoom = 1f,
                            density = density,
                            groupOverlaps = false,
                        )
                    }
                MarkerCanvas(
                    groups = groups,
                    onMarkerSelected = onMarkerSelected,
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                )
            }
        }
        MarkerRows(markers, onMarkerSelected = onMarkerSelected)
    }
}

private val mapMarkerLogger = createPlatformLogger()

@Composable
internal fun MarkerCanvas(
    groups: List<MapMarkerGroup>,
    onMarkerSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    pan: Offset = Offset.Zero,
) {
    val colors = waystoneMapColors
    val drawingOrder = remember(groups) { groups.sortedBy { it.selected } }
    val currentPan by rememberUpdatedState(pan)
    val currentGroups by rememberUpdatedState(groups)
    val selectMarker by rememberUpdatedState(onMarkerSelected)
    val hasAvailableMarkers =
        remember(groups) {
            groups.any { group ->
                group.markers.any { marker ->
                    marker.state.hasAvailableShimmer() ||
                        marker.segments.any { it.state.hasAvailableShimmer() }
                }
            }
        }
    val shimmerProgress =
        if (hasAvailableMarkers) {
            val shimmerTransition = rememberInfiniteTransition(label = "available marker shimmer")
            shimmerTransition
                .animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 1_600, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart,
                        ),
                    label = "available marker shimmer progress",
                )
                .value
        } else {
            0f
        }
    Canvas(
        modifier =
            modifier.pointerInput(Unit) {
                detectTapGestures { tapOffset ->
                    currentGroups
                        .hitMapMarker(tapOffset, currentPan, MAP_MARKER_TOUCH_RADIUS.toPx())
                        ?.let { group ->
                            if (group.markers.size > 1) {
                                mapMarkerLogger.debug(
                                    "Selected overlapping map markers (count=${group.markers.size})"
                                )
                            }
                            selectMarker(group.selectionId)
                        }
                }
            }
    ) {
        val drawMargin = MAP_MARKER_TOUCH_RADIUS.toPx()
        drawingOrder.forEach { group ->
            val center = group.center + pan
            if (
                center.x !in -drawMargin..(size.width + drawMargin) ||
                    center.y !in -drawMargin..(size.height + drawMargin)
            )
                return@forEach

            val marker = group.firstMarker
            val radius = group.radiusPx(this)
            val canonical = marker.resolvedBorderThicknessPx != null
            val isGroup = group.drawsPie
            val borderWidth =
                if (group.markers.size > 1) {
                    1.dp.toPx()
                } else {
                    markerBorderWidth(marker, radius, 0.75.dp.toPx())
                }
            val innerRadius = radius - borderWidth
            val pathBorder = if (canonical) borderWidth else 0f
            val backgroundRadius = if (canonical) innerRadius else radius
            group.highlight.colorOrNull()?.let { highlightColor ->
                drawMarkerHighlightGlow(
                    color = highlightColor,
                    shape = if (isGroup) MapMarkerShape.Rect else marker.shape,
                    radius = if (isGroup) radius else backgroundRadius,
                    center = center,
                    isCircle = isGroup,
                    orientation = marker.orientation,
                    border = pathBorder,
                    legacyTrapezoid = !canonical,
                )
            }
            if (isGroup) {
                drawCircle(
                    color = colors.ink.copy(alpha = 0.9f),
                    radius = radius,
                    center = center,
                )
            } else {
                drawMarkerShape(
                    color = colors.ink.copy(alpha = 0.9f),
                    shape = marker.shape,
                    radius = backgroundRadius,
                    center = center,
                    orientation = marker.orientation,
                    border = pathBorder,
                    legacyTrapezoid = !canonical,
                )
            }
            if (isGroup) {
                var startAngle = -90f
                group.pieWeights.forEach { (state, weight) ->
                    val sweepAngle = 360f * weight / group.pieTotalWeight
                    drawArc(
                        color = state.markerColor(),
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = true,
                        topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                        size = Size(innerRadius * 2f, innerRadius * 2f),
                    )
                    if (state.hasAvailableShimmer()) {
                        drawArc(
                            brush = availableShimmerBrush(center, innerRadius, shimmerProgress),
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = true,
                            topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
                            size =
                                Size(
                                    innerRadius * 2f,
                                    innerRadius * 2f,
                                ),
                        )
                    }
                    startAngle += sweepAngle
                }
            } else {
                drawMarkerShape(
                    color = marker.state.markerColor(),
                    shape = marker.shape,
                    radius = innerRadius,
                    center = center,
                    orientation = marker.orientation,
                    legacyTrapezoid = !canonical,
                )
                if (marker.state.hasAvailableShimmer()) {
                    drawMarkerShape(
                        brush = availableShimmerBrush(center, innerRadius, shimmerProgress),
                        shape = marker.shape,
                        radius = innerRadius,
                        center = center,
                        orientation = marker.orientation,
                        legacyTrapezoid = !canonical,
                    )
                }
            }
            if (group.selected) {
                val strokeWidth = 1.5.dp.toPx()
                val ringRadius = if (isGroup) radius else radius * 1.41421356f
                drawCircle(
                    color = colors.paper,
                    radius = ringRadius + strokeWidth,
                    center = center,
                    style = Stroke(width = strokeWidth),
                )
            }
        }
    }
}

private fun DrawScope.drawMarkerHighlightGlow(
    color: Color,
    shape: MapMarkerShape,
    radius: Float,
    center: Offset,
    isCircle: Boolean,
    orientation: MapMarkerOrientation,
    border: Float,
    legacyTrapezoid: Boolean,
) {
    // PopTracker's Highlight is independent of accessibility: it is an outer halo around the
    // normal red/yellow/green marker. Layer a few translucent strokes to retain that distinction
    // without relying on platform-specific blur effects.
    listOf(7f to 0.16f, 4f to 0.32f, 2f to 0.9f).forEach { (widthDp, alpha) ->
        val width = widthDp.dp.toPx()
        if (isCircle) {
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = radius + width / 2f,
                center = center,
                style = Stroke(width = width),
            )
        } else {
            drawMarkerShape(
                color = color.copy(alpha = alpha),
                shape = shape,
                radius = radius + width / 2f,
                center = center,
                style = Stroke(width = width),
                orientation = orientation,
                border = border,
                legacyTrapezoid = legacyTrapezoid,
            )
        }
    }
}

internal fun markerBorderWidth(
    marker: TrackerMarkerViewState,
    radius: Float,
    minimum: Float,
): Float {
    val canonical = marker.resolvedBorderThicknessPx != null
    val sourceBorder =
        (marker.resolvedBorderThicknessPx ?: marker.borderThicknessPx.toFloat()).coerceAtLeast(0f)
    if (canonical && sourceBorder == 0f) return 0f

    val sourceRadius = marker.sizePx.coerceAtLeast(1) / 2f
    val sourceOuterRadius = if (canonical) sourceRadius + sourceBorder else sourceRadius
    return (radius * sourceBorder / sourceOuterRadius)
        .coerceAtLeast(minimum)
        .coerceAtMost(radius * 0.4f)
}

private fun DrawScope.drawMarkerShape(
    color: Color,
    shape: MapMarkerShape,
    radius: Float,
    center: Offset,
    style: DrawStyle = Fill,
    orientation: MapMarkerOrientation = MapMarkerOrientation.North,
    border: Float = 0f,
    legacyTrapezoid: Boolean = false,
) {
    drawPath(
        markerPath(shape, radius, center, border, orientation, legacyTrapezoid),
        color,
        style = style,
    )
}

private fun DrawScope.drawMarkerShape(
    brush: Brush,
    shape: MapMarkerShape,
    radius: Float,
    center: Offset,
    orientation: MapMarkerOrientation = MapMarkerOrientation.North,
    legacyTrapezoid: Boolean = false,
) {
    drawPath(markerPath(shape, radius, center, 0f, orientation, legacyTrapezoid), brush)
}

private fun availableShimmerBrush(center: Offset, radius: Float, progress: Float): Brush {
    val bandCenterX = center.x - radius * 2f + radius * 4f * progress
    return Brush.linearGradient(
        colorStops =
            arrayOf(
                0f to Color.Transparent,
                0.35f to Color.Transparent,
                0.5f to AVAILABLE_SHIMMER_COLOR,
                0.65f to Color.Transparent,
                1f to Color.Transparent,
            ),
        start = Offset(bandCenterX - radius, center.y - radius),
        end = Offset(bandCenterX + radius, center.y + radius),
    )
}

internal fun TrackerCheckStateViewState.hasAvailableShimmer(): Boolean =
    this == TrackerCheckStateViewState.Available

internal fun TrackerCheckStateViewState.markerColor(): Color = baseMarkerColor()

internal fun TrackerMarkerHighlight.colorOrNull(): Color? =
    when (this) {
        TrackerMarkerHighlight.Priority -> Color(0xFFFFD700)
        TrackerMarkerHighlight.Avoid -> Color(0xFFFF0000)
        TrackerMarkerHighlight.NoPriority -> Color(0xFF6A7FF8)
        TrackerMarkerHighlight.Unspecified -> Color.White
        TrackerMarkerHighlight.None -> null
    }

private fun TrackerCheckStateViewState.baseMarkerColor(): Color =
    when (this) {
        TrackerCheckStateViewState.Available -> Color(0xFF2E7D32)
        TrackerCheckStateViewState.AvailableWithSequenceBreak -> Color(0xFFFFFF20)
        TrackerCheckStateViewState.Inspectable -> Color(0xFF1565C0)
        TrackerCheckStateViewState.Mixed -> Color(0xFFF9A825)
        TrackerCheckStateViewState.Complete -> Color(0xFF757575)
        TrackerCheckStateViewState.Unknown -> Color(0xFF546E7A)
        TrackerCheckStateViewState.Unavailable -> Color(0xFFC62828)
    }

private val AVAILABLE_SHIMMER_COLOR = Color(0xFF76FF03)

@Preview
@Composable
private fun MarkerOverlayPreview() {
    WaystoneTheme {
        Surface {
            MarkerOverlay(
                markers = TrackerPreviewState.state.contentState.markers,
                onMarkerSelected = {},
            )
        }
    }
}
