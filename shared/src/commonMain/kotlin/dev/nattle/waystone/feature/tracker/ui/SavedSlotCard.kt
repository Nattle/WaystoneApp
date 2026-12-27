package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_SERVER
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_action_cancel
import waystone.shared.generated.resources.connection_action_connect
import waystone.shared.generated.resources.connection_loading_stage_connecting
import waystone.shared.generated.resources.connection_loading_title
import waystone.shared.generated.resources.connection_port_label
import waystone.shared.generated.resources.connection_reconnect_edit
import waystone.shared.generated.resources.saved_sessions_actions_icon
import waystone.shared.generated.resources.saved_sessions_delete
import waystone.shared.generated.resources.saved_sessions_menu
import waystone.shared.generated.resources.saved_sessions_offline
import waystone.shared.generated.resources.saved_sessions_open
import waystone.shared.generated.resources.saved_sessions_rename
import waystone.shared.generated.resources.saved_sessions_text_only

@Composable
internal fun SavedSlotCard(
    session: SavedTrackerSession,
    isActive: Boolean,
    isConnecting: Boolean,
    expanded: Boolean,
    onExpand: () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onConnect: (String) -> Unit,
    onCancelConnection: () -> Unit = {},
    connectionStage: String = "",
    connectionDetail: String? = null,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    port: String = session.port,
    onPortChanged: (String) -> Unit = {},
    fitContent: Boolean = false,
) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
        Box(
            modifier =
                Modifier.matchParentSize()
                    .offset(x = if (fitContent) 3.dp else 5.dp, y = if (fitContent) 4.dp else 6.dp)
                    .clip(SavedSlotCartridgeShape)
                    .background(MaterialTheme.colorScheme.outline)
        )
        Surface(
            modifier =
                (if (fitContent) Modifier.heightIn(min = 48.dp)
                    else
                        Modifier.fillMaxWidth()
                            .then(if (expanded) Modifier else Modifier.aspectRatio(1f))
                            .heightIn(min = if (expanded) 0.dp else 148.dp))
                    .clickable(enabled = !isConnecting, onClick = onExpand),
            shape = SavedSlotCartridgeShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border =
                BorderStroke(
                    2.dp,
                    if (isActive) waystoneColors.secondary else MaterialTheme.colorScheme.outline,
                ),
        ) {
            val padding =
                if (fitContent)
                    Modifier.padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 19.dp)
                else Modifier.padding(16.dp)
            Box {
                Column(
                    modifier = padding.then(if (fitContent) Modifier else Modifier.fillMaxWidth()),
                    verticalArrangement = Arrangement.spacedBy(if (fitContent) 2.dp else 6.dp),
                ) {
                    session.groupName?.let { group ->
                        Text(
                            group,
                            style = MaterialTheme.typography.labelSmall,
                            color = waystoneColors.secondary,
                        )
                    }
                    Row {
                        Text(
                            session.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = if (fitContent) Modifier else Modifier.weight(1f),
                        )
                        if (expanded) {
                            Box {
                                val actionsLabel = stringResource(Res.string.saved_sessions_menu)
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier =
                                        Modifier.semantics { contentDescription = actionsLabel },
                                ) {
                                    Text(
                                        stringResource(Res.string.saved_sessions_actions_icon),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                                TrackerDropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(Res.string.connection_reconnect_edit)
                                            )
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onEdit()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(Res.string.saved_sessions_rename))
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onRename()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(stringResource(Res.string.saved_sessions_delete))
                                        },
                                        onClick = {
                                            menuExpanded = false
                                            onDelete()
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        session.trackerLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    session.connectionLabel()?.let { label ->
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (expanded) {
                        if (!session.isOfflineSlot()) {
                            if (!isConnecting) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Button(
                                        onClick = { onConnect(port) },
                                        shape = RectangleShape,
                                    ) {
                                        Text(stringResource(Res.string.connection_action_connect))
                                    }
                                    OutlinedTextField(
                                        value = port,
                                        onValueChange = {
                                            if (isValidPortInput(it)) onPortChanged(it)
                                        },
                                        label = {
                                            Text(stringResource(Res.string.connection_port_label))
                                        },
                                        singleLine = true,
                                        keyboardOptions =
                                            KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f).widthIn(max = 112.dp),
                                    )
                                }
                            }
                            if (isConnecting) {
                                SavedConnectionProgress(
                                    sessionName = session.displayName,
                                    stage = connectionStage,
                                    detail = connectionDetail,
                                )
                                Row(
                                    modifier =
                                        Modifier.fillMaxWidth()
                                            .padding(end = 20.dp, bottom = 18.dp),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    TextButton(
                                        onClick = onCancelConnection,
                                        contentPadding =
                                            androidx.compose.foundation.layout.PaddingValues(
                                                horizontal = 10.dp,
                                                vertical = 2.dp,
                                            ),
                                    ) {
                                        Text(stringResource(Res.string.connection_action_cancel))
                                    }
                                }
                            }
                        }
                        if (session.isOfflineSlot() || session.opensFullscreenDirectly()) {
                            Button(
                                onClick = onOpen,
                                shape = RectangleShape,
                                modifier = Modifier.padding(start = 24.dp),
                            ) {
                                Text(stringResource(Res.string.saved_sessions_open))
                            }
                        }
                    }
                }
                if (fitContent) {
                    val shade = MaterialTheme.colorScheme.surfaceContainerLowest
                    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                    Canvas(
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .padding(bottom = 5.dp)
                                .size(width = 34.dp, height = 8.dp)
                    ) {
                        for (row in 0..1) {
                            val y = (1 + row * 4).dp.toPx()
                            drawLine(shade, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                            drawLine(
                                highlight,
                                Offset(0f, y + 1.dp.toPx()),
                                Offset(size.width, y + 1.dp.toPx()),
                                1.dp.toPx(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedConnectionProgress(sessionName: String, stage: String, detail: String?) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 3.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(Res.string.connection_loading_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stage.ifBlank {
                            stringResource(Res.string.connection_loading_stage_connecting)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                detail ?: sessionName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (detail != null) {
                Text(
                    sessionName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private val SavedSlotCartridgeShape = GenericShape { size, _ ->
    val connectorInset = size.width * 0.1f
    val connectorStart = size.height * 0.78f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, connectorStart)
    lineTo(size.width - connectorInset, size.height)
    lineTo(connectorInset, size.height)
    lineTo(0f, connectorStart)
    close()
}

@Preview
@Composable
private fun SavedSlotCardPreview() {
    WaystoneTheme {
        Surface {
            SavedSlotCard(
                session =
                    SavedTrackerSession(
                        id = "active-session",
                        displayName = "My Ocarina Run",
                        server = "archipelago.gg",
                        port = "38281",
                        username = "Link",
                        trackerMode = TrackerMode.PopTracker,
                        gameName = "The Legend of Link: Time for Ocarina ",
                        lastUsedEpochMillis = 0,
                    ),
                isActive = true,
                isConnecting = false,
                expanded = false,
                onExpand = {},
                onOpen = {},
                onEdit = {},
                onConnect = {},
                onCancelConnection = {},
                onRename = {},
                onDelete = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview
@Composable
private fun ExpandedSavedSlotCardPreview() {
    WaystoneTheme {
        Surface {
            SavedSlotCard(
                session =
                    SavedTrackerSession(
                        id = "offline-session",
                        displayName = "Offline Practice",
                        server = "",
                        port = "",
                        username = "",
                        trackerMode = TrackerMode.TextClientOnly,
                        lastUsedEpochMillis = 0,
                    ),
                isActive = false,
                isConnecting = false,
                expanded = true,
                onExpand = {},
                onOpen = {},
                onEdit = {},
                onConnect = {},
                onRename = {},
                onDelete = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun SavedTrackerSession.trackerLabel(): String =
    when (trackerMode) {
        TrackerMode.TextClientOnly -> stringResource(Res.string.saved_sessions_text_only)
        else -> gameName ?: packageName ?: stringResource(Res.string.saved_sessions_offline)
    }

private fun SavedTrackerSession.connectionLabel(): String? {
    if (isOfflineSlot()) return null
    val host = server.ifBlank { DEFAULT_ARCHIPELAGO_SERVER }
    val address = if (port.isBlank()) host else "$host:$port"
    return if (username.isBlank()) address else "$username @ $address"
}
