package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.nattle.waystone.core.logging.UiStateEvent
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Preview
@Composable
private fun ConnectedTrackerScreenPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        ConnectedTrackerScreen(
            state = TrackerPreviewState.state,
            themeStyle = WaystoneThemeStyle.Sleek,
            themeMode = WaystoneThemeMode.Dark,
            onThemeStyleSelected = {},
            onThemeModeSelected = {},
            connectedDisplayMode = ConnectedDisplayMode.StayBright,
            isConnectedDisplayModeSupported = true,
            onConnectedDisplayModeSelected = {},
            onEvent = {},
            onExitRuntime = {},
            onMapImageRequested = {},
            onItemImagesRequested = {},
        )
    }
}

@Preview(name = "Universal Tracker YAML error")
@Composable
private fun ConnectedTrackerScreenYamlErrorPreview() {
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        ConnectedTrackerScreen(
            state =
                TrackerPreviewState.state.copy(
                    importState =
                        TrackerPreviewState.state.importState.copy(
                            trackerMode = TrackerMode.UniversalTracker
                        ),
                    universalTrackerDiagnostic =
                        "This tracker needs the original player YAML to reconstruct the game."
                            .asUiText(),
                ),
            themeStyle = WaystoneThemeStyle.Sleek,
            themeMode = WaystoneThemeMode.Dark,
            onThemeStyleSelected = {},
            onThemeModeSelected = {},
            connectedDisplayMode = ConnectedDisplayMode.StayBright,
            isConnectedDisplayModeSupported = true,
            onConnectedDisplayModeSelected = {},
            onEvent = {},
            onExitRuntime = {},
            onMapImageRequested = {},
            onItemImagesRequested = {},
        )
    }
}

@Composable
fun ConnectedTrackerScreen(
    state: TrackerViewState,
    themeStyle: WaystoneThemeStyle,
    themeMode: WaystoneThemeMode,
    onThemeStyleSelected: (WaystoneThemeStyle) -> Unit,
    onThemeModeSelected: (WaystoneThemeMode) -> Unit,
    connectedDisplayMode: ConnectedDisplayMode,
    isConnectedDisplayModeSupported: Boolean,
    onConnectedDisplayModeSelected: (ConnectedDisplayMode) -> Unit,
    onEvent: (TrackerViewEvent) -> Unit,
    allowReconnect: Boolean = true,
    showTextClient: Boolean = true,
    onExitRuntime: () -> Unit,
    onEditConnection: () -> Unit = onExitRuntime,
    onMapImageRequested: (String) -> Unit,
    onMapOverlayImageRequested: (String) -> Unit = {},
    onItemImagesRequested: (List<String>) -> Unit,
    mapSelectorInitiallyExpanded: Boolean = false,
    showMapSelectorInNavigation: Boolean = true,
    decodedMapImage: ImageBitmap? = null,
    modifier: Modifier = Modifier,
    initiallyShowTextClient: Boolean = false,
) {
    var showExternalMapPackNotice by
        rememberSaveable(state.importState.importedPackageName) {
            mutableStateOf(true)
        }
    val availability =
        RuntimeContentAvailability(
            hasMaps = state.contentState.mapOptions.isNotEmpty(),
            hasItems = hasDisplayableItems(state.contentState),
            hasChecks = state.contentState.checks.totalCheckCount > 0,
            hasEntrances = state.contentState.entrances.links.isNotEmpty(),
            hasTracker = state.importState.trackerMode != TrackerMode.TextClientOnly,
            hasTextClient = showTextClient,
        )
    val isUniversalTrackerLoading =
        shouldShowUniversalTrackerLoading(
            trackerMode = state.importState.trackerMode,
            isConnected = state.connectionState.isConnected,
            hasMaps = availability.hasMaps,
            hasItems = availability.hasItems,
            hasDiagnostic = state.universalTrackerDiagnostic != null,
            hasChecks = availability.hasChecks,
            hasEntrances = availability.hasEntrances,
        )
    var destination by rememberSaveable {
        mutableStateOf(
            if (initiallyShowTextClient && availability.hasTextClient) RuntimeDestination.TextClient
            else availability.defaultDestination
        )
    }
    var hadTrackerContent by rememberSaveable {
        mutableStateOf(availability.hasTrackerContent)
    }
    val activeDestination = availability.resolveDestination(destination, isUniversalTrackerLoading)
    UiStateEvent(
        "runtime",
        buildJsonObject {
            put("panel", activeDestination.name)
            put("mode", state.importState.trackerMode.name)
            put("connected", state.connectionState.isConnected)
            put("loading", state.importState.isLoading || isUniversalTrackerLoading)
            put("error", state.visibleError != null)
            put("generation", state.workspaceGeneration)
            put("maps", state.contentState.mapOptions.size)
            put("mapImageReady", state.contentState.mapImage?.bytes != null)
            put("hasItems", availability.hasItems)
            put("checks", state.contentState.checks.totalCheckCount)
        },
    )
    var navigationMinimized by rememberSaveable { mutableStateOf(false) }
    var showReconnectDialog by rememberSaveable { mutableStateOf(false) }
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val minimizedNavigation = navigationMinimized && canMinimizeRuntimeNavigation(activeDestination)
    val navigationVisible = !minimizedNavigation && !imeVisible
    val contentBottomPadding =
        when {
            imeVisible -> 0.dp
            navigationVisible ->
                runtimeNavigationHeight(activeDestination) + platformRuntimeNavigationContentInset()
            else -> RuntimeNavigationMinimizedHeight
        }

    LaunchedEffect(
        availability.hasMaps,
        availability.hasItems,
        availability.hasChecks,
        availability.hasEntrances,
        availability.hasTracker,
        availability.hasTextClient,
    ) {
        val trackerContentIsNowAvailable = availability.hasTrackerContent
        if (
            !hadTrackerContent &&
                trackerContentIsNowAvailable &&
                destination == RuntimeDestination.TextClient
        ) {
            destination = availability.defaultDestination
        }
        hadTrackerContent = hadTrackerContent || trackerContentIsNowAvailable
        if (destination != activeDestination) {
            destination = activeDestination
        }
    }

    LaunchedEffect(activeDestination) {
        if (!canMinimizeRuntimeNavigation(activeDestination)) {
            navigationMinimized = false
        }
    }

    val imageBitmapCache =
        remember(state.importState.importedPackageName, state.importState.selectedVariantUid) {
            PackImageBitmapCache(48L * 1024L * 1024L)
        }
    LifecycleStartEffect(imageBitmapCache) {
        imageBitmapCache.resume()
        onStopOrDispose { imageBitmapCache.pause() }
    }
    val mapStateHolder = rememberSaveableStateHolder()
    CompositionLocalProvider(LocalPackImageBitmapCache provides imageBitmapCache) {
        BoxWithConstraints(
            modifier = modifier.fillMaxSize().clipToBounds().background(waystoneMapColors.backdrop)
        ) {
            val split = availability.hasMaps && hasTrackerPaneSpace(maxWidth)
            val panelDestination = activeDestination.takeUnless { it == RuntimeDestination.Map }
            PlatformBackHandler(
                enabled =
                    split &&
                        panelDestination != null &&
                        !showReconnectDialog &&
                        !state.connectionState.isConnecting,
                onBack = { destination = RuntimeDestination.Map },
            )
            if (split || panelDestination == null) {
                mapStateHolder.SaveableStateProvider("map") {
                    MapCanvas(
                        state = state.contentState,
                        canLoadMapImage = !state.connectionState.isConnecting,
                        onMapSelected = { onEvent(TrackerViewEvent.MapSelected(it)) },
                        onMapImageRequested = onMapImageRequested,
                        onPlayerMarkerImageRequested = onMapOverlayImageRequested,
                        onItemImagesRequested = onItemImagesRequested,
                        onMarkerSelected = { onEvent(TrackerViewEvent.MarkerSelected(it)) },
                        onLocationSectionStateChanged = { sectionId, action ->
                            onEvent(
                                TrackerViewEvent.LocationSectionStateChangeRequested(
                                    sectionId,
                                    action,
                                )
                            )
                        },
                        showMapSelector = false,
                        decodedMapImage = decodedMapImage,
                        floatingControls = true,
                        floatingControlsBottomPadding = contentBottomPadding,
                        coveredEndWidth =
                            if (split && panelDestination != null) maxWidth * 0.5f else 0.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            TrackerEndPane(panelDestination, split, Modifier.align(Alignment.CenterEnd)) { panel ->
                FullScreenRuntimeSurface(contentBottomPadding = contentBottomPadding) {
                    when (panel) {
                        RuntimeDestination.Map -> Unit
                        RuntimeDestination.Items ->
                            ItemTrackerPanel(
                                groups =
                                    state.contentState.itemGroups.filterNot { it.isPackSettings },
                                universalTrackerMode =
                                    state.importState.trackerMode == TrackerMode.UniversalTracker,
                                onImagesRequested = onItemImagesRequested,
                                onItemStateChanged = { itemId, action ->
                                    onEvent(
                                        TrackerViewEvent.ItemStateChangeRequested(itemId, action)
                                    )
                                },
                                modifier = Modifier.fillMaxSize(),
                            )

                        RuntimeDestination.Checks ->
                            ChecksPanel(
                                state = state.contentState.checks,
                                onFilterSelected = {
                                    onEvent(TrackerViewEvent.ChecksFilterSelected(it))
                                },
                                showExternalMapPackNotice =
                                    state.contentState.externalMapPackMissing &&
                                        showExternalMapPackNotice,
                                onDismissExternalMapPackNotice = {
                                    showExternalMapPackNotice = false
                                },
                                modifier = Modifier.fillMaxSize(),
                            )

                        RuntimeDestination.Entrances ->
                            EntrancesPanel(
                                state = state.contentState.entrances,
                                onRevealChanged = {
                                    onEvent(TrackerViewEvent.EntrancePairingsRevealChanged(it))
                                },
                                showExternalMapPackNotice =
                                    state.contentState.externalMapPackMissing &&
                                        showExternalMapPackNotice,
                                onDismissExternalMapPackNotice = {
                                    showExternalMapPackNotice = false
                                },
                                modifier = Modifier.fillMaxSize(),
                            )

                        RuntimeDestination.TextClient ->
                            TextClientPanel(
                                state = state.textClientState,
                                onSubmit = { onEvent(TrackerViewEvent.TextCommandSubmitted(it)) },
                                showInput =
                                    shouldShowRuntimeTextClientInput(
                                        isConnected = state.connectionState.isConnected,
                                        allowReconnect = allowReconnect,
                                    ),
                                modifier = Modifier.fillMaxSize(),
                            )

                        RuntimeDestination.Settings ->
                            RuntimeSettingsPanel(
                                state = state,
                                themeStyle = themeStyle,
                                themeMode = themeMode,
                                onThemeStyleSelected = onThemeStyleSelected,
                                onThemeModeSelected = onThemeModeSelected,
                                connectedDisplayMode = connectedDisplayMode,
                                isConnectedDisplayModeSupported = isConnectedDisplayModeSupported,
                                onConnectedDisplayModeSelected = onConnectedDisplayModeSelected,
                                onItemImagesRequested = onItemImagesRequested,
                                onEvent = onEvent,
                                onReconnectRequested = { showReconnectDialog = true },
                                allowReconnect = allowReconnect,
                                onExitRuntime = onExitRuntime,
                                modifier = Modifier.fillMaxSize(),
                            )
                    }
                }
            }

            if (!imeVisible && !isUniversalTrackerLoading) {
                RuntimeNavigation(
                    selected = activeDestination,
                    mapState = state.contentState,
                    hasMaps = availability.hasMaps,
                    hasItems = availability.hasItems,
                    hasChecks = availability.hasChecks,
                    hasEntrances = availability.hasEntrances,
                    hasTracker = availability.hasTracker,
                    hasTextClient = availability.hasTextClient,
                    minimized = minimizedNavigation,
                    isConnected = state.connectionState.isConnected,
                    isConnecting = state.connectionState.isConnecting,
                    canReconnect = state.connectionState.isActionEnabled,
                    showReconnect = allowReconnect,
                    onMinimizedChanged = { navigationMinimized = it },
                    onReconnect = { showReconnectDialog = true },
                    onMapSelected = { onEvent(TrackerViewEvent.MapSelected(it)) },
                    onDestinationSelected = {
                        destination = it
                        if (!canMinimizeRuntimeNavigation(it)) {
                            navigationMinimized = false
                        }
                    },
                    mapSelectorInitiallyExpanded = mapSelectorInitiallyExpanded,
                    showMapSelectorInNavigation = showMapSelectorInNavigation,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            if (state.visibleError == null) {
                state.universalTrackerDiagnostic?.let { diagnostic ->
                    Surface(
                        modifier =
                            Modifier.align(Alignment.TopCenter)
                                .windowInsetsPadding(
                                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
                                )
                                .padding(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        shadowElevation = 4.dp,
                    ) {
                        Text(
                            text = diagnostic.asString(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            state.visibleError?.let { error ->
                ErrorBanner(
                    error = error.asString(),
                    onDismissed = { onEvent(TrackerViewEvent.DismissError) },
                    modifier =
                        Modifier.align(Alignment.TopCenter)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
                            )
                            .padding(12.dp),
                )
            }
        }
    }

    if (showReconnectDialog) {
        ReconnectPortDialog(
            currentPort = state.connectionState.port,
            onDismiss = { showReconnectDialog = false },
            onEditConnection = {
                showReconnectDialog = false
                onEditConnection()
            },
            onReconnect = { port ->
                showReconnectDialog = false
                onEvent(TrackerViewEvent.PortChanged(port))
                onEvent(TrackerViewEvent.ConnectClicked)
            },
        )
    }
    if (state.connectionState.isConnecting) {
        TrackerLoadingDialog(
            title = state.connectionState.actionLabel.asString(),
            message = state.connectionState.body.asString(),
        )
    }
}
