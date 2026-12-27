package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.settings_pack_empty

@Composable
fun PackSettingsPanel(
    groups: List<TrackerItemGroupViewState>,
    onImagesRequested: (List<String>) -> Unit,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = groups.flatMap { it.rows.flatten() }
    if (items.isEmpty()) {
        Text(
            stringResource(Res.string.settings_pack_empty),
            modifier = modifier,
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            count = items.size,
            key = { index -> "pack-setting-$index-${items[index].id}" },
        ) { index ->
            val item = items[index]
            PackSettingCard(
                item = item,
                onImagesRequested = onImagesRequested,
                onItemStateChanged = onItemStateChanged,
            )
        }
    }
}

@Composable
private fun PackSettingCard(
    item: TrackerItemViewState,
    onImagesRequested: (List<String>) -> Unit,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
) {
    RequestTrackerItemImages(item, onImagesRequested)
    val bitmap = rememberPackImageBitmap(item.imagePath, item.imageBytes)
    val overlayBitmaps = rememberPackImageBitmaps(item.overlayImageAssets)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackerItemImage(
                item = item,
                bitmap = bitmap,
                overlayBitmaps = overlayBitmaps,
                modifier = Modifier.size(54.dp),
                imageSize = 42.dp,
            )
            Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
                Text(item.label, style = MaterialTheme.typography.titleSmall)
                Text(item.status.asString(), style = MaterialTheme.typography.bodySmall)
            }
            TrackerItemStateControls(item, onItemStateChanged)
        }
    }
}
