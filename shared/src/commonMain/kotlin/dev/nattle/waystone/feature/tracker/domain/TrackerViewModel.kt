package dev.nattle.waystone.feature.tracker.domain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

private data class TrackerEventClock(val token: Long = 0, val session: Long = 0)

private data class TrackerQueuedEvent(
    val event: TrackerViewEvent,
    val receipt: TrackerAcceptanceReceipt? = null,
)

class TrackerViewModel(
    private val logger: PopLogger,
    private val actionMapper: TrackerActionMapper,
    combiner: TrackerCombiner,
    private val reducer: TrackerReducer,
    archipelagoInteractor: ArchipelagoInteractor,
) : ViewModel() {
    private val events = Channel<TrackerQueuedEvent>(Channel.UNLIMITED)
    private val platformNotifications = Channel<TrackerPlatformNotification>(Channel.UNLIMITED)
    /** One platform coordinator consumes observations and receipts in order. */
    val platformEvents = platformNotifications.receiveAsFlow()
    private val eventClock = MutableStateFlow(TrackerEventClock())
    private val pendingArchipelagoEvents = mutableListOf<ArchipelagoEvent>()
    private var archipelagoFlushJob: Job? = null
    private var backgroundDisconnectJob: Job? = null
    private var lastLoggedSummary: String? = null

    val viewState: StateFlow<TrackerViewState> =
        combiner
            .interactWithAcceptance(
                events
                    .receiveAsFlow()
                    .onStart { emit(TrackerQueuedEvent(TrackerViewEvent.AppStarted)) }
                    .map(::mapAction),
                isCurrent = ::isAcceptanceCurrent,
                onAccepted = {
                    logger.debug(
                        "Tracker persistence action accepted: token=${it.token}, session=${it.session}"
                    )
                    platformNotifications.send(TrackerPlatformNotification.Accepted(it))
                },
            )
            .runningFold(TrackerReduction(), ::reduceState)
            .map { it.view }
            .onEach(::logState)
            // World initialization and inventory replay can block the iOS main dispatcher.
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, TrackerViewState())

    init {
        viewModelScope.launch {
            archipelagoInteractor.events().collect { event ->
                if (event is ArchipelagoEvent.DebugLog) {
                    logger.info("Archipelago server diagnostic received")
                    return@collect
                }
                if (event.shouldBatch()) {
                    enqueueArchipelagoEvent(event)
                } else {
                    flushArchipelagoEvents()
                    onEvent(TrackerViewEvent.ArchipelagoEventObserved(event))
                }
            }
        }
    }

    private fun mapAction(queued: TrackerQueuedEvent): TrackerQueuedAction {
        val event = queued.event
        val log =
            event !is TrackerViewEvent.ArchipelagoEventObserved ||
                event.event !is ArchipelagoEvent.DebugLog
        if (log) logger.info("Tracker event queued: ${event.debugLabel()}")
        val action = actionMapper.map(event)
        if (log) logger.info("Tracker action mapped: ${action.debugLabel()}")
        return TrackerQueuedAction(action, queued.receipt)
    }

    private fun reduceState(
        previous: TrackerReduction,
        state: TrackerDomainState,
    ): TrackerReduction =
        try {
            reducer.reduceNext(previous, state)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            logger.error("Tracker reduce failed")
            reducer.failedReduction(
                state,
                error.message ?: error::class.simpleName ?: error.toString(),
            )
        }

    private fun logState(state: TrackerViewState) {
        val content = state.contentState
        val summary =
            "connected=${state.connectionState.isConnected}, " +
                "imageLoaded=${content.mapImage?.bytes != null}, " +
                "markers=${content.markers.size}, graphMarkers=${content.markers.count { it.isMapOnly }}"
        if (summary == lastLoggedSummary) return
        lastLoggedSummary = summary
        logger.info("Tracker state reduced: $summary")
    }

    private fun enqueueArchipelagoEvent(event: ArchipelagoEvent) {
        pendingArchipelagoEvents += event
        if (archipelagoFlushJob?.isActive == true) return
        archipelagoFlushJob = viewModelScope.launch {
            delay(ARCHIPELAGO_BATCH_WINDOW_MS)
            flushArchipelagoEvents()
        }
    }

    private fun flushArchipelagoEvents() {
        if (pendingArchipelagoEvents.isEmpty()) return
        archipelagoFlushJob?.cancel()
        val batch = pendingArchipelagoEvents.toList()
        pendingArchipelagoEvents.clear()
        onEvent(TrackerViewEvent.ArchipelagoEventsObserved(batch))
    }

    fun onEvent(event: TrackerViewEvent) {
        when (event) {
            TrackerViewEvent.AppBackgrounded -> scheduleBackgroundDisconnect()
            TrackerViewEvent.AppForegrounded -> backgroundDisconnectJob?.cancel()
            TrackerViewEvent.DisconnectClicked -> backgroundDisconnectJob?.cancel()
            TrackerViewEvent.BackgroundConnectionTimeout -> backgroundDisconnectJob = null
            else -> Unit
        }
        val invalidatesSession = event.invalidatesPersistenceSession()
        if (invalidatesSession) {
            archipelagoFlushJob?.cancel()
            pendingArchipelagoEvents.clear()
        }
        val clock = eventClock.updateAndGet {
            TrackerEventClock(
                it.token + 1,
                it.session + if (invalidatesSession) 1 else 0,
            )
        }
        platformNotifications.trySend(TrackerPlatformNotification.Observed(event))
        val receipt =
            if (event.isPersistenceEvent())
                TrackerAcceptanceReceipt(clock.token, clock.session, event)
            else null
        val result = events.trySend(TrackerQueuedEvent(event, receipt))
        if (result.isFailure) {
            logger.error("Tracker event dropped: ${event.debugLabel()}")
        }
    }

    /** Consumers must check this immediately before applying a buffered receipt. */
    fun isAcceptanceCurrent(receipt: TrackerAcceptanceReceipt): Boolean =
        receipt.session == eventClock.value.session

    private fun scheduleBackgroundDisconnect() {
        backgroundDisconnectJob?.cancel()
        if (!viewState.value.connectionState.isConnected) return
        backgroundDisconnectJob = viewModelScope.launch {
            delay(BACKGROUND_CONNECTION_TIMEOUT_MS)
            onEvent(TrackerViewEvent.BackgroundConnectionTimeout)
        }
    }

    private fun ArchipelagoEvent.shouldBatch(): Boolean =
        when (this) {
            is ArchipelagoEvent.Message,
            // Keep the sync marker and its items together to avoid evaluating an empty inventory.
            is ArchipelagoEvent.ReceivedItemsSync,
            is ArchipelagoEvent.ItemReceived,
            is ArchipelagoEvent.LocationChecked,
            is ArchipelagoEvent.LocationScouted,
            is ArchipelagoEvent.Clear,
            is ArchipelagoEvent.Retrieved,
            is ArchipelagoEvent.SetReply,
            is ArchipelagoEvent.Bounced -> true
            else -> false
        }

    private companion object {
        const val BACKGROUND_CONNECTION_TIMEOUT_MS = 5 * 60 * 1_000L
        const val ARCHIPELAGO_BATCH_WINDOW_MS = 100L
    }
}
