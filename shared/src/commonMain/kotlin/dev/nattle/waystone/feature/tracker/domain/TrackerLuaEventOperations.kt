package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaArchipelagoCommand
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.rethrowRefreshProtection
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal fun TrackerDomainState.applyLuaUiEffects(
    operationContext: TrackerDependencies,
    luaUiEffects: LuaUiEffects?,
): TrackerDomainState {
    val stateWithLuaMarkers =
        applyLuaMapMarkerUpdates(operationContext, luaUiEffects?.mapMarkerUpdates.orEmpty())
    val activatedMap =
        luaUiEffects?.activatedTab?.let { tab ->
            stateWithLuaMarkers.resolveMapName(tab, allowNumericMapIndex = false)
        }
    if (luaUiEffects?.activatedTab != null) {
        operationContext.logger.info(
            "Lua tab activation: requested=${luaUiEffects.activatedTab}, " +
                "resolved=${activatedMap ?: "-"}, " +
                "current=${stateWithLuaMarkers.selectedMapName ?: "-"}"
        )
    }
    return activatedMap?.let { mapName ->
        stateWithLuaMarkers.copy(selectedMapName = mapName, mapBackStack = emptyList())
    } ?: stateWithLuaMarkers
}

internal suspend fun TrackerDomainState.applyLocationTrackingPosition(
    operationContext: TrackerDependencies,
    event: ArchipelagoEvent,
): TrackerDomainState {
    val (key, value) =
        when (event) {
            is ArchipelagoEvent.Retrieved -> event.key to event.value
            is ArchipelagoEvent.SetReply -> event.key to event.value
            else -> return this
        }
    val session = loadedPackage?.luaSession ?: return this
    val trackingKey =
        withContext(operationContext.luaDispatcher) {
            session.locationTrackingKey(teamNumber, playerNumber)
        }
    if (key != trackingKey) return this
    val position =
        withContext(operationContext.luaDispatcher) { session.resolveLocationTracking(value) }
    val markers = luaMapMarkers.toMutableMap()
    locationTrackingMarkerKey?.let(markers::remove)
    if (position == null) {
        operationContext.logger.info("Live position unavailable for PopTracker pack")
        return copy(luaMapMarkers = markers, locationTrackingMarkerKey = null)
    }
    val mapName = resolveMapName(position.mapName, allowNumericMapIndex = false)
    if (mapName == null) {
        operationContext.logger.info("Live position ignored: pack returned an unknown map")
        return copy(luaMapMarkers = markers, locationTrackingMarkerKey = null)
    }
    val marker =
        LuaMapMarker(
            mapName = mapName,
            markerId = WAYSTONE_LIVE_POSITION_MARKER_ID,
            xPx = position.xPx,
            yPx = position.yPx,
            sizePx = WAYSTONE_LIVE_POSITION_MARKER_SIZE_PX,
        )
    operationContext.logger.info("Live position resolved for map $mapName")
    return copy(
        luaMapMarkers = markers + (marker.key to marker),
        locationTrackingMarkerKey = marker.key,
    )
}

internal suspend fun TrackerDomainState.dispatchLuaEvent(
    operationContext: TrackerDependencies,
    event: ArchipelagoEvent,
): LuaUiEffects? {
    val session = loadedPackage?.luaSession ?: return null
    val packName = loadedPackage.loadedPackage.pack.gameName
    val eventName = event::class.simpleName ?: "Unknown"
    return withContext(operationContext.luaDispatcher) {
        val startedAt = TimeSource.Monotonic.markNow()
        var outcome = LuaCallbackOutcome.Success
        runCatching { operationContext.runtimeDiagnostics.luaCallbackStarted(packName, eventName) }
            .onFailure { error ->
                operationContext.logger.warn("Lua callback diagnostics failed to start", error)
            }
        try {
            when (event) {
                is ArchipelagoEvent.Connected -> {
                    session.updateArchipelagoIdentity(
                        event.playerNumber,
                        event.teamNumber,
                        event.seed,
                        event.playerNamesById,
                        event.playerGamesById,
                        event.missingLocationIds,
                        event.checkedLocationIds,
                    )
                    session.beginArchipelagoItemTracking()
                    session.dispatchClear(event.slotData)
                }
                is ArchipelagoEvent.RoomUpdated ->
                    session
                        .updateArchipelagoPlayers(
                            event.playerNumber,
                            event.teamNumber,
                            event.seed,
                            event.playerNamesById,
                            event.playerGamesById,
                        )
                        .also {
                            if (event.slotData != null) {
                                val slotData = serverSlotData.mergeSlotData(event.slotData)
                                if (session.usesArchipelagoItemHandlers) {
                                    session.clearAndReplayArchipelagoProgress(
                                        slotData,
                                        checkedLocationsForLuaReplay(),
                                        replayItems = true,
                                    )
                                } else {
                                    session.dispatchClear(slotData)
                                }
                            }
                        }
                is ArchipelagoEvent.ReceivedItemsSync ->
                    if (
                        event.startIndex == 0 &&
                            receivedItemIndexes.isNotEmpty() &&
                            session.usesArchipelagoItemHandlers
                    ) {
                        session.clearAndReplayArchipelagoProgress(
                            serverSlotData,
                            checkedLocationsForLuaReplay(),
                            replayItems = false,
                        )
                    }
                is ArchipelagoEvent.Clear -> session.dispatchClear(event.slotData)
                is ArchipelagoEvent.ItemReceived ->
                    session.dispatchItem(
                        event.index,
                        event.itemId,
                        resolvedItemName(event),
                        event.player,
                    )
                is ArchipelagoEvent.LocationChecked ->
                    session.dispatchLocation(event.locationId, resolvedLocationName(event))
                is ArchipelagoEvent.LocationScouted ->
                    session.dispatchScout(
                        event.locationId,
                        resolvedLocationName(event),
                        event.itemId,
                        event.itemName,
                        event.player,
                    )
                is ArchipelagoEvent.Retrieved -> session.dispatchRetrieved(event.key, event.value)
                is ArchipelagoEvent.SetReply ->
                    session.dispatchSetReply(event.key, event.value, event.oldValue)
                is ArchipelagoEvent.Bounced -> session.dispatchBounced(event.packet)
                is ArchipelagoEvent.DataPackage ->
                    session.updateArchipelagoNames(
                        event.itemNamesByGame,
                        event.locationNamesByGame,
                    )
                ArchipelagoEvent.Disconnected -> session.clearArchipelagoIdentity()
                else -> Unit
            }
            drainLuaEffects(
                operationContext,
                session = session,
                eventName = eventName,
                canSendCommands =
                    event is ArchipelagoEvent.Connected ||
                        connectionStatus == TrackerConnectionStatus.Connected,
            )
        } catch (error: CancellationException) {
            outcome = LuaCallbackOutcome.Cancelled
            throw error
        } catch (error: Throwable) {
            outcome = LuaCallbackOutcome.Failed
            error.rethrowRefreshProtection()
            operationContext.onRuntimeFailure()
            operationContext.logger.error(
                "Lua Archipelago callback failed: ${event::class.simpleName}",
                error,
            )
            null
        } finally {
            runCatching {
                operationContext.runtimeDiagnostics.luaCallbackFinished(
                    packName = packName,
                    eventName = eventName,
                    durationMillis = startedAt.elapsedNow().inWholeMilliseconds,
                    outcome = outcome,
                )
            }
                .onFailure { error ->
                    operationContext.logger.warn("Lua callback diagnostics failed to finish", error)
                }
        }
    }
}

private fun TrackerDomainState.checkedLocationsForLuaReplay(): Map<Long, String> =
    serverCheckedLocationIds.orEmpty().associateWith {
        serverLocationNamesById[it] ?: it.toString()
    }

internal suspend fun drainLuaEffects(
    operationContext: TrackerDependencies,
    session: LuaPackSession,
    eventName: String,
    canSendCommands: Boolean,
): LuaUiEffects {
    session.drainCallbackErrors().forEach { message ->
        operationContext.onRuntimeFailure()
        operationContext.logger.warn(
            "Lua Archipelago callback reported an error for $eventName: $message"
        )
    }
    if (canSendCommands) {
        val commands = session.drainArchipelagoCommands()
        // Hints can spend server currency. Send each once, in order, without reconnect replay.
        commands.filterIsInstance<LuaArchipelagoCommand.Hint>().forEach { hint ->
            operationContext.logger.info("Lua requested an Archipelago hint")
            operationContext.archipelagoInteractor
                .send(ArchipelagoCommand.Say(hint.text))
                .onFailure {
                    if (it is CancellationException) throw it
                    operationContext.logger.warn("Archipelago hint send failed", it)
                }
        }
        val getKeys =
            commands.filterIsInstance<LuaArchipelagoCommand.Get>().mapTo(mutableSetOf()) {
                it.key
            }
        val notifyKeys =
            commands.filterIsInstance<LuaArchipelagoCommand.Notify>().mapTo(mutableSetOf()) {
                it.key
            }
        val locationChecks =
            commands.filterIsInstance<LuaArchipelagoCommand.LocationChecks>().flatMapTo(
                mutableSetOf()
            ) {
                it.locationIds
            }
        val locationScouts =
            commands.filterIsInstance<LuaArchipelagoCommand.LocationScouts>().groupBy {
                it.createAsHint
            }
        val statuses = commands.filterIsInstance<LuaArchipelagoCommand.StatusUpdate>()
        if (notifyKeys.isNotEmpty()) {
            operationContext.archipelagoInteractor
                .send(ArchipelagoCommand.SetNotify(notifyKeys))
                .getOrThrow()
        }
        if (getKeys.isNotEmpty()) {
            operationContext.archipelagoInteractor
                .send(ArchipelagoCommand.Get(getKeys))
                .getOrThrow()
        }
        if (locationChecks.isNotEmpty()) {
            operationContext.logger.info(
                "Lua requested ${locationChecks.size} Archipelago location checks"
            )
            operationContext.archipelagoInteractor
                .send(ArchipelagoCommand.LocationChecks(locationChecks))
                .getOrThrow()
        }
        locationScouts.forEach { (createAsHint, requests) ->
            val locationIds = requests.flatMapTo(mutableSetOf()) { it.locationIds }
            if (locationIds.isNotEmpty()) {
                operationContext.logger.info(
                    "Lua requested ${locationIds.size} Archipelago location scouts " +
                        "(createAsHint=$createAsHint)"
                )
                operationContext.archipelagoInteractor
                    .send(ArchipelagoCommand.LocationScouts(locationIds, createAsHint))
                    .getOrThrow()
            }
        }
        statuses.lastOrNull()?.let { command ->
            operationContext.logger.info(
                "Lua requested Archipelago status update: ${command.status}"
            )
            operationContext.archipelagoInteractor
                .send(ArchipelagoCommand.StatusUpdate(command.status))
                .getOrThrow()
        }
    }
    val uiHints = session.drainUiHints()
    return LuaUiEffects(
        activatedTab = uiHints.lastOrNull { (hint, _) -> hint == "ActivateTab" }?.second,
        mapMarkerUpdates =
            uiHints.mapNotNull { (hint, value) -> parseLuaMapMarkerHint(hint, value) },
    )
}

internal fun TrackerDomainState.applyLuaMapMarkerUpdates(
    operationContext: TrackerDependencies,
    updates: List<LuaMapMarkerUpdate>,
): TrackerDomainState {
    if (updates.isEmpty()) return this
    val markers = luaMapMarkers.toMutableMap()
    updates.forEach { update ->
        when (update) {
            is LuaMapMarkerUpdate.Set -> markers[update.marker.key] = update.marker
            is LuaMapMarkerUpdate.Remove -> markers.remove(update.key)
        }
    }
    if (markers == luaMapMarkers) return this
    operationContext.logger.info(
        "Applied ${updates.size} Lua map marker update(s); active=${markers.size}"
    )
    return copy(luaMapMarkers = markers)
}

internal data class LuaUiEffects(
    val activatedTab: String?,
    val mapMarkerUpdates: List<LuaMapMarkerUpdate>,
)

private const val WAYSTONE_LIVE_POSITION_MARKER_ID = "__waystone_live_position"

private const val WAYSTONE_LIVE_POSITION_MARKER_SIZE_PX = 28
