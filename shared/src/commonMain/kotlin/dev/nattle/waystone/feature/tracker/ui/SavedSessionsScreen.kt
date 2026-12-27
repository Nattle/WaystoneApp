package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.saved_sessions_cancel
import waystone.shared.generated.resources.saved_sessions_delete
import waystone.shared.generated.resources.saved_sessions_delete_body
import waystone.shared.generated.resources.saved_sessions_delete_title
import waystone.shared.generated.resources.saved_sessions_name_label
import waystone.shared.generated.resources.saved_sessions_new
import waystone.shared.generated.resources.saved_sessions_rename_title
import waystone.shared.generated.resources.saved_sessions_save
import waystone.shared.generated.resources.saved_sessions_supporting
import waystone.shared.generated.resources.saved_sessions_title

@Composable
internal fun SavedSessionsContent(
    sessions: List<SavedTrackerSession>,
    activeSessionId: String?,
    connectingSessionId: String?,
    onSessionOpened: (SavedTrackerSession) -> Unit,
    onSessionEdited: (SavedTrackerSession) -> Unit,
    onSessionConnected: (SavedTrackerSession, String) -> Unit,
    onSessionConnectionCancelled: () -> Unit = {},
    connectingStage: String = "",
    connectingDetail: String? = null,
    onNewSession: () -> Unit,
    onRenameSession: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    modifier: Modifier = Modifier,
    showNewSessionAction: Boolean = true,
    useWideLayout: Boolean = false,
) {
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedSlotId by rememberSaveable { mutableStateOf<String?>(null) }
    val savedPort = sessions.firstOrNull { it.id == expandedSlotId }?.port.orEmpty()
    var expandedPort by rememberSaveable(expandedSlotId, savedPort) { mutableStateOf(savedPort) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(Res.string.saved_sessions_title).uppercase(),
                style = MaterialTheme.typography.headlineSmall,
                color = waystoneColors.paper,
            )
            Text(
                stringResource(Res.string.saved_sessions_supporting),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columnCount = savedSlotColumnCount(maxWidth)
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SavedSlotGrid(
                    sessions =
                        sessions.sortedWith(
                            compareBy<SavedTrackerSession> { it.groupName == null }
                                .thenBy { it.groupName?.lowercase() }
                                .thenByDescending { it.lastUsedEpochMillis }
                        ),
                    columnCount = columnCount,
                    useWideLayout = useWideLayout,
                    activeSessionId = activeSessionId,
                    connectingSessionId = connectingSessionId,
                    expandedSlotId = expandedSlotId,
                    expandedPort = expandedPort,
                    onExpandedPortChanged = { expandedPort = it },
                    onExpand = { id -> expandedSlotId = if (expandedSlotId == id) null else id },
                    onOpen = onSessionOpened,
                    onEdit = onSessionEdited,
                    onConnect = onSessionConnected,
                    onCancelConnection = onSessionConnectionCancelled,
                    connectionStage = connectingStage,
                    connectionDetail = connectingDetail,
                    onRename = { renameTargetId = it.id },
                    onDelete = { deleteTargetId = it.id },
                )
            }
        }
        if (showNewSessionAction) {
            Button(
                onClick = onNewSession,
                modifier =
                    if (useWideLayout) Modifier.widthIn(max = 320.dp).fillMaxWidth()
                    else Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            ) {
                Text(stringResource(Res.string.saved_sessions_new))
            }
        }
    }

    sessions
        .firstOrNull { it.id == renameTargetId }
        ?.let { session ->
            RenameSavedSessionDialog(
                session = session,
                onDismiss = { renameTargetId = null },
                onSave = { name ->
                    onRenameSession(session.id, name)
                    renameTargetId = null
                },
            )
        }
    sessions
        .firstOrNull { it.id == deleteTargetId }
        ?.let { session ->
            AlertDialog(
                onDismissRequest = { deleteTargetId = null },
                title = { Text(stringResource(Res.string.saved_sessions_delete_title)) },
                text = { Text(stringResource(Res.string.saved_sessions_delete_body)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteSession(session.id)
                            deleteTargetId = null
                        }
                    ) {
                        Text(stringResource(Res.string.saved_sessions_delete))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteTargetId = null }) {
                        Text(stringResource(Res.string.saved_sessions_cancel))
                    }
                },
            )
        }
}

@Composable
private fun SavedSlotGrid(
    sessions: List<SavedTrackerSession>,
    columnCount: Int,
    useWideLayout: Boolean,
    activeSessionId: String?,
    connectingSessionId: String?,
    expandedSlotId: String?,
    expandedPort: String,
    onExpandedPortChanged: (String) -> Unit,
    onExpand: (String) -> Unit,
    onOpen: (SavedTrackerSession) -> Unit,
    onEdit: (SavedTrackerSession) -> Unit,
    onConnect: (SavedTrackerSession, String) -> Unit,
    onCancelConnection: () -> Unit,
    connectionStage: String,
    connectionDetail: String?,
    onRename: (SavedTrackerSession) -> Unit,
    onDelete: (SavedTrackerSession) -> Unit,
) {
    val slot: @Composable (SavedTrackerSession, Modifier) -> Unit = { session, modifier ->
        val expanded = session.id == expandedSlotId
        SavedSlotCard(
            session = session,
            isActive = session.id == activeSessionId,
            isConnecting = session.id == connectingSessionId,
            expanded = expanded,
            fitContent = useWideLayout && !expanded,
            port = if (expanded) expandedPort else session.port,
            onPortChanged = onExpandedPortChanged,
            onExpand = { onExpand(session.id) },
            onOpen = { onOpen(session) },
            onEdit = { onEdit(session) },
            onConnect = { port -> onConnect(session, port) },
            onCancelConnection = onCancelConnection,
            connectionStage = connectionStage,
            connectionDetail = connectionDetail,
            onRename = { onRename(session) },
            onDelete = { onDelete(session) },
            modifier = modifier,
        )
    }
    var index = 0
    var renderedGroup: String? = null
    while (index < sessions.size) {
        val session = sessions[index]
        val groupName = session.groupName
        val groupKey = groupName?.lowercase()
        if (groupName != null && groupKey != renderedGroup) {
            Text(
                text = groupName,
                style = MaterialTheme.typography.titleSmall,
                color = waystoneColors.secondary,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
            renderedGroup = groupKey
        }
        if (session.id == expandedSlotId) {
            val modifier = if (useWideLayout) Modifier.widthIn(max = 400.dp) else Modifier
            slot(session, modifier.fillMaxWidth())
            index++
        } else {
            val rowLimit =
                if (useWideLayout) sessions.size else minOf(index + columnCount, sessions.size)
            var end = index + 1
            while (end < rowLimit) {
                val next = sessions[end]
                if (next.id == expandedSlotId || next.groupName?.lowercase() != groupKey) break
                end++
            }
            val row = sessions.subList(index, end)
            if (useWideLayout) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { slot(it, Modifier.widthIn(max = 320.dp)) }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEach { slot(it, Modifier.weight(1f)) }
                    repeat(columnCount - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            index = end
        }
    }
}

internal fun savedSlotColumnCount(width: Dp): Int =
    when {
        width >= 1280.dp -> 5
        width >= 1000.dp -> 4
        width >= 620.dp -> 3
        width >= 320.dp -> 2
        else -> 1
    }

@Composable
private fun RenameSavedSessionDialog(
    session: SavedTrackerSession,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by rememberSaveable(session.id) { mutableStateOf(session.displayName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.saved_sessions_rename_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.saved_sessions_name_label)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(Res.string.saved_sessions_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.saved_sessions_cancel))
            }
        },
    )
}

@Preview
@Composable
private fun SavedSessionsContentPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        Surface {
            SavedSessionsContent(
                sessions =
                    listOf(
                        SavedTrackerSession(
                            id = "zelda",
                            displayName = "Hyrule Quest",
                            server = "archipelago.gg",
                            port = "38281",
                            username = "Link",
                            trackerMode = TrackerMode.PopTracker,
                            gameName = "The Legend of Zelda",
                            lastUsedEpochMillis = 0,
                        ),
                        SavedTrackerSession(
                            id = "metroid",
                            displayName = "Planet Zebes",
                            server = "",
                            port = "",
                            username = "",
                            trackerMode = TrackerMode.TextClientOnly,
                            lastUsedEpochMillis = 0,
                        ),
                    ),
                activeSessionId = "zelda",
                connectingSessionId = null,
                onSessionOpened = {},
                onSessionEdited = {},
                onSessionConnected = { _, _ -> },
                onSessionConnectionCancelled = {},
                onNewSession = {},
                onRenameSession = { _, _ -> },
                onDeleteSession = {},
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}
