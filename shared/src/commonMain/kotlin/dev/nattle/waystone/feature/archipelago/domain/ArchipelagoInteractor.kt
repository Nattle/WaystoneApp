package dev.nattle.waystone.feature.archipelago.domain

import dev.nattle.waystone.core.mvi.FlowInteractor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class ArchipelagoInteractor(private val repository: ArchipelagoRepository) :
    FlowInteractor<ArchipelagoCommand, Result<Unit>> {
    fun events(): Flow<ArchipelagoEvent> = repository.events()

    suspend fun connect(request: ArchipelagoConnectRequest) {
        repository.connect(request)
    }

    suspend fun disconnect() {
        repository.disconnect()
    }

    override fun interact(upstream: Flow<ArchipelagoCommand>): Flow<Result<Unit>> = flow {
        upstream.collect { command -> emit(repository.send(command)) }
    }

    suspend fun send(command: ArchipelagoCommand): Result<Unit> = repository.send(command)
}
