package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.packsanity.feature.packruntime.domain.model.matchArchipelagoItemCodes
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlinx.serialization.json.JsonObject

internal suspend fun TrackerDomainState.applyArchipelagoEvent(
    operationContext: TrackerDependencies,
    event: ArchipelagoEvent,
): TrackerDomainState {
    val luaUiEffects = dispatchLuaEvent(operationContext, event)
    val nextState =
        when (event) {
            ArchipelagoEvent.Connecting ->
                clearTrackerProgress()
                    .copy(
                        selectedMapName = defaultMapName(),
                        mapBackStack = emptyList(),
                        connectionStatus = TrackerConnectionStatus.Connecting,
                        connectionRefusal = null,
                        locationTrackingMarkerKey = null,
                        luaMapMarkers =
                            locationTrackingMarkerKey?.let(luaMapMarkers::minus) ?: luaMapMarkers,
                        connectionDetail = connectionServerUri(),
                        backgroundDisconnectScheduled = false,
                    )
                    .withConnectionLog("Connecting")
            is ArchipelagoEvent.DebugLog -> withConnectionLog("Server diagnostic received")
            is ArchipelagoEvent.Message ->
                appendTextMessage(TrackerTextMessage(text = event.text, isOutgoing = false))
            is ArchipelagoEvent.Connected -> {
                operationContext.logger.info(
                    "Connected location set received: " +
                        (event.seedLocationIds?.size?.toString() ?: "not provided")
                )
                copy(
                        connectionStatus = TrackerConnectionStatus.Connected,
                        connectionDetail = event.seed ?: "Connected",
                        backgroundDisconnectScheduled = false,
                        playerNumber = event.playerNumber,
                        teamNumber = event.teamNumber,
                        playerAlias =
                            event.playerNamesById[event.playerNumber]?.celesteStorageAlias(),
                        serverSlotData = event.slotData,
                        slotDataCodes = event.slotData.enabledCodes(),
                        slotDataValues = event.slotData.primitiveValues(),
                        revealEntranceDestinations = false,
                        seedLocationIds = event.seedLocationIds,
                        serverMissingLocationIds = event.missingLocationIds,
                        serverCheckedLocationIds = event.checkedLocationIds,
                        initialServerCheckedLocationIds = event.checkedLocationIds.orEmpty(),
                        selectedMapName =
                            loadedPackage
                                ?.loadedPackage
                                // PopTracker Lua controls visibility from slot data. The AP
                                // location set remains available for check-state matching, but
                                // must not select away maps whose pack mappings differ.
                                ?.mapNamesForSeed(seedLocationIds = null)
                                ?.let { mapNames ->
                                    selectedMapName?.takeIf(mapNames::contains)
                                        ?: mapNames.firstOrNull()
                                },
                        visibleError = null,
                    )
                    .withConnectionLog("Connected")
                    .requestDataPackageForGame(
                        operationContext,
                        game =
                            event.playerGamesById[event.playerNumber]
                                ?: loadedPackage?.loadedPackage?.pack?.gameName,
                        reason = "after connect",
                        whenConnectionStartedWithoutGame = true,
                    )
                    .subscribeMovementStorageForLoadedGame(operationContext, "after connect")
            }
            is ArchipelagoEvent.ConnectionRefused ->
                copy(
                        connectionStatus = TrackerConnectionStatus.Disconnected,
                        connectionDetail = null,
                        visibleError = connectionRefusedMessage(event.reasons),
                        connectionRefusal = event,
                    )
                    .withConnectionLog("Connection refused: ${event.reasons.joinToString()}")
            ArchipelagoEvent.Disconnected ->
                copy(
                        connectionStatus = TrackerConnectionStatus.Disconnected,
                        connectionDetail = null,
                        connectionGame = null,
                        playerNumber = null,
                        teamNumber = null,
                        playerAlias = null,
                        subscribedMovementStorageKeys = emptySet(),
                        luaMapMarkers =
                            locationTrackingMarkerKey?.let(luaMapMarkers::minus) ?: luaMapMarkers,
                        locationTrackingMarkerKey = null,
                        serverSlotData = JsonObject(emptyMap()),
                        slotDataCodes = emptySet(),
                        slotDataValues = emptyMap(),
                        revealEntranceDestinations = false,
                        seedLocationIds = null,
                    )
                    .withConnectionLog("Connection closed")
            is ArchipelagoEvent.Error ->
                copy(
                        connectionStatus = TrackerConnectionStatus.Disconnected,
                        connectionDetail = null,
                        visibleError =
                            if (event.gameMismatch) GAME_MISMATCH_MESSAGE
                            else connectionErrorMessage(event.message),
                    )
                    .withConnectionLog("Connection error")
            is ArchipelagoEvent.ItemReceived ->
                with(this) {
                    if (event.index in receivedItemIndexes) {
                        withConnectionLog("Item already synced")
                    } else {
                        val itemName = resolvedItemName(event)
                        val itemCodes =
                            loadedPackage.matchItemCodes(event.copy(itemName = itemName))
                        val updatedItemCounts = receivedItemCounts.incrementProgressCodes(itemCodes)
                        val progressiveCounts =
                            loadedPackage
                                ?.loadedPackage
                                ?.items
                                ?.filter { item ->
                                    item.kind == TrackerItemKind.Progressive &&
                                        item.codes.any { it in itemCodes }
                                }
                                ?.joinToString { item ->
                                    "${item.id}=${item.codes.maxOfOrNull { code -> updatedItemCounts[code] ?: 0 } ?: 0}"
                                }
                                .orEmpty()
                        operationContext.logger.info(
                            "Archipelago item received: id=${event.itemId}, " +
                                "name=$itemName, codes=${itemCodes.sorted()}, " +
                                "progressives=$progressiveCounts"
                        )
                        copy(
                                receivedItemCodes = receivedItemCodes + itemCodes,
                                receivedItemCounts = updatedItemCounts,
                                receivedItemIndexes = receivedItemIndexes + event.index,
                            )
                            .withConnectionLog("Item received")
                    }
                }
            is ArchipelagoEvent.ReceivedItemsSync ->
                if (event.startIndex == 0) {
                    operationContext.logger.info(
                        "Replacing cached received-item progress from server full sync"
                    )
                    clearReceivedItemProgress()
                } else {
                    this
                }
            is ArchipelagoEvent.RoomUpdated -> {
                val mergedSlotData = serverSlotData.mergeSlotData(event.slotData)
                copy(
                    playerNumber = event.playerNumber ?: playerNumber,
                    teamNumber = event.teamNumber ?: teamNumber,
                    playerAlias =
                        event.playerNumber?.let(event.playerNamesById::get)?.celesteStorageAlias()
                            ?: playerAlias,
                    connectionDetail = event.seed ?: connectionDetail,
                    serverSlotData = mergedSlotData,
                    slotDataCodes = mergedSlotData.enabledCodes(),
                    slotDataValues = mergedSlotData.primitiveValues(),
                )
            }
            is ArchipelagoEvent.LocationChecked -> {
                val shouldRecordCompletionOrder =
                    event.locationId !in initialServerCheckedLocationIds &&
                        observedLocationChecks.none { it.locationId == event.locationId }
                val observedChecks =
                    if (shouldRecordCompletionOrder) {
                        observedLocationChecks +
                            ObservedLocationCheck(
                                locationId = event.locationId,
                                locationName = resolvedLocationName(event),
                            )
                    } else {
                        observedLocationChecks
                    }
                if (shouldRecordCompletionOrder) {
                    operationContext.logger.info(
                        "Location check observed: id=${event.locationId}, " +
                            "completionOrder=${observedChecks.size}"
                    )
                }
                copy(
                        checkedLocationKeys = checkedLocationKeys + locationKeys(event),
                        serverMissingLocationIds =
                            serverMissingLocationIds?.minus(event.locationId),
                        serverCheckedLocationIds = serverCheckedLocationIds?.plus(event.locationId),
                        observedLocationChecks = observedChecks,
                    )
                    .withConnectionLog("Location checked")
            }
            is ArchipelagoEvent.LocationScouted ->
                copy(pendingLocationKeys = pendingLocationKeys + locationKeys(event))
                    .withConnectionLog("Location scouted")
            is ArchipelagoEvent.DataPackage -> applyDataPackage(event)
            is ArchipelagoEvent.Retrieved ->
                applyMovementPayload(operationContext, event.key, event.value)
            is ArchipelagoEvent.SetReply ->
                applyMovementPayload(operationContext, event.key, event.value)
            is ArchipelagoEvent.Bounced ->
                applyMovementPayload(
                    operationContext,
                    null,
                    (event.packet as? JsonObject)?.get("data") ?: event.packet,
                )
            is ArchipelagoEvent.Clear ->
                copy(
                    serverSlotData = event.slotData,
                    slotDataCodes = event.slotData.enabledCodes(),
                    slotDataValues = event.slotData.primitiveValues(),
                )
        }
    return nextState
        .applyLuaUiEffects(operationContext, luaUiEffects)
        .applyLocationTrackingPosition(operationContext, event)
}

internal fun ImportedTrackerPackage?.matchItemCodes(
    event: ArchipelagoEvent.ItemReceived
): Set<String> {
    return this?.loadedPackage.matchArchipelagoItemCodes(event.itemId, event.itemName)
}

internal fun TrackerDomainState.resolvedItemName(event: ArchipelagoEvent.ItemReceived): String =
    serverItemNamesById[event.itemId] ?: event.itemName

internal fun TrackerDomainState.resolvedLocationName(
    event: ArchipelagoEvent.LocationChecked
): String = serverLocationNamesById[event.locationId] ?: event.locationName

internal fun TrackerDomainState.resolvedLocationName(
    event: ArchipelagoEvent.LocationScouted
): String = serverLocationNamesById[event.locationId] ?: event.locationName

internal fun TrackerDomainState.locationKeys(event: ArchipelagoEvent.LocationChecked): Set<String> =
    setOf(event.locationId.toString(), event.locationName, resolvedLocationName(event)).filterTo(
        mutableSetOf()
    ) {
        it.isNotBlank()
    }

internal fun TrackerDomainState.locationKeys(event: ArchipelagoEvent.LocationScouted): Set<String> =
    setOf(event.locationId.toString(), event.locationName, resolvedLocationName(event)).filterTo(
        mutableSetOf()
    ) {
        it.isNotBlank()
    }

internal fun TrackerDomainState.applyDataPackage(
    event: ArchipelagoEvent.DataPackage
): TrackerDomainState {
    val locationNames = serverLocationNamesById + event.locationNamesById
    return copy(
            serverItemNamesById = serverItemNamesById + event.itemNamesById,
            serverLocationNamesById = locationNames,
            checkedLocationKeys = checkedLocationKeys.withProgressServerNames(locationNames),
            pendingLocationKeys = pendingLocationKeys.withProgressServerNames(locationNames),
        )
        .withConnectionLog(
            "Data package loaded: ${event.itemNamesById.size} items, ${event.locationNamesById.size} locations"
        )
}

internal fun Set<String>.withProgressServerNames(
    locationNamesById: Map<Long, String>
): Set<String> = this + mapNotNull { key -> key.toLongOrNull()?.let(locationNamesById::get) }

internal fun Map<String, Int>.incrementProgressCodes(codes: Set<String>): Map<String, Int> =
    codes.fold(this) { counts, code -> counts + (code to ((counts[code] ?: 0) + 1)) }
