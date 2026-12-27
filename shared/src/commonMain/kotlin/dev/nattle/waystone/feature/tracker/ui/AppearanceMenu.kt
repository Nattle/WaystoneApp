package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.UiStateEvent
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.settings_label_color_mode
import waystone.shared.generated.resources.settings_label_theme

@Composable
fun AppearanceMenu(
    selectedTheme: WaystoneThemeStyle,
    selectedMode: WaystoneThemeMode,
    onThemeSelected: (WaystoneThemeStyle) -> Unit,
    onModeSelected: (WaystoneThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    UiStateEvent(
        "appearance",
        buildJsonObject {
            put("theme", selectedTheme.name)
            put("mode", selectedMode.name)
        },
    )
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppearanceSelector(
            label = stringResource(Res.string.settings_label_theme),
            selectedLabel = stringResource(selectedTheme.displayNameRes),
            supportingText = stringResource(selectedTheme.descriptionRes),
            options = WaystoneThemeStyle.entries,
            selectedOption = selectedTheme,
            optionLabel = { stringResource(it.displayNameRes) },
            onSelected = onThemeSelected,
        )
        AppearanceSelector(
            label = stringResource(Res.string.settings_label_color_mode),
            selectedLabel = stringResource(selectedMode.displayNameRes),
            supportingText = null,
            options = WaystoneThemeMode.entries,
            selectedOption = selectedMode,
            optionLabel = { stringResource(it.displayNameRes) },
            onSelected = onModeSelected,
        )
    }
}

@Composable
private fun <T> AppearanceSelector(
    label: String,
    selectedLabel: String,
    supportingText: String?,
    options: List<T>,
    selectedOption: T,
    optionLabel: @Composable (T) -> String,
    onSelected: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            SettingsMenuButton(
                text = selectedLabel,
                onClick = { expanded = true },
                supportingText = supportingText,
            )
            TrackerDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.fillMaxWidth(),
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                optionLabel(option),
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .background(
                                            if (option == selectedOption) {
                                                MaterialTheme.colorScheme.primary.copy(
                                                    alpha = 0.12f
                                                )
                                            } else {
                                                Color.Transparent
                                            },
                                            MaterialTheme.shapes.extraSmall,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelected(option)
                        },
                    )
                }
            }
        }
    }
}
