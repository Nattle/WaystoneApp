package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.rethrowRefreshProtection
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal data class TrackerActionOutcome(
    val state: TrackerDomainState,
    val packageImportFailed: Boolean,
    val actionFailed: Boolean,
)

internal suspend fun routeTrackerAction(
    operationContext: TrackerDependencies,
    action: TrackerAction,
    currentState: TrackerDomainState,
    universalTrackerSession: UniversalTrackerSessionCombiner?,
    onAccumulatedState: suspend (TrackerDomainState) -> Unit,
    onPreviewState: suspend (TrackerDomainState) -> Unit,
): TrackerActionOutcome {
    var state = currentState
    var packageImportFailed = false
    var actionFailed = false
    state =
        runCatching {
            when (action) {
                TrackerAction.AppStarted -> {
                    operationContext.logger.info("Tracker shell started")
                    state.copy(started = true, visibleError = null)
                }
                // Keep the inline world diagnostic after the banner closes.
                TrackerAction.DismissError ->
                    state.copy(visibleError = null, connectionRefusal = null)
                TrackerAction.AcknowledgePackProtection -> state.copy(packProtection = null)
                TrackerAction.Connect -> {
                    if (state.connectionStatus == TrackerConnectionStatus.Disconnected) {
                        closeUniversalTrackerSession(operationContext, universalTrackerSession)
                        state.clearUniversalTrackerProgress().connect(operationContext) {
                            connectingState ->
                            state = connectingState.copy(lastActionLabel = action.debugLabel())
                            onAccumulatedState(state)
                        }
                    } else {
                        state
                    }
                }
                TrackerAction.Disconnect -> {
                    closeUniversalTrackerSession(operationContext, universalTrackerSession)
                    state
                        .disconnect(operationContext)
                        .copy(
                            universalTrackerState = null,
                            universalTrackerDiagnostic = null,
                            universalTrackerStoredDataKeys = emptySet(),
                        )
                }
                TrackerAction.AppBackgrounded ->
                    if (state.connectionStatus == TrackerConnectionStatus.Connected) {
                        state.copy(backgroundDisconnectScheduled = true)
                    } else {
                        state
                    }
                TrackerAction.AppForegrounded -> state.copy(backgroundDisconnectScheduled = false)
                TrackerAction.BackgroundConnectionTimeout ->
                    if (
                        state.backgroundDisconnectScheduled &&
                            state.connectionStatus == TrackerConnectionStatus.Connected
                    ) {
                        state
                            .disconnect(operationContext)
                            .copy(
                                backgroundReconnectPrompt = true,
                                backgroundDisconnectScheduled = false,
                            )
                            .withConnectionLog("Disconnected after background timeout")
                    } else {
                        state
                    }
                TrackerAction.ConfirmBackgroundReconnect -> {
                    closeUniversalTrackerSession(operationContext, universalTrackerSession)
                    state
                        .clearUniversalTrackerProgress()
                        .copy(backgroundReconnectPrompt = false)
                        .connect(operationContext) { connectingState ->
                            state = connectingState.copy(lastActionLabel = action.debugLabel())
                            onAccumulatedState(state)
                        }
                }
                TrackerAction.EditBackgroundReconnect ->
                    state.copy(backgroundReconnectPrompt = false)
                TrackerAction.ResetTrackerState ->
                    state
                        .clearTrackerProgress()
                        .resetLuaLocalOverrides(operationContext)
                        .withConnectionLog("Tracker state reset")
                TrackerAction.ResetSavedSessionWorkspace,
                is TrackerAction.SelectTrackerMode ->
                    routeTrackerWorkspaceAction(
                        operationContext,
                        action,
                        state,
                        universalTrackerSession,
                    )
                is TrackerAction.RestoreSession ->
                    state.restoreSession(operationContext, action.snapshot)
                is TrackerAction.SurfaceStartupError -> state.withPackageLoadFailure(action.message)
                is TrackerAction.StartPackageImport ->
                    state.copy(
                        packageLoad = TrackerPackageLoad(displayName = action.displayName),
                        visibleError = null,
                    )
                is TrackerAction.UpdatePackageLoadProgress ->
                    state.packageLoad?.let { load ->
                        state.copy(packageLoad = load.copy(progress = action.progress))
                    } ?: state
                is TrackerAction.StartSavedSessionPackageDownload ->
                    state
                        .copy(
                            connectionStatus = TrackerConnectionStatus.Connecting,
                            connectionDetail = action.displayName,
                            packageLoad = TrackerPackageLoad(isRecovery = true),
                            visibleError = null,
                        )
                        .withConnectionLog("Downloading ${action.displayName} before connecting")
                TrackerAction.CancelPackageImport -> {
                    val cancelled =
                        if (state.isRecoveringSavedPackage) {
                            state.disconnect(operationContext)
                        } else {
                            state
                        }
                    cancelled.copy(packageLoad = null, visibleError = null)
                }
                is TrackerAction.PackageImported -> {
                    closeUniversalTrackerSession(operationContext, universalTrackerSession)
                    val previousSession = state.loadedPackage?.luaSession
                    val importedState =
                        state
                            .disconnect(operationContext)
                            .clearTrackerProgress()
                            .copy(
                                trackerMode =
                                    if (action.importedPackage.universalTrackerWorld != null) {
                                        TrackerMode.UniversalTracker
                                    } else {
                                        TrackerMode.PopTracker
                                    },
                                universalTrackerState = null,
                                universalTrackerDiagnostic = null,
                                universalTrackerStoredDataKeys = emptySet(),
                            )
                            .withImportedPackage(operationContext, action.importedPackage)
                    state =
                        importedState.copy(
                            packageLoad =
                                TrackerPackageLoad(
                                    progress = PackageLoadProgress("Refreshing tracker state")
                                )
                        )
                    onAccumulatedState(state)
                    if (previousSession !== action.importedPackage.luaSession) {
                        closeLuaSession(
                            operationContext.logger,
                            previousSession,
                            "tracker package replaced",
                        )
                    }
                    importedState
                }
                is TrackerAction.SelectVariant -> state.requestVariant(operationContext, action.uid)
                is TrackerAction.SurfacePackageImportError ->
                    state.withPackageLoadFailure(action.message)
                TrackerAction.ConfirmPackageUpdatePrompt -> {
                    val request =
                        when (val prompt = state.packageUpdatePrompt) {
                            is PackageUpdatePrompt.TrustSource ->
                                PackageUpdateInteractor.Request.TrustAndCheck(
                                    prompt.pack,
                                    prompt.host,
                                )
                            is PackageUpdatePrompt.UpdateAvailable ->
                                PackageUpdateInteractor.Request.Download(prompt.update)
                            is PackageUpdatePrompt.Failed -> prompt.retryRequest
                            null -> null
                        }
                    if (request == null) {
                        state
                    } else {
                        state =
                            state.copy(
                                packageUpdatePrompt = null,
                                packageLoad =
                                    (request as? PackageUpdateInteractor.Request.Download)
                                        ?.update
                                        ?.let {
                                            TrackerPackageLoad(
                                                displayName =
                                                    "${it.packName} ${it.availableVersion}",
                                                progress =
                                                    PackageLoadProgress("Preparing tracker update"),
                                            )
                                        },
                            )
                        onAccumulatedState(state)
                        state.performPackageUpdateRequest(operationContext, request)
                    }
                }
                TrackerAction.DismissPackageUpdatePrompt -> state.copy(packageUpdatePrompt = null)
                TrackerAction.ConfirmInsecureConnection -> {
                    val prompt = state.insecureConnectionPrompt
                    if (prompt == null) {
                        state
                    } else {
                        state
                            .copy(insecureConnectionPrompt = null)
                            .connect(
                                operationContext,
                                serverUri = prompt.serverUri,
                                slotName = prompt.slotName,
                                password = prompt.password,
                                game = prompt.game,
                                onConnecting = { onPreviewState(it) },
                            )
                    }
                }
                TrackerAction.DismissInsecureConnectionPrompt ->
                    state.copy(insecureConnectionPrompt = null)
                is TrackerAction.ArchipelagoEventReceived -> {
                    val eventState = state.applyArchipelagoEvent(operationContext, action.event)
                    if (action.event is ArchipelagoEvent.Connected) {
                        // Publish authentication before CPython starts building the world.
                        state = eventState.copy(lastActionLabel = action.debugLabel())
                        onAccumulatedState(state)
                    }
                    eventState.applyUniversalTrackerEvents(
                        operationContext,
                        universalTrackerSession,
                        listOf(action.event),
                    )
                }
                is TrackerAction.ArchipelagoEventsReceived ->
                    state.applyArchipelagoBatch(
                        operationContext,
                        events = action.events,
                        universalTrackerSession = universalTrackerSession,
                        emitConnectedState = { connectedState ->
                            state = connectedState.copy(lastActionLabel = action.debugLabel())
                            onAccumulatedState(state)
                        },
                    )
                is TrackerAction.InitializeUniversalTracker -> {
                    val session = universalTrackerSession
                    if (session == null) {
                        operationContext.logger.error(
                            "Universal Tracker was requested but this platform runtime is unavailable"
                        )
                        state.copy(
                            universalTrackerState = null,
                            universalTrackerDiagnostic =
                                UniversalTrackerDiagnostic(
                                    UniversalTrackerDiagnosticCode.RUNTIME_FAILED,
                                    "Universal Tracker runtime is unavailable on this platform.",
                                ),
                            visibleError =
                                "Universal Tracker runtime is unavailable on this platform.",
                        )
                    } else {
                        state.withUniversalTrackerResult(
                            operationContext,
                            withContext(operationContext.universalTrackerDispatcher) {
                                session.start(action.initialization)
                            },
                        )
                    }
                }
                is TrackerAction.UpdateServer ->
                    state.updateServer(action.value).copy(visibleError = null)
                is TrackerAction.UpdateServerProtocol ->
                    state.copy(
                        serverProtocol =
                            action.value.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS }
                                ?: DEFAULT_ARCHIPELAGO_PROTOCOL,
                        visibleError = null,
                    )
                is TrackerAction.UpdatePort ->
                    state.copy(
                        port = action.value.filter(Char::isDigit),
                        visibleError = null,
                    )
                is TrackerAction.UpdateSlot -> state.copy(slot = action.value, visibleError = null)
                is TrackerAction.UpdatePassword ->
                    state.copy(password = action.value, visibleError = null)
                is TrackerAction.SelectMap -> state.selectMap(operationContext, action.mapName)
                TrackerAction.NavigateBack -> state.navigateBack(operationContext)
                TrackerAction.SelectPreviousMap -> state.selectRelativeMap(operationContext, -1)
                TrackerAction.SelectNextMap -> state.selectRelativeMap(operationContext, 1)
                is TrackerAction.MapImageLoaded -> {
                    operationContext.logger.info("Map image loaded")
                    state.withMapImage(action.path, action.bytes)
                }
                is TrackerAction.MapImageLoadFailed -> {
                    operationContext.logger.error("Map image failed - ${action.message}")
                    state.copy(
                        visibleError = "Could not load map image ${action.path}: ${action.message}"
                    )
                }
                is TrackerAction.MapOverlayImageLoaded -> {
                    operationContext.logger.info("Universal Tracker map overlay image loaded")
                    state.withMapOverlayImage(action.path, action.bytes)
                }
                is TrackerAction.MapOverlayImageLoadFailed -> {
                    operationContext.logger.error(
                        "Universal Tracker map overlay image failed - ${action.message}"
                    )
                    state
                }
                is TrackerAction.ItemImageLoaded -> {
                    operationContext.logger.info("Item image loaded")
                    state.withItemImage(action.path, action.bytes)
                }
                is TrackerAction.ItemImagesLoaded -> {
                    operationContext.logger.info("${action.assets.size} item images loaded")
                    state.withItemImages(action.assets)
                }
                is TrackerAction.ItemImageLoadFailed -> {
                    operationContext.logger.error("Item image failed")
                    state
                }
                is TrackerAction.ChangeItemState ->
                    state.changeItemState(operationContext, action.itemId, action.action)
                is TrackerAction.ChangeLocationSectionState ->
                    state.changeLocationSectionState(
                        operationContext,
                        action.sectionId,
                        action.action,
                    )
                is TrackerAction.AdvancePackSetting ->
                    state.changeItemState(
                        operationContext,
                        action.itemId,
                        TrackerInteractionAction.Primary,
                    )
                is TrackerAction.SelectMarker ->
                    state.copy(
                        selectedMarkerId =
                            action.markerId.takeUnless { it == state.selectedMarkerId }
                    )
                is TrackerAction.SelectChecksFilter -> {
                    operationContext.logger.info("Checks filter selected: ${action.filter}")
                    state.copy(checksFilter = action.filter)
                }
                is TrackerAction.SetEntrancePairingsRevealed -> {
                    operationContext.logger.info(
                        "Entrance seed pairings revealed: ${action.reveal}"
                    )
                    state.copy(revealEntranceDestinations = action.reveal)
                }
                is TrackerAction.SendTextCommand ->
                    state.sendTextCommand(operationContext, action.text)
            }
        }
            .getOrElse { error ->
                if (error is CancellationException) throw error
                error.rethrowRefreshProtection()
                actionFailed = true
                packageImportFailed = action is TrackerAction.PackageImported
                val message = error.message ?: error::class.simpleName ?: "unknown error"
                operationContext.logger.error(
                    "Tracker action failed: ${action.debugLabel()}",
                    error,
                )
                state
                    .copy(
                        packageLoad = if (packageImportFailed) null else state.packageLoad,
                        visibleError = "Tracker action failed: $message",
                    )
                    .withConnectionLog("Action failed: ${action.debugLabel()}")
            }

    return TrackerActionOutcome(state, packageImportFailed, actionFailed)
}
