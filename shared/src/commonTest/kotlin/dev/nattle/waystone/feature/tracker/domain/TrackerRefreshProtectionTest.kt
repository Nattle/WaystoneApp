package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.LuaRefreshProtectionException
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class TrackerRefreshProtectionTest {
    @Test
    fun initialNotificationsUseWorkBudgetWhileReplaysRemainBounded() {
        val budget = LocationRefreshBudget()
        budget.finishConstruction()
        repeat(5_000) { budget.charge(4_096) }
        budget.beginReplay()
        repeat(4_882) { budget.charge(4_096) }
        assertFailsWith<LuaRefreshProtectionException> { budget.charge(4_096) }

        val totalBudget = LocationRefreshBudget()
        totalBudget.finishConstruction()
        assertFailsWith<LuaRefreshProtectionException> { totalBudget.charge(101_000_001) }
    }

    @Test
    fun exhaustedRefreshPublishesStateAndClosesRuntime() = runTest {
        val delegate = RecordingPackRuntime()
        val runtime =
            object : LuaPackRuntime by delegate {
                override fun callString(functionName: String, argument: String): String {
                    if (functionName == "PackSanityItemStates") {
                        throw IllegalStateException("Lua refresh instruction limit exceeded")
                    }
                    return delegate.callString(functionName, argument)
                }
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val combiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                luaDispatcher = Dispatchers.Unconfined,
            )
        val states =
            combiner
                .interact(flowOf(TrackerAction.PackageImported(imported, fromSetup = true)))
                .toList()
        assertTrue(states.all { it.setupPackageLoadCount == 0 })
        assertEquals(1, delegate.closeCount)
        assertEquals(null, states.last().loadedPackage?.luaSession)
        val failure = assertNotNull(states.last().packProtection)
        assertEquals(imported.loadedPackage.pack.uid, failure.packUid)
        assertEquals("Lua refresh instruction limit exceeded", failure.reason)
    }

    @Test
    fun interleavedCollectionCannotAcceptAFailedAction() = runTest {
        val runtime =
            object : LuaPackRuntime by RecordingPackRuntime() {
                override fun execute(source: String, chunkName: String) {
                    if (source.startsWith("PackSanityDispatchClear(")) error("callback failed")
                }
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val combiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                luaDispatcher = Dispatchers.Unconfined,
            )
        val clear = ArchipelagoEvent.Clear(JsonObject(emptyMap()))
        val failed =
            TrackerAcceptanceReceipt(1, 1, TrackerViewEvent.ArchipelagoEventObserved(clear))
        val successful = TrackerAcceptanceReceipt(2, 2, TrackerViewEvent.ResetTrackerStateClicked)
        val accepted = mutableListOf<TrackerAcceptanceReceipt>()
        fun process(vararg actions: TrackerQueuedAction) =
            combiner.interactWithAcceptance(flowOf(*actions), { true }, { accepted += it })

        val failedAction = TrackerAction.ArchipelagoEventReceived(clear)
        process(
                TrackerQueuedAction(TrackerAction.PackageImported(imported), null),
                TrackerQueuedAction(failedAction, failed),
            )
            .collect { state ->
                // Emission suspends the first collection immediately before its receipt check.
                if (state.lastActionLabel == failedAction.debugLabel()) {
                    process(TrackerQueuedAction(TrackerAction.ResetTrackerState, successful))
                        .toList()
                }
            }

        assertEquals(listOf(successful), accepted)
    }

    @Test
    fun routedBatchStopsAfterProtectionAndAllowsFreshSession() = runTest {
        val delegate = RecordingPackRuntime()
        var clearCalls = 0
        val runtime =
            object : LuaPackRuntime by delegate {
                override fun execute(source: String, chunkName: String) {
                    if (source.startsWith("PackSanityDispatchClear(")) {
                        clearCalls++
                        throw IllegalStateException("Lua instruction limit exceeded")
                    }
                    delegate.execute(source, chunkName)
                }
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val replacementRuntime = RecordingPackRuntime()
        val replacement =
            fakeImportedPackage().copy(luaSession = LuaPackSession(replacementRuntime))
        val event =
            TrackerAction.ArchipelagoEventReceived(ArchipelagoEvent.Clear(JsonObject(emptyMap())))
        val combiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                luaDispatcher = Dispatchers.Unconfined,
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventsReceived(
                            listOf(
                                ArchipelagoEvent.Clear(JsonObject(emptyMap())),
                                ArchipelagoEvent.Clear(JsonObject(emptyMap())),
                            )
                        ),
                        event,
                        TrackerAction.PackageImported(imported),
                        TrackerAction.AcknowledgePackProtection,
                        event,
                        TrackerAction.ResetSavedSessionWorkspace,
                        TrackerAction.PackageImported(replacement),
                    )
                )
                .toList()
        val terminal = states.first { it.packProtection != null }
        assertEquals("Lua instruction limit exceeded", terminal.packProtection?.reason)
        assertEquals(null, terminal.loadedPackage)
        assertEquals(1, clearCalls)
        assertEquals(1, delegate.closeCount)
        assertEquals(null, states.last().packProtection)
        assertEquals(replacement, states.last().loadedPackage)
        assertEquals(1, replacementRuntime.closeCount)
    }

    @Test
    fun warningBlocksQueuedImportsUntilAcknowledgedAndWorkspaceCanBeRestored() = runTest {
        val delegate = RecordingPackRuntime()
        val runtime =
            object : LuaPackRuntime by delegate {
                override fun callString(functionName: String, argument: String): String {
                    if (functionName == "PackSanityItemStates")
                        throw IllegalStateException("Lua refresh instruction limit exceeded")
                    return delegate.callString(functionName, argument)
                }
            }
        val broken = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val queued = fakeImportedPackage().copy(luaSession = LuaPackSession(RecordingPackRuntime()))
        val replacement =
            fakeImportedPackage().copy(luaSession = LuaPackSession(RecordingPackRuntime()))
        val combiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                luaDispatcher = Dispatchers.Unconfined,
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(broken),
                        TrackerAction.PackageImported(queued),
                        TrackerAction.AcknowledgePackProtection,
                        TrackerAction.AcknowledgePackProtection,
                        TrackerAction.ResetSavedSessionWorkspace,
                        TrackerAction.PackageImported(broken),
                        TrackerAction.PackageImported(queued),
                        TrackerAction.PackageImported(replacement),
                    )
                )
                .toList()
        assertEquals(1, states.count { it.packProtection != null })
        assertEquals(
            1,
            states.count {
                it.packProtection == null &&
                    it.loadedPackage == null &&
                    it.workspaceGeneration == 0 &&
                    it.lastActionLabel == "PackageImported"
            },
        )
        assertEquals(1, states.last().workspaceGeneration)
        assertEquals(replacement, states.last().loadedPackage)
        assertEquals(1, delegate.closeCount)
    }

    @Test
    fun snapshotExhaustionEscapesFallbackAndClosesScope() = runTest {
        val delegate = RecordingPackRuntime()
        val events = mutableListOf<String>()
        val runtime =
            object : LuaPackRuntime by delegate {
                override fun beginRefresh(instructionLimit: Long) {
                    events += "begin:$instructionLimit"
                    delegate.beginRefresh(instructionLimit)
                }

                override fun endRefresh() {
                    events += "end"
                    delegate.endRefresh()
                }

                override fun callString(functionName: String, argument: String): String {
                    if (functionName == "PackSanityItemStates") {
                        throw IllegalStateException("Lua refresh instruction limit exceeded")
                    }
                    return delegate.callString(functionName, argument)
                }
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val context =
            TrackerDependencies(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                PackageUpdateInteractor(NoOpPackageUpdateRepository),
                NoOpTrackerRuntimeDiagnostics,
                { imported },
                Dispatchers.Unconfined,
                Dispatchers.Unconfined,
                RuleEvaluator(),
            )
        assertFailsWith<LuaRefreshProtectionException> {
            TrackerDomainState(loadedPackage = imported).refreshLuaAccess(context, true, true)
        }
        assertEquals(listOf("begin:1000000000", "end"), events)
    }
}
