package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerMapImageViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerPlayerMarkerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.map_decode_failed
import waystone.shared.generated.resources.map_loading

private val MapOffsetSaver =
    listSaver<Offset, Float>(
        save = { listOf(it.x, it.y) },
        restore = { Offset(it[0], it[1]) },
    )

@Composable
internal fun PackMapViewport(
    mapImage: TrackerMapImageViewState,
    markers: List<TrackerMarkerViewState>,
    playerMarkers: List<TrackerPlayerMarkerViewState>,
    onMarkerSelected: (String) -> Unit,
    onPlayerMarkerImageRequested: (String) -> Unit,
    decodedImageCache: PackImageBitmapCache,
    decodedMapImage: ImageBitmap? = null,
    modifier: Modifier = Modifier,
    groupOverlaps: Boolean = true,
    overlay: @Composable BoxScope.(List<TrackerMarkerViewState>) -> Unit = {},
) {
    val decodedState by
        produceState(
            initialValue =
                decodedMapImage?.let(MapDecodeState::Ready)
                    ?: mapImage.bytes
                        ?.let { bytes -> decodedImageCache[mapImage.path, bytes] }
                        ?.let(MapDecodeState::Ready)
                    ?: MapDecodeState.Loading,
            key1 = mapImage.renderKey,
            key2 = mapImage.bytes,
            key3 = decodedMapImage,
        ) {
            if (decodedMapImage != null) {
                value = MapDecodeState.Ready(decodedMapImage)
                mapImage.bytes?.let { bytes ->
                    decodedImageCache[mapImage.path, bytes] = decodedMapImage
                }
                return@produceState
            }
            mapImage.bytes
                ?.let { bytes -> decodedImageCache[mapImage.path, bytes] }
                ?.let {
                    value = MapDecodeState.Ready(it)
                    return@produceState
                }
            value = MapDecodeState.Loading
            value =
                mapImage.bytes
                    ?.let { bytes -> decodePackImage(mapImage.path, bytes) }
                    ?.let(MapDecodeState::Ready) ?: MapDecodeState.Failed
            (value as? MapDecodeState.Ready)?.bitmap?.let { bitmap ->
                mapImage.bytes?.let { bytes -> decodedImageCache[mapImage.path, bytes] = bitmap }
            }
        }
    val decoded =
        when (val state = decodedState) {
            MapDecodeState.Loading -> {
                Box(modifier) {
                    Text(
                        stringResource(Res.string.map_loading),
                        color = waystoneMapColors.mutedPaper,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    overlay(markers.firstOrNull { it.isSelected }?.let(::listOf).orEmpty())
                }
                return
            }

            MapDecodeState.Failed -> {
                Box(modifier) {
                    Text(
                        Res.string.map_decode_failed.asUiText(mapImage.path).asString(),
                        color = waystoneMapColors.mutedPaper,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    overlay(markers.firstOrNull { it.isSelected }?.let(::listOf).orEmpty())
                }
                return
            }

            is MapDecodeState.Ready -> state.bitmap
        }

    BoxWithConstraints(modifier = modifier) {
        var scale by rememberSaveable(mapImage.renderKey) { mutableFloatStateOf(1f) }
        var offset by
            rememberSaveable(mapImage.renderKey, stateSaver = MapOffsetSaver) {
                mutableStateOf(Offset.Zero)
            }
        val viewportSize = IntSize(constraints.maxWidth, constraints.maxHeight)
        val panAllowancePx = with(LocalDensity.current) { MAP_PAN_ALLOWANCE.toPx() }
        val maximumScale =
            maximumMapScale(
                imageSize = IntSize(decoded.width, decoded.height),
                viewportSize = viewportSize,
            )
        val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
            val nextScale = (scale * zoomChange).coerceIn(MINIMUM_MAP_SCALE, maximumScale)
            offset =
                constrainMapOffset(
                    requestedOffset =
                        if (nextScale == MINIMUM_MAP_SCALE) Offset.Zero else offset + panChange,
                    scale = nextScale,
                    imageSize = IntSize(decoded.width, decoded.height),
                    viewportSize = viewportSize,
                    panAllowancePx = panAllowancePx,
                )
            scale = nextScale
        }
        LaunchedEffect(viewportSize, maximumScale) {
            if (viewportSize == IntSize.Zero) return@LaunchedEffect
            scale = scale.coerceIn(MINIMUM_MAP_SCALE, maximumScale)
            offset =
                constrainMapOffset(
                    requestedOffset = offset,
                    scale = scale,
                    imageSize = IntSize(decoded.width, decoded.height),
                    viewportSize = viewportSize,
                    panAllowancePx = panAllowancePx,
                )
        }

        val density = LocalDensity.current
        val imageSize = IntSize(decoded.width, decoded.height)
        val markerGroups =
            remember(markers, imageSize, viewportSize, scale, density, groupOverlaps) {
                layoutMapMarkers(markers, imageSize, viewportSize, scale, density, groupOverlaps)
            }

        Box(
            modifier =
                Modifier.fillMaxSize()
                    .clipToBounds()
                    .background(waystoneMapColors.backdrop)
                    .transformable(transformState),
            contentAlignment = Alignment.Center,
        ) {
            val mapTransform =
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
            Image(
                bitmap = decoded,
                contentDescription = mapImage.renderKey,
                contentScale = ContentScale.Fit,
                filterQuality =
                    if (mapImage.smoothScaling) FilterQuality.Medium else FilterQuality.None,
                modifier = mapTransform,
            )
            MarkerCanvas(
                groups = markerGroups,
                onMarkerSelected = onMarkerSelected,
                pan = offset,
                modifier = Modifier.fillMaxSize(),
            )
            PlayerMarkerOverlay(
                markers = playerMarkers,
                imageWidthPx = decoded.width,
                imageHeightPx = decoded.height,
                viewportScale = scale,
                onImageRequested = onPlayerMarkerImageRequested,
                modifier = mapTransform,
            )
        }
        overlay(markerGroups.firstOrNull { it.selected }?.markers.orEmpty())
    }
}

@Composable
internal fun LoadingMapSurface(label: String) {
    val colors = waystoneColors
    val mapColors = waystoneMapColors
    val language = waystoneLanguage
    Box(
        modifier = Modifier.fillMaxSize().heightIn(min = 220.dp).background(mapColors.backdrop),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GameStatusBadge(text = language.waitingForMap, color = colors.tertiary)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = mapColors.mutedPaper)
        }
    }
}

private sealed interface MapDecodeState {
    data object Loading : MapDecodeState

    data object Failed : MapDecodeState

    data class Ready(val bitmap: ImageBitmap) : MapDecodeState
}

private const val MINIMUM_MAP_SCALE = 1f
private const val DEFAULT_MAXIMUM_MAP_SCALE = 5f
private const val LARGE_MAP_MAXIMUM_MAP_SCALE = 7f
private const val DETAIL_RATIO_BEFORE_EXTRA_ZOOM = 2f
private val MAP_PAN_ALLOWANCE = 48.dp

internal fun maximumMapScale(imageSize: IntSize, viewportSize: IntSize): Float {
    if (
        imageSize.width <= 0 ||
            imageSize.height <= 0 ||
            viewportSize.width <= 0 ||
            viewportSize.height <= 0
    ) {
        return DEFAULT_MAXIMUM_MAP_SCALE
    }
    val fitScale =
        minOf(
            viewportSize.width.toFloat() / imageSize.width,
            viewportSize.height.toFloat() / imageSize.height,
        )
    val sourcePixelsPerViewportPixel = 1f / fitScale
    val extraZoom =
        (sourcePixelsPerViewportPixel - DETAIL_RATIO_BEFORE_EXTRA_ZOOM).coerceIn(
            0f,
            LARGE_MAP_MAXIMUM_MAP_SCALE - DEFAULT_MAXIMUM_MAP_SCALE,
        )
    return DEFAULT_MAXIMUM_MAP_SCALE + extraZoom
}

internal fun constrainMapOffset(
    requestedOffset: Offset,
    scale: Float,
    imageSize: IntSize,
    viewportSize: IntSize,
    panAllowancePx: Float,
): Offset {
    if (
        scale <= MINIMUM_MAP_SCALE ||
            imageSize.width <= 0 ||
            imageSize.height <= 0 ||
            viewportSize.width <= 0 ||
            viewportSize.height <= 0
    ) {
        return Offset.Zero
    }
    val fitScale =
        minOf(
            viewportSize.width.toFloat() / imageSize.width,
            viewportSize.height.toFloat() / imageSize.height,
        )
    val maximumX = imageSize.width * fitScale * scale / 2f + panAllowancePx
    val maximumY = imageSize.height * fitScale * scale / 2f + panAllowancePx
    return Offset(
        x = requestedOffset.x.coerceIn(-maximumX, maximumX),
        y = requestedOffset.y.coerceIn(-maximumY, maximumY),
    )
}
