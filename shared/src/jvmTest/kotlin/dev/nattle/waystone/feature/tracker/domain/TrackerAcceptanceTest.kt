package dev.nattle.waystone.feature.tracker.domain

import androidx.lifecycle.viewModelScope
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.LuaRefreshProtectionException
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.JsonObject

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerAcceptanceTest {
    @Test
    fun receiptsFollowFinalProcessingAndInvalidateOldWork() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val block = AtomicBoolean(false)
        val protect = AtomicBoolean(false)
        val fail = AtomicBoolean(false)
        val delegate = RecordingPackRuntime()
        val runtime =
            object : LuaPackRuntime by delegate {
                override fun execute(source: String, chunkName: String) {
                    if (source.startsWith("PackSanityDispatchClear(")) {
                        if (block.compareAndSet(true, false)) {
                            entered.countDown()
                            check(release.await(10, TimeUnit.SECONDS))
                        }
                        if (protect.get()) throw LuaRefreshProtectionException("test protection")
                        if (fail.compareAndSet(true, false))
                            throw IllegalStateException("test callback failure")
                    }
                    delegate.execute(source, chunkName)
                }
            }
        val interactor = ArchipelagoInteractor(FakeArchipelagoRepository())
        val vm =
            TrackerViewModel(
                NoOpPopLogger,
                TrackerActionMapper(),
                TrackerCombiner(NoOpPopLogger, interactor),
                TrackerReducer(),
                interactor,
            )
        val receipts = java.util.concurrent.CopyOnWriteArrayList<TrackerAcceptanceReceipt>()
        val collector = launch {
            vm.platformEvents.filterIsInstance<TrackerPlatformNotification.Accepted>().collect {
                val event = it.receipt.event
                if (
                    event is TrackerViewEvent.ArchipelagoEventsObserved ||
                        (event is TrackerViewEvent.ArchipelagoEventObserved &&
                            event.event is ArchipelagoEvent.Clear)
                ) {
                    receipts.add(it.receipt)
                }
            }
        }
        val clear =
            TrackerViewEvent.ArchipelagoEventObserved(
                ArchipelagoEvent.Clear(JsonObject(emptyMap()))
            )
        val batch =
            TrackerViewEvent.ArchipelagoEventsObserved(
                listOf(ArchipelagoEvent.Clear(JsonObject(emptyMap())))
            )
        suspend fun awaitCondition(condition: () -> Boolean) =
            withContext(Dispatchers.Default) {
                withTimeout(10000) { while (!condition()) delay(10) }
            }
        try {
            vm.onEvent(
                TrackerViewEvent.PackageImportCompleted(
                    fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
                )
            )
            awaitCondition { vm.viewState.value.importState.importedPackageName != null }
            block.set(true)
            vm.onEvent(clear)
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertTrue(receipts.isEmpty(), "premature receipts: $receipts")
            vm.onEvent(clear) // queued in the old session
            vm.onEvent(TrackerViewEvent.ResetTrackerStateClicked)
            release.countDown()
            vm.onEvent(batch)
            awaitCondition { receipts.any { it.event == batch } }
            assertEquals(listOf(batch), receipts.map { it.event })
            vm.onEvent(clear)
            awaitCondition { receipts.size == 2 }
            assertEquals(clear, receipts.last().event)
            assertTrue(receipts[1].token > receipts[0].token)
            assertTrue(vm.isAcceptanceCurrent(receipts.last()))
            fail.set(true)
            vm.onEvent(clear)
            vm.onEvent(batch) // barrier after failed action
            awaitCondition { receipts.size == 3 }
            assertEquals(batch, receipts.last().event)
            fail.set(false)
            protect.set(true)
            vm.onEvent(clear)
            awaitCondition { delegate.closeCount > 0 }
            assertEquals(3, receipts.size)
        } finally {
            release.countDown()
            collector.cancelAndJoin()
            vm.viewModelScope.coroutineContext[Job]?.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }
}
