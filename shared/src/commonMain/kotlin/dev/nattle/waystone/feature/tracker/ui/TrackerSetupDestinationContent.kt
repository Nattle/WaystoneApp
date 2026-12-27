package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.PackageReview
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.setup_connection_heading
import waystone.shared.generated.resources.setup_connection_required_heading
import waystone.shared.generated.resources.setup_group_existing
import waystone.shared.generated.resources.setup_group_label
import waystone.shared.generated.resources.setup_group_placeholder
import waystone.shared.generated.resources.setup_server_required
import waystone.shared.generated.resources.setup_start_offline

@Composable
internal fun TrackerSetupDestinationContent(
    setupDestination: TrackerSetupDestination,
    state: TrackerViewState,
    onEvent: (TrackerViewEvent) -> Unit,
    onImportPackageRequested: () -> Unit,
    onCancelPackageImportRequested: () -> Unit,
    onDownloadPackageRequested: (GameTrackerSource) -> Unit,
    isUniversalTrackerSupported: Boolean,
    cachedPackageRepositories: Set<String>,
    requestReview: suspend (GameTrackerSource) -> PackageReview,
    downloadedPackages: List<DownloadedTrackerPackage>,
    onDeleteDownloadedPackage: (DownloadedTrackerPackage) -> Unit,
    onTextClientSelected: () -> Unit,
    onStartOffline: (SavedTrackerConnection) -> Unit,
    showTrackerSummary: Boolean = true,
    existingGroupNames: List<String> = emptyList(),
    initialGroupName: String = "",
) {
    val language = waystoneLanguage
    val colors = waystoneColors
    when (setupDestination) {
        TrackerSetupDestination.SavedSlots -> Unit
        TrackerSetupDestination.Tracker -> {
            GamePanel(label = language.packagePanel, accent = colors.primary) {
                PackageImportScreen(
                    state.importState,
                    onImportPackageRequested = onImportPackageRequested,
                    onCancelPackageImportRequested = onCancelPackageImportRequested,
                    onDownloadPackageRequested = onDownloadPackageRequested,
                    isUniversalTrackerSupported = isUniversalTrackerSupported,
                    cachedPackageRepositories = cachedPackageRepositories,
                    requestReview = requestReview,
                    downloadedPackages = downloadedPackages,
                    onDeleteDownloadedPackage = onDeleteDownloadedPackage,
                    onTrackerModeSelected = { requestedMode ->
                        onEvent(TrackerViewEvent.TrackerModeSelected(requestedMode))
                    },
                    onTextClientSelected = {
                        onTextClientSelected()
                    },
                )
            }
            state.visibleError?.let { error ->
                ErrorBanner(
                    error = error.asString(),
                    onDismissed = { onEvent(TrackerViewEvent.DismissError) },
                )
            }
        }
        TrackerSetupDestination.Connection -> {
            var groupName by
                rememberSaveable(state.workspaceGeneration, initialGroupName) {
                    mutableStateOf(initialGroupName)
                }
            val savedGroupName = resolveRunGroupName(groupName, existingGroupNames)
            val canStartOffline = state.importState.trackerMode == TrackerMode.PopTracker
            Text(
                text =
                    stringResource(
                        if (canStartOffline) {
                            Res.string.setup_connection_heading
                        } else {
                            Res.string.setup_connection_required_heading
                        }
                    ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (showTrackerSummary) {
                TrackerSetupSummary(
                    state = state,
                    onVariantSelected = {
                        onEvent(TrackerViewEvent.VariantSelected(it))
                    },
                )
            }
            GamePanel(label = language.connectionPanel, accent = colors.secondary) {
                TrackerConnectionControls(
                    state = state,
                    onEvent = onEvent,
                    onConnect = { onEvent(TrackerViewEvent.SetupConnectClicked(savedGroupName)) },
                    additionalFields = {
                        OutlinedTextField(
                            value = groupName,
                            onValueChange = { groupName = it },
                            label = { Text(stringResource(Res.string.setup_group_label)) },
                            placeholder = {
                                Text(stringResource(Res.string.setup_group_placeholder))
                            },
                            singleLine = true,
                            enabled = state.connectionState.areFieldsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (existingGroupNames.isNotEmpty()) {
                            Text(
                                stringResource(Res.string.setup_group_existing),
                                style = MaterialTheme.typography.labelMedium,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                existingGroupNames.forEach { existing ->
                                    FilterChip(
                                        selected = savedGroupName == existing,
                                        enabled = state.connectionState.areFieldsEnabled,
                                        onClick = { groupName = existing },
                                        label = { Text(existing) },
                                    )
                                }
                            }
                        }
                    },
                )
            }
            state.visibleError?.let { error ->
                ErrorBanner(
                    error = error.asString(),
                    onDismissed = { onEvent(TrackerViewEvent.DismissError) },
                )
            }
            if (canStartOffline) {
                OutlinedButton(
                    onClick = {
                        onStartOffline(
                            SavedTrackerConnection(
                                serverProtocol = state.connectionState.serverProtocol,
                                server = state.connectionState.server,
                                port = state.connectionState.port,
                                username = state.connectionState.slot,
                                password = state.connectionState.password,
                                groupName = savedGroupName,
                            )
                        )
                    },
                    enabled =
                        state.importState.importedPackageName != null &&
                            !state.connectionState.isConnecting,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(stringResource(Res.string.setup_start_offline))
                }
            } else {
                Text(
                    stringResource(Res.string.setup_server_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
