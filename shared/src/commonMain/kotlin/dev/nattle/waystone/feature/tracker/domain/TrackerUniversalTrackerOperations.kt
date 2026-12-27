package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInitialization
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerResult
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerSlot
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement

internal suspend fun TrackerDomainState.applyUniversalTrackerEvents(
    operationContext: TrackerDependencies,
    session: UniversalTrackerSessionCombiner?,
    events: List<ArchipelagoEvent>,
): TrackerDomainState {
    session ?: return this
    val connected = events.filterIsInstance<ArchipelagoEvent.Connected>().lastOrNull()
    val world = loadedPackage?.universalTrackerWorld
    val result = withContext(operationContext.universalTrackerDispatcher) { session.apply(events) }
    val current = if (connected != null && world != null) clearUniversalTrackerProgress() else this
    var next = current.withUniversalTrackerResult(operationContext, result)
    if (connected != null && world != null && !session.isStarted) {
        val game = connected.playerGamesById[connected.playerNumber] ?: world.manifest?.game
        if (game.isNullOrBlank()) {
            return next.copy(
                universalTrackerDiagnostic =
                    UniversalTrackerDiagnostic(
                        UniversalTrackerDiagnosticCode.GAME_MISMATCH,
                        "The connected slot did not report a game for this APWorld.",
                    )
            )
        }
        val initialization =
            UniversalTrackerInitialization(
                world = world,
                slot =
                    UniversalTrackerSlot(
                        game = game,
                        slot = connected.playerNumber,
                        slotName = slot,
                        team = connected.teamNumber,
                        slotDataJson =
                            PopJson.encodeToString(
                                JsonElement.serializer(),
                                serverSlotData,
                            ),
                    ),
            )
        next =
            next.withUniversalTrackerResult(
                operationContext,
                withContext(operationContext.universalTrackerDispatcher) {
                    session.start(initialization)
                },
            )
    }
    return next
}

internal suspend fun TrackerDomainState.withUniversalTrackerResult(
    operationContext: TrackerDependencies,
    result: UniversalTrackerResult?,
): TrackerDomainState {
    val next =
        when (result) {
            null -> this
            is UniversalTrackerResult.Ready -> {
                val activeMapId = result.state.map?.activeMapId
                val previousActiveMapId = universalTrackerState?.map?.activeMapId
                copy(
                    universalTrackerState = result.state,
                    universalTrackerDiagnostic = null,
                    // A successful UT update should clear a previous UT diagnostic, but it
                    // must not dismiss an unrelated error banner that arrived meanwhile.
                    visibleError =
                        visibleError?.takeUnless {
                            it == universalTrackerDiagnostic?.message
                        },
                    selectedMapName =
                        activeMapId?.takeIf { it != previousActiveMapId }
                            ?: selectedMapName?.takeIf { selected ->
                                result.state.map?.maps?.any { it.id == selected } == true
                            }
                            ?: activeMapId
                            ?: result.state.map?.maps?.firstOrNull()?.id,
                )
            }
            is UniversalTrackerResult.Incompatible ->
                copy(
                    universalTrackerState = null,
                    universalTrackerDiagnostic = result.diagnostic,
                    visibleError = result.diagnostic.message,
                )
            is UniversalTrackerResult.Failed ->
                copy(
                    universalTrackerState = null,
                    universalTrackerDiagnostic = result.diagnostic,
                    visibleError = result.diagnostic.message,
                )
        }
    if (result !is UniversalTrackerResult.Ready) return next
    val newKeys = result.requiredStoredDataKeys - next.universalTrackerStoredDataKeys
    if (newKeys.isEmpty() || next.connectionStatus != TrackerConnectionStatus.Connected) return next
    val notify = operationContext.archipelagoInteractor.send(ArchipelagoCommand.SetNotify(newKeys))
    val get = operationContext.archipelagoInteractor.send(ArchipelagoCommand.Get(newKeys))
    notify.onFailure {
        operationContext.logger.error("Universal Tracker data-storage notify failed", it)
    }
    get.onFailure {
        operationContext.logger.error("Universal Tracker data-storage read failed", it)
    }
    return next
        .copy(universalTrackerStoredDataKeys = next.universalTrackerStoredDataKeys + newKeys)
        .withConnectionLog("Subscribed to Universal Tracker storage: ${newKeys.size} keys")
}
