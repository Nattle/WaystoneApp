package dev.nattle.waystone.feature.universaltracker.domain

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInitialization
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerResult
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerRuntime
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerRuntimeFactory
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlinx.coroutines.CancellationException

/**
 * Stateful UT session owner for a TrackerCombiner. It turns AP protocol events into complete
 * snapshots before crossing into CPython, so Python never observes partially applied event state.
 */
class UniversalTrackerSessionCombiner(
    private val logger: PopLogger,
    private val runtimeFactory: UniversalTrackerRuntimeFactory,
) : AutoCloseable {
    private val accumulator = UniversalTrackerServerStateAccumulator(logger)
    private var runtime: UniversalTrackerRuntime? = null

    val isStarted: Boolean
        get() = runtime != null

    suspend fun start(initialization: UniversalTrackerInitialization): UniversalTrackerResult {
        closeRuntime("replaced by new UT session")
        logger.info(
            "Starting Universal Tracker session: game=${initialization.slot.game}, " +
                "slot=${initialization.slot.slot}, package=${initialization.world.packageId}"
        )
        val candidate =
            runCatching(runtimeFactory::create).getOrElse { error ->
                if (error is CancellationException) throw error
                logger.error("Could not create Universal Tracker runtime", error)
                return UniversalTrackerResult.Failed(
                    UniversalTrackerDiagnostic(
                        UniversalTrackerDiagnosticCode.RUNTIME_FAILED,
                        error.message ?: "Could not create Universal Tracker runtime.",
                    )
                )
            }
        logger.info("Universal Tracker runtime created; initializing APWorld")
        var ownedBySession = false
        try {
            val initialized = candidate.initialize(initialization)
            if (initialized !is UniversalTrackerResult.Ready) {
                logger.warn(
                    "Universal Tracker APWorld initialization did not complete: $initialized"
                )
                return initialized
            }
            logger.info("Universal Tracker session initialized; applying accumulated AP state")
            val initialState = accumulator.snapshot()
            logger.info(
                "Updating Universal Tracker with initial AP state: " +
                    "items=${initialState.receivedItems.size}, checked=${initialState.checkedLocationIds.size}"
            )
            val result = candidate.update(initialState)
            if (result is UniversalTrackerResult.Ready) {
                runtime = candidate
                ownedBySession = true
            } else {
                logger.warn("Universal Tracker initial state replay did not complete: $result")
            }
            return result
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            logger.error("Could not initialize Universal Tracker session", error)
            return UniversalTrackerResult.Failed(
                UniversalTrackerDiagnostic(
                    UniversalTrackerDiagnosticCode.RUNTIME_FAILED,
                    error.message ?: "Could not initialize Universal Tracker session.",
                )
            )
        } finally {
            if (!ownedBySession) closeCandidate(candidate, "startup did not complete")
        }
    }

    /** Returns null when an AP event cannot affect Universal Tracker logic state. */
    suspend fun apply(event: ArchipelagoEvent): UniversalTrackerResult? = apply(listOf(event))

    /** Applies a protocol batch atomically and recomputes Python logic at most once. */
    suspend fun apply(events: List<ArchipelagoEvent>): UniversalTrackerResult? {
        val relevant = events.filter { it.affectsUniversalTrackerState() }
        if (relevant.isEmpty()) return null
        if (relevant.any { it is ArchipelagoEvent.Connected }) {
            closeRuntime("server authenticated a new UT connection")
        }
        val state = accumulator.apply(relevant)
        val activeRuntime = runtime ?: return null
        return activeRuntime.update(state)
    }

    override fun close() {
        closeRuntime("session closed")
        accumulator.clear()
    }

    private fun closeRuntime(reason: String) {
        runtime?.let {
            closeCandidate(it, reason)
        }
        runtime = null
    }

    private fun closeCandidate(candidate: UniversalTrackerRuntime, reason: String) {
        logger.info("Closing Universal Tracker session: $reason")
        runCatching(candidate::close).onFailure { error ->
            logger.error("Could not close Universal Tracker runtime", error)
        }
    }
}

private fun ArchipelagoEvent.affectsUniversalTrackerState(): Boolean =
    this is ArchipelagoEvent.Connected ||
        (this is ArchipelagoEvent.RoomUpdated && this.slotData != null) ||
        this is ArchipelagoEvent.ReceivedItemsSync ||
        this is ArchipelagoEvent.ItemReceived ||
        this is ArchipelagoEvent.LocationChecked ||
        this is ArchipelagoEvent.Retrieved ||
        this is ArchipelagoEvent.SetReply
