package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerMapLegendViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.map_loading

@Composable
fun MapCanvas(
    state: TrackerContentViewState,
    canLoadMapImage: Boolean,
    onMapSelected: (String) -> Unit,
    onMapImageRequested: (String) -> Unit,
    onPlayerMarkerImageRequested: (String) -> Unit = {},
    onItemImagesRequested: (List<String>) -> Unit = {},
    onMarkerSelected: (String) -> Unit,
    onLocationSectionStateChanged: (String, TrackerInteractionAction) -> Unit = { _, _ -> },
    showMapSelector: Boolean = true,
    mapSelectorAlignment: Alignment = Alignment.TopStart,
    mapSelectorInitiallyExpanded: Boolean = false,
    decodedMapImage: ImageBitmap? = null,
    modifier: Modifier = Modifier,
    floatingControls: Boolean = false,
    floatingControlsBottomPadding: Dp = 0.dp,
    coveredEndWidth: Dp = 0.dp,
) {
    val decodedImageCache = LocalPackImageBitmapCache.current
    val mapColors = waystoneMapColors
    GameGridBackdrop(modifier = modifier.fillMaxSize(), colors = mapColors) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val mapImage = state.mapImage
            val mapLegend = state.mapLegend
            // A tracker package is useful before connecting too.  Only defer image I/O during
            // the connection handshake, when a large map read can otherwise keep the modal up.
            if (canLoadMapImage && mapImage != null && mapImage.bytes == null) {
                LaunchedEffect(mapImage.renderKey) { onMapImageRequested(mapImage.path) }
            }
            if (canLoadMapImage) {
                mapLegend
                    ?.takeIf { it.image.bytes == null }
                    ?.let { legend ->
                        LaunchedEffect(legend.image.renderKey) {
                            onMapImageRequested(legend.image.path)
                        }
                    }
            }

            val availableWidth = maxWidth
            val availableHeight = maxHeight
            val overlay: @Composable BoxScope.(List<TrackerMarkerViewState>) -> Unit =
                { selectedMarkers ->
                    if (selectedMarkers.isNotEmpty()) {
                        MapFooter(
                            markers = selectedMarkers,
                            onMarkerSelected = onMarkerSelected,
                            onLocationSectionStateChanged = onLocationSectionStateChanged,
                            onMarkerImageRequested = onMapImageRequested,
                            onHostedItemImagesRequested = onItemImagesRequested,
                            floating = floatingControls,
                            floatingBottomPadding = floatingControlsBottomPadding,
                            maxWidth =
                                if (coveredEndWidth > 0.dp) availableWidth - coveredEndWidth - 16.dp
                                else if (availableWidth > availableHeight)
                                    minOf(availableWidth * 0.72f, 640.dp)
                                else minOf(availableWidth - 16.dp, 420.dp),
                            maxCheckListHeight =
                                (availableHeight * 0.42f - MAP_FOOTER_HEADER_HEIGHT).coerceAtLeast(
                                    GROUP_CHECK_ROW_HEIGHT
                                ),
                            modifier =
                                Modifier.align(Alignment.BottomCenter)
                                    .padding(end = coveredEndWidth),
                        )
                    }
                }

            if (mapImage?.bytes != null) {
                key(mapImage.renderKey) {
                    PackMapViewport(
                        mapImage = mapImage,
                        markers = state.markers,
                        playerMarkers = state.playerMarkers,
                        onMarkerSelected = onMarkerSelected,
                        onPlayerMarkerImageRequested = onPlayerMarkerImageRequested,
                        decodedImageCache = decodedImageCache,
                        decodedMapImage = decodedMapImage,
                        modifier = Modifier.fillMaxSize(),
                        overlay = overlay,
                    )
                }
            } else {
                when {
                    mapImage != null ->
                        LoadingMapSurface(label = stringResource(Res.string.map_loading))
                    state.markers.isNotEmpty() ->
                        MarkerOverlay(
                            markers = state.markers,
                            onMarkerSelected = onMarkerSelected,
                            modifier = Modifier.fillMaxSize(),
                        )
                    else -> LoadingMapSurface(label = state.body.asString())
                }
                overlay(state.markers.firstOrNull { it.isSelected }?.let(::listOf).orEmpty())
            }

            if (showMapSelector) {
                MapSelector(
                    state = state,
                    onMapSelected = onMapSelected,
                    initiallyExpanded = mapSelectorInitiallyExpanded,
                    modifier = Modifier.align(mapSelectorAlignment),
                )
            }
            mapLegend?.let { legend ->
                MapLegendPanel(
                    legend = legend,
                    decodedImageCache = decodedImageCache,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = coveredEndWidth),
                )
            }
        }
    }
}

@Composable
private fun MapLegendPanel(
    legend: TrackerMapLegendViewState,
    decodedImageCache: PackImageBitmapCache,
    modifier: Modifier = Modifier,
) {
    val colors = waystoneColors
    var expanded by remember(legend.image.renderKey) { mutableStateOf(false) }
    Surface(
        modifier =
            modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                )
                .padding(8.dp)
                .widthIn(min = 196.dp, max = 300.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        border = BorderStroke(2.dp, colors.primary),
        shadowElevation = 8.dp,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${legend.title.asString().uppercase()}  ${if (expanded) "▴" else "▾"}",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (expanded) {
                PackMapViewport(
                    mapImage = legend.image,
                    markers = legend.markers,
                    playerMarkers = emptyList(),
                    onMarkerSelected = {},
                    onPlayerMarkerImageRequested = {},
                    decodedImageCache = decodedImageCache,
                    modifier = Modifier.fillMaxWidth().height(108.dp),
                    groupOverlaps = false,
                )
            }
        }
    }
}

@Preview
@Composable
private fun MapCanvasPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        MapCanvas(
            state = TrackerPreviewState.state.contentState,
            canLoadMapImage = true,
            onMapSelected = {},
            onMapImageRequested = {},
            onMarkerSelected = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}
