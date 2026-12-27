package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocation
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerLocationSection
import dev.nattle.packsanity.feature.packruntime.domain.rules.MarkerState

internal fun List<TrackerLocation>.flattenLocationTree(): List<TrackerLocation> =
    flatMap { location ->
        listOf(location) + location.children.flattenLocationTree()
    }

internal fun TrackerLocationSection.checkState(
    location: TrackerLocation,
    accessState: MarkerState,
    checkedLocations: LocationMatchIndex,
    pendingLocations: LocationMatchIndex,
    providedHostedItems: Set<String>,
    luaState: dev.nattle.packsanity.feature.packruntime.data.LuaLocationState?,
): TrackerCheckStateViewState {
    val activeHostedItems = hostedItems.count { code ->
        code in providedHostedItems ||
            // Older packs can use the server check key as the hosted item code.
            (luaState == null &&
                mappedLocationIds.isEmpty() &&
                checkedLocations.matchesAny(setOf(code)))
    }
    val allHostedItemsProvided = activeHostedItems == hostedItems.size
    if (!checkedLocations.isEmpty || !pendingLocations.isEmpty) {
        val mappedIds = mappedLocationIds.mapTo(mutableSetOf(), Long::toString)
        if (mappedIds.isNotEmpty()) {
            val checkedCount = checkedLocations.matchingCount(mappedIds)
            if (checkedCount == mappedIds.size && allHostedItemsProvided) {
                return TrackerCheckStateViewState.Complete
            }
            if (checkedCount in 1 until mappedIds.size) return TrackerCheckStateViewState.Mixed
        } else {
            val candidates = matchCandidates() + location.id + location.name
            if (allHostedItemsProvided && checkedLocations.matchesAny(candidates)) {
                return TrackerCheckStateViewState.Complete
            }
        }
        val candidates = matchCandidates() + location.id + location.name
        if (pendingLocations.matchesAny(candidates)) return TrackerCheckStateViewState.Mixed
    }
    val chestsCleared =
        luaState?.let { it.availableChestCount <= 0 }
            ?: (itemCount == 0 && hostedItems.isNotEmpty())
    if (chestsCleared) {
        if (allHostedItemsProvided) return TrackerCheckStateViewState.Complete
        if (activeHostedItems > 0) return TrackerCheckStateViewState.Mixed
    }
    return accessState.toCheckState()
}

/** PopTracker uses the opened image for a fully cleared section and the closed image otherwise. */
internal fun TrackerLocationSection.checkIconPath(state: TrackerCheckStateViewState): String? =
    if (state == TrackerCheckStateViewState.Complete) chestOpenedImagePath
    else chestUnopenedImagePath

internal fun TrackerLocationSection.isCompleteFromArchipelago(
    location: TrackerLocation,
    checkedLocations: LocationMatchIndex,
): Boolean {
    if (checkedLocations.isEmpty) return false
    val mappedIds = mappedLocationIds.mapTo(mutableSetOf(), Long::toString)
    return if (mappedIds.isNotEmpty()) {
        checkedLocations.matchingCount(mappedIds) == mappedIds.size
    } else {
        checkedLocations.matchesAny(matchCandidates() + location.id + location.name)
    }
}

internal fun TrackerLocation.checkState(
    accessState: MarkerState,
    checkedLocations: LocationMatchIndex,
    pendingLocations: LocationMatchIndex,
): TrackerCheckStateViewState {
    if (!checkedLocations.isEmpty || !pendingLocations.isEmpty) {
        val candidates = setOf(id, name)
        if (checkedLocations.matchesAny(candidates)) return TrackerCheckStateViewState.Complete
        if (pendingLocations.matchesAny(candidates)) return TrackerCheckStateViewState.Mixed
    }
    return accessState.toCheckState()
}

internal fun MarkerState.toCheckState(): TrackerCheckStateViewState =
    when (this) {
        MarkerState.Accessible -> TrackerCheckStateViewState.Available
        MarkerState.SequenceBreak -> TrackerCheckStateViewState.AvailableWithSequenceBreak
        MarkerState.Inspect -> TrackerCheckStateViewState.Inspectable
        MarkerState.Completed -> TrackerCheckStateViewState.Complete
        MarkerState.Pending -> TrackerCheckStateViewState.Mixed
        MarkerState.Unavailable,
        MarkerState.Unknown -> TrackerCheckStateViewState.Unavailable
    }

internal fun TrackerCheckStateViewState.isReachableCheck(): Boolean =
    this == TrackerCheckStateViewState.Available ||
        this == TrackerCheckStateViewState.AvailableWithSequenceBreak ||
        this == TrackerCheckStateViewState.Inspectable ||
        this == TrackerCheckStateViewState.Mixed

internal fun List<TrackerMarkerSegmentViewState>.aggregateState(): TrackerCheckStateViewState {
    return map { it.state }.aggregateState()
}

internal fun Collection<TrackerCheckStateViewState>.aggregateState(): TrackerCheckStateViewState {
    val states = toMutableSet()
    return when {
        states.size > 1 || TrackerCheckStateViewState.Mixed in states ->
            TrackerCheckStateViewState.Mixed
        else -> states.singleOrNull() ?: TrackerCheckStateViewState.Unavailable
    }
}

internal fun List<TrackerMarkerSegmentViewState>.aggregateHighlight(): TrackerMarkerHighlight =
    maxByOrNull { it.highlight.ordinal }?.highlight ?: TrackerMarkerHighlight.None

internal fun Int?.toMarkerHighlight(): TrackerMarkerHighlight =
    when (this) {
        -1 -> TrackerMarkerHighlight.Avoid
        1 -> TrackerMarkerHighlight.NoPriority
        2 -> TrackerMarkerHighlight.Unspecified
        3 -> TrackerMarkerHighlight.Priority
        else -> TrackerMarkerHighlight.None
    }
