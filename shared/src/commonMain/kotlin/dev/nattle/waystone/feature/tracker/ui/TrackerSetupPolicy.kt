package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode

enum class TrackerSetupDestination {
    SavedSlots,
    Tracker,
    Connection,
}

internal fun initialSetupStage(
    trackerMode: TrackerMode,
    importedPackageName: String?,
): TrackerSetupDestination =
    if (trackerMode == TrackerMode.TextClientOnly || importedPackageName != null) {
        TrackerSetupDestination.Connection
    } else {
        TrackerSetupDestination.Tracker
    }

/** A saved slot or port can reconnect through the default host with a blank server. */
internal fun SavedTrackerSession.isOfflineSlot(): Boolean =
    server.isBlank() && port.isBlank() && username.isBlank()

internal fun SavedTrackerSession.opensFullscreenDirectly(): Boolean =
    canOpenOfflineRuntime(trackerMode, packageName) &&
        (trackerMode == TrackerMode.PopTracker || isOfflineSlot())

internal fun SavedTrackerSession.waitsForWorkspaceRestore(): Boolean =
    packageName != null || trackerMode == TrackerMode.TextClientOnly

internal fun canOpenOfflineRuntime(
    trackerMode: TrackerMode,
    importedPackageName: String?,
): Boolean =
    when (trackerMode) {
        TrackerMode.PopTracker -> importedPackageName != null
        TrackerMode.TextClientOnly -> true
        TrackerMode.UniversalTracker -> false
    }

internal fun shouldAdvanceAfterPackageLoad(
    destination: TrackerSetupDestination,
    completionCount: Int,
): Boolean = completionCount > 0 && destination == TrackerSetupDestination.Tracker

internal fun previousSetupDestination(
    destination: TrackerSetupDestination,
    connectionBackDestination: TrackerSetupDestination,
): TrackerSetupDestination? =
    when (destination) {
        TrackerSetupDestination.SavedSlots -> null
        TrackerSetupDestination.Tracker -> TrackerSetupDestination.SavedSlots
        TrackerSetupDestination.Connection -> connectionBackDestination
    }

internal fun resolveRunGroupName(input: String, existingGroups: List<String>): String {
    val name = input.trim()
    return existingGroups.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
}
