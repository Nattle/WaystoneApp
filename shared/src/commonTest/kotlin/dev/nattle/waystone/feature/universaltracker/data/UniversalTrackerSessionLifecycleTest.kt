package dev.nattle.waystone.feature.universaltracker.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.universaltracker.domain.*
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import kotlin.test.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class UniversalTrackerSessionLifecycleTest {
    private val ready =
        UniversalTrackerResult.Ready(
            UniversalTrackerState("Example", 1, "Player", emptyList(), emptyList(), emptyList())
        )
    private val failure =
        UniversalTrackerResult.Failed(
            UniversalTrackerDiagnostic(UniversalTrackerDiagnosticCode.RUNTIME_FAILED, "failure")
        )

    private fun initialization() =
        UniversalTrackerInitialization(
            world = UniversalTrackerWorldPackage("example", "/example.apworld", "example"),
            slot = UniversalTrackerSlot("Example", 1, "Player", 0, "{}"),
        )

    private inner class Runtime : UniversalTrackerRuntime {
        var initializeResult: UniversalTrackerResult = ready
        var updateResult: UniversalTrackerResult = ready
        var initializeError: Throwable? = null
        var closeError: Throwable? = null
        var closed = 0
        val snapshots = mutableListOf<UniversalTrackerServerState>()

        override suspend fun initialize(
            request: UniversalTrackerInitialization
        ): UniversalTrackerResult {
            initializeError?.let { throw it }
            return initializeResult
        }

        override suspend fun update(state: UniversalTrackerServerState): UniversalTrackerResult {
            snapshots += state
            return updateResult
        }

        override fun close() {
            closed++
            closeError?.let { throw it }
        }
    }

    @Test
    fun `replacement closes old runtime and replays the current connected snapshot`() = runTest {
        val first = Runtime()
        val second = Runtime()
        var created = 0
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory {
                    if (created++ == 0) first else second.also { assertEquals(1, first.closed) }
                },
            )
        session.start(initialization())
        session.apply(ArchipelagoEvent.ItemReceived(0, 10, "Old", 1, 20, 1))
        session.apply(
            ArchipelagoEvent.Connected(
                1,
                0,
                "new",
                slotData = Json.parseToJsonElement("{\"seed\":2}"),
            )
        )
        session.apply(ArchipelagoEvent.ItemReceived(0, 30, "New", 1, 40, 1))
        session.start(initialization())
        assertEquals(listOf(30L), second.snapshots.single().receivedItems.map { it.itemId })
        assertEquals("{\"seed\":2}", second.snapshots.single().slotDataJson)
        session.close()
        session.close()
        assertEquals(1, second.closed)
        assertFalse(session.isStarted)
    }

    @Test
    fun `failed initial state replay closes candidate and permits a fresh retry`() = runTest {
        val failed = Runtime().apply { updateResult = failure }
        val retry = Runtime()
        var created = 0
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory {
                    if (created++ == 0) failed else retry
                },
            )
        session.apply(ArchipelagoEvent.ItemReceived(0, 10, "Key", 1, 20, 1))
        assertEquals(failure, session.start(initialization()))
        assertEquals(1, failed.closed)
        assertFalse(session.isStarted)
        assertEquals(ready, session.start(initialization()))
        assertEquals(10L, retry.snapshots.single().receivedItems.single().itemId)
        session.close()
    }

    @Test
    fun `initialization exceptions close candidates and become diagnostics`() = runTest {
        val candidate =
            Runtime().apply { initializeError = IllegalStateException("broken initialization") }
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory { candidate },
            )
        val result = assertIs<UniversalTrackerResult.Failed>(session.start(initialization()))
        assertEquals("broken initialization", result.diagnostic.message)
        assertEquals(1, candidate.closed)
        assertFalse(session.isStarted)
    }

    @Test
    fun `cleanup exceptions preserve the original initialization diagnostic`() = runTest {
        val candidate =
            Runtime().apply {
                initializeResult = failure
                closeError = IllegalStateException("close failed")
            }
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory { candidate },
            )
        assertEquals(failure, session.start(initialization()))
        assertEquals(1, candidate.closed)
        assertFalse(session.isStarted)
    }

    @Test
    fun `cancellation during initialization closes candidate and propagates`() = runTest {
        val cancelled = CancellationException("cancelled")
        val candidate = Runtime().apply { initializeError = cancelled }
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory { candidate },
            )
        assertSame(
            cancelled,
            assertFailsWith<CancellationException> { session.start(initialization()) },
        )
        assertEquals(1, candidate.closed)
        assertFalse(session.isStarted)
    }

    @Test
    fun `factory cancellation propagates instead of becoming a failure`() = runTest {
        val cancelled = CancellationException("cancelled")
        val session =
            UniversalTrackerSessionCombiner(
                NoOpPopLogger,
                UniversalTrackerRuntimeFactory { throw cancelled },
            )
        assertSame(
            cancelled,
            assertFailsWith<CancellationException> { session.start(initialization()) },
        )
    }
}
