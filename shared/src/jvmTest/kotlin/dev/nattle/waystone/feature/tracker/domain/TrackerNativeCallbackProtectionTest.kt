package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.packruntime.data.NativeBridgeLuaPackRuntime
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import dev.nattle.waystone.feature.packruntime.data.locationAliasPriorityArchive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class TrackerNativeCallbackProtectionTest {
    @Test
    fun realNativeCallbackExhaustionStopsBatchAndPreservesAcceptedProgress() = runTest {
        assertNativeProtection("Archipelago:AddClearHandler")
    }

    @Test
    fun realNativeBatchFrameExhaustionAlsoStopsTheSession() = runTest {
        assertNativeProtection("ScriptHost:AddOnFrameHandler")
    }

    private suspend fun assertNativeProtection(registerHandler: String) {
        val runtimes = mutableListOf<LuaPackRuntime>()
        try {
            val loaded =
                LuaTrackerPackageLoader(
                        createWaystonePackParser(),
                        LuaPackRuntimeLoader {
                            NativeBridgeLuaPackRuntime(2_000_000).also { runtimes += it }
                        },
                    )
                    .load(locationAliasPriorityArchive(), "standard")
                    .getOrThrow()
            val runtime = runtimes.last()
            val imported =
                fakeImportedPackage()
                    .copy(loadedPackage = loaded.loadedPackage, luaSession = loaded.luaSession)
            val receipt =
                TrackerAcceptanceReceipt(
                    1,
                    0,
                    TrackerViewEvent.ArchipelagoEventsObserved(emptyList()),
                )
            val accepted = mutableListOf<TrackerAcceptanceReceipt>()
            val prior =
                TrackerAcceptanceReceipt(
                    0,
                    0,
                    TrackerViewEvent.ArchipelagoEventObserved(
                        ArchipelagoEvent.Clear(JsonObject(emptyMap()))
                    ),
                )
            val combiner =
                TrackerCombiner(
                    NoOpPopLogger,
                    ArchipelagoInteractor(FakeArchipelagoRepository()),
                    luaDispatcher = Dispatchers.Unconfined,
                )
            val states =
                combiner
                    .interactWithAcceptance(
                        flow {
                            emit(TrackerQueuedAction(TrackerAction.PackageImported(imported), null))
                            emit(
                                TrackerQueuedAction(
                                    TrackerAction.ArchipelagoEventReceived(
                                        ArchipelagoEvent.Clear(JsonObject(emptyMap()))
                                    ),
                                    prior,
                                )
                            )
                            runtime.execute(
                                """
                                $registerHandler('exhaust', function()
                                    while true do end
                                end)
                                """
                                    .trimIndent(),
                                "@test/native-callback.lua",
                            )
                            emit(
                                TrackerQueuedAction(
                                    TrackerAction.ArchipelagoEventsReceived(
                                        listOf(
                                            ArchipelagoEvent.Clear(JsonObject(emptyMap())),
                                            ArchipelagoEvent.Clear(JsonObject(emptyMap())),
                                        )
                                    ),
                                    receipt,
                                )
                            )
                        },
                        { true },
                        { accepted += it },
                    )
                    .toList()
            val stopped = states.last()
            assertTrue(
                assertNotNull(stopped.packProtection)
                    .reason
                    .contains("Lua instruction limit exceeded")
            )
            assertEquals(null, stopped.loadedPackage)
            assertEquals(
                listOf(prior),
                accepted,
                "Failed native batch must leave accepted progress intact",
            )
            val closed = runCatching {
                runtime.execute("error('must not run')", "@test/closed.lua")
            }
                .exceptionOrNull()
            assertTrue(closed?.message?.contains("closed") == true, "Native runtime must be closed")
        } finally {
            runtimes.forEach { it.close() }
        }
    }
}
