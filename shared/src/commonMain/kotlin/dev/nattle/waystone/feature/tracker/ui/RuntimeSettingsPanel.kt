package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_reconnect_confirm
import waystone.shared.generated.resources.generic_disconnect
import waystone.shared.generated.resources.generic_reset_progress
import waystone.shared.generated.resources.runtime_exit_to_setup
import waystone.shared.generated.resources.settings_section_appearance
import waystone.shared.generated.resources.settings_section_display
import waystone.shared.generated.resources.settings_tab_pack
import waystone.shared.generated.resources.settings_tab_system

@Composable
fun RuntimeSettingsPanel(
    state: TrackerViewState,
    themeStyle: WaystoneThemeStyle,
    themeMode: WaystoneThemeMode,
    onThemeStyleSelected: (WaystoneThemeStyle) -> Unit,
    onThemeModeSelected: (WaystoneThemeMode) -> Unit,
    connectedDisplayMode: ConnectedDisplayMode,
    isConnectedDisplayModeSupported: Boolean,
    onConnectedDisplayModeSelected: (ConnectedDisplayMode) -> Unit,
    onItemImagesRequested: (List<String>) -> Unit,
    onEvent: (TrackerViewEvent) -> Unit,
    onReconnectRequested: () -> Unit = { onEvent(TrackerViewEvent.ConnectClicked) },
    allowReconnect: Boolean = true,
    onExitRuntime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val language = waystoneLanguage
    val packSettingGroups = state.contentState.itemGroups.filter { it.isPackSettings }
    var selectedTabName by rememberSaveable { mutableStateOf(RuntimeSettingsTab.System.name) }
    val selectedTab = RuntimeSettingsTab.valueOf(selectedTabName)
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(language.settingsTitle, style = MaterialTheme.typography.headlineSmall)
            SecondaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                RuntimeSettingsTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTabName = tab.name },
                        text = {
                            Text(
                                stringResource(
                                    if (tab == RuntimeSettingsTab.Pack) Res.string.settings_tab_pack
                                    else Res.string.settings_tab_system
                                )
                            )
                        },
                    )
                }
            }
        }
        if (selectedTab == RuntimeSettingsTab.Pack) {
            PackSettingsPanel(
                groups = packSettingGroups,
                onImagesRequested = onItemImagesRequested,
                onItemStateChanged = { itemId, action ->
                    onEvent(TrackerViewEvent.ItemStateChangeRequested(itemId, action))
                },
                modifier =
                    Modifier.weight(1f)
                        .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 32.dp),
            )
        } else {
            Column(
                modifier =
                    Modifier.weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 32.dp)
            ) {
                RuntimeSystemSettings(
                    state = state,
                    themeStyle = themeStyle,
                    themeMode = themeMode,
                    onThemeStyleSelected = onThemeStyleSelected,
                    onThemeModeSelected = onThemeModeSelected,
                    connectedDisplayMode = connectedDisplayMode,
                    isConnectedDisplayModeSupported = isConnectedDisplayModeSupported,
                    onConnectedDisplayModeSelected = onConnectedDisplayModeSelected,
                    onEvent = onEvent,
                    onReconnectRequested = onReconnectRequested,
                    allowReconnect = allowReconnect,
                    onExitRuntime = onExitRuntime,
                )
            }
        }
    }
}

private enum class RuntimeSettingsTab {
    Pack,
    System,
}

@Composable
private fun RuntimeSystemSettings(
    state: TrackerViewState,
    themeStyle: WaystoneThemeStyle,
    themeMode: WaystoneThemeMode,
    onThemeStyleSelected: (WaystoneThemeStyle) -> Unit,
    onThemeModeSelected: (WaystoneThemeMode) -> Unit,
    connectedDisplayMode: ConnectedDisplayMode,
    isConnectedDisplayModeSupported: Boolean,
    onConnectedDisplayModeSelected: (ConnectedDisplayMode) -> Unit,
    onEvent: (TrackerViewEvent) -> Unit,
    onReconnectRequested: () -> Unit,
    allowReconnect: Boolean,
    onExitRuntime: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (isConnectedDisplayModeSupported) {
            SettingsSection(title = stringResource(Res.string.settings_section_display)) {
                ConnectedDisplaySelector(
                    selectedMode = connectedDisplayMode,
                    onModeSelected = onConnectedDisplayModeSelected,
                )
            }
        }
        SettingsSection(title = stringResource(Res.string.settings_section_appearance)) {
            AppearanceMenu(
                selectedTheme = themeStyle,
                selectedMode = themeMode,
                onThemeSelected = onThemeStyleSelected,
                onModeSelected = onThemeModeSelected,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { onEvent(TrackerViewEvent.ResetTrackerStateClicked) },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.generic_reset_progress))
            }
            if (state.connectionState.isConnected || allowReconnect) {
                OutlinedButton(
                    onClick = {
                        if (state.connectionState.isConnected) {
                            onEvent(TrackerViewEvent.DisconnectClicked)
                        } else {
                            onReconnectRequested()
                        }
                    },
                    enabled =
                        state.connectionState.isConnected || state.connectionState.isActionEnabled,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.connectionState.isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(state.connectionState.actionLabel.asString())
                    } else {
                        Text(
                            stringResource(
                                if (state.connectionState.isConnected) {
                                    Res.string.generic_disconnect
                                } else {
                                    Res.string.connection_reconnect_confirm
                                }
                            )
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = onExitRuntime,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.runtime_exit_to_setup))
            }
        }
    }
}

@Preview
@Composable
private fun RuntimeSettingsPanelPreview() {
    WaystoneTheme {
        Surface {
            RuntimeSettingsPanel(
                state = TrackerPreviewState.state,
                themeStyle = WaystoneThemeStyle.Sleek,
                themeMode = WaystoneThemeMode.Dark,
                onThemeStyleSelected = {},
                onThemeModeSelected = {},
                connectedDisplayMode = ConnectedDisplayMode.StayBright,
                isConnectedDisplayModeSupported = true,
                onConnectedDisplayModeSelected = {},
                onItemImagesRequested = {},
                onEvent = {},
                onExitRuntime = {},
            )
        }
    }
}
