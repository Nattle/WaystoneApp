package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksFilter
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksStatusFilter
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksView
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.checks_clear_filters
import waystone.shared.generated.resources.checks_count_format
import waystone.shared.generated.resources.checks_filter_menu_hint
import waystone.shared.generated.resources.checks_filter_open
import waystone.shared.generated.resources.checks_filter_reachable
import waystone.shared.generated.resources.checks_filters
import waystone.shared.generated.resources.checks_filters_active
import waystone.shared.generated.resources.checks_group_duplicate_checks
import waystone.shared.generated.resources.checks_history_count_format
import waystone.shared.generated.resources.checks_view_history
import waystone.shared.generated.resources.checks_view_list
import waystone.shared.generated.resources.checks_view_map_summary
import waystone.shared.generated.resources.menu_checks

@Composable
internal fun ChecksToolbar(
    state: TrackerChecksViewState,
    visibleCount: Int,
    modifier: Modifier = Modifier,
    onFilterSelected: (TrackerChecksFilter) -> Unit,
) {
    val filter = state.filter
    val selectedFilterCount =
        filter.statusFilters.size +
            if (filter.view == TrackerChecksView.List && !filter.groupDuplicateChecks) 1 else 0
    val summary =
        if (filter.view == TrackerChecksView.History) {
            stringResource(Res.string.checks_history_count_format, visibleCount)
        } else {
            stringResource(
                Res.string.checks_count_format,
                visibleCount,
                state.totalCheckCount,
            )
        }
    val viewLabel =
        stringResource(
            when (filter.view) {
                TrackerChecksView.List -> Res.string.checks_view_list
                TrackerChecksView.MapSummary -> Res.string.checks_view_map_summary
                TrackerChecksView.History -> Res.string.checks_view_history
            }
        )
    var showViewMenu by remember { mutableStateOf(false) }
    var showFiltersMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(Res.string.menu_checks),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (filter.view != TrackerChecksView.History) {
                Box {
                    OutlinedButton(
                        onClick = { showFiltersMenu = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        shape = MaterialTheme.shapes.small,
                        colors =
                            ButtonDefaults.outlinedButtonColors(
                                containerColor =
                                    if (selectedFilterCount > 0) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                contentColor =
                                    if (selectedFilterCount > 0) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                            ),
                    ) {
                        Text(
                            text =
                                if (selectedFilterCount == 0) {
                                    stringResource(Res.string.checks_filters)
                                } else {
                                    stringResource(
                                        Res.string.checks_filters_active,
                                        selectedFilterCount,
                                    )
                                },
                            maxLines = 1,
                        )
                    }
                    TrackerDropdownMenu(
                        expanded = showFiltersMenu,
                        onDismissRequest = { showFiltersMenu = false },
                    ) {
                        Text(
                            text = stringResource(Res.string.checks_filter_menu_hint),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusFilterItem(
                            label = stringResource(Res.string.checks_filter_open),
                            checked = TrackerChecksStatusFilter.Open in filter.statusFilters,
                            onClick = {
                                onFilterSelected(filter.toggle(TrackerChecksStatusFilter.Open))
                            },
                        )
                        StatusFilterItem(
                            label = stringResource(Res.string.checks_filter_reachable),
                            checked = TrackerChecksStatusFilter.Reachable in filter.statusFilters,
                            onClick = {
                                onFilterSelected(filter.toggle(TrackerChecksStatusFilter.Reachable))
                            },
                        )
                        if (filter.view == TrackerChecksView.List) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            StatusFilterItem(
                                label = stringResource(Res.string.checks_group_duplicate_checks),
                                checked = filter.groupDuplicateChecks,
                                onClick = {
                                    onFilterSelected(
                                        filter.copy(
                                            groupDuplicateChecks = !filter.groupDuplicateChecks
                                        )
                                    )
                                },
                            )
                        }
                        if (selectedFilterCount > 0) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.checks_clear_filters)) },
                                onClick = {
                                    onFilterSelected(
                                        filter.copy(
                                            statusFilters = emptySet(),
                                            groupDuplicateChecks =
                                                if (filter.view == TrackerChecksView.List) true
                                                else filter.groupDuplicateChecks,
                                        )
                                    )
                                },
                            )
                        }
                    }
                }
            }
            Box {
                OutlinedButton(
                    onClick = { showViewMenu = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(text = viewLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(4.dp))
                    Text("▾", style = MaterialTheme.typography.labelLarge)
                }
                TrackerDropdownMenu(
                    expanded = showViewMenu,
                    onDismissRequest = { showViewMenu = false },
                ) {
                    TrackerChecksView.entries.forEach { view ->
                        val optionLabel =
                            when (view) {
                                TrackerChecksView.List -> Res.string.checks_view_list
                                TrackerChecksView.MapSummary -> Res.string.checks_view_map_summary
                                TrackerChecksView.History -> Res.string.checks_view_history
                            }
                        DropdownMenuItem(
                            text = { Text(stringResource(optionLabel)) },
                            trailingIcon = {
                                if (filter.view == view) {
                                    Text(
                                        text = "✓",
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            },
                            onClick = {
                                showViewMenu = false
                                if (view == TrackerChecksView.History) {
                                    showFiltersMenu = false
                                }
                                onFilterSelected(
                                    filter.copy(
                                        view = view,
                                        statusFilters =
                                            if (view == TrackerChecksView.History) emptySet()
                                            else filter.statusFilters,
                                    )
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun TrackerChecksFilter.toggle(
    statusFilter: TrackerChecksStatusFilter
): TrackerChecksFilter =
    copy(
        statusFilters =
            if (statusFilter in statusFilters) statusFilters - statusFilter
            else statusFilters + statusFilter
    )

@Composable
private fun StatusFilterItem(label: String, checked: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Checkbox(checked = checked, onCheckedChange = null) },
        onClick = onClick,
    )
}
