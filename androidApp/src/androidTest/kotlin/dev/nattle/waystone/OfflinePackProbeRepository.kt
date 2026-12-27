package dev.nattle.waystone

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Pack probes feed server events directly into the combiner. */
internal object OfflinePackProbeRepository : ArchipelagoRepository {
    override fun events(): Flow<ArchipelagoEvent> = emptyFlow()

    override suspend fun connect(request: ArchipelagoConnectRequest) = Unit

    override suspend fun disconnect() = Unit

    override suspend fun send(command: ArchipelagoCommand): Result<Unit> = Result.success(Unit)
}
