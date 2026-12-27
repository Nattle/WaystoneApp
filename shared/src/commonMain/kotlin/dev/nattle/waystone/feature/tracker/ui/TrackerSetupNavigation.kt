package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.setup_navigation_connection
import waystone.shared.generated.resources.setup_navigation_saved_slots
import waystone.shared.generated.resources.setup_navigation_step_one
import waystone.shared.generated.resources.setup_navigation_step_three
import waystone.shared.generated.resources.setup_navigation_step_two
import waystone.shared.generated.resources.setup_navigation_tracker

@Composable
internal fun SetupNavigation(
    destination: TrackerSetupDestination,
    enabled: Boolean,
    onSavedSlotsSelected: () -> Unit,
    onTrackerSelected: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SetupNavigationItem(
                step = stringResource(Res.string.setup_navigation_step_one),
                label = stringResource(Res.string.setup_navigation_saved_slots),
                selected = false,
                completed = true,
                enabled = enabled,
                onClick = onSavedSlotsSelected,
                modifier = Modifier.weight(1f),
            )
            SetupNavigationArrow(active = true)
            SetupNavigationItem(
                step = stringResource(Res.string.setup_navigation_step_two),
                label = stringResource(Res.string.setup_navigation_tracker),
                selected = destination == TrackerSetupDestination.Tracker,
                completed = destination == TrackerSetupDestination.Connection,
                enabled = enabled && destination == TrackerSetupDestination.Connection,
                onClick = onTrackerSelected,
                modifier = Modifier.weight(1f),
            )
            SetupNavigationArrow(active = destination == TrackerSetupDestination.Connection)
            SetupNavigationItem(
                step = stringResource(Res.string.setup_navigation_step_three),
                label = stringResource(Res.string.setup_navigation_connection),
                selected = destination == TrackerSetupDestination.Connection,
                completed = false,
                enabled = false,
                onClick = {},
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SetupNavigationItem(
    step: String,
    label: String,
    selected: Boolean,
    completed: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val indicatorColor =
        when {
            selected -> MaterialTheme.colorScheme.primary
            completed -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
        }
    val indicatorContentColor =
        when {
            selected -> MaterialTheme.colorScheme.onPrimary
            completed -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        }
    val labelColor =
        when {
            selected -> MaterialTheme.colorScheme.primary
            completed -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f)
        }
    Column(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.size(20.dp),
            shape = CircleShape,
            color = indicatorColor,
        ) {
            Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelSmall,
                    color = indicatorContentColor,
                )
            }
        }
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun SetupNavigationArrow(active: Boolean) {
    SetupDirectionIcon(
        pointsRight = true,
        tint =
            if (active) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f),
        modifier = Modifier.size(18.dp),
    )
}
