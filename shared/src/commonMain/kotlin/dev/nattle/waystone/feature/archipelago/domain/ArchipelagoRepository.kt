package dev.nattle.waystone.feature.archipelago.domain

import kotlinx.coroutines.flow.Flow

interface ArchipelagoRepository {
    fun events(): Flow<ArchipelagoEvent>

    suspend fun connect(request: ArchipelagoConnectRequest)

    suspend fun disconnect()

    suspend fun send(command: ArchipelagoCommand): Result<Unit>
}
