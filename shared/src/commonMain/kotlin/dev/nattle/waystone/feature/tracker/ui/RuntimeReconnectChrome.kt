package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_port_label
import waystone.shared.generated.resources.connection_reconnect_confirm
import waystone.shared.generated.resources.connection_reconnect_edit
import waystone.shared.generated.resources.connection_reconnect_port_body
import waystone.shared.generated.resources.connection_reconnect_port_title

@Composable
internal fun ReconnectPortDialog(
    currentPort: String,
    onDismiss: () -> Unit,
    onEditConnection: () -> Unit,
    onReconnect: (String) -> Unit,
) {
    var port by remember(currentPort) { mutableStateOf(currentPort) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connection_reconnect_port_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.connection_reconnect_port_body))
                OutlinedTextField(
                    value = port,
                    onValueChange = { if (isValidPortInput(it)) port = it },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text(stringResource(Res.string.connection_port_label)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onReconnect(port) }, enabled = port.isNotBlank()) {
                Text(stringResource(Res.string.connection_reconnect_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onEditConnection) {
                Text(stringResource(Res.string.connection_reconnect_edit))
            }
        },
    )
}

@Composable
internal fun FullScreenRuntimeSurface(
    contentBottomPadding: Dp,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top +
                                WindowInsetsSides.Bottom +
                                WindowInsetsSides.Start +
                                WindowInsetsSides.End
                        )
                    )
                    .padding(top = 16.dp, bottom = contentBottomPadding)
        ) {
            content()
        }
    }
}
