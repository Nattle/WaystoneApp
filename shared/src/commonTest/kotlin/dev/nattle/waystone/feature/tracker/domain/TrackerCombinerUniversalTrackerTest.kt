package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.universaltracker.data.embeddedUniversalTrackerRuntimeFactory
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInitialization
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntime
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerSlot
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.ut_error_missing_yaml

class TrackerCombinerUniversalTrackerTest : TrackerCombinerTestFixture() {
    @Test
    fun cancellingAnActiveCollectorClosesTheWorldOnItsDispatcher() = runTest {
        val bridge = RecordingUniversalTrackerBridge()
        val combiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )
        val ready = CompletableDeferred<Unit>()
        val job = launch {
            combiner
                .interact(
                    flow {
                        emit(
                            TrackerAction.InitializeUniversalTracker(
                                UniversalTrackerInitialization(
                                    world =
                                        UniversalTrackerWorldPackage(
                                            "death-door",
                                            "/deaths_door.apworld",
                                            "deaths_door",
                                        ),
                                    slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
                                )
                            )
                        )
                        ready.complete(Unit)
                        awaitCancellation()
                    }
                )
                .collect {}
        }
        ready.await()
        assertTrue(bridge.lastState != null && !bridge.closed)
        job.cancelAndJoin()
        assertTrue(bridge.closed)
    }

    @Test
    fun routesArchipelagoEventsToInitializedUniversalTracker() = runTest {
        val utBridge = RecordingUniversalTrackerBridge()
        val utCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { utBridge },
                    ),
            )

        val states =
            utCombiner
                .interact(
                    flowOf(
                        TrackerAction.InitializeUniversalTracker(
                            UniversalTrackerInitialization(
                                trackerPackage =
                                    UniversalTrackerWorldPackage(
                                        "ut",
                                        "/tracker.apworld",
                                        "tracker",
                                    ),
                                world =
                                    UniversalTrackerWorldPackage(
                                        "death-door",
                                        "/deaths_door.apworld",
                                        "deaths_door",
                                    ),
                                slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1001, "Key", 1, 2002, 5)
                        ),
                    )
                )
                .toList()

        assertEquals("Death's Door", states.last().universalTrackerState?.game)
        assertTrue(utBridge.lastState.orEmpty().contains("\"location_id\":2002"))
        assertTrue(utBridge.closed)
    }

    @Test
    fun connectingClearsStaleUniversalTrackerStateBeforeServerSync() = runTest {
        val bridge = RecordingUniversalTrackerBridge()
        val utCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )

        val states =
            utCombiner
                .interact(
                    flowOf(
                        TrackerAction.InitializeUniversalTracker(
                            UniversalTrackerInitialization(
                                world =
                                    UniversalTrackerWorldPackage(
                                        "death-door",
                                        "/deaths_door.apworld",
                                        "deaths_door",
                                    ),
                                slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
                            )
                        ),
                        TrackerAction.Connect,
                    )
                )
                .toList()

        assertNull(states.last().universalTrackerState)
        assertTrue(bridge.closed)
    }

    @Test
    fun reportsUnavailableUniversalTrackerRuntimeInsteadOfSilentlyIgnoringIt() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.InitializeUniversalTracker(
                            UniversalTrackerInitialization(
                                trackerPackage =
                                    UniversalTrackerWorldPackage(
                                        "ut",
                                        "/tracker.apworld",
                                        "tracker",
                                    ),
                                world =
                                    UniversalTrackerWorldPackage(
                                        "death-door",
                                        "/deaths_door.apworld",
                                        "deaths_door",
                                    ),
                                slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
                            )
                        )
                    )
                )
                .toList()

        assertEquals(
            UniversalTrackerDiagnosticCode.RUNTIME_FAILED,
            states.last().universalTrackerDiagnostic?.code,
        )
    }

    @Test
    fun dismissingUniversalTrackerDiagnosticRetainsContextForTheTextClient() = runTest {
        val bridge = RecordingUniversalTrackerBridge(requiresYaml = true)
        val utCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )
        val states =
            utCombiner
                .interact(
                    flowOf(
                        TrackerAction.InitializeUniversalTracker(
                            UniversalTrackerInitialization(
                                world =
                                    UniversalTrackerWorldPackage(
                                        "death-door",
                                        "/deaths_door.apworld",
                                        "deaths_door",
                                    ),
                                slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
                            )
                        ),
                        TrackerAction.DismissError,
                    )
                )
                .toList()

        assertNull(states.last().visibleError)
        assertEquals(
            UniversalTrackerDiagnosticCode.MISSING_YAML,
            states.last().universalTrackerDiagnostic?.code,
        )
        val reducer = TrackerReducer()
        val expected = Res.string.ut_error_missing_yaml.asUiText()
        assertEquals(expected, reducer.reduce(states[1]).visibleError)
        assertEquals(expected, reducer.reduce(states.last()).universalTrackerDiagnostic)
    }

    @Test
    fun startsImportedApWorldFromConnectedSlotAndSubscribesStorage() = runTest {
        val repository = FakeArchipelagoRepository()
        val bridge = RecordingUniversalTrackerBridge()
        val utCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(repository),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )
        val world =
            UniversalTrackerWorldPackage("death-door", "/deaths_door.apworld", "deaths_door")
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("death-door", "deaths_door.apworld", "/deaths_door.apworld"),
                world,
            )

        val states =
            utCombiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.UpdateSlot("Crow"),
                        TrackerAction.ArchipelagoEventsReceived(
                            listOf(
                                ArchipelagoEvent.Connected(
                                    playerNumber = 1,
                                    teamNumber = 2,
                                    seed = "seed",
                                    slotData = JsonObject(emptyMap()),
                                    playerGamesById = mapOf(1 to "Death's Door"),
                                ),
                                ArchipelagoEvent.ItemReceived(0, 1001, "Key", 1, 2002, 1),
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("Death's Door", states.last().universalTrackerState?.game)
        assertTrue(repository.sentCommands.any { it is ArchipelagoCommand.SetNotify })
        assertTrue(repository.sentCommands.any { it is ArchipelagoCommand.Get })
        assertTrue(bridge.lastState.orEmpty().contains("\"location_id\":2002"))
        val connectedState = states.first {
            it.connectionStatus == TrackerConnectionStatus.Connected
        }
        assertNull(connectedState.universalTrackerState)
        assertTrue(states.indexOf(connectedState) < states.lastIndex)
    }

    @Test
    fun roomUpdateRefreshesApWorldEntrancesInRunState() = runTest {
        val emptyState =
            """{"game":"Death's Door","slot":1,"slot_name":"Crow","locations":[],"inventory":[],"regions":[]}"""
        val bridge =
            object : UniversalTrackerJsonRuntime {
                override fun loadTrackerPackage(requestJson: String) =
                    """{"version":"${UniversalTrackerPackage.VERSION}"}"""

                override fun loadWorld(requestJson: String) = """{"games":["Death's Door"]}"""

                override fun initializeTracker(requestJson: String) = emptyState

                override fun updateState(stateJson: String): String {
                    val target =
                        Json.parseToJsonElement(stateJson)
                            .jsonObject["slot_data"]
                            ?.jsonObject
                            ?.get("entrance_pairings")
                            ?.jsonObject
                            ?.get("A")
                            ?.jsonPrimitive
                            ?.content ?: return emptyState
                    return """{"game":"Death's Door","slot":1,"slot_name":"Crow","locations":[],"inventory":[],"regions":[],"entrances":[{"id":"A","source_region":"A","destination_region":"$target","discovered":true}]}"""
                }

                override fun close() = Unit
            }
        val combiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )
        val world =
            UniversalTrackerWorldPackage("death-door", "/deaths_door.apworld", "deaths_door")
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("death-door", "deaths_door.apworld", "/deaths_door.apworld"),
                world,
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.UpdateSlot("Crow"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "seed",
                                slotData =
                                    Json.parseToJsonElement(
                                        """{"entrance_pairings":{"A":"B"},"keep":7}"""
                                    ),
                                playerGamesById = mapOf(1 to "Death's Door"),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.RoomUpdated(
                                slotData =
                                    Json.parseToJsonElement("""{"entrance_pairings":{"A":"C"}}""")
                            )
                        ),
                    )
                )
                .toList()

        assertTrue(
            states.any { state ->
                state.universalTrackerState?.entrances?.singleOrNull()?.destinationRegion == "B"
            }
        )
        assertEquals(
            "C",
            states.last().universalTrackerState?.entrances?.single()?.destinationRegion,
        )
        assertEquals(
            "C",
            TrackerReducer()
                .reduce(states.last())
                .contentState
                .entrances
                .links
                .single()
                .destinationLabel,
        )
    }

    @Test
    fun successfulUniversalTrackerUpdateDoesNotDismissUnrelatedError() = runTest {
        val bridge = RecordingUniversalTrackerBridge()
        val utCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(FakeArchipelagoRepository()),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )
        val world =
            UniversalTrackerWorldPackage("death-door", "/deaths_door.apworld", "deaths_door")
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("death-door", "deaths_door.apworld", "/deaths_door.apworld"),
                world,
            )

        val states =
            utCombiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.UpdateSlot("Crow"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 1,
                                seed = "seed",
                                slotData = JsonObject(emptyMap()),
                                playerGamesById = mapOf(1 to "Death's Door"),
                            )
                        ),
                        TrackerAction.MapImageLoadFailed("map.png", "network error"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1001, "Key", 1, 2002, 5)
                        ),
                    )
                )
                .toList()

        assertEquals(
            "Could not load map image map.png: network error",
            states.last().visibleError,
        )
    }

    @Test
    fun subscribesKeysDiscoveredBeforeTheServerConnects() = runTest {
        val repository = FakeArchipelagoRepository()
        val bridge = RecordingUniversalTrackerBridge()
        val utCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(repository),
                universalTrackerRuntimeFactory =
                    embeddedUniversalTrackerRuntimeFactory(
                        NoOpPopLogger,
                        UniversalTrackerJsonRuntimeFactory { bridge },
                    ),
            )

        utCombiner
            .interact(
                flowOf(
                    TrackerAction.InitializeUniversalTracker(
                        UniversalTrackerInitialization(
                            world =
                                UniversalTrackerWorldPackage(
                                    "death-door",
                                    "/deaths_door.apworld",
                                    "deaths_door",
                                ),
                            slot = UniversalTrackerSlot("Death's Door", 1, "Crow", 1, "{}"),
                        )
                    ),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(
                            playerNumber = 1,
                            teamNumber = 1,
                            seed = "seed",
                            slotData = JsonObject(emptyMap()),
                        )
                    ),
                )
            )
            .toList()

        assertTrue(repository.sentCommands.any { it is ArchipelagoCommand.SetNotify })
        assertTrue(repository.sentCommands.any { it is ArchipelagoCommand.Get })
    }
}
