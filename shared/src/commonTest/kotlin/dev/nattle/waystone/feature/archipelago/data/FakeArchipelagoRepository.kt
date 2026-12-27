package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.JsonObject

class FakeArchipelagoRepository : ArchipelagoRepository {
    private val eventFlow = MutableSharedFlow<ArchipelagoEvent>(extraBufferCapacity = 32)
    val sentCommands = mutableListOf<ArchipelagoCommand>()
    val connectRequests = mutableListOf<ArchipelagoConnectRequest>()

    override fun events(): Flow<ArchipelagoEvent> = eventFlow.asSharedFlow()

    override suspend fun connect(request: ArchipelagoConnectRequest) {
        connectRequests += request
        eventFlow.emit(ArchipelagoEvent.Connecting)
        eventFlow.emit(
            ArchipelagoEvent.Connected(
                playerNumber = 1,
                teamNumber = 0,
                seed = null,
                slotData = JsonObject(emptyMap()),
            )
        )
    }

    override suspend fun disconnect() {
        eventFlow.emit(ArchipelagoEvent.Disconnected)
    }

    override suspend fun send(command: ArchipelagoCommand): Result<Unit> = runCatching {
        sentCommands += command
    }

    suspend fun emit(event: ArchipelagoEvent) {
        eventFlow.emit(event)
    }
}
