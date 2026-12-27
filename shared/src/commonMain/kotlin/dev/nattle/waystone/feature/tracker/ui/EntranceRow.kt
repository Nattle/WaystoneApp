package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceAccess
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceDirection
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceDiscovery
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceEligibility
import dev.nattle.waystone.feature.tracker.domain.TrackerEntrancePairing
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.entrances_access_label
import waystone.shared.generated.resources.entrances_blocked
import waystone.shared.generated.resources.entrances_coupled
import waystone.shared.generated.resources.entrances_destination_label
import waystone.shared.generated.resources.entrances_discovered
import waystone.shared.generated.resources.entrances_discovery_label
import waystone.shared.generated.resources.entrances_discovery_unknown
import waystone.shared.generated.resources.entrances_eligibility_unknown
import waystone.shared.generated.resources.entrances_hidden_destination
import waystone.shared.generated.resources.entrances_no_link_reported
import waystone.shared.generated.resources.entrances_not_discovered
import waystone.shared.generated.resources.entrances_one_way
import waystone.shared.generated.resources.entrances_reachable
import waystone.shared.generated.resources.entrances_unknown_access
import waystone.shared.generated.resources.entrances_unlinked

@Composable
internal fun EntranceRow(link: TrackerEntranceViewState, modifier: Modifier = Modifier) {
    val destination =
        when (link.pairing) {
            TrackerEntrancePairing.Unknown -> stringResource(Res.string.entrances_no_link_reported)
            TrackerEntrancePairing.Unlinked -> stringResource(Res.string.entrances_unlinked)
            TrackerEntrancePairing.Hidden -> stringResource(Res.string.entrances_hidden_destination)
            TrackerEntrancePairing.Known ->
                link.destinationLabel
                    ?: link.destinationRegion
                    ?: stringResource(Res.string.entrances_no_link_reported)
        }
    val access =
        when (link.access) {
            TrackerEntranceAccess.Reachable -> stringResource(Res.string.entrances_reachable)
            TrackerEntranceAccess.Blocked -> stringResource(Res.string.entrances_blocked)
            TrackerEntranceAccess.Unknown -> stringResource(Res.string.entrances_unknown_access)
        }
    val discovered =
        when (link.discovery) {
            TrackerEntranceDiscovery.Discovered -> stringResource(Res.string.entrances_discovered)
            TrackerEntranceDiscovery.Undiscovered ->
                stringResource(Res.string.entrances_not_discovered)
            TrackerEntranceDiscovery.Unknown ->
                stringResource(Res.string.entrances_discovery_unknown)
        }
    val direction =
        when (link.direction) {
            TrackerEntranceDirection.OneWay -> stringResource(Res.string.entrances_one_way)
            TrackerEntranceDirection.Coupled -> stringResource(Res.string.entrances_coupled)
            TrackerEntranceDirection.Unknown -> null
        }
    val eligibility =
        if (link.eligibility == TrackerEntranceEligibility.Unknown) {
            stringResource(Res.string.entrances_eligibility_unknown)
        } else {
            null
        }
    val destinationLabel = stringResource(Res.string.entrances_destination_label)
    val discoveryLabel = stringResource(Res.string.entrances_discovery_label)
    val accessLabel = stringResource(Res.string.entrances_access_label)
    Surface(
        modifier =
            modifier.fillMaxWidth().semantics {
                contentDescription =
                    listOfNotNull(
                            link.label,
                            link.sourceRegion.takeIf { it != link.label },
                            "$destinationLabel: $destination",
                            "$discoveryLabel: $discovered",
                            "$accessLabel: $access",
                            direction,
                            eligibility,
                        )
                        .joinToString(", ")
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    link.label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                if (direction != null) {
                    Text(
                        direction,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    destinationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(destination, style = MaterialTheme.typography.bodyLarge)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                EntranceStatus(
                    label = stringResource(Res.string.entrances_discovery_label),
                    value = discovered,
                    modifier = Modifier.weight(1f),
                )
                EntranceStatus(
                    label = stringResource(Res.string.entrances_access_label),
                    value = access,
                    modifier = Modifier.weight(1f),
                )
            }
            if (eligibility != null) {
                Text(
                    eligibility,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EntranceStatus(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
