package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.waystone.core.mvi.FlowInteractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface PackageUpdateRepository {
    val isAvailable: Boolean

    fun isHostTrusted(host: String): Boolean

    fun trustHost(host: String)

    suspend fun checkForUpdate(pack: TrackerPack): Result<PackUpdate?>

    suspend fun downloadUpdate(update: PackUpdate): Result<ImportedTrackerPackage>
}

object NoOpPackageUpdateRepository : PackageUpdateRepository {
    override val isAvailable = false

    override fun isHostTrusted(host: String) = false

    override fun trustHost(host: String) = Unit

    override suspend fun checkForUpdate(pack: TrackerPack) = Result.success<PackUpdate?>(null)

    override suspend fun downloadUpdate(update: PackUpdate) =
        Result.failure<ImportedTrackerPackage>(
            UnsupportedOperationException("Tracker updates are unavailable")
        )
}

class PackageUpdateInteractor(private val repository: PackageUpdateRepository) :
    FlowInteractor<PackageUpdateInteractor.Request, PackageUpdateInteractor.Result> {
    sealed interface Request {
        data class Check(val pack: TrackerPack) : Request

        data class TrustAndCheck(val pack: TrackerPack, val host: String) : Request

        data class Download(val update: PackUpdate) : Request
    }

    sealed interface Result {
        data class Checked(val pack: TrackerPack, val update: PackUpdate?) : Result

        data class Downloaded(val importedPackage: ImportedTrackerPackage) : Result

        data class Failed(val request: Request, val message: String) : Result
    }

    val isAvailable: Boolean
        get() = repository.isAvailable

    fun isHostTrusted(host: String): Boolean = repository.isHostTrusted(host)

    override fun interact(upstream: Flow<Request>): Flow<Result> = upstream.map(::execute)

    suspend fun execute(request: Request): Result {
        val operation =
            when (request) {
                is Request.Check ->
                    repository.checkForUpdate(request.pack).map { Result.Checked(request.pack, it) }
                is Request.TrustAndCheck -> {
                    repository.trustHost(request.host)
                    repository.checkForUpdate(request.pack).map { Result.Checked(request.pack, it) }
                }
                is Request.Download ->
                    repository.downloadUpdate(request.update).map(Result::Downloaded)
            }
        return operation.fold(
            onSuccess = { it },
            onFailure = { error ->
                if (error is CancellationException) throw error
                Result.Failed(request, error.message ?: "Tracker update request failed")
            },
        )
    }
}
