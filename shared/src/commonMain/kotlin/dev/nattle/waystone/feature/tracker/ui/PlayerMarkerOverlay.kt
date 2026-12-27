package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerMapCoordinateOrigin
import dev.nattle.waystone.feature.tracker.domain.TrackerPlayerMarkerViewState
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.map_player_position

@Composable
internal fun PlayerMarkerOverlay(
    markers: List<TrackerPlayerMarkerViewState>,
    imageWidthPx: Int,
    imageHeightPx: Int,
    viewportScale: Float,
    onImageRequested: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier,
        content = {
            markers.forEach { marker ->
                key(marker.id, marker.iconPath) {
                    PlayerMarkerIcon(marker, onImageRequested)
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth.coerceAtLeast(1)
        val height = constraints.maxHeight.coerceAtLeast(1)
        // Compose can retain a stale measurable briefly while a live-position marker is added or
        // removed. Pair only the current marker/measurable set rather than indexing the marker
        // list with that transient layout count.
        val placements =
            measurables.zip(markers).map { (measurable, marker) ->
                val bounds =
                    playerMarkerBounds(
                        markerX = marker.xPx,
                        markerY = marker.yPx,
                        markerSize = marker.sizePx,
                        coordinateOrigin = marker.coordinateOrigin,
                        imageWidth = imageWidthPx,
                        imageHeight = imageHeightPx,
                        canvasWidth = width,
                        canvasHeight = height,
                    )
                val size =
                    (bounds.size / if (marker.scalesWithMap) 1f else viewportScale)
                        .roundToInt()
                        .coerceAtLeast(1)
                Triple(
                    measurable.measure(Constraints.fixed(size, size)),
                    bounds.left.roundToInt(),
                    bounds.top.roundToInt(),
                )
            }
        layout(width, height) {
            placements.forEach { (placeable, x, y) -> placeable.place(x, y) }
        }
    }
}

@Composable
private fun PlayerMarkerIcon(
    marker: TrackerPlayerMarkerViewState,
    onImageRequested: (String) -> Unit,
) {
    val iconPath = marker.iconPath
    if (iconPath != null && marker.iconBytes == null) {
        LaunchedEffect(iconPath) { onImageRequested(iconPath) }
    }
    val decodedIcon = rememberPackImageBitmap(iconPath, marker.iconBytes)
    val description = marker.label.ifBlank { stringResource(Res.string.map_player_position) }
    val fallbackColor = waystoneMapColors.backdrop
    if (decodedIcon != null) {
        Image(
            bitmap = decodedIcon,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    } else if (marker.showDiamondFallback) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val diamond =
                Path().apply {
                    moveTo(center.x, center.y - radius)
                    lineTo(center.x + radius, center.y)
                    lineTo(center.x, center.y + radius)
                    lineTo(center.x - radius, center.y)
                    close()
                }
            drawPath(diamond, Color.Black)
            val innerRadius = (radius - 2.dp.toPx()).coerceAtLeast(0f)
            val innerDiamond =
                Path().apply {
                    moveTo(center.x, center.y - innerRadius)
                    lineTo(center.x + innerRadius, center.y)
                    lineTo(center.x, center.y + innerRadius)
                    lineTo(center.x - innerRadius, center.y)
                    close()
                }
            // PopTracker marker colours are conventional 0xAARRGGBB values. The ULong Color
            // constructor expects Compose's packed colour-space encoding, not raw ARGB.
            drawPath(innerDiamond, Color(marker.fallbackColorArgb.toInt()))
        }
    } else {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = 0.95f), radius = size.minDimension / 2f)
            drawCircle(fallbackColor, radius = size.minDimension * 0.28f)
        }
    }
}

internal data class PlayerMarkerBounds(
    val left: Float,
    val top: Float,
    val size: Float,
)

/** Converts UT/Kivy bottom-left widget coordinates into Compose's top-left coordinate space. */
internal fun playerMarkerBounds(
    markerX: Double,
    markerY: Double,
    markerSize: Double,
    imageWidth: Int,
    imageHeight: Int,
    canvasWidth: Int,
    canvasHeight: Int,
    coordinateOrigin: TrackerMapCoordinateOrigin = TrackerMapCoordinateOrigin.BottomLeft,
): PlayerMarkerBounds {
    val boundedImageWidth = imageWidth.coerceAtLeast(1)
    val boundedImageHeight = imageHeight.coerceAtLeast(1)
    val fitScale =
        minOf(
            canvasWidth.coerceAtLeast(1) / boundedImageWidth.toFloat(),
            canvasHeight.coerceAtLeast(1) / boundedImageHeight.toFloat(),
        )
    val drawnWidth = boundedImageWidth * fitScale
    val drawnHeight = boundedImageHeight * fitScale
    val size = markerSize.coerceAtLeast(1.0).toFloat() * fitScale
    return PlayerMarkerBounds(
        left =
            (canvasWidth - drawnWidth) / 2f + markerX.toFloat() * fitScale -
                if (coordinateOrigin == TrackerMapCoordinateOrigin.TopLeft) size / 2f else 0f,
        top =
            (canvasHeight - drawnHeight) / 2f +
                when (coordinateOrigin) {
                    TrackerMapCoordinateOrigin.TopLeft -> markerY.toFloat() * fitScale - size / 2f
                    TrackerMapCoordinateOrigin.BottomLeft ->
                        (boundedImageHeight - markerY.toFloat()) * fitScale - size
                },
        size = size,
    )
}
