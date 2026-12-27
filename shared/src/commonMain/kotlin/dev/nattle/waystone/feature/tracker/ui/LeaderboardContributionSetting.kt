package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.settings_privacy_connection_data_summary
import waystone.shared.generated.resources.settings_privacy_connection_data_title
import waystone.shared.generated.resources.settings_privacy_leaderboard_summary
import waystone.shared.generated.resources.settings_privacy_leaderboard_title
import waystone.shared.generated.resources.settings_section_privacy

@Composable
fun LeaderboardContributionSetting(enabled: Boolean, onEnabledChanged: (Boolean) -> Unit) {
    SettingsSection(title = stringResource(Res.string.settings_section_privacy)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.settings_privacy_connection_data_title))
            Text(
                stringResource(Res.string.settings_privacy_connection_data_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.settings_privacy_leaderboard_title))
                Text(
                    stringResource(Res.string.settings_privacy_leaderboard_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChanged)
        }
    }
}
