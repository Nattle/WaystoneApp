package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.ARCHIPELAGO_SERVER_PROTOCOLS
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_SERVER
import dev.nattle.waystone.feature.tracker.domain.TrackerConnectionViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_password_label
import waystone.shared.generated.resources.connection_port_label
import waystone.shared.generated.resources.connection_reset_tracker
import waystone.shared.generated.resources.connection_server_label
import waystone.shared.generated.resources.connection_slot_label

@Composable
fun ConnectionPanel(
    state: TrackerConnectionViewState,
    onServerChanged: (String) -> Unit,
    onServerProtocolChanged: (String) -> Unit,
    onPortChanged: (String) -> Unit,
    onSlotChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onConnectionAction: () -> Unit,
    onResetTrackerState: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    additionalFields: @Composable () -> Unit = {},
) {
    val colors = waystoneColors
    val language = waystoneLanguage
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(state.title.asString().uppercase(), style = MaterialTheme.typography.titleMedium)
            GameStatusBadge(
                text =
                    if (state.isConnected) language.connectedBadge else language.disconnectedBadge,
                color = if (state.isConnected) colors.secondary else colors.primary,
            )
        }
        if (!state.isConnected) {
            ServerAddressField(
                protocol = state.serverProtocol,
                onProtocolChanged = onServerProtocolChanged,
                server = state.server,
                onServerChanged = onServerChanged,
                enabled = state.areFieldsEnabled,
            )
            CursorStableTextField(
                value = state.port,
                onValueChange = onPortChanged,
                numericOnly = true,
                label = stringResource(Res.string.connection_port_label),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                enabled = state.areFieldsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
            CursorStableTextField(
                value = state.slot,
                onValueChange = onSlotChanged,
                label = stringResource(Res.string.connection_slot_label),
                enabled = state.areFieldsEnabled,
                modifier = Modifier.fillMaxWidth(),
            )
            CursorStableTextField(
                value = state.password,
                onValueChange = onPasswordChanged,
                label = stringResource(Res.string.connection_password_label),
                enabled = state.areFieldsEnabled,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            additionalFields()
        }
        Text(state.body.asString(), style = MaterialTheme.typography.bodyMedium)
        if (state.isConnecting) {
            Button(
                onClick = {},
                enabled = false,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(state.actionLabel.asString())
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onConnectionAction,
                    enabled = state.isActionEnabled,
                    shape = MaterialTheme.shapes.small,
                    border =
                        BorderStroke(
                            2.dp,
                            MaterialTheme.colorScheme.primary.copy(
                                alpha = if (state.isActionEnabled) 1f else 0.38f
                            ),
                        ),
                ) {
                    Text(state.actionLabel.asString())
                }
                if (onResetTrackerState != null) {
                    OutlinedButton(
                        onClick = onResetTrackerState,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(stringResource(Res.string.connection_reset_tracker))
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerAddressField(
    protocol: String,
    onProtocolChanged: (String) -> Unit,
    server: String,
    onServerChanged: (String) -> Unit,
    enabled: Boolean,
) {
    var protocolMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            OutlinedButton(
                onClick = { protocolMenuExpanded = true },
                shape = MaterialTheme.shapes.small,
                enabled = enabled,
            ) {
                Text(protocol)
            }
            TrackerDropdownMenu(
                expanded = protocolMenuExpanded,
                onDismissRequest = { protocolMenuExpanded = false },
            ) {
                ARCHIPELAGO_SERVER_PROTOCOLS.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onProtocolChanged(option)
                            protocolMenuExpanded = false
                        },
                    )
                }
            }
        }
        CursorStableTextField(
            value = server,
            onValueChange = onServerChanged,
            label = stringResource(Res.string.connection_server_label),
            defaultValue = DEFAULT_ARCHIPELAGO_SERVER,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CursorStableTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    defaultValue: String? = null,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    numericOnly: Boolean = false,
) {
    var fieldValue by remember {
        val initialValue = value.ifEmpty { defaultValue.orEmpty() }
        mutableStateOf(TextFieldValue(initialValue, selection = TextRange(initialValue.length)))
    }
    var lastExternalValue by remember { mutableStateOf(value) }
    var hasPendingLocalEdit by remember { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (value != lastExternalValue) {
            lastExternalValue = value
            fieldValue =
                reconcileTextFieldValue(
                    currentValue = fieldValue,
                    externalValue = value,
                    hasPendingLocalEdit = hasPendingLocalEdit,
                )
            if (value == fieldValue.text) {
                hasPendingLocalEdit = false
            }
        }
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = { nextValue ->
            if (numericOnly && !isValidPortInput(nextValue.text)) return@OutlinedTextField
            fieldValue = nextValue
            if (nextValue.text != value) {
                hasPendingLocalEdit = true
                onValueChange(nextValue.text)
            } else {
                hasPendingLocalEdit = false
            }
        },
        label = { Text(label) },
        placeholder = defaultValue?.let { { Text(it) } },
        enabled = enabled,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        modifier =
            modifier.onFocusChanged { focusState ->
                val updatedText =
                    defaultTextForFocusChange(
                        currentText = fieldValue.text,
                        defaultValue = defaultValue,
                        isFocused = focusState.isFocused,
                    )
                if (updatedText != null) {
                    fieldValue =
                        TextFieldValue(updatedText, selection = TextRange(updatedText.length))
                    hasPendingLocalEdit = true
                    onValueChange(updatedText)
                }
            },
    )
}

internal fun defaultTextForFocusChange(
    currentText: String,
    defaultValue: String?,
    isFocused: Boolean,
): String? =
    when {
        defaultValue == null -> null
        isFocused && currentText == defaultValue -> ""
        !isFocused && currentText.isEmpty() -> defaultValue
        else -> null
    }

internal fun reconcileTextFieldValue(
    currentValue: TextFieldValue,
    externalValue: String,
    hasPendingLocalEdit: Boolean,
): TextFieldValue =
    when {
        hasPendingLocalEdit || externalValue == currentValue.text -> currentValue
        else -> TextFieldValue(text = externalValue, selection = TextRange(externalValue.length))
    }

@Preview
@Composable
fun ServerAddressFieldPreview() {
    WaystoneTheme {
        Surface {
            ServerAddressField(
                protocol = "wss://",
                onProtocolChanged = {},
                server = "archipelago.gg",
                onServerChanged = {},
                enabled = true,
            )
        }
    }
}

@Preview
@Composable
private fun ConnectionPanelPreview() {
    WaystoneTheme {
        Surface {
            ConnectionPanel(
                state = TrackerPreviewState.disconnected.connectionState,
                onServerChanged = {},
                onServerProtocolChanged = {},
                onPortChanged = {},
                onSlotChanged = {},
                onPasswordChanged = {},
                onConnectionAction = {},
                onResetTrackerState = {},
            )
        }
    }
}

/** Ports use ASCII decimal digits; an empty draft is allowed while editing. */
internal fun isValidPortInput(value: String): Boolean = value.all { it in '0'..'9' }
