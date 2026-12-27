package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal data class TrackerImageSource(
    val workspaceGeneration: Int,
    val packageName: String?,
    val variantUid: String?,
)

internal val TrackerViewState.imageSource: TrackerImageSource
    get() =
        TrackerImageSource(
            workspaceGeneration,
            importState.importedPackageName,
            importState.selectedVariantUid,
        )

/** Requests and queue mutations run on the composition's dispatcher for one image source. */
internal class TrackerImageCoordinator(
    private val scope: CoroutineScope,
    private val loadImage: suspend (String) -> Result<ByteArray>,
    private val failureMessage: () -> String,
    private val isCurrent: () -> Boolean,
    private val onEvent: (TrackerViewEvent) -> Unit,
    private val logger: PopLogger = createPlatformLogger(),
) {
    private val pendingItems = linkedSetOf<String>()
    private var itemJob: Job? = null

    fun requestMap(path: String) {
        requestImage(path, TrackerViewEvent::MapImageLoaded, TrackerViewEvent::MapImageLoadFailed)
    }

    fun requestOverlay(path: String) {
        requestImage(
            path,
            TrackerViewEvent::MapOverlayImageLoaded,
            TrackerViewEvent::MapOverlayImageLoadFailed,
        )
    }

    private fun requestImage(
        path: String,
        loaded: (String, ByteArray) -> TrackerViewEvent,
        failed: (String, String) -> TrackerViewEvent,
    ) {
        scope.launch {
            val result = readImage(path)
            if (isCurrent()) {
                onEvent(
                    result.fold(
                        onSuccess = { loaded(path, it) },
                        onFailure = { failed(path, it.message ?: failureMessage()) },
                    )
                )
            }
        }
    }

    fun requestItems(paths: List<String>) {
        pendingItems.addAll(paths)
        if (pendingItems.isEmpty() || itemJob?.isActive == true) return
        itemJob = scope.launch {
            while (pendingItems.isNotEmpty() && isCurrent()) {
                // Coalesce small bursts without delaying full batches during fast scrolling.
                if (pendingItems.size < ITEM_BATCH_SIZE) delay(COALESCE_DELAY_MS)
                val batch = pendingItems.take(ITEM_BATCH_SIZE)
                val assets = readItems(batch)
                batch.forEach(pendingItems::remove)
                if (assets.size < batch.size) {
                    logger.debug("Item image reads failed: count=${batch.size - assets.size}")
                }
                if (assets.isNotEmpty() && isCurrent()) {
                    onEvent(TrackerViewEvent.ItemImagesLoaded(assets))
                }
            }
        }
    }

    private suspend fun readItems(paths: List<String>): Map<String, ByteArray> = coroutineScope {
        paths
            .map { path -> async { readImage(path).getOrNull()?.let { path to it } } }
            .awaitAll()
            .filterNotNull()
            .toMap()
    }

    private suspend fun readImage(path: String): Result<ByteArray> {
        val result: Result<ByteArray> =
            try {
                loadImage(path)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            }
        currentCoroutineContext().ensureActive()
        result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return result
    }

    private companion object {
        const val ITEM_BATCH_SIZE = 32
        const val COALESCE_DELAY_MS = 32L
    }
}
