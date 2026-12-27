package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent

data class TrackerAcceptanceReceipt(val token: Long, val session: Long, val event: TrackerViewEvent)

sealed interface TrackerPlatformNotification {
    data class Observed(val event: TrackerViewEvent) : TrackerPlatformNotification

    data class Accepted(val receipt: TrackerAcceptanceReceipt) : TrackerPlatformNotification
}

internal data class TrackerQueuedAction(
    val action: TrackerAction,
    val receipt: TrackerAcceptanceReceipt?,
)

internal fun TrackerViewEvent.isPersistenceEvent(): Boolean =
    this is TrackerViewEvent.ArchipelagoEventObserved ||
        this is TrackerViewEvent.ArchipelagoEventsObserved ||
        this is TrackerViewEvent.MapSelected ||
        this == TrackerViewEvent.ResetTrackerStateClicked

internal fun TrackerViewEvent.invalidatesPersistenceSession(): Boolean =
    when (this) {
        TrackerViewEvent.ResetTrackerStateClicked,
        TrackerViewEvent.SavedSessionWorkspaceReset,
        TrackerViewEvent.ConnectClicked,
        is TrackerViewEvent.SetupConnectClicked,
        TrackerViewEvent.DisconnectClicked,
        TrackerViewEvent.BackgroundConnectionTimeout,
        TrackerViewEvent.BackgroundReconnectConfirmed,
        is TrackerViewEvent.TrackerModeSelected,
        is TrackerViewEvent.VariantSelected,
        is TrackerViewEvent.PackageImportStarted,
        is TrackerViewEvent.PackageImportCompleted,
        TrackerViewEvent.PackageImportCancelled -> true
        is TrackerViewEvent.ArchipelagoEventObserved -> event is ArchipelagoEvent.Connected
        is TrackerViewEvent.ArchipelagoEventsObserved ->
            events.any { it is ArchipelagoEvent.Connected }
        else -> false
    }
