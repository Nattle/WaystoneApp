package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage

/** Applies a receipt at most once, after the caller verifies its current session. */
class AcceptedProgress {
    private var lastToken = 0L

    fun apply(
        receipt: TrackerAcceptanceReceipt,
        current: Boolean,
        snapshot: TrackerSessionSnapshot,
        loadedPackage: LoadedTrackerPackage?,
    ): TrackerSessionSnapshot? {
        if (!current || receipt.token <= lastToken) return null
        lastToken = receipt.token
        return when (val event = receipt.event) {
            is TrackerViewEvent.ArchipelagoEventObserved ->
                snapshot.applyArchipelagoEvent(event.event, loadedPackage)
            is TrackerViewEvent.ArchipelagoEventsObserved ->
                event.events.fold(snapshot) { state, item ->
                    state.applyArchipelagoEvent(item, loadedPackage)
                }
            is TrackerViewEvent.MapSelected ->
                snapshot.copy(selectedMapName = event.mapName, selectedMarkerId = null)
            TrackerViewEvent.ResetTrackerStateClicked -> TrackerSessionSnapshot()
            else -> null
        }
    }
}
