package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMode

internal enum class RuntimeDestination {
    Map,
    Items,
    Checks,
    Entrances,
    TextClient,
    Settings,
}

internal fun defaultRuntimeDestination(
    hasMaps: Boolean,
    hasItems: Boolean = true,
    hasTracker: Boolean = true,
    hasTextClient: Boolean = true,
    hasChecks: Boolean = false,
    hasEntrances: Boolean = false,
): RuntimeDestination =
    when {
        !hasTracker && hasTextClient -> RuntimeDestination.TextClient
        hasMaps -> RuntimeDestination.Map
        hasItems -> RuntimeDestination.Items
        hasChecks -> RuntimeDestination.Checks
        hasEntrances -> RuntimeDestination.Entrances
        hasTextClient -> RuntimeDestination.TextClient
        else -> RuntimeDestination.Settings
    }

/** Restoring Items requires visible groups, even when the flattened list has rows. */
internal fun hasDisplayableItems(contentState: TrackerContentViewState): Boolean =
    contentState.itemGroups.any { group ->
        !group.isPackSettings && group.rows.any { row -> row.isNotEmpty() }
    }

internal fun shouldShowRuntimeScreen(
    runtimeSessionStarted: Boolean,
    importedPackageName: String?,
    trackerMode: TrackerMode = TrackerMode.PopTracker,
    runtimeStartedOffline: Boolean = false,
): Boolean =
    runtimeSessionStarted &&
        (!runtimeStartedOffline || canOpenOfflineRuntime(trackerMode, importedPackageName)) &&
        (trackerMode == TrackerMode.TextClientOnly || importedPackageName != null)

internal fun shouldShowRuntimeReconnect(isConnected: Boolean, allowReconnect: Boolean): Boolean =
    allowReconnect && !isConnected

internal fun shouldShowRuntimeTextClientInput(
    isConnected: Boolean,
    allowReconnect: Boolean,
): Boolean = !shouldShowRuntimeReconnect(isConnected, allowReconnect)

internal fun canMinimizeRuntimeNavigation(destination: RuntimeDestination): Boolean =
    destination == RuntimeDestination.Map

internal fun runtimeNavigationHeight(destination: RuntimeDestination): Dp =
    if (canMinimizeRuntimeNavigation(destination)) RuntimeNavigationExpandedHeight
    else RuntimeNavigationBarHeight + RuntimeNavigationVerticalPadding

internal fun shouldUseCompactRuntimeNavigationLabels(
    destination: RuntimeDestination,
    availableWidth: Dp,
    hasEntrances: Boolean = false,
): Boolean =
    (destination == RuntimeDestination.Map || hasEntrances) &&
        availableWidth < if (hasEntrances) 520.dp else 420.dp

internal fun shouldShowRuntimeNavigationLabel(selected: Boolean, compactLabels: Boolean): Boolean =
    selected || !compactLabels

internal fun runtimeNavigationButtonWeight(selected: Boolean, compactLabels: Boolean): Float =
    if (selected && compactLabels) 1.8f else 1f

/** Keep chat history accessible after disconnecting. */
internal fun shouldShowRuntimeTextClient(runtimeStartedOffline: Boolean): Boolean =
    !runtimeStartedOffline

internal fun shouldShowUniversalTrackerLoading(
    trackerMode: TrackerMode,
    isConnected: Boolean,
    hasMaps: Boolean,
    hasItems: Boolean,
    hasDiagnostic: Boolean,
    hasChecks: Boolean = false,
    hasEntrances: Boolean = false,
): Boolean =
    trackerMode == TrackerMode.UniversalTracker &&
        isConnected &&
        !hasMaps &&
        !hasItems &&
        !hasChecks &&
        !hasEntrances &&
        !hasDiagnostic
