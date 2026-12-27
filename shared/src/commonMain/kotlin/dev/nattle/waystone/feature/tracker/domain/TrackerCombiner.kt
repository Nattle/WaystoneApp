package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.LuaRefreshProtectionException
import dev.nattle.packsanity.feature.packruntime.data.rethrowRefreshProtection
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerRuntimeFactory
import dev.nattle.waystone.core.mvi.FlowInteractor
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.withContext

class TrackerCombiner(
    private val logger: PopLogger,
    archipelagoInteractor: ArchipelagoInteractor,
    packageUpdateInteractor: PackageUpdateInteractor =
        PackageUpdateInteractor(NoOpPackageUpdateRepository),
    runtimeDiagnostics: TrackerRuntimeDiagnostics = NoOpTrackerRuntimeDiagnostics,
    googleApprovalTestPackageProvider: suspend () -> ImportedTrackerPackage =
        ::loadGoogleApprovalTestPackage,
    luaDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val universalTrackerRuntimeFactory: UniversalTrackerRuntimeFactory? = null,
    universalTrackerDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : FlowInteractor<TrackerAction, TrackerDomainState> {
    private val dependencies =
        TrackerDependencies(
            logger,
            archipelagoInteractor,
            packageUpdateInteractor,
            runtimeDiagnostics,
            googleApprovalTestPackageProvider,
            luaDispatcher,
            universalTrackerDispatcher,
            RuleEvaluator(),
        )

    override fun interact(upstream: Flow<TrackerAction>): Flow<TrackerDomainState> =
        interactWithAcceptance(upstream.map { TrackerQueuedAction(it, null) }, { true }, {})

    internal fun interactWithAcceptance(
        upstream: Flow<TrackerQueuedAction>,
        isCurrent: (TrackerAcceptanceReceipt) -> Boolean,
        onAccepted: suspend (TrackerAcceptanceReceipt) -> Unit,
    ): Flow<TrackerDomainState> = flow {
        var state = TrackerDomainState()
        val universalTrackerSession = universalTrackerRuntimeFactory?.let {
            UniversalTrackerSessionCombiner(logger, it)
        }
        emit(state)
        val terminatedSessions = mutableListOf<LuaPackSession>()
        var sessionTerminated = false

        val statefulUpstream = upstream.onCompletion {
            closeLuaSession(
                logger,
                state.loadedPackage?.luaSession,
                "tracker state flow ended",
            )
            withContext(NonCancellable) {
                closeUniversalTrackerSession(dependencies, universalTrackerSession)
            }
        }
        statefulUpstream.collect { queued ->
            val action = queued.action
            val receipt = queued.receipt
            if (receipt != null && !isCurrent(receipt)) return@collect
            if (
                action is TrackerAction.PackageImported &&
                    action.importedPackage.luaSession?.let { candidate ->
                        terminatedSessions.any { it === candidate }
                    } == true
            )
                return@collect
            if (sessionTerminated) {
                if (action == TrackerAction.AcknowledgePackProtection) {
                    if (state.packProtection != null) {
                        state = state.copy(packProtection = null)
                        emit(state)
                    }
                    return@collect
                }
                if (
                    state.packProtection != null ||
                        action != TrackerAction.ResetSavedSessionWorkspace
                ) {
                    if (action is TrackerAction.PackageImported) {
                        action.importedPackage.luaSession?.let { candidate ->
                            if (terminatedSessions.none { it === candidate }) {
                                terminatedSessions += candidate
                                closeLuaSession(
                                    logger,
                                    candidate,
                                    "discarded after pack protection",
                                )
                            }
                        }
                    }
                    return@collect
                }
            }
            val beforeAction = state
            var runtimeActionFailed = false
            val operationContext =
                if (receipt == null) dependencies
                else dependencies.copy(onRuntimeFailure = { runtimeActionFailed = true })
            try {
                val outcome =
                    routeTrackerAction(
                        operationContext,
                        action,
                        state,
                        universalTrackerSession,
                        onAccumulatedState = { connectingState ->
                            state = connectingState
                            emit(state)
                        },
                        onPreviewState = { connectingState -> emit(connectingState) },
                    )
                state = outcome.state
                if (action == TrackerAction.ResetSavedSessionWorkspace) sessionTerminated = false
                if (action is TrackerAction.SelectVariant && state === beforeAction) return@collect
                if (
                    outcome.packageImportFailed ||
                        action is TrackerAction.UpdatePackageLoadProgress ||
                        action is TrackerAction.SelectVariant
                ) {
                    state = state.copy(lastActionLabel = action.debugLabel())
                    emit(state)
                    return@collect
                }
                if (action is TrackerAction.PackageImported) {
                    state =
                        runCatching {
                                state
                                    .refreshLuaRegisteredPackage(operationContext, force = true)
                                    .refreshLuaAccess(
                                        operationContext,
                                        force = true,
                                        refreshLuaItemState = action.refreshesLuaItemState(),
                                    )
                            }
                            .fold(
                                onSuccess = { refreshed ->
                                    refreshed.copy(lastActionLabel = action.debugLabel())
                                },
                                onFailure = { error ->
                                    if (error is CancellationException) throw error
                                    error.rethrowRefreshProtection()
                                    val message =
                                        error.message ?: error::class.simpleName ?: "unknown error"
                                    logger.error(
                                        "Tracker state refresh failed after package import",
                                        error,
                                    )
                                    state
                                        .copy(
                                            packageLoad = null,
                                            visibleError = "Tracker action failed: $message",
                                            lastActionLabel = action.debugLabel(),
                                        )
                                        .withConnectionLog("Package state refresh failed")
                                },
                            )
                    if (state.visibleError == null) {
                        sessionTerminated = false
                        state =
                            state.copy(
                                packProtection = null,
                                setupPackageLoadCount =
                                    if (action.fromSetup) state.setupPackageLoadCount + 1
                                    else state.setupPackageLoadCount,
                            )
                    }
                    emit(state)
                    if (state.visibleError == null) {
                        val updateCheckedState = state.preparePackageUpdateCheck(operationContext)
                        if (updateCheckedState != state) {
                            state = updateCheckedState
                            emit(state)
                        }
                    }
                    return@collect
                }
                val luaSession = state.loadedPackage?.luaSession
                val startedLuaSession =
                    luaSession != null && luaSession !== beforeAction.loadedPackage?.luaSession
                val forceLuaRefresh =
                    startedLuaSession ||
                        action is TrackerAction.ArchipelagoEventReceived ||
                        action is TrackerAction.ArchipelagoEventsReceived ||
                        action is TrackerAction.ChangeItemState ||
                        action is TrackerAction.ChangeLocationSectionState ||
                        action is TrackerAction.AdvancePackSetting ||
                        action == TrackerAction.ResetTrackerState
                val refreshLuaItemState = startedLuaSession || action.refreshesLuaItemState()
                state =
                    state
                        .refreshLuaRegisteredPackage(operationContext, forceLuaRefresh)
                        .refreshLuaAccess(operationContext, forceLuaRefresh, refreshLuaItemState)
                        .copy(lastActionLabel = action.debugLabel())
                emit(state)
                if (
                    receipt != null &&
                        !outcome.actionFailed &&
                        !runtimeActionFailed &&
                        isCurrent(receipt) &&
                        (action !is TrackerAction.SelectMap ||
                            state.selectedMapName == action.mapName) &&
                        state.universalTrackerDiagnostic == null
                ) {
                    onAccepted(receipt)
                }
            } catch (error: LuaRefreshProtectionException) {
                val affected =
                    (action as? TrackerAction.PackageImported)?.importedPackage
                        ?: beforeAction.loadedPackage
                        ?: state.loadedPackage
                if (
                    action is TrackerAction.PackageImported &&
                        state.loadedPackage === beforeAction.loadedPackage &&
                        beforeAction.loadedPackage?.luaSession !== affected?.luaSession
                ) {
                    closeLuaSession(
                        logger,
                        beforeAction.loadedPackage?.luaSession,
                        "failed package replacement",
                    )
                }
                val session = affected?.luaSession
                if (session != null && terminatedSessions.none { it === session }) {
                    terminatedSessions += session
                    closeLuaSession(logger, session, "pack protection")
                }
                val pack = affected?.loadedPackage?.pack
                logger.error(
                    "Pack protection terminated ${pack?.uid} version ${pack?.packageVersion}",
                    error,
                )
                sessionTerminated = true
                val disconnected =
                    try {
                        beforeAction.disconnect(operationContext)
                    } catch (disconnectError: Exception) {
                        if (disconnectError is CancellationException) throw disconnectError
                        logger.error("Pack protection disconnect failed", disconnectError)
                        beforeAction.copy(connectionStatus = TrackerConnectionStatus.Disconnected)
                    }
                state =
                    disconnected.copy(
                        loadedPackage = null,
                        backgroundReconnectPrompt = false,
                        backgroundDisconnectScheduled = false,
                        packageLoad = null,
                        packProtection =
                            PackProtectionFailure(
                                packUid = pack?.uid.orEmpty(),
                                packName = pack?.name.orEmpty(),
                                packageVersion = pack?.packageVersion,
                                reason = error.message ?: "Lua refresh protection",
                            ),
                        lastActionLabel = action.debugLabel(),
                    )
                emit(state)
            }
        }
    }
}
