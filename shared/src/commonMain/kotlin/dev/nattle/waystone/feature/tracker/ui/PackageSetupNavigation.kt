package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal enum class SetupNavigationDirection {
    Back,
    Forward,
}

@Composable
internal fun SetupNavigationAction(
    label: String,
    direction: SetupNavigationDirection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clickable(
                    enabled = enabled,
                    role = androidx.compose.ui.semantics.Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (direction == SetupNavigationDirection.Back) {
            SetupDirectionArrow(pointsRight = false, enabled = enabled)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color =
                if (enabled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        )
        if (direction == SetupNavigationDirection.Forward) {
            SetupDirectionArrow(pointsRight = true, enabled = enabled)
        }
    }
}

@Composable
private fun SetupDirectionArrow(pointsRight: Boolean, enabled: Boolean) {
    val arrowColor =
        if (enabled) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = Modifier.size(40.dp),
        shape = CircleShape,
        color =
            if (enabled) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            SetupDirectionIcon(
                pointsRight = pointsRight,
                tint = arrowColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
