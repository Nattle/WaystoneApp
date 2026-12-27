package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.item_count

@Composable
internal fun TrackerItemCard(
    item: TrackerItemViewState,
    isExpanded: Boolean,
    isLarge: Boolean,
    textOnly: Boolean,
    onImagesRequested: (List<String>) -> Unit,
    onCardClick: (() -> Unit)?,
    onItemStateChanged: ((String, TrackerInteractionAction) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    RequestTrackerItemImages(item, onImagesRequested)
    val status = item.status.asString()
    val bitmap = rememberPackImageBitmap(item.imagePath, item.imageBytes)
    val overlayBitmaps = rememberPackImageBitmaps(item.overlayImageAssets)

    val shape = RoundedCornerShape(8.dp)
    val cardModifier =
        modifier
            .animateContentSize()
            .clip(shape)
            .then(onCardClick?.let { Modifier.clickable(onClick = it) } ?: Modifier)
            .semantics { contentDescription = status }
    if (isExpanded) {
        val isUnavailableUniversalTrackerItem = textOnly && !item.isActive
        Surface(
            modifier =
                cardModifier.border(
                    2.dp,
                    if (isUnavailableUniversalTrackerItem) MaterialTheme.colorScheme.outline
                    else MaterialTheme.colorScheme.primary,
                    shape,
                ),
            color =
                if (isUnavailableUniversalTrackerItem) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                },
            shape = shape,
        ) {
            if (textOnly) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(10.dp)
                            .alpha(if (isUnavailableUniversalTrackerItem) 0.62f else 1f)
                ) {
                    Text(item.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = status,
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    item.quantity?.let { quantity ->
                        Text(
                            text = stringResource(Res.string.item_count, quantity),
                            modifier = Modifier.padding(top = 2.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(item.label, style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackerItemImage(
                            item = item,
                            bitmap = bitmap,
                            overlayBitmaps = overlayBitmaps,
                            modifier = Modifier.size(72.dp),
                            imageSize = 56.dp,
                        )
                        Text(
                            text = status,
                            modifier =
                                Modifier.widthIn(min = 160.dp * LocalDensity.current.fontScale)
                                    .weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (onItemStateChanged != null) {
                        TrackerItemStateControls(item, onItemStateChanged)
                    }
                }
            }
        }
    } else {
        Column(modifier = cardModifier) {
            TrackerItemImage(
                item = item,
                bitmap = bitmap,
                overlayBitmaps = overlayBitmaps,
                modifier =
                    Modifier.width(if (isLarge) LARGE_ITEM_CARD_WIDTH else ITEM_CARD_WIDTH)
                        .height(if (isLarge) LARGE_ITEM_IMAGE_HEIGHT else ITEM_IMAGE_HEIGHT),
                imageSize = if (isLarge) LARGE_ITEM_IMAGE_SIZE else ITEM_IMAGE_SIZE,
            )
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp),
                modifier = Modifier.width(if (isLarge) LARGE_ITEM_CARD_WIDTH else ITEM_CARD_WIDTH),
            ) {
                Text(
                    text = status,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal val ITEM_CARD_WIDTH = 42.dp
internal val ITEM_IMAGE_HEIGHT = 40.dp
internal val ITEM_IMAGE_SIZE = 30.dp
internal val LARGE_ITEM_CARD_WIDTH = 64.dp
internal val LARGE_ITEM_IMAGE_HEIGHT = 52.dp
internal val LARGE_ITEM_IMAGE_SIZE = 42.dp
