package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.licenses.domain.OssLicenseGroup
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerAcceptanceReceipt
import dev.nattle.waystone.feature.tracker.domain.TrackerPlatformNotification
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewModel
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_insecure_warning_body
import waystone.shared.generated.resources.connection_insecure_warning_confirm
import waystone.shared.generated.resources.connection_insecure_warning_title
import waystone.shared.generated.resources.connection_reconnect_body
import waystone.shared.generated.resources.connection_reconnect_confirm
import waystone.shared.generated.resources.connection_reconnect_edit
import waystone.shared.generated.resources.connection_reconnect_title
import waystone.shared.generated.resources.error_map_image_load_failed
import waystone.shared.generated.resources.error_package_import_failed
import waystone.shared.generated.resources.error_tracker_download_failed
import waystone.shared.generated.resources.generic_later

@Composable
internal fun TrackerApp(
    viewModel: TrackerViewModel = koinInject(),
    themeStyle: WaystoneThemeStyle = WaystoneThemeStyle.Sleek,
    themeMode: WaystoneThemeMode = WaystoneThemeMode.System,
    onThemeStyleSelected: (WaystoneThemeStyle) -> Unit = {},
    onThemeModeSelected: (WaystoneThemeMode) -> Unit = {},
    connectedDisplayMode: ConnectedDisplayMode = ConnectedDisplayMode.StayBright,
    isConnectedDisplayModeSupported: Boolean = false,
    onConnectedDisplayModeSelected: (ConnectedDisplayMode) -> Unit = {},
    packageActions: TrackerPackageActions,
    isUniversalTrackerSupported: Boolean = true,
    cachedPackageRepositories: Set<String> = emptySet(),
    downloadedPackages: List<DownloadedTrackerPackage> = emptyList(),
    platformEvents: Flow<TrackerViewEvent>,
    onTrackerEvent: (TrackerViewEvent) -> TrackerViewEvent? = { null },
    onAcceptedTrackerEvent: (TrackerAcceptanceReceipt) -> Unit = {},
    savedTrackerSessions: List<SavedTrackerSession> = emptyList(),
    activeSavedTrackerSessionId: String? = null,
    sessionActions: SavedSessionActions,
    onConnectionDisplayStateChanged: (Boolean, ConnectedDisplayMode) -> Unit = { _, _ -> },
    showOnboardingOnLaunch: Boolean = false,
    onOnboardingDismissed: () -> Unit = {},
    appVersion: String = "",
    openSourceLicenseGroups: List<OssLicenseGroup> = emptyList(),
    onOpenSourceLicensesOpened: () -> Unit = {},
    openExternalUrl: (String) -> Unit,
    leaderboardState: GameLeaderboardState = GameLeaderboardState.Unavailable,
    onLeaderboardRefreshRequested: () -> Unit = {},
    leaderboardContributionsEnabled: Boolean = true,
    onLeaderboardContributionsEnabledChanged: (Boolean) -> Unit = {},
    showSupportTipSetting: Boolean = false,
    supportTipOptions: List<SupportTipOption> = emptyList(),
    isSupportTipLoading: Boolean = false,
    onSupportTipSelected: (String) -> Unit = {},
) {
    val state = viewModel.viewState.collectAsStateWithLifecycle()
    val isConnected = state.value.connectionState.isConnected
    val importFailure = stringResource(Res.string.error_package_import_failed)
    val downloadFailure = stringResource(Res.string.error_tracker_download_failed)
    val imageFailure by rememberUpdatedState(stringResource(Res.string.error_map_image_load_failed))
    val packages = remember(viewModel) { TrackerPackageCoordinator(viewModel::onEvent) }
    DisposableEffect(packages) { onDispose(packages::invalidate) }
    val currentLoadImage by rememberUpdatedState(packageActions.loadImage)
    val source = state.value.imageSource
    val images =
        key(viewModel, source) {
            val scope = rememberCoroutineScope()
            remember {
                TrackerImageCoordinator(
                    scope = scope,
                    loadImage = { currentLoadImage(it) },
                    failureMessage = { imageFailure },
                    isCurrent = { viewModel.viewState.value.imageSource == source },
                    onEvent = viewModel::onEvent,
                )
            }
        }

    val dispatch = viewModel::onEvent
    val pendingVariant = state.value.importState.pendingVariantUid
    LaunchedEffect(packages, source, pendingVariant) {
        if (
            pendingVariant != null &&
                viewModel.viewState.value.importState.pendingVariantUid == pendingVariant
        ) {
            packages.loadVariant(pendingVariant, importFailure, packageActions.loadVariant)
        }
    }

    val observe by rememberUpdatedState(onTrackerEvent)
    val accept by rememberUpdatedState(onAcceptedTrackerEvent)
    LaunchedEffect(viewModel) {
        viewModel.platformEvents.collect { notification ->
            when (notification) {
                is TrackerPlatformNotification.Observed ->
                    observe(notification.event)?.let(dispatch)
                is TrackerPlatformNotification.Accepted ->
                    if (viewModel.isAcceptanceCurrent(notification.receipt))
                        accept(notification.receipt)
            }
        }
    }

    LaunchedEffect(isConnected, connectedDisplayMode, onConnectionDisplayStateChanged) {
        onConnectionDisplayStateChanged(isConnected, connectedDisplayMode)
    }

    LaunchedEffect(viewModel, platformEvents) {
        platformEvents.collect { event ->
            if (event == TrackerViewEvent.SavedSessionWorkspaceReset) packages.invalidate()
            dispatch(event)
        }
    }

    PlatformBackHandler(
        enabled = isConnected && state.value.contentState.canNavigateBack,
        onBack = { dispatch(TrackerViewEvent.BackRequested) },
    )

    TrackerScreen(
        state = state.value,
        themeStyle = themeStyle,
        themeMode = themeMode,
        onThemeStyleSelected = onThemeStyleSelected,
        onThemeModeSelected = onThemeModeSelected,
        connectedDisplayMode = connectedDisplayMode,
        isConnectedDisplayModeSupported = isConnectedDisplayModeSupported,
        onConnectedDisplayModeSelected = onConnectedDisplayModeSelected,
        onEvent = dispatch,
        onImportPackageRequested = {
            packages.request(null, importFailure, packageActions.pickArchive)
        },
        onCancelPackageImportRequested = {
            packages.invalidate()
            dispatch(TrackerViewEvent.PackageImportCancelled)
            packageActions.cancel()
        },
        isUniversalTrackerSupported = isUniversalTrackerSupported,
        cachedPackageRepositories = cachedPackageRepositories,
        requestReview = packageActions.requestReview,
        downloadedPackages = downloadedPackages,
        onDeleteDownloadedPackage = packageActions.delete,
        onDownloadPackageRequested = { source ->
            packages.request(source.gameName, downloadFailure) { finish ->
                packageActions.download(source, finish)
            }
        },
        onMapImageRequested = images::requestMap,
        onMapOverlayImageRequested = images::requestOverlay,
        onItemImagesRequested = images::requestItems,
        savedTrackerSessions = savedTrackerSessions,
        activeSavedTrackerSessionId = activeSavedTrackerSessionId,
        sessionActions = sessionActions,
        showOnboardingOnLaunch = showOnboardingOnLaunch,
        onOnboardingDismissed = onOnboardingDismissed,
        appVersion = appVersion,
        openSourceLicenseGroups = openSourceLicenseGroups,
        onOpenSourceLicensesOpened = onOpenSourceLicensesOpened,
        openExternalUrl = openExternalUrl,
        leaderboardState = leaderboardState,
        onLeaderboardRefreshRequested = onLeaderboardRefreshRequested,
        leaderboardContributionsEnabled = leaderboardContributionsEnabled,
        onLeaderboardContributionsEnabledChanged = onLeaderboardContributionsEnabledChanged,
        showSupportTipSetting = showSupportTipSetting,
        supportTipOptions = supportTipOptions,
        isSupportTipLoading = isSupportTipLoading,
        onSupportTipSelected = onSupportTipSelected,
    )

    TrackerDialogs(state.value, dispatch)
}

@Composable
private fun TrackerDialogs(state: TrackerViewState, dispatch: (TrackerViewEvent) -> Unit) {
    if (state.packProtectionPrompt != null) return

    state.packageUpdatePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { dispatch(TrackerViewEvent.PackageUpdatePromptDismissed) },
            title = { Text(prompt.title.asString()) },
            text = { Text(prompt.body.asString()) },
            confirmButton = {
                TextButton(onClick = { dispatch(TrackerViewEvent.PackageUpdatePromptConfirmed) }) {
                    Text(stringResource(prompt.confirmLabel))
                }
            },
            dismissButton = {
                TextButton(onClick = { dispatch(TrackerViewEvent.PackageUpdatePromptDismissed) }) {
                    Text(stringResource(Res.string.generic_later))
                }
            },
        )
    }

    state.insecureConnectionPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { dispatch(TrackerViewEvent.InsecureConnectionDismissed) },
            title = { Text(stringResource(Res.string.connection_insecure_warning_title)) },
            text = {
                Text(
                    stringResource(
                        Res.string.connection_insecure_warning_body,
                        prompt.serverUri,
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { dispatch(TrackerViewEvent.InsecureConnectionConfirmed) }) {
                    Text(stringResource(Res.string.connection_insecure_warning_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { dispatch(TrackerViewEvent.InsecureConnectionDismissed) }) {
                    Text(stringResource(Res.string.generic_later))
                }
            },
        )
    }

    if (state.backgroundReconnectPrompt) {
        AlertDialog(
            onDismissRequest = { dispatch(TrackerViewEvent.BackgroundReconnectEditRequested) },
            title = { Text(stringResource(Res.string.connection_reconnect_title)) },
            text = { Text(stringResource(Res.string.connection_reconnect_body)) },
            confirmButton = {
                TextButton(onClick = { dispatch(TrackerViewEvent.BackgroundReconnectConfirmed) }) {
                    Text(stringResource(Res.string.connection_reconnect_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { dispatch(TrackerViewEvent.BackgroundReconnectEditRequested) }
                ) {
                    Text(stringResource(Res.string.connection_reconnect_edit))
                }
            },
        )
    }
}
