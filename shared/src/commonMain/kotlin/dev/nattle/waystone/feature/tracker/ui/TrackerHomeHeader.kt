package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.menu_about
import waystone.shared.generated.resources.menu_community_events
import waystone.shared.generated.resources.menu_help
import waystone.shared.generated.resources.menu_popular_games
import waystone.shared.generated.resources.menu_settings
import waystone.shared.generated.resources.menu_title

@Composable
internal fun TrackerHomeHeader(
    title: String,
    useSideMenu: Boolean,
    homeMenuExpanded: Boolean,
    onMenuExpandedChanged: (Boolean) -> Unit,
    onHelpRequested: () -> Unit,
    onLeaderboardRequested: () -> Unit,
    onCommunityEventsRequested: () -> Unit,
    onSettingsRequested: () -> Unit,
    onAboutRequested: () -> Unit,
) {
    val colors = waystoneColors
    val language = waystoneLanguage
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title.uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.paper,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        onHelpRequested()
                    },
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(Res.string.menu_help))
                }

                Box {
                    OutlinedButton(
                        onClick = { onMenuExpandedChanged(true) },
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(stringResource(Res.string.menu_title))
                    }
                    if (!useSideMenu) {
                        TrackerDropdownMenu(
                            expanded = homeMenuExpanded,
                            onDismissRequest = { onMenuExpandedChanged(false) },
                        ) {
                            TrackerHomeMenu(
                                onLeaderboardRequested = onLeaderboardRequested,
                                onCommunityEventsRequested = onCommunityEventsRequested,
                                onSettingsRequested = onSettingsRequested,
                                onAboutRequested = onAboutRequested,
                            )
                        }
                    }
                }
            }
        }
        Text(
            language.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun TrackerHomeMenu(
    onLeaderboardRequested: () -> Unit,
    onCommunityEventsRequested: () -> Unit,
    onSettingsRequested: () -> Unit,
    onAboutRequested: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.menu_popular_games)) },
        onClick = onLeaderboardRequested,
    )
    val showCommunityEvent = false
    if (showCommunityEvent) {
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.menu_community_events)) },
            onClick = onCommunityEventsRequested,
        )
    }
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.menu_settings)) },
        onClick = onSettingsRequested,
    )
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.menu_about)) },
        onClick = onAboutRequested,
    )
}
