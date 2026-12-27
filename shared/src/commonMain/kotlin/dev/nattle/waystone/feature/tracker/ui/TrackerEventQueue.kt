package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Buffers host events until the tracker attaches. Consumed events must never replay on
 * reattachment.
 */
class TrackerEventQueue {
    private val pending = Channel<TrackerViewEvent>(Channel.UNLIMITED)
    val events = pending.receiveAsFlow()

    fun send(event: TrackerViewEvent) {
        pending.trySend(event)
    }

    fun sendAll(events: List<TrackerViewEvent>) = events.forEach(::send)

    fun close() = pending.cancel()
}
