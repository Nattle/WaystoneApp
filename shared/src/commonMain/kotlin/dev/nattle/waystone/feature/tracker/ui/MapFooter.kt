package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerHighlight
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerSegmentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import dev.nattle.waystone.feature.tracker.domain.aggregateState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.button_activate
import waystone.shared.generated.resources.button_deactivate
import waystone.shared.generated.resources.generic_close
import waystone.shared.generated.resources.marker_check_count
import waystone.shared.generated.resources.marker_check_multiplier
import waystone.shared.generated.resources.marker_nearby_checks

@Composable
internal fun MapFooter(
    markers: List<TrackerMarkerViewState>,
    onMarkerSelected: (String) -> Unit,
    onLocationSectionStateChanged: (String, TrackerInteractionAction) -> Unit,
    onMarkerImageRequested: (String) -> Unit,
    onHostedItemImagesRequested: (List<String>) -> Unit,
    floating: Boolean,
    floatingBottomPadding: Dp,
    maxWidth: Dp,
    maxCheckListHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = waystoneColors
    val selectedMarker = markers.first { it.isSelected }
    val grouped = markers.size > 1
    val stateLabel =
        if (grouped) markers.map { it.state }.aggregateState().labelRes
        else selectedMarker.stateLabelRes
    val highlight =
        if (grouped) markers.maxBy { it.highlight.ordinal }.highlight else selectedMarker.highlight
    val checkCount = markers.sumOf { it.checkCount }
    val popupRowCount = markers.sumOf { it.popupRowCount } + if (grouped) markers.size else 0
    Surface(
        modifier =
            modifier
                .then(
                    if (floating) {
                        Modifier.widthIn(max = maxWidth)
                            .fillMaxWidth()
                            .padding(
                                start = 8.dp,
                                top = 8.dp,
                                end = 8.dp,
                                bottom = 8.dp + floatingBottomPadding,
                            )
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                    )
                ),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, colors.secondary),
        shadowElevation = if (floating) 8.dp else 4.dp,
        shape = if (floating) MaterialTheme.shapes.medium else MaterialTheme.shapes.extraSmall,
    ) {
        Column(
            modifier =
                Modifier.then(if (floating) Modifier else Modifier.fillMaxWidth())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (grouped) stringResource(Res.string.marker_nearby_checks)
                        else selectedMarker.label,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    MarkerStateAndHintLabels(
                        stateLabel = stringResource(stateLabel),
                        highlight = highlight,
                    )
                }
                TextButton(onClick = { onMarkerSelected(selectedMarker.id) }) {
                    Text(stringResource(Res.string.generic_close))
                }
            }
            if (checkCount > 1) {
                Text(
                    Res.string.marker_check_count.asUiText(checkCount).asString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.secondary,
                )
            }
            LazyColumn(
                modifier =
                    Modifier.fillMaxWidth()
                        .heightIn(
                            max = minOf(groupCheckListHeight(popupRowCount), maxCheckListHeight)
                        ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                markers.forEach { marker ->
                    if (grouped) {
                        item {
                            Text(
                                marker.label,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.secondary,
                            )
                        }
                    }
                    markerDetails(
                        marker,
                        onLocationSectionStateChanged,
                        onMarkerImageRequested,
                        onHostedItemImagesRequested,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.markerDetails(
    marker: TrackerMarkerViewState,
    onLocationSectionStateChanged: (String, TrackerInteractionAction) -> Unit,
    onMarkerImageRequested: (String) -> Unit,
    onHostedItemImagesRequested: (List<String>) -> Unit,
) {
    items(marker.segments) { segment ->
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(GROUP_CHECK_ROW_HEIGHT)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                CheckSegmentIcon(
                    segment = segment,
                    onImageRequested = onMarkerImageRequested,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = segment.label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                MarkerStateAndHintLabels(
                    stateLabel =
                        buildString {
                            append(stringResource(segment.state.labelRes))
                            if (segment.weight > 1) {
                                append(
                                    Res.string.marker_check_multiplier
                                        .asUiText(segment.weight)
                                        .asString()
                                )
                            }
                        },
                    highlight = segment.highlight,
                )
            }
            if (segment.canManuallyChangeState) {
                val isComplete = segment.state == TrackerCheckStateViewState.Complete
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!isComplete) {
                        TextButton(
                            onClick = {
                                onLocationSectionStateChanged(
                                    segment.id,
                                    TrackerInteractionAction.Primary,
                                )
                            }
                        ) {
                            Text(stringResource(Res.string.button_activate))
                        }
                    }
                    if (isComplete) {
                        TextButton(
                            onClick = {
                                onLocationSectionStateChanged(
                                    segment.id,
                                    TrackerInteractionAction.Secondary,
                                )
                            }
                        ) {
                            Text(stringResource(Res.string.button_deactivate))
                        }
                    }
                }
            }
        }
    }
    marker.hostedItemGroups.forEach { group ->
        item {
            Text(
                text = group.label,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = waystoneColors.secondary,
            )
        }
        items(group.items) { item ->
            val colors = waystoneColors
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(HOSTED_ITEM_ROW_HEIGHT)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                        .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HostedItemIcon(
                    item = item,
                    onImagesRequested = onHostedItemImagesRequested,
                    modifier = Modifier.size(40.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    item.overlayText?.let { overlay ->
                        Text(
                            text = overlay,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item.quantity?.let { quantity ->
                    Text(
                        text = quantity.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.secondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkerStateAndHintLabels(
    stateLabel: String,
    highlight: TrackerMarkerHighlight,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stateLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        highlight.labelRes?.let { labelRes ->
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = highlight.colorOrNull() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HostedItemIcon(
    item: TrackerItemViewState,
    onImagesRequested: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    RequestTrackerItemImages(item, onImagesRequested)
    TrackerItemImage(
        item = item,
        bitmap = rememberPackImageBitmap(item.imagePath, item.imageBytes),
        overlayBitmaps = rememberPackImageBitmaps(item.overlayImageAssets),
        modifier = modifier,
        imageSize = 30.dp,
    )
}

@Composable
private fun CheckSegmentIcon(
    segment: TrackerMarkerSegmentViewState,
    onImageRequested: (String) -> Unit,
) {
    val iconPath = segment.iconPath
    if (iconPath != null && segment.iconBytes == null) {
        LaunchedEffect(iconPath) { onImageRequested(iconPath) }
    }
    val image = rememberPackImageBitmap(iconPath, segment.iconBytes)
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(modifier = Modifier.size(9.dp).background(segment.state.markerColor(), CircleShape))
    }
}

internal val GROUP_CHECK_ROW_HEIGHT = 72.dp
private val HOSTED_ITEM_ROW_HEIGHT = 72.dp
internal val MAP_FOOTER_HEADER_HEIGHT = 90.dp
private const val GROUP_VISIBLE_CHECK_ROWS = 3.5f

internal fun groupCheckListHeight(checkCount: Int) =
    GROUP_CHECK_ROW_HEIGHT * minOf(checkCount.toFloat(), GROUP_VISIBLE_CHECK_ROWS)
