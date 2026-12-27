package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsMenuButton(
    text: String,
    onClick: () -> Unit,
    supportingText: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(text, style = MaterialTheme.typography.titleSmall)
                if (supportingText != null) {
                    Text(
                        supportingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            DisclosureChevron()
        }
    }
}

@Composable
private fun DisclosureChevron() {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = Modifier.size(20.dp)) {
        val centerX = size.width / 2f
        val centerY = size.height / 2f
        val arm = size.width * 0.2f
        val drop = size.height * 0.14f
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(centerX - arm, centerY - drop),
            end = androidx.compose.ui.geometry.Offset(centerX, centerY + drop),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(centerX, centerY + drop),
            end = androidx.compose.ui.geometry.Offset(centerX + arm, centerY - drop),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun ConnectedDisplaySelector(
    selectedMode: ConnectedDisplayMode,
    onModeSelected: (ConnectedDisplayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsMenuButton(
            text = stringResource(selectedMode.displayNameRes),
            onClick = { expanded = true },
            supportingText = stringResource(selectedMode.descriptionRes),
        )
        TrackerDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(),
        ) {
            ConnectedDisplayMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = {
                        Column(
                            modifier =
                                Modifier.background(
                                        if (mode == selectedMode) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        } else {
                                            Color.Transparent
                                        },
                                        MaterialTheme.shapes.extraSmall,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                stringResource(mode.displayNameRes),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                stringResource(mode.descriptionRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onModeSelected(mode)
                    },
                )
            }
        }
    }
}
