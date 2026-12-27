package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_close

@Composable
fun TrackerItemDetailDialog(
    item: TrackerItemViewState,
    onDismissed: () -> Unit,
    onImagesRequested: (List<String>) -> Unit,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissed,
        text = {
            TrackerItemCard(
                item = item,
                isExpanded = true,
                isLarge = false,
                textOnly = false,
                onImagesRequested = onImagesRequested,
                onCardClick = null,
                onItemStateChanged = onItemStateChanged,
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(onClick = onDismissed) { Text(stringResource(Res.string.generic_close)) }
        },
    )
}
