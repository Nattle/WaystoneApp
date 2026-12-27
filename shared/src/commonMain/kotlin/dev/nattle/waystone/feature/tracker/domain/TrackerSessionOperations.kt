package dev.nattle.waystone.feature.tracker.domain

import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

internal fun TrackerDomainState.restoreSession(
    operationContext: TrackerDependencies,
    snapshot: TrackerSessionSnapshot,
): TrackerDomainState {
    if (snapshot.selectedMarkerId != null) {
        operationContext.logger.info("Discarded cached marker selection")
    }
    return copy(
            receivedItemCodes = receivedItemCodes + snapshot.receivedItemCodes,
            receivedItemCounts =
                receivedItemCounts.mergeProgressMaximums(snapshot.receivedItemCounts),
            receivedItemIndexes = receivedItemIndexes + snapshot.receivedItemIndexes,
            serverItemNamesById = snapshot.serverItemNamesById + serverItemNamesById,
            serverLocationNamesById = snapshot.serverLocationNamesById + serverLocationNamesById,
            checkedLocationKeys =
                (checkedLocationKeys + snapshot.checkedLocationKeys).withProgressServerNames(
                    snapshot.serverLocationNamesById + serverLocationNamesById
                ),
            pendingLocationKeys =
                (pendingLocationKeys + snapshot.pendingLocationKeys).withProgressServerNames(
                    snapshot.serverLocationNamesById + serverLocationNamesById
                ),
            selectedMapName =
                snapshot.selectedMapName?.takeIf { it in availableMapNames() }
                    ?: selectedMapName
                    ?: defaultMapName(),
            mapBackStack = emptyList(),
            // A marker opens transient detail UI. Restoring it makes connecting look like
            // the app selected a check, so restored sessions always start with just the map.
            selectedMarkerId = null,
            visibleError = null,
        )
        .withConnectionLog("Restored cached tracker state")
}

internal fun Map<String, Int>.mergeProgressMaximums(other: Map<String, Int>): Map<String, Int> =
    (keys + other.keys).associateWith { key -> maxOf(this[key] ?: 0, other[key] ?: 0) }

internal fun TrackerDomainState.clearTrackerProgress(): TrackerDomainState =
    copy(
        receivedItemCodes = emptySet(),
        receivedItemCounts = emptyMap(),
        receivedItemIndexes = emptySet(),
        luaItemCounts = emptyMap(),
        luaLocationHighlights = emptyMap(),
        luaMapMarkers = emptyMap(),
        serverItemNamesById = emptyMap(),
        serverLocationNamesById = emptyMap(),
        serverMissingLocationIds = null,
        serverCheckedLocationIds = null,
        serverSlotData = JsonObject(emptyMap()),
        slotDataCodes = emptySet(),
        slotDataValues = emptyMap(),
        seedLocationIds = null,
        checkedLocationKeys = emptySet(),
        pendingLocationKeys = emptySet(),
        observedLocationChecks = emptyList(),
        initialServerCheckedLocationIds = emptySet(),
        checksFilter = TrackerChecksFilter(),
        revealEntranceDestinations = false,
        selectedMarkerId = null,
        visibleError = null,
    )

internal fun TrackerDomainState.clearUniversalTrackerProgress(): TrackerDomainState =
    copy(
        universalTrackerState = null,
        universalTrackerDiagnostic = null,
        universalTrackerStoredDataKeys = emptySet(),
    )

internal suspend fun TrackerDomainState.resetLuaLocalOverrides(
    operationContext: TrackerDependencies
): TrackerDomainState {
    val session = loadedPackage?.luaSession ?: return this
    operationContext.logger.info("Resetting local Lua tracker overrides")
    withContext(operationContext.luaDispatcher) { session.resetLocalOverrides() }
    return this
}

internal fun TrackerDomainState.clearReceivedItemProgress(): TrackerDomainState =
    copy(
        receivedItemCodes = emptySet(),
        receivedItemCounts = emptyMap(),
        receivedItemIndexes = emptySet(),
    )
