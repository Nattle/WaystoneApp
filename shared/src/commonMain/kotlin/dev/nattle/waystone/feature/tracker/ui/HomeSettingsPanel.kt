package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.UiStateEvent
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.settings_section_appearance
import waystone.shared.generated.resources.settings_section_display

@Composable
fun HomeSettingsPanel(
    themeStyle: WaystoneThemeStyle,
    themeMode: WaystoneThemeMode,
    onThemeStyleSelected: (WaystoneThemeStyle) -> Unit,
    onThemeModeSelected: (WaystoneThemeMode) -> Unit,
    connectedDisplayMode: ConnectedDisplayMode,
    isConnectedDisplayModeSupported: Boolean,
    onConnectedDisplayModeSelected: (ConnectedDisplayMode) -> Unit,
    leaderboardContributionsEnabled: Boolean,
    onLeaderboardContributionsEnabledChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    UiStateEvent("settings", buildJsonObject { put("scope", "Home") })
    val language = waystoneLanguage
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(language.settingsTitle, style = MaterialTheme.typography.headlineSmall)
        SettingsSection(title = stringResource(Res.string.settings_section_appearance)) {
            AppearanceMenu(
                selectedTheme = themeStyle,
                selectedMode = themeMode,
                onThemeSelected = onThemeStyleSelected,
                onModeSelected = onThemeModeSelected,
            )
        }
        LeaderboardContributionSetting(
            enabled = leaderboardContributionsEnabled,
            onEnabledChanged = onLeaderboardContributionsEnabledChanged,
        )
        if (isConnectedDisplayModeSupported) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SettingsSection(title = stringResource(Res.string.settings_section_display)) {
                ConnectedDisplaySelector(
                    selectedMode = connectedDisplayMode,
                    onModeSelected = onConnectedDisplayModeSelected,
                )
            }
        }
    }
}

@Preview
@Composable
private fun HomeSettingsPanelPreview() {
    WaystoneTheme {
        Surface {
            HomeSettingsPanel(
                themeStyle = WaystoneThemeStyle.Sleek,
                themeMode = WaystoneThemeMode.Dark,
                onThemeStyleSelected = {},
                onThemeModeSelected = {},
                connectedDisplayMode = ConnectedDisplayMode.StayBright,
                isConnectedDisplayModeSupported = true,
                onConnectedDisplayModeSelected = {},
                leaderboardContributionsEnabled = true,
                onLeaderboardContributionsEnabledChanged = {},
            )
        }
    }
}
