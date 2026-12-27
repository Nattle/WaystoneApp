package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.waystone.feature.tracker.domain.RecordingPackRuntime
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.fakeImportedPackage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class TrackerPackageCoordinatorTest {
    private val events = mutableListOf<TrackerViewEvent>()
    private val coordinator = TrackerPackageCoordinator(events::add, logger = NoOpPopLogger)

    @Test
    fun onlyTheLatestPickerOrDownloadCanCompleteSetup() {
        val callbacks = mutableListOf<PackageLoadCallback>()
        val imported = fakeImportedPackage()
        coordinator.request(null, "import failed", callbacks::add)
        coordinator.request("Selected", "download failed", callbacks::add)
        callbacks.first()(Result.failure(IllegalStateException()))
        callbacks.last()(Result.success(imported))
        callbacks.last()(Result.failure(IllegalStateException()))

        assertEquals(
            listOf(
                TrackerViewEvent.PackageImportStarted(),
                TrackerViewEvent.PackageImportStarted("Selected"),
                TrackerViewEvent.PackageImportCompleted(imported, fromSetup = true),
            ),
            events,
        )
    }

    @Test
    fun cancelledPickerCannotChangeTheNextWorkspace() {
        val callbacks = mutableListOf<PackageLoadCallback>()
        coordinator.request(null, "failed", callbacks::add)
        coordinator.invalidate()
        val runtime = RecordingPackRuntime()
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        repeat(2) { callbacks.single()(Result.success(imported)) }
        assertEquals(1, runtime.closeCount)
        assertEquals(TrackerViewEvent.PackageImportStarted(), events.single())
    }

    @Test
    fun cancelledVariantClosesAResultReturnedAfterCancellation() = runTest {
        val runtime = RecordingPackRuntime()
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val job =
            launch(start = CoroutineStart.UNDISPATCHED) {
                coordinator.loadVariant("alternate", "failed") {
                    coordinator.invalidate()
                    Result.success(imported)
                }
            }
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(events.isEmpty())
        assertEquals(1, runtime.closeCount)
    }

    @Test
    fun variantChangePublishesTheReplacementWithoutAdvancingSetup() = runTest {
        val replacement = fakeImportedPackage().copy(selectedVariantUid = "horizontal")
        coordinator.loadVariant("horizontal", "failed") { uid ->
            assertEquals(replacement.selectedVariantUid, uid)
            Result.success(replacement)
        }
        assertEquals(TrackerViewEvent.PackageImportCompleted(replacement), events.single())
    }

    @Test
    fun variantCancellationSuppressesEvenALoaderThatCatchesCancellation() = runTest {
        val job =
            launch(start = CoroutineStart.UNDISPATCHED) {
                coordinator.loadVariant("horizontal", "failed") {
                    runCatching { awaitCancellation() }
                }
            }
        coordinator.invalidate()
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(events.isEmpty())
    }

    @Test
    fun loaderFailuresUseTheLocalizedFallbackWhenNoDiagnosticIsAvailable() = runTest {
        coordinator.loadVariant("horizontal", "failed") { throw IllegalStateException() }
        assertEquals(TrackerViewEvent.PackageImportFailed("failed"), events.single())
    }

    @Test
    fun hostEventsWaitForAttachmentAndNeverReplayConsumedFields() = runTest {
        val queue = TrackerEventQueue()
        val fields =
            listOf(
                TrackerViewEvent.SavedSessionWorkspaceReset,
                TrackerViewEvent.SlotChanged("slot"),
                TrackerViewEvent.PasswordChanged("sample"),
            )
        queue.sendAll(fields)
        queue.send(TrackerViewEvent.ConnectClicked)
        assertEquals(fields, queue.events.take(fields.size).toList())
        assertEquals(TrackerViewEvent.ConnectClicked, queue.events.first())
        queue.close()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun immediateCompletionAndReplacementLeaveOnlyTheLatestJobCancellable() =
        runTest(UnconfinedTestDispatcher()) {
            val loads = PackageLoadJob(this)
            val steps = mutableListOf<String>()
            loads.start { steps += "inline" }
            loads.start {
                try {
                    awaitCancellation()
                } finally {
                    steps += "replaced"
                }
            }
            loads.start {
                try {
                    awaitCancellation()
                } finally {
                    steps += "cancelled"
                }
            }
            loads.cancel()
            assertEquals(listOf("inline", "replaced", "cancelled"), steps)
        }
}
