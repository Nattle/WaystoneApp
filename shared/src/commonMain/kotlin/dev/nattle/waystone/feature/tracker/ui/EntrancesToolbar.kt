package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerEntrancesViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.entrances_count_format
import waystone.shared.generated.resources.entrances_filter_count
import waystone.shared.generated.resources.entrances_filters
import waystone.shared.generated.resources.entrances_reachable_only
import waystone.shared.generated.resources.entrances_reveal
import waystone.shared.generated.resources.entrances_reveal_description
import waystone.shared.generated.resources.entrances_search
import waystone.shared.generated.resources.entrances_undiscovered_only
import waystone.shared.generated.resources.menu_entrances

@Composable
internal fun EntrancesToolbar(
    state: TrackerEntrancesViewState,
    visibleCount: Int,
    query: String,
    onQueryChanged: (String) -> Unit,
    reachableOnly: Boolean,
    onReachableOnlyChanged: (Boolean) -> Unit,
    undiscoveredOnly: Boolean,
    onUndiscoveredOnlyChanged: (Boolean) -> Unit,
    onRevealChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showFiltersMenu by remember { mutableStateOf(false) }
    val activeFilterCount = listOf(reachableOnly, undiscoveredOnly).count { it }
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(Res.string.menu_entrances),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(
                            Res.string.entrances_count_format,
                            visibleCount,
                            state.links.size,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    OutlinedButton(
                        onClick = { showFiltersMenu = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = MaterialTheme.shapes.small,
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                containerColor =
                                    if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                            ),
                    ) {
                        Text(
                            if (activeFilterCount == 0) {
                                stringResource(Res.string.entrances_filters)
                            } else {
                                stringResource(Res.string.entrances_filter_count, activeFilterCount)
                            }
                        )
                    }
                    TrackerDropdownMenu(
                        expanded = showFiltersMenu,
                        onDismissRequest = { showFiltersMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.entrances_reachable_only)) },
                            leadingIcon = {
                                Checkbox(checked = reachableOnly, onCheckedChange = null)
                            },
                            onClick = { onReachableOnlyChanged(!reachableOnly) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.entrances_undiscovered_only)) },
                            leadingIcon = {
                                Checkbox(checked = undiscoveredOnly, onCheckedChange = null)
                            },
                            onClick = { onUndiscoveredOnlyChanged(!undiscoveredOnly) },
                        )
                        if (state.canRevealSeedPairings) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(stringResource(Res.string.entrances_reveal))
                                        Text(
                                            stringResource(Res.string.entrances_reveal_description),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                trailingIcon = {
                                    Switch(
                                        checked = state.revealSeedPairings,
                                        onCheckedChange = null,
                                    )
                                },
                                onClick = {
                                    onRevealChanged(!state.revealSeedPairings)
                                    showFiltersMenu = false
                                },
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChanged,
                placeholder = { Text(stringResource(Res.string.entrances_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
