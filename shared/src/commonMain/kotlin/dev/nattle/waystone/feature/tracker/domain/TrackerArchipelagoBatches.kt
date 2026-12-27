package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaRefreshProtectionException
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal suspend fun TrackerDomainState.applyArchipelagoBatch(
    operationContext: TrackerDependencies,
    events: List<ArchipelagoEvent>,
    universalTrackerSession: UniversalTrackerSessionCombiner?,
    emitConnectedState: suspend (TrackerDomainState) -> Unit,
): TrackerDomainState {
    val connectedIndex = events.indexOfLast { it is ArchipelagoEvent.Connected }
    if (connectedIndex < 0) {
        return applyArchipelagoEvents(operationContext, events)
            .applyUniversalTrackerEvents(operationContext, universalTrackerSession, events)
    }

    // A server's initial item sync can take seconds to evaluate. Surface its Connected packet
    // first so the UI leaves the modal connecting state while the sync remains one atomic UT
    // update below.
    val startedAt = TimeSource.Monotonic.markNow()
    val beforeAndIncludingConnected = events.take(connectedIndex + 1)
    val afterConnected = events.drop(connectedIndex + 1)
    val connectedState = applyArchipelagoEvents(operationContext, beforeAndIncludingConnected)
    operationContext.logger.info(
        "Connection established; rendering before synchronizing ${afterConnected.size} " +
            "remaining server events"
    )
    emitConnectedState(connectedState)
    return connectedState
        .applyArchipelagoEvents(operationContext, afterConnected)
        .applyUniversalTrackerEvents(operationContext, universalTrackerSession, events)
        .also {
            operationContext.logger.info(
                "Initial server sync completed in " +
                    "${startedAt.elapsedNow().inWholeMilliseconds}ms"
            )
        }
}

internal suspend fun TrackerDomainState.applyArchipelagoEvents(
    operationContext: TrackerDependencies,
    events: List<ArchipelagoEvent>,
): TrackerDomainState {
    if (events.isEmpty()) return this
    operationContext.logger.info("Applying Archipelago event batch: ${events.size} events")
    val batchStartedAt = TimeSource.Monotonic.markNow()
    val session = loadedPackage?.luaSession?.takeIf { events.size > 1 }
    if (session != null) {
        withContext(operationContext.luaDispatcher) { session.beginArchipelagoEventBatch() }
    }
    var nextState = this
    try {
        events.forEach { event ->
            nextState = with(nextState) { applyArchipelagoEvent(operationContext, event) }
        }
    } catch (error: Throwable) {
        if (
            session != null &&
                error !is CancellationException &&
                error !is LuaRefreshProtectionException
        ) {
            withContext(operationContext.luaDispatcher) { session.finishArchipelagoEventBatch() }
        }
        throw error
    }
    if (session != null) {
        val effects =
            withContext(operationContext.luaDispatcher) {
                session.finishArchipelagoEventBatch()
                drainLuaEffects(
                    operationContext,
                    session = session,
                    eventName = "ArchipelagoBatch",
                    canSendCommands =
                        nextState.connectionStatus == TrackerConnectionStatus.Connected,
                )
            }
        nextState = nextState.applyLuaUiEffects(operationContext, effects)
        operationContext.logger.info(
            "Lua Archipelago batch frame completed for ${events.size} events in " +
                "${batchStartedAt.elapsedNow().inWholeMilliseconds}ms"
        )
    }
    return if (events.any { it.isProgressUpdate() }) {
        nextState.withConnectionLog("Processed ${events.size} Archipelago updates")
    } else {
        nextState
    }
}

internal fun ArchipelagoEvent.isProgressUpdate(): Boolean =
    when (this) {
        is ArchipelagoEvent.ItemReceived,
        is ArchipelagoEvent.ReceivedItemsSync,
        is ArchipelagoEvent.LocationChecked,
        is ArchipelagoEvent.LocationScouted -> true
        else -> false
    }

internal fun TrackerAction.refreshesLuaItemState(): Boolean =
    when (this) {
        is TrackerAction.ArchipelagoEventReceived -> event.refreshesLuaItemState()
        is TrackerAction.ArchipelagoEventsReceived -> events.any { it.refreshesLuaItemState() }
        is TrackerAction.ChangeItemState,
        is TrackerAction.ChangeLocationSectionState,
        is TrackerAction.AdvancePackSetting -> true
        else -> false
    }

internal fun ArchipelagoEvent.refreshesLuaItemState(): Boolean =
    // Every event routed to a pack callback can change a Lua item's state. In particular,
    // some packs use Retrieved/SetReply data-storage values for game events rather than an
    // Archipelago item or location check.
    this is ArchipelagoEvent.Connected ||
        this is ArchipelagoEvent.RoomUpdated ||
        this is ArchipelagoEvent.Clear ||
        this is ArchipelagoEvent.ItemReceived ||
        this is ArchipelagoEvent.LocationChecked ||
        this is ArchipelagoEvent.LocationScouted ||
        this is ArchipelagoEvent.Retrieved ||
        this is ArchipelagoEvent.SetReply ||
        this is ArchipelagoEvent.Bounced ||
        (this is ArchipelagoEvent.ReceivedItemsSync && startIndex == 0)
