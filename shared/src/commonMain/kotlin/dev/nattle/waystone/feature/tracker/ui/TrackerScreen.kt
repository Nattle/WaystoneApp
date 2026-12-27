package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.UiStateEvent
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.licenses.domain.OssLicenseGroup
import dev.nattle.waystone.feature.licenses.ui.OpenSourceLicensesSheet
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.PackageReview
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.generic_close
import waystone.shared.generated.resources.setup_navigation_tracker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerScreen(
    state: TrackerViewState,
    themeStyle: WaystoneThemeStyle = WaystoneThemeStyle.Sleek,
    themeMode: WaystoneThemeMode = WaystoneThemeMode.System,
    onThemeStyleSelected: (WaystoneThemeStyle) -> Unit = {},
    onThemeModeSelected: (WaystoneThemeMode) -> Unit = {},
    connectedDisplayMode: ConnectedDisplayMode = ConnectedDisplayMode.StayBright,
    isConnectedDisplayModeSupported: Boolean = false,
    onConnectedDisplayModeSelected: (ConnectedDisplayMode) -> Unit = {},
    onEvent: (TrackerViewEvent) -> Unit,
    onImportPackageRequested: () -> Unit,
    onCancelPackageImportRequested: () -> Unit = {},
    isUniversalTrackerSupported: Boolean = true,
    cachedPackageRepositories: Set<String> = emptySet(),
    requestReview: suspend (GameTrackerSource) -> PackageReview = {
        PackageReview(it, Result.success(null))
    },
    downloadedPackages: List<DownloadedTrackerPackage> = emptyList(),
    onDeleteDownloadedPackage: (DownloadedTrackerPackage) -> Unit = {},
    onDownloadPackageRequested: (GameTrackerSource) -> Unit,
    onMapImageRequested: (String) -> Unit,
    onMapOverlayImageRequested: (String) -> Unit = {},
    onItemImagesRequested: (List<String>) -> Unit,
    savedTrackerSessions: List<SavedTrackerSession> = emptyList(),
    activeSavedTrackerSessionId: String? = null,
    sessionActions: SavedSessionActions = SavedSessionActions(),
    showOnboardingOnLaunch: Boolean = false,
    initialSetupDestination: TrackerSetupDestination = TrackerSetupDestination.SavedSlots,
    onOnboardingDismissed: () -> Unit = {},
    appVersion: String = "",
    openSourceLicenseGroups: List<OssLicenseGroup> = emptyList(),
    onOpenSourceLicensesOpened: () -> Unit = {},
    openExternalUrl: (String) -> Unit = {},
    leaderboardState: GameLeaderboardState = GameLeaderboardState.Unavailable,
    onLeaderboardRefreshRequested: () -> Unit = {},
    leaderboardContributionsEnabled: Boolean = true,
    onLeaderboardContributionsEnabledChanged: (Boolean) -> Unit = {},
    showSupportTipSetting: Boolean = false,
    supportTipOptions: List<SupportTipOption> = emptyList(),
    isSupportTipLoading: Boolean = false,
    onSupportTipSelected: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    initiallyShowHomeSettings: Boolean = false,
) {
    val logger = remember { createPlatformLogger() }
    var showOnboarding by rememberSaveable { mutableStateOf(showOnboardingOnLaunch) }
    fun dismissOnboarding() {
        showOnboarding = false
        onOnboardingDismissed()
    }
    val navigation = rememberTrackerScreenNavigation(state, initialSetupDestination)
    navigation.ObserveSessionTransitions(state)
    state.packProtectionPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(prompt.title.asString()) },
            text = { Text(prompt.body.asString()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        navigation.returnToSavedSlotsAfterProtection()
                        onEvent(TrackerViewEvent.PackProtectionAcknowledged)
                    }
                ) {
                    Text(stringResource(prompt.confirmLabel))
                }
            },
        )
    }
    fun navigateToSavedSlots() {
        navigation.openingSavedSessionGeneration = null
        onEvent(TrackerViewEvent.DismissError)
        navigation.setupDestinationName = TrackerSetupDestination.SavedSlots.name
    }

    fun navigateBackThroughSetup() {
        navigation.openingSavedSessionGeneration = null
        previousSetupDestination(navigation.setupDestination, navigation.connectionBackDestination)
            ?.let { destination ->
                onEvent(TrackerViewEvent.DismissError)
                navigation.setupDestinationName = destination.name
            }
    }

    val runtimeVisible =
        navigation.openingSavedSessionGeneration == null &&
            shouldShowRuntimeScreen(
                navigation.runtimeSessionStarted,
                state.importState.importedPackageName,
                state.importState.trackerMode,
                navigation.runtimeStartedOffline,
            )
    UiStateEvent(
        "workspace",
        buildJsonObject {
            put("screen", if (runtimeVisible) "Runtime" else navigation.setupDestination.name)
            put("ready", state.isReady)
            put("universalTrackerAvailable", isUniversalTrackerSupported)
            put(
                "loading",
                state.importState.isLoading || navigation.openingSavedSessionGeneration != null,
            )
            put("restoringSlot", navigation.openingSavedSessionGeneration != null)
            put("packageLoaded", state.importState.importedPackageName != null)
            put("mode", state.importState.trackerMode.name)
            put("offline", navigation.runtimeStartedOffline)
            put("error", state.visibleError != null)
            put("generation", state.workspaceGeneration)
            put("savedSlots", savedTrackerSessions.size)
            put("downloadedPackages", downloadedPackages.size)
            put("themeMode", themeMode.name)
            put("onboarding", showOnboarding)
        },
    )

    if (runtimeVisible) {
        val onRuntimeEvent: (TrackerViewEvent) -> Unit = { event ->
            onEvent(event)
            if (event == TrackerViewEvent.DisconnectClicked) {
                navigation.runtimeSessionStarted = false
                navigation.runtimeStartedOffline = false
                navigation.setupDestinationName = TrackerSetupDestination.Connection.name
                navigation.connectionBackDestinationName = TrackerSetupDestination.SavedSlots.name
            }
        }
        ConnectedTrackerScreen(
            state = state,
            themeStyle = themeStyle,
            themeMode = themeMode,
            onThemeStyleSelected = onThemeStyleSelected,
            onThemeModeSelected = onThemeModeSelected,
            connectedDisplayMode = connectedDisplayMode,
            isConnectedDisplayModeSupported = isConnectedDisplayModeSupported,
            onConnectedDisplayModeSelected = onConnectedDisplayModeSelected,
            onEvent = onRuntimeEvent,
            allowReconnect = !navigation.runtimeStartedOffline,
            showTextClient = shouldShowRuntimeTextClient(navigation.runtimeStartedOffline),
            onExitRuntime = {
                if (state.connectionState.isConnected || state.connectionState.isConnecting) {
                    navigation.exitToSavedSlotsPending = true
                    onEvent(TrackerViewEvent.DisconnectClicked)
                } else {
                    navigation.runtimeSessionStarted = false
                    navigation.runtimeStartedOffline = false
                    navigation.setupDestinationName = TrackerSetupDestination.SavedSlots.name
                }
            },
            onEditConnection = {
                if (state.connectionState.isConnected || state.connectionState.isConnecting) {
                    onEvent(TrackerViewEvent.DisconnectClicked)
                }
                navigation.runtimeSessionStarted = false
                navigation.runtimeStartedOffline = false
                navigation.setupDestinationName = TrackerSetupDestination.Connection.name
                navigation.connectionBackDestinationName = TrackerSetupDestination.SavedSlots.name
            },
            onMapImageRequested = onMapImageRequested,
            onMapOverlayImageRequested = onMapOverlayImageRequested,
            onItemImagesRequested = onItemImagesRequested,
            modifier = modifier,
        )
        return
    }

    val setupNavigationForTracker: @Composable () -> Unit = {
        SetupNavigation(
            destination = navigation.setupDestination,
            enabled = !state.connectionState.isConnecting,
            onSavedSlotsSelected = ::navigateToSavedSlots,
            onTrackerSelected = {
                onEvent(TrackerViewEvent.DismissError)
                navigation.setupDestinationName = TrackerSetupDestination.Tracker.name
            },
        )
    }
    var homeDestination by rememberSaveable {
        mutableStateOf(if (initiallyShowHomeSettings) HomeDestination.Settings else null)
    }
    var showOpenSourceLicenses by rememberSaveable { mutableStateOf(false) }
    fun selectHomeDestination(destination: HomeDestination) {
        homeDestination = destination
        if (destination == HomeDestination.Leaderboard) onLeaderboardRefreshRequested()
    }

    val savedSlots: @Composable (Boolean, Boolean) -> Unit = { showNewAction, split ->
        SavedSessionsContent(
            sessions = savedTrackerSessions,
            activeSessionId = activeSavedTrackerSessionId,
            connectingSessionId = navigation.connectingSavedSessionId,
            onSessionOpened = { session ->
                navigation.runtimeSessionStarted = false
                navigation.runtimeStartedOffline = session.opensFullscreenDirectly()
                navigation.openingSavedSessionPackageName = session.packageName
                navigation.openingSavedSessionGeneration =
                    (state.workspaceGeneration + 1).takeIf {
                        session.waitsForWorkspaceRestore()
                    }
                navigation.setupDestinationName =
                    if (navigation.openingSavedSessionGeneration != null) {
                        TrackerSetupDestination.SavedSlots.name
                    } else {
                        TrackerSetupDestination.Tracker.name
                    }
                logger.info(
                    "Opening saved slot: " +
                        "generation=${navigation.openingSavedSessionGeneration}"
                )
                navigation.connectionBackDestinationName = TrackerSetupDestination.SavedSlots.name
                sessionActions.open(session.id)
            },
            onSessionEdited = { session ->
                navigation.openingSavedSessionGeneration = null
                sessionActions.open(session.id)
                navigation.runtimeStartedOffline = false
                navigation.runtimeSessionStarted = false
                navigation.setupDestinationName = TrackerSetupDestination.Connection.name
                navigation.connectionBackDestinationName = TrackerSetupDestination.SavedSlots.name
            },
            onSessionConnected = { session, port ->
                navigation.openingSavedSessionGeneration = null
                if (sessionActions.connect(session.id, port)) {
                    navigation.connectingSavedSessionId = session.id
                } else {
                    navigation.setupDestinationName = TrackerSetupDestination.Tracker.name
                    navigation.connectionBackDestinationName =
                        TrackerSetupDestination.SavedSlots.name
                }
            },
            onSessionConnectionCancelled = {
                navigation.connectingSavedSessionId = null
                if (state.importState.isLoading || state.connectionState.isRecoveringSavedPackage) {
                    onCancelPackageImportRequested()
                } else {
                    onEvent(TrackerViewEvent.DisconnectClicked)
                }
            },
            connectingStage =
                state.importState.loadingStage?.asString()
                    ?: state.connectionState.loadingStage?.asString()
                    ?: state.connectionState.body.asString(),
            connectingDetail =
                state.importState.loadingDetail?.asString()
                    ?: state.connectionState.loadingDetail?.asString(),
            onNewSession = {
                navigation.openingSavedSessionGeneration = null
                sessionActions.create()
                navigation.setupDestinationName = TrackerSetupDestination.Tracker.name
                navigation.connectionBackDestinationName = TrackerSetupDestination.Tracker.name
            },
            showNewSessionAction = showNewAction,
            useWideLayout = split,
            onRenameSession = sessionActions.rename,
            onDeleteSession = sessionActions.delete,
        )
    }
    val setupContent: @Composable (Boolean) -> Unit = { showSummary ->
        TrackerSetupDestinationContent(
            setupDestination = navigation.setupDestination,
            state = state,
            onEvent = onEvent,
            onImportPackageRequested = onImportPackageRequested,
            onCancelPackageImportRequested = onCancelPackageImportRequested,
            onDownloadPackageRequested = onDownloadPackageRequested,
            isUniversalTrackerSupported = isUniversalTrackerSupported,
            cachedPackageRepositories = cachedPackageRepositories,
            requestReview = requestReview,
            downloadedPackages = downloadedPackages,
            onDeleteDownloadedPackage = onDeleteDownloadedPackage,
            onTextClientSelected = {
                onEvent(TrackerViewEvent.DismissError)
                navigation.setupDestinationName = TrackerSetupDestination.Connection.name
                navigation.connectionBackDestinationName = TrackerSetupDestination.Tracker.name
            },
            onStartOffline = { connection ->
                sessionActions.save(connection)
                navigation.runtimeStartedOffline = true
                navigation.runtimeSessionStarted = true
            },
            showTrackerSummary = showSummary,
            existingGroupNames =
                savedTrackerSessions.mapNotNull { it.groupName }.distinctBy { it.lowercase() },
            initialGroupName =
                savedTrackerSessions
                    .firstOrNull { it.id == activeSavedTrackerSessionId }
                    ?.groupName
                    .orEmpty(),
        )
    }

    val savedSlotsStateHolder = rememberSaveableStateHolder()
    val setupStateHolder = key(state.workspaceGeneration) { rememberSaveableStateHolder() }
    GameGridBackdrop(modifier = modifier.fillMaxSize().clipToBounds()) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            val split = hasTrackerPaneSpace(maxWidth)
            val setupDestination = navigation.setupDestination
            val sideMenu = homeDestination.takeIf { split }
            PlatformBackHandler(
                enabled =
                    sideMenu != null || setupDestination != TrackerSetupDestination.SavedSlots,
                onBack = {
                    if (sideMenu != null) {
                        homeDestination = null
                    } else if (!state.connectionState.isConnecting) {
                        navigateBackThroughSetup()
                    }
                },
            )
            val header: @Composable () -> Unit = {
                TrackerHomeHeader(
                    title = state.title.asString(),
                    useSideMenu = split,
                    homeMenuExpanded = homeDestination == HomeDestination.Menu,
                    onMenuExpandedChanged = {
                        homeDestination = if (it) HomeDestination.Menu else null
                    },
                    onHelpRequested = {
                        homeDestination = null
                        showOnboarding = true
                    },
                    onLeaderboardRequested = { selectHomeDestination(HomeDestination.Leaderboard) },
                    onCommunityEventsRequested = {
                        selectHomeDestination(HomeDestination.CommunityEvents)
                    },
                    onSettingsRequested = { selectHomeDestination(HomeDestination.Settings) },
                    onAboutRequested = { selectHomeDestination(HomeDestination.About) },
                )
            }
            val homeContent: @Composable (HomeDestination) -> Unit = { page ->
                when (page) {
                    HomeDestination.Menu ->
                        TrackerHomeMenu(
                            onLeaderboardRequested = {
                                selectHomeDestination(HomeDestination.Leaderboard)
                            },
                            onCommunityEventsRequested = {
                                selectHomeDestination(HomeDestination.CommunityEvents)
                            },
                            onSettingsRequested = {
                                selectHomeDestination(HomeDestination.Settings)
                            },
                            onAboutRequested = { selectHomeDestination(HomeDestination.About) },
                        )
                    HomeDestination.Settings ->
                        HomeSettingsPanel(
                            themeStyle = themeStyle,
                            themeMode = themeMode,
                            onThemeStyleSelected = onThemeStyleSelected,
                            onThemeModeSelected = onThemeModeSelected,
                            connectedDisplayMode = connectedDisplayMode,
                            isConnectedDisplayModeSupported = isConnectedDisplayModeSupported,
                            onConnectedDisplayModeSelected = onConnectedDisplayModeSelected,
                            leaderboardContributionsEnabled = leaderboardContributionsEnabled,
                            onLeaderboardContributionsEnabledChanged =
                                onLeaderboardContributionsEnabledChanged,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    HomeDestination.Leaderboard ->
                        LeaderboardSheet(
                            state = leaderboardState,
                            onRefresh = onLeaderboardRefreshRequested,
                        )
                    HomeDestination.CommunityEvents -> CommunityEventsSheet()
                    HomeDestination.About ->
                        AboutContent(
                            appVersion = appVersion,
                            showSupportTipSetting = showSupportTipSetting,
                            supportTipOptions = supportTipOptions,
                            isSupportTipLoading = isSupportTipLoading,
                            onSupportTipSelected = onSupportTipSelected,
                            onOpenSourceLicensesRequested = {
                                onOpenSourceLicensesOpened()
                                homeDestination = null
                                showOpenSourceLicenses = true
                            },
                            openExternalUrl = openExternalUrl,
                        )
                }
            }
            Column(modifier = Modifier.fillMaxSize().imePadding()) {
                if (split) {
                    Column(
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        header()
                        if (setupDestination != TrackerSetupDestination.SavedSlots) {
                            setupNavigationForTracker()
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    if (
                        setupDestination == TrackerSetupDestination.SavedSlots ||
                            (split && setupDestination == TrackerSetupDestination.Tracker)
                    ) {
                        savedSlotsStateHolder.SaveableStateProvider(
                            TrackerSetupDestination.SavedSlots.name
                        ) {
                            TrackerSetupPane(
                                Modifier.weight(1f),
                                compactHeader = header.takeUnless { split },
                            ) {
                                savedSlots(
                                    setupDestination == TrackerSetupDestination.SavedSlots,
                                    split,
                                )
                            }
                        }
                    }
                    if (split && setupDestination == TrackerSetupDestination.Connection) {
                        TrackerSetupPane(Modifier.weight(1f)) {
                            GamePanel(label = stringResource(Res.string.setup_navigation_tracker)) {
                                TrackerSetupSummary(
                                    state = state,
                                    onVariantSelected = {
                                        onEvent(TrackerViewEvent.VariantSelected(it))
                                    },
                                )
                            }
                        }
                    }
                    if (setupDestination != TrackerSetupDestination.SavedSlots) {
                        setupStateHolder.SaveableStateProvider(setupDestination.name) {
                            TrackerSetupPane(
                                Modifier.weight(1f),
                                compactHeader = header.takeUnless { split },
                            ) {
                                if (!split) setupNavigationForTracker()
                                setupContent(!split)
                            }
                        }
                    }
                }
            }
            TrackerEndPane(
                sideMenu,
                split = split,
                modifier = Modifier.align(Alignment.CenterEnd),
            ) { page ->
                Surface(modifier = Modifier.fillMaxSize(), shadowElevation = 12.dp) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        TextButton(
                            onClick = { homeDestination = null },
                            modifier = Modifier.align(Alignment.End).padding(horizontal = 12.dp),
                        ) {
                            Text(stringResource(Res.string.generic_close))
                        }
                        homeContent(page)
                    }
                }
            }
            if (!split) {
                homeDestination
                    ?.takeUnless { it == HomeDestination.Menu }
                    ?.let { page ->
                        ModalBottomSheet(onDismissRequest = { homeDestination = null }) {
                            homeContent(page)
                        }
                    }
            }
        }
    }
    if (showOnboarding) {
        OnboardingSheet(onDismissed = ::dismissOnboarding)
    }
    if (showOpenSourceLicenses) {
        OpenSourceLicensesSheet(
            licenseGroups = openSourceLicenseGroups,
            onDismissed = { showOpenSourceLicenses = false },
        )
    }
    TrackerSetupLoadingDialog(
        state = state,
        connectingSavedSessionId = navigation.connectingSavedSessionId,
        openingSavedSessionPackageName =
            navigation.openingSavedSessionPackageName.takeIf {
                navigation.openingSavedSessionGeneration != null
            },
        onEvent = onEvent,
        onCancelPackageImportRequested = {
            if (navigation.openingSavedSessionGeneration != null) {
                navigation.openingSavedSessionGeneration = null
                navigation.runtimeSessionStarted = false
                navigation.runtimeStartedOffline = false
                navigation.setupDestinationName = TrackerSetupDestination.SavedSlots.name
            }
            onCancelPackageImportRequested()
        },
    )
}

private enum class HomeDestination {
    Menu,
    Settings,
    Leaderboard,
    CommunityEvents,
    About,
}

@Composable
private fun TrackerSetupPane(
    modifier: Modifier,
    compactHeader: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        compactHeader?.invoke()
        content()
    }
}

@Preview
@Composable
private fun TrackerScreenPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        TrackerScreen(
            state = TrackerPreviewState.state,
            themeStyle = WaystoneThemeStyle.Stylish,
            themeMode = WaystoneThemeMode.Dark,
            onEvent = {},
            onImportPackageRequested = {},
            onDownloadPackageRequested = {},
            onMapImageRequested = {},
            onItemImagesRequested = {},
        )
    }
}
