package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.feature.tracker.domain.TrackerImportViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerImageCoordinatorTest {
    private val events = mutableListOf<TrackerViewEvent>()
    private val bytes = byteArrayOf(1, 2, 3)
    private val initial =
        TrackerViewState(
            workspaceGeneration = 2,
            importState =
                TrackerImportViewState(
                    importedPackageName = "game.zip",
                    selectedVariantUid = "one",
                ),
        )
    private var state = initial

    private fun CoroutineScope.coordinator(load: suspend (String) -> Result<ByteArray>) =
        TrackerImageCoordinator(
            scope = this,
            loadImage = load,
            failureMessage = { "fallback" },
            isCurrent = { state.imageSource == initial.imageSource },
            onEvent = events::add,
            logger = NoOpPopLogger,
        )

    @Test
    fun fullBatchesRunImmediatelyAndPartialBatchesCoalesce() = runTest {
        val coordinator = coordinator { Result.success(bytes) }
        val paths = List(33) { "image-$it" }
        coordinator.requestItems(paths)
        runCurrent()
        assertEquals(
            paths.take(32),
            assertIs<TrackerViewEvent.ItemImagesLoaded>(events.single()).assets.keys.toList(),
        )

        coordinator.requestItems(listOf("image-32", "image-33"))
        advanceUntilIdle()
        assertEquals(2, events.size)
        assertEquals(
            setOf("image-32", "image-33"),
            assertIs<TrackerViewEvent.ItemImagesLoaded>(events.last()).assets.keys,
        )
    }

    @Test
    fun pendingReadsAreDeduplicatedAndAFailedItemCanBeRetried() = runTest {
        val result = CompletableDeferred<Result<ByteArray>>()
        val reads = mutableListOf<String>()
        val coordinator = coordinator { path ->
            reads += path
            if (path == "slow" && reads.count { it == "slow" } == 1) result.await()
            else Result.success(bytes)
        }
        coordinator.requestItems(listOf("slow", "slow", "ready"))
        advanceUntilIdle()
        coordinator.requestItems(listOf("slow"))
        result.complete(Result.failure(IllegalStateException()))
        advanceUntilIdle()
        assertEquals(listOf("slow", "ready"), reads)
        assertEquals(
            mapOf("ready" to bytes),
            assertIs<TrackerViewEvent.ItemImagesLoaded>(events.single()).assets,
        )

        coordinator.requestItems(listOf("slow"))
        advanceUntilIdle()
        assertEquals(2, reads.count { it == "slow" })
        assertEquals(2, events.size)
        assertEquals(
            mapOf("slow" to bytes),
            assertIs<TrackerViewEvent.ItemImagesLoaded>(events.last()).assets,
        )
    }

    @Test
    fun mapAndOverlayReadsKeepDistinctEventsAndLocalizedFailureFallbacks() = runTest {
        val coordinator = coordinator { path ->
            when (path) {
                "bad-map" -> error("missing")
                "bad-overlay" -> Result.failure(IllegalArgumentException())
                else -> Result.success(bytes)
            }
        }
        coordinator.requestMap("map")
        coordinator.requestOverlay("overlay")
        coordinator.requestMap("bad-map")
        coordinator.requestOverlay("bad-overlay")
        advanceUntilIdle()
        assertEquals(
            listOf(
                TrackerViewEvent.MapImageLoaded("map", bytes),
                TrackerViewEvent.MapOverlayImageLoaded("overlay", bytes),
                TrackerViewEvent.MapImageLoadFailed("bad-map", "missing"),
                TrackerViewEvent.MapOverlayImageLoadFailed("bad-overlay", "fallback"),
            ),
            events,
        )
    }

    @Test
    fun lateReadsCannotPopulateAnotherWorkspacePackageOrVariant() = runTest {
        val replacements =
            listOf(
                initial.copy(workspaceGeneration = 3),
                initial.copy(
                    importState = initial.importState.copy(importedPackageName = "other.zip")
                ),
                initial.copy(importState = initial.importState.copy(selectedVariantUid = "two")),
            )
        for (replacement in replacements) {
            state = initial
            val done = CompletableDeferred<Unit>()
            val coordinator = coordinator { path ->
                done.await()
                if (path == "overlay") error("missing") else Result.success(bytes)
            }
            coordinator.requestMap("map")
            coordinator.requestOverlay("overlay")
            coordinator.requestItems(listOf("item"))
            advanceUntilIdle()
            state = replacement
            done.complete(Unit)
            advanceUntilIdle()
            assertTrue(events.isEmpty())
        }
    }

    @Test
    fun discardedCompositionCannotReportLoaderCancellationAsAnImageFailure() = runTest {
        val pending = CompletableDeferred<ByteArray>()
        val coordinator = backgroundScope.coordinator { runCatching { pending.await() } }
        coordinator.requestMap("map")
        runCurrent()
        backgroundScope.cancel()
        runCurrent()
        assertTrue(events.isEmpty())
    }
}
