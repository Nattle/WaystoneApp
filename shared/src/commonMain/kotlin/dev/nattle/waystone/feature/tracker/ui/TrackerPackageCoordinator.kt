package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.closeLuaSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job

/** File pickers can finish after cancellation or after another workspace has opened. */
internal class TrackerPackageCoordinator(
    private val dispatch: (TrackerViewEvent) -> Unit,
    private val logger: PopLogger = createPlatformLogger(),
) {
    private var pending: Any? = null
    private var variantJob: Job? = null

    fun request(
        name: String?,
        failureMessage: String,
        start: (PackageLoadCallback) -> Unit,
    ) {
        invalidate()
        val request = Any()
        pending = request
        dispatch(TrackerViewEvent.PackageImportStarted(name))
        var completed = false
        start { result ->
            if (completed) return@start
            completed = true
            if (pending === request) {
                pending = null
                dispatch(result.toEvent(failureMessage, fromSetup = true))
            } else {
                closeLuaSession(logger, result.getOrNull()?.luaSession, "obsolete import")
            }
        }
    }

    suspend fun loadVariant(
        uid: String,
        failureMessage: String,
        load: suspend (String) -> Result<ImportedTrackerPackage>,
    ) {
        val context = currentCoroutineContext()
        variantJob = context.job
        try {
            val result =
                try {
                    load(uid)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Result.failure(error)
                }
            if (!context.isActive) {
                closeLuaSession(logger, result.getOrNull()?.luaSession, "cancelled variant")
                context.ensureActive()
            }
            dispatch(result.toEvent(failureMessage, fromSetup = false))
        } finally {
            if (variantJob === context.job) variantJob = null
        }
    }

    fun invalidate() {
        pending = null
        variantJob?.cancel()
        variantJob = null
    }

    private fun Result<ImportedTrackerPackage>.toEvent(fallback: String, fromSetup: Boolean) =
        fold(
            onSuccess = { TrackerViewEvent.PackageImportCompleted(it, fromSetup) },
            onFailure = { TrackerViewEvent.PackageImportFailed(it.message ?: fallback) },
        )
}
