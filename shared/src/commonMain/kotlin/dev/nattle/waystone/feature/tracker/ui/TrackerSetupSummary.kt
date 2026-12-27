package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.setup_selected_tracker
import waystone.shared.generated.resources.setup_variant_summary
import waystone.shared.generated.resources.tracker_mode_text_client
import waystone.shared.generated.resources.tracker_mode_universal

@Composable
internal fun TrackerSetupSummary(
    state: TrackerViewState,
    onVariantSelected: (String) -> Unit,
) {
    var showVariants by
        remember(state.importState.importedPackageName) {
            mutableStateOf(false)
        }
    val selectedVariant =
        state.importState.variants.firstOrNull { it.uid == state.importState.selectedVariantUid }
    val trackerLabel =
        when (state.importState.trackerMode) {
            TrackerMode.TextClientOnly -> stringResource(Res.string.tracker_mode_text_client)
            TrackerMode.UniversalTracker ->
                state.importState.importedPackageName
                    ?: stringResource(Res.string.tracker_mode_universal)
            TrackerMode.PopTracker -> state.importState.importedPackageName.orEmpty()
        }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    stringResource(Res.string.setup_selected_tracker),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = trackerLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.importState.variants.size > 1) {
                    Box {
                        SettingsMenuButton(
                            text =
                                stringResource(
                                    Res.string.setup_variant_summary,
                                    selectedVariant?.displayName
                                        ?: state.importState.variants.first().displayName,
                                ),
                            onClick = { showVariants = true },
                        )
                        TrackerDropdownMenu(
                            expanded = showVariants,
                            onDismissRequest = { showVariants = false },
                        ) {
                            state.importState.variants.forEach { variant ->
                                DropdownMenuItem(
                                    text = { Text(variant.displayName) },
                                    onClick = {
                                        showVariants = false
                                        if (variant.uid != state.importState.selectedVariantUid) {
                                            onVariantSelected(variant.uid)
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else {
                    selectedVariant?.let { variant ->
                        Text(
                            stringResource(Res.string.setup_variant_summary, variant.displayName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
