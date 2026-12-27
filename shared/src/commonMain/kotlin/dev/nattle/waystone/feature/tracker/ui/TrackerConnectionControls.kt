package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState

@Composable
fun TrackerConnectionControls(
    state: TrackerViewState,
    onEvent: (TrackerViewEvent) -> Unit,
    onConnect: () -> Unit = { onEvent(TrackerViewEvent.ConnectClicked) },
    additionalFields: @Composable () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ConnectionPanel(
            state = state.connectionState,
            onServerChanged = { onEvent(TrackerViewEvent.ServerChanged(it)) },
            onServerProtocolChanged = {
                onEvent(TrackerViewEvent.ServerProtocolChanged(it))
            },
            onPortChanged = { onEvent(TrackerViewEvent.PortChanged(it)) },
            onSlotChanged = { onEvent(TrackerViewEvent.SlotChanged(it)) },
            onPasswordChanged = { onEvent(TrackerViewEvent.PasswordChanged(it)) },
            onConnectionAction = {
                if (state.connectionState.isConnected) {
                    onEvent(TrackerViewEvent.DisconnectClicked)
                } else {
                    onConnect()
                }
            },
            additionalFields = additionalFields,
            onResetTrackerState =
                if (state.importState.importedPackageName != null) {
                    { onEvent(TrackerViewEvent.ResetTrackerStateClicked) }
                } else {
                    null
                },
        )
    }
}

@Preview
@Composable
private fun TrackerConnectionControlsPreview() {
    WaystoneTheme {
        Surface {
            TrackerConnectionControls(state = TrackerPreviewState.disconnected, onEvent = {})
        }
    }
}
