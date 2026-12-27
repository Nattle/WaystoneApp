package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.settings_support_google_play
import waystone.shared.generated.resources.settings_support_loading
import waystone.shared.generated.resources.settings_support_summary
import waystone.shared.generated.resources.settings_support_tip_action
import waystone.shared.generated.resources.settings_support_title
import waystone.shared.generated.resources.settings_support_unavailable

@Composable
fun SupportTipSetting(
    options: List<SupportTipOption>,
    isLoading: Boolean,
    onTipSelected: (String) -> Unit,
) {
    SettingsSection(title = stringResource(Res.string.settings_support_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.settings_support_summary))
            Text(
                stringResource(Res.string.settings_support_google_play),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            isLoading -> Text(stringResource(Res.string.settings_support_loading))
            options.isEmpty() ->
                Text(
                    stringResource(Res.string.settings_support_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            else ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { option ->
                        OutlinedButton(
                            onClick = { onTipSelected(option.productId) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                stringResource(
                                    Res.string.settings_support_tip_action,
                                    option.formattedPrice,
                                )
                            )
                        }
                    }
                }
        }
    }
}
