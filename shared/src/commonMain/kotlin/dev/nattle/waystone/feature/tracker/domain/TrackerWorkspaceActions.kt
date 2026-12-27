package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner

internal suspend fun routeTrackerWorkspaceAction(
    operationContext: TrackerDependencies,
    action: TrackerAction,
    state: TrackerDomainState,
    universalTrackerSession: UniversalTrackerSessionCombiner?,
): TrackerDomainState =
    when (action) {
        TrackerAction.ResetSavedSessionWorkspace -> {
            val generation = state.workspaceGeneration + 1
            operationContext.logger.info("Resetting saved slot workspace: generation=$generation")
            closeLuaSession(
                operationContext.logger,
                state.loadedPackage?.luaSession,
                "saved session changed",
            )
            closeUniversalTrackerSession(operationContext, universalTrackerSession)
            state.disconnect(operationContext).let { disconnected ->
                TrackerDomainState(
                    started = disconnected.started,
                    workspaceGeneration = generation,
                    setupPackageLoadCount = disconnected.setupPackageLoadCount,
                    connectionLog = disconnected.connectionLog,
                )
            }
        }
        is TrackerAction.SelectTrackerMode -> {
            val packageMatchesMode =
                when (action.mode) {
                    TrackerMode.PopTracker -> state.loadedPackage?.universalTrackerWorld == null
                    TrackerMode.UniversalTracker ->
                        state.loadedPackage?.universalTrackerWorld != null
                    TrackerMode.TextClientOnly -> state.loadedPackage == null
                }
            operationContext.logger.info("Tracker mode selected: ${action.mode}")
            if (packageMatchesMode) {
                state.copy(trackerMode = action.mode, visibleError = null)
            } else {
                closeLuaSession(
                    operationContext.logger,
                    state.loadedPackage?.luaSession,
                    "tracker mode changed",
                )
                closeUniversalTrackerSession(operationContext, universalTrackerSession)
                state
                    .disconnect(operationContext)
                    .clearTrackerProgress()
                    .copy(
                        trackerMode = action.mode,
                        importedPackageName = null,
                        importedPackagePath = null,
                        loadedPackage = null,
                        packageLoad = null,
                        universalTrackerState = null,
                        universalTrackerDiagnostic = null,
                        universalTrackerStoredDataKeys = emptySet(),
                        selectedMapName = null,
                        mapBackStack = emptyList(),
                        visibleError = null,
                    )
            }
        }
        else -> error("Unsupported tracker workspace action: $action")
    }
