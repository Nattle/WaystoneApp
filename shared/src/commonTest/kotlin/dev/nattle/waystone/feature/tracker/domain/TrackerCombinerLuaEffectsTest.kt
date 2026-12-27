package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackFileKind
import dev.nattle.packsanity.feature.packruntime.data.LuaPackLoadEvent
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRegistrations
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.LuaRegisteredPackageResolver
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemLayoutGroup
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMap
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerLuaEffectsTest : TrackerCombinerTestFixture() {
    @Test
    fun duplicateItemsAndFullSyncReplayDoNotRepeatLuaCallbacksUntilClear() = runTest {
        val runtime = RecordingPackRuntime()
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val item = ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(imported),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "seed", JsonObject(emptyMap()))
                    ),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ReceivedItemsSync(0, 1)
                    ),
                    TrackerAction.ArchipelagoEventReceived(item),
                    TrackerAction.ArchipelagoEventReceived(item),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ReceivedItemsSync(0, 1)
                    ),
                    TrackerAction.ArchipelagoEventReceived(item),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Clear(JsonObject(emptyMap()))
                    ),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ReceivedItemsSync(0, 1)
                    ),
                    TrackerAction.ArchipelagoEventReceived(item),
                )
            )
            .toList()
        assertEquals(2, runtime.executedChunks.count { it.startsWith("PackSanityDispatchItem(0,") })
    }

    @Test
    fun luaItemCallbackAllowsLaterResolvedNameAndLocalReset() {
        val runtime = RecordingPackRuntime()
        val session = LuaPackSession(runtime)
        session.dispatchItem(0, 123, "123", 1)
        session.dispatchItem(0, 123, "Named item", 1)
        session.dispatchItem(0, 123, "Named item", 1)
        session.resetLocalOverrides()
        session.dispatchItem(0, 123, "Named item", 1)
        assertEquals(3, runtime.executedChunks.count { it.startsWith("PackSanityDispatchItem(0,") })
    }

    @Test
    fun sendsHintChatRequestsInOrderWithoutScoutFlags() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                stringResults["PackSanityDrainArchipelagoCommands"] =
                    "hint_item\u001e4d6f6f6e20506561726c\u001fhint_location\u001e4368657374\u001fhint_item\u001e4d6f6f6e20506561726c"
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(imported),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.Connected(1, 0, "seed", JsonObject(emptyMap()))
                    ),
                )
            )
            .toList()
        assertEquals(
            listOf(
                ArchipelagoCommand.Say("!hint Moon Pearl"),
                ArchipelagoCommand.Say("!hint_location Chest"),
                ArchipelagoCommand.Say("!hint Moon Pearl"),
            ),
            archipelagoRepository.sentCommands.filterIsInstance<ArchipelagoCommand.Say>(),
        )
    }

    @Test
    fun reportsLuaCallbackLifecycleForArchipelagoEvents() = runTest {
        val runtime = RecordingPackRuntime()
        val diagnostics = RecordingTrackerRuntimeDiagnostics()
        val diagnosticCombiner =
            TrackerCombiner(
                NoOpPopLogger,
                ArchipelagoInteractor(archipelagoRepository),
                runtimeDiagnostics = diagnostics,
            )
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))

        diagnosticCombiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(imported),
                    TrackerAction.ArchipelagoEventReceived(
                        ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                    ),
                )
            )
            .toList()

        assertEquals(listOf("Tunic|ItemReceived"), diagnostics.started)
        assertEquals(1, diagnostics.finished.size)
        assertEquals("Tunic", diagnostics.finished.single().packName)
        assertEquals("ItemReceived", diagnostics.finished.single().eventName)
        assertTrue(diagnostics.finished.single().durationMillis >= 0)
        assertEquals(LuaCallbackOutcome.Success, diagnostics.finished.single().outcome)
    }

    @Test
    fun luaActivateTabHintSelectsTheMatchingMap() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                stringResults["PackSanityDrainUiHints"] = "ActivateTab\u001EEast Forest"
                stringResults["PackSanityDrainCallbackErrors"] =
                    "scripts/autotracking.lua:43: attempt to call a nil value"
                stringResults["PackSanityDrainArchipelagoCommands"] =
                    "notify\u001ESlot:1:Current Map\u001Fget\u001ESlot:1:Current Map"
            }
        val base = fakeImportedPackage(includeSecondMap = true, includeThirdMap = true)
        val imported = base.copy(luaSession = LuaPackSession(runtime))

        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = JsonObject(emptyMap()),
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("east_forest", states.last().selectedMapName)
        assertMovementStorageCommandsWereSent()
    }

    @Test
    fun luaMapMarkerHintUpdatesThePopTrackerMapOverlay() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                stringResults["PackSanityDrainUiHints"] =
                    "MapMarker overworld\u001E{\"id\":\"player\",\"x\":321.5,\"y\":654.25,\"appearance\":{\"type\":\"icon\",\"path\":\"images/player.png\",\"size\":24},\"label\":\"Player 1\"}"
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))

        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = JsonObject(emptyMap()),
                            )
                        ),
                    )
                )
                .toList()

        assertEquals(
            LuaMapMarker(
                mapName = "overworld",
                markerId = "player",
                xPx = 321.5,
                yPx = 654.25,
                appearance = LuaMapMarkerAppearance.Icon("images/player.png", 24),
                label = "Player 1",
            ),
            states.last().luaMapMarkers["overworld\u001Fplayer"],
        )
        val marker = TrackerReducer().reduce(states.last()).contentState.playerMarkers.single()
        assertEquals(TrackerMapCoordinateOrigin.TopLeft, marker.coordinateOrigin)
        assertEquals(321.5, marker.xPx)
        assertEquals(654.25, marker.yPx)
        assertEquals("images/player.png", marker.iconPath)
        assertEquals(24.0, marker.sizePx)
        assertEquals("Player 1", marker.label)
    }

    @Test
    fun poptrackerLocationTrackingContractSubscribesAndPlacesResolvedPosition() = runTest {
        val runtime =
            RecordingPackRuntime().apply {
                stringResults["PackSanityLocationTrackingContract"] = "LivePosition_{team}_{player}"
                stringResults["PackSanityResolveLocationTracking"] =
                    "overworld\u001E412.5\u001E387.25"
            }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))

        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 3,
                                teamNumber = 7,
                                seed = "Seed",
                                slotData = JsonObject(emptyMap()),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Retrieved(
                                key = "LivePosition_7_3",
                                value =
                                    buildJsonObject {
                                        put("x", 62.5)
                                        put("y", -20.0)
                                        put("z", 63.75)
                                    },
                            )
                        ),
                    )
                )
                .toList()

        assertTrue(
            archipelagoRepository.sentCommands
                .filterIsInstance<ArchipelagoCommand.SetNotify>()
                .any { it.keys == setOf("LivePosition_7_3") }
        )
        assertTrue(
            archipelagoRepository.sentCommands.filterIsInstance<ArchipelagoCommand.Get>().any {
                it.keys == setOf("LivePosition_7_3")
            }
        )
        val marker = states.last().luaMapMarkers["overworld\u001F__waystone_live_position"]
        assertEquals(412.5, marker?.xPx)
        assertEquals(387.25, marker?.yPx)
        assertEquals(28, marker?.sizePx)
        assertEquals("", marker?.label, "Use the localized player position fallback")
    }

    @Test
    fun refreshesMapsAndItemGroupsWhenSlotDataChangesLuaLayoutRegistrations() = runTest {
        val runtime = RecordingPackRuntime()
        val initialRegistrations =
            LuaPackRegistrations(
                listOf(LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/initial.json"))
            )
        val updatedRegistrations =
            LuaPackRegistrations(
                initialRegistrations.events +
                    LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/slot-data.json")
            )
        runtime.stringResults["PackSanityRegisteredLoadEvents"] =
            "layouts\u001Elayouts/initial.json"
        runtime.registeredPathsAfterClear =
            "layouts\u001Elayouts/initial.json\u001Flayouts\u001Elayouts/slot-data.json"
        val initial = fakeImportedPackage()
        val refreshedPackage =
            initial.loadedPackage.copy(
                maps = initial.loadedPackage.maps + TrackerMap("b-side", "maps/b-side.png"),
                mapViews =
                    listOf(
                        TrackerMapView(
                            title = "Chapters",
                            children =
                                listOf(
                                    TrackerMapView(
                                        title = "B-Side",
                                        mapNames = listOf("b-side"),
                                    )
                                ),
                        )
                    ),
                itemLayoutGroups =
                    listOf(
                        TrackerItemLayoutGroup(
                            title = "B-Side interactables",
                            rows = listOf(listOf("sword")),
                        )
                    ),
            )
        var resolvedRegistrations: LuaPackRegistrations? = null
        val imported =
            initial.copy(
                luaSession = LuaPackSession(runtime),
                luaRegistrations = initialRegistrations,
                luaPackageResolver =
                    LuaRegisteredPackageResolver { registrations ->
                        resolvedRegistrations = registrations
                        refreshedPackage
                    },
            )

        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = buildJsonObject { put("split_interactables", 3) },
                            )
                        ),
                    )
                )
                .toList()

        assertEquals(updatedRegistrations, resolvedRegistrations)
        assertEquals(
            listOf("b-side"),
            states.last().loadedPackage?.loadedPackage?.mapViews?.mapNamesDepthFirst(),
        )
        assertEquals(
            "B-Side interactables",
            states.last().loadedPackage?.loadedPackage?.itemLayoutGroups?.single()?.title,
        )
    }
}
