package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.marker_check_count

@Composable
fun MarkerRows(markers: List<TrackerMarkerViewState>, onMarkerSelected: (String) -> Unit) {
    val colors = waystoneColors
    val scrollState = rememberScrollState()
    val selectedIndex = markers.indexOfFirst { it.isSelected }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0) {
            scrollState.animateScrollTo((selectedIndex * 32).coerceAtLeast(0))
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        markers.forEach { marker ->
            val stateLabel = stringResource(marker.stateLabelRes)
            val label = buildString {
                append(if (marker.isSelected) "> " else "· ")
                append(marker.label.uppercase())
                append("  //  ")
                append(stateLabel.uppercase())
                if (marker.checkCount > 1) {
                    append("  //  ")
                    append(Res.string.marker_check_count.asUiText(marker.checkCount).asString())
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color =
                    if (marker.isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                modifier =
                    Modifier.fillMaxWidth()
                        .background(
                            if (marker.isSelected) colors.primary
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                            MaterialTheme.shapes.extraSmall,
                        )
                        .clickable { onMarkerSelected(marker.id) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}
