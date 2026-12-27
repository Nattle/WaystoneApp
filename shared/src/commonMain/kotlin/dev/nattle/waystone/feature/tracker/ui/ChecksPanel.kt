package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksFilter
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksStatusFilter
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksView
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.checks_empty
import waystone.shared.generated.resources.checks_group_match_many
import waystone.shared.generated.resources.checks_group_match_one
import waystone.shared.generated.resources.checks_server_supplied
import waystone.shared.generated.resources.checks_shared_group_title

@Composable
fun ChecksPanel(
    state: TrackerChecksViewState,
    onFilterSelected: (TrackerChecksFilter) -> Unit,
    showExternalMapPackNotice: Boolean = false,
    onDismissExternalMapPackNotice: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val showingHistory = state.filter.view == TrackerChecksView.History
    val showingMapSummary = state.filter.view == TrackerChecksView.MapSummary
    val visibleCount = state.visibleCheckCount()
    val hasChecks =
        if (showingHistory) state.completedChecks.isNotEmpty() else state.mapGroups.isNotEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        stickyHeader {
            ChecksToolbar(
                state = state,
                visibleCount = visibleCount,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                onFilterSelected = onFilterSelected,
            )
        }
        if (showExternalMapPackNotice) {
            item(key = "external-map-pack-notice") {
                ExternalMapPackNotice(
                    onDismiss = onDismissExternalMapPackNotice,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        if (showingHistory) {
            itemsIndexed(
                state.completedChecks,
                key = { index, check -> "completed/$index/${check.id}" },
            ) { _, check ->
                CheckRow(check = check, showMapName = check.mapLabel.isNotBlank())
            }
        } else {
            state.mapGroups.forEachIndexed { groupIndex, group ->
                item(key = "header/$groupIndex/${group.mapId}") {
                    CheckGroupHeader(
                        group = group,
                        showMatchCount = state.filter.statusFilters.isNotEmpty(),
                    )
                }
                if (!showingMapSummary) {
                    items(
                        group.checks,
                        key = { check -> "check/$groupIndex/${check.id}" },
                    ) { check ->
                        CheckRow(check = check, showMapName = group.isSharedChecksGroup)
                    }
                }
            }
        }
        if (!hasChecks) {
            item {
                Text(
                    text = stringResource(Res.string.checks_empty),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal fun TrackerChecksViewState.visibleCheckCount(): Int =
    (if (filter.view == TrackerChecksView.History) completedChecks
        else mapGroups.flatMap { it.checks })
        .distinctBy { it.id }
        .sumOf { it.checkCount }

@Composable
private fun CheckGroupHeader(
    group: TrackerCheckGroupViewState,
    showMatchCount: Boolean,
) {
    val completeCount =
        group.checks
            .filter { it.state == TrackerCheckStateViewState.Complete }
            .sumOf { it.checkCount }
    val totalCount = group.checks.sumOf { it.checkCount }
    Row(
        modifier =
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CheckStatePie(
            states = group.checks.flatMap { check -> List(check.checkCount) { check.state } },
            modifier = Modifier.size(28.dp),
        )
        Text(
            text =
                if (group.isSharedChecksGroup) {
                    stringResource(Res.string.checks_shared_group_title)
                } else if (group.isServerSupplied) {
                    stringResource(Res.string.checks_server_supplied)
                } else {
                    group.mapLabel
                },
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text =
                if (showMatchCount) {
                    stringResource(
                        if (totalCount == 1) Res.string.checks_group_match_one
                        else Res.string.checks_group_match_many,
                        totalCount,
                    )
                } else {
                    "$completeCount/$totalCount"
                },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CheckRow(check: TrackerCheckViewState, showMapName: Boolean = false) {
    val label = check.labelText?.asString() ?: check.label
    val stateLabel = stringResource(check.state.labelRes)
    val visibleSecondaryLabel =
        when {
            showMapName && check.occurrenceMapLabels.isNotEmpty() ->
                check.occurrenceMapLabels.joinToString(" · ")
            showMapName -> check.mapLabel.takeIf { it.isNotBlank() }
            else -> null
        }
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .semantics {
                    contentDescription =
                        listOfNotNull(label, stateLabel, visibleSecondaryLabel).joinToString(", ")
                }
                .padding(start = 24.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CheckStateDot(check.state, Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!visibleSecondaryLabel.isNullOrBlank()) {
                Text(
                    text = visibleSecondaryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    )
}

@Composable
private fun CheckStateDot(state: TrackerCheckStateViewState, modifier: Modifier = Modifier) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    Canvas(modifier = modifier) {
        drawCircle(color = state.markerColor())
        drawCircle(
            color = surfaceColor,
            radius = size.minDimension * 0.18f,
        )
    }
}

@Composable
private fun CheckStatePie(
    states: List<TrackerCheckStateViewState>,
    modifier: Modifier = Modifier,
) {
    val stateCounts = states.groupingBy { it }.eachCount()
    Canvas(modifier = modifier) {
        var startAngle = -90f
        stateCounts.entries
            .sortedBy { it.key.ordinal }
            .forEach { (state, count) ->
                val sweepAngle = 360f * count / states.size.coerceAtLeast(1)
                drawArc(
                    color = state.markerColor(),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = true,
                )
                startAngle += sweepAngle
            }
    }
}

@Preview(name = "Checks filters", widthDp = 360, heightDp = 420)
@Composable
private fun ChecksPanelFiltersPreview() {
    WaystoneTheme {
        Surface {
            ChecksPanel(
                state =
                    TrackerChecksViewState(
                        filter =
                            TrackerChecksFilter(
                                statusFilters =
                                    setOf(
                                        TrackerChecksStatusFilter.Open,
                                        TrackerChecksStatusFilter.Reachable,
                                    )
                            ),
                        totalCheckCount = 3,
                        mapGroups =
                            listOf(
                                TrackerCheckGroupViewState(
                                    mapId = "overworld",
                                    mapLabel = "Overworld",
                                    checks =
                                        listOf(
                                            TrackerCheckViewState(
                                                id = "chest",
                                                label = "East Forest Chest",
                                                mapLabel = "Overworld",
                                                state = TrackerCheckStateViewState.Available,
                                            ),
                                            TrackerCheckViewState(
                                                id = "well",
                                                label = "Wishing Well",
                                                mapLabel = "Overworld",
                                                state = TrackerCheckStateViewState.Inspectable,
                                            ),
                                        ),
                                )
                            ),
                    ),
                onFilterSelected = {},
            )
        }
    }
}
