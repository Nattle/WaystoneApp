package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState

internal class TrackerScreenNavigation(
    runtimeSessionStartedState: MutableState<Boolean>,
    runtimeStartedOfflineState: MutableState<Boolean>,
    setupDestinationNameState: MutableState<String>,
    connectionBackDestinationNameState: MutableState<String>,
    connectingSavedSessionIdState: MutableState<String?>,
    openingSavedSessionGenerationState: MutableState<Int?>,
    openingSavedSessionPackageNameState: MutableState<String?>,
    exitToSavedSlotsPendingState: MutableState<Boolean>,
) {
    var runtimeSessionStarted by runtimeSessionStartedState
    var runtimeStartedOffline by runtimeStartedOfflineState
    var setupDestinationName by setupDestinationNameState
    var connectionBackDestinationName by connectionBackDestinationNameState
    var connectingSavedSessionId by connectingSavedSessionIdState
    var openingSavedSessionGeneration by openingSavedSessionGenerationState
    var openingSavedSessionPackageName by openingSavedSessionPackageNameState
    var exitToSavedSlotsPending by exitToSavedSlotsPendingState

    fun returnToSavedSlotsAfterProtection() {
        openingSavedSessionGeneration = null
        openingSavedSessionPackageName = null
        connectingSavedSessionId = null
        exitToSavedSlotsPending = false
        runtimeSessionStarted = false
        runtimeStartedOffline = false
        setupDestinationName = TrackerSetupDestination.SavedSlots.name
        connectionBackDestinationName = TrackerSetupDestination.SavedSlots.name
    }

    val setupDestination
        get() = TrackerSetupDestination.valueOf(setupDestinationName)

    val connectionBackDestination
        get() = TrackerSetupDestination.valueOf(connectionBackDestinationName)
}

@Composable
internal fun rememberTrackerScreenNavigation(
    state: TrackerViewState,
    initialSetupDestination: TrackerSetupDestination,
): TrackerScreenNavigation {
    val runtimeSessionStarted = rememberSaveable {
        mutableStateOf(state.connectionState.isConnected)
    }
    val runtimeStartedOffline = rememberSaveable { mutableStateOf(false) }
    val setupDestinationName = rememberSaveable {
        mutableStateOf(initialSetupDestination.name)
    }
    val connectionBackDestinationName = rememberSaveable {
        mutableStateOf(TrackerSetupDestination.SavedSlots.name)
    }
    val connectingSavedSessionId = rememberSaveable { mutableStateOf<String?>(null) }
    val openingSavedSessionGeneration = remember { mutableStateOf<Int?>(null) }
    val openingSavedSessionPackageName = remember { mutableStateOf<String?>(null) }
    val exitToSavedSlotsPending = rememberSaveable { mutableStateOf(false) }
    return remember {
        TrackerScreenNavigation(
            runtimeSessionStarted,
            runtimeStartedOffline,
            setupDestinationName,
            connectionBackDestinationName,
            connectingSavedSessionId,
            openingSavedSessionGeneration,
            openingSavedSessionPackageName,
            exitToSavedSlotsPending,
        )
    }
}

@Composable
internal fun TrackerScreenNavigation.ObserveSessionTransitions(state: TrackerViewState) {
    val logger = remember { createPlatformLogger() }
    LaunchedEffect(state.connectionState.isConnected, openingSavedSessionGeneration) {
        if (state.connectionState.isConnected && openingSavedSessionGeneration == null) {
            runtimeSessionStarted = true
            runtimeStartedOffline = false
        }
    }
    LaunchedEffect(
        openingSavedSessionGeneration,
        state.workspaceGeneration,
        state.importState.isLoading,
        state.importState.importedPackageName,
        state.importState.trackerMode,
        state.visibleError,
    ) {
        val expectedGeneration = openingSavedSessionGeneration
        if (expectedGeneration != null && state.workspaceGeneration >= expectedGeneration) {
            if (state.visibleError != null) {
                logger.warn("Saved slot restore failed: generation=$expectedGeneration")
                openingSavedSessionGeneration = null
                runtimeStartedOffline = false
                setupDestinationName = TrackerSetupDestination.Tracker.name
            } else if (
                !state.importState.isLoading &&
                    (state.importState.trackerMode == TrackerMode.TextClientOnly ||
                        state.importState.importedPackageName != null)
            ) {
                // The reset and load can be conflated into one UI update. The generation
                // acknowledges the selected workspace without relying on seeing an empty frame.
                openingSavedSessionGeneration = null
                val canOpenOffline =
                    runtimeStartedOffline &&
                        canOpenOfflineRuntime(
                            state.importState.trackerMode,
                            state.importState.importedPackageName,
                        )
                logger.info(
                    "Saved slot restore ready: generation=$expectedGeneration, " +
                        "mode=${state.importState.trackerMode}, offline=$canOpenOffline"
                )
                runtimeSessionStarted = canOpenOffline
                runtimeStartedOffline = canOpenOffline
                if (!canOpenOffline) {
                    setupDestinationName = TrackerSetupDestination.Connection.name
                    connectionBackDestinationName = TrackerSetupDestination.Tracker.name
                }
            }
        }
    }
    val completionCount = state.importState.setupPackageLoadCount
    var lastCompletion by remember { mutableStateOf(completionCount) }
    LaunchedEffect(completionCount) {
        if (lastCompletion == completionCount) return@LaunchedEffect
        lastCompletion = completionCount
        if (
            shouldAdvanceAfterPackageLoad(
                destination = setupDestination,
                completionCount = completionCount,
            )
        ) {
            setupDestinationName = TrackerSetupDestination.Connection.name
            connectionBackDestinationName = TrackerSetupDestination.Tracker.name
        }
    }
    LaunchedEffect(
        connectingSavedSessionId,
        state.connectionState.isConnected,
        state.connectionState.isConnecting,
        state.visibleError,
    ) {
        if (
            connectingSavedSessionId != null &&
                (state.connectionState.isConnected ||
                    (!state.connectionState.isConnecting && state.visibleError != null))
        ) {
            connectingSavedSessionId = null
        }
    }
    LaunchedEffect(
        exitToSavedSlotsPending,
        state.connectionState.isConnected,
        state.connectionState.isConnecting,
    ) {
        if (
            exitToSavedSlotsPending &&
                !state.connectionState.isConnected &&
                !state.connectionState.isConnecting
        ) {
            exitToSavedSlotsPending = false
            runtimeSessionStarted = false
            runtimeStartedOffline = false
            setupDestinationName = TrackerSetupDestination.SavedSlots.name
        }
    }
}
