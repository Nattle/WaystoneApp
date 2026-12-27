package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceAccess
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceDirection
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceDiscovery
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceEligibility
import dev.nattle.waystone.feature.tracker.domain.TrackerEntrancePairing
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerEntrancesViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.entrances_empty
import waystone.shared.generated.resources.entrances_how_to_read

@Composable
fun EntrancesPanel(
    state: TrackerEntrancesViewState,
    onRevealChanged: (Boolean) -> Unit,
    showExternalMapPackNotice: Boolean = false,
    onDismissExternalMapPackNotice: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var reachableOnly by rememberSaveable { mutableStateOf(false) }
    var undiscoveredOnly by rememberSaveable { mutableStateOf(false) }
    val visibleLinks =
        state.links.filter { link ->
            (!reachableOnly || link.access == TrackerEntranceAccess.Reachable) &&
                (!undiscoveredOnly || link.discovery != TrackerEntranceDiscovery.Discovered) &&
                (query.isBlank() ||
                    link.sourceRegion.contains(query, ignoreCase = true) ||
                    link.label.contains(query, ignoreCase = true) ||
                    link.destinationLabel?.contains(query, ignoreCase = true) == true ||
                    link.destinationRegion?.contains(query, ignoreCase = true) == true)
        }
    val hasAreaGroups =
        state.links.any { it.sourceRegion != it.id && it.sourceRegion != it.label } ||
            state.links.groupBy { it.sourceRegion }.any { it.value.size > 1 }
    val groupedLinks =
        if (hasAreaGroups) visibleLinks.groupBy { it.sourceRegion }.toList().sortedBy { it.first }
        else listOf("" to visibleLinks.sortedBy { it.label })
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        stickyHeader {
            Box(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                EntrancesToolbar(
                    state = state,
                    visibleCount = visibleLinks.size,
                    query = query,
                    onQueryChanged = { query = it },
                    reachableOnly = reachableOnly,
                    onReachableOnlyChanged = { reachableOnly = it },
                    undiscoveredOnly = undiscoveredOnly,
                    onUndiscoveredOnlyChanged = { undiscoveredOnly = it },
                    onRevealChanged = onRevealChanged,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        if (showExternalMapPackNotice) {
            item(key = "external-map-pack-notice") {
                ExternalMapPackNotice(
                    onDismiss = onDismissExternalMapPackNotice,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
        item(key = "entrance-guide") {
            Text(
                text = stringResource(Res.string.entrances_how_to_read),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        groupedLinks.forEach { (region, links) ->
            if (region.isNotBlank()) {
                item(key = "region:$region") {
                    Text(
                        text = region,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
            items(links, key = { "entrance:${it.id}" }) { link ->
                EntranceRow(link = link, modifier = Modifier.padding(horizontal = 10.dp))
            }
        }
        if (visibleLinks.isEmpty()) {
            item {
                Text(
                    stringResource(Res.string.entrances_empty),
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview
@Composable
private fun EntrancesPanelPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        EntrancesPanel(
            state =
                TrackerEntrancesViewState(
                    links =
                        listOf(
                            TrackerEntranceViewState(
                                id = "grove",
                                label = "Grove doorway",
                                sourceRegion = "Grove of Spirits",
                                destinationLabel = "Lost Cemetery doorway",
                                destinationRegion = "Lost Cemetery",
                                pairing = TrackerEntrancePairing.Known,
                                discovery = TrackerEntranceDiscovery.Discovered,
                                access = TrackerEntranceAccess.Reachable,
                                eligibility = TrackerEntranceEligibility.Active,
                                direction = TrackerEntranceDirection.Coupled,
                            ),
                            TrackerEntranceViewState(
                                id = "crypt",
                                label = "Crypt entrance",
                                sourceRegion = "Crypt entrance",
                                pairing = TrackerEntrancePairing.Hidden,
                                discovery = TrackerEntranceDiscovery.Undiscovered,
                                access = TrackerEntranceAccess.Blocked,
                                eligibility = TrackerEntranceEligibility.Active,
                            ),
                        ),
                    canRevealSeedPairings = true,
                ),
            onRevealChanged = {},
        )
    }
}
