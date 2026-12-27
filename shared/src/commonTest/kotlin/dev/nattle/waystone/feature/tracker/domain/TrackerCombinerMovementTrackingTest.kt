package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerMovementTrackingTest : TrackerCombinerTestFixture() {
    @Test
    fun bouncedAreaPayloadTransitionsToMatchingMapView() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Bounced(
                                buildJsonObject {
                                    put(
                                        "tags",
                                        kotlinx.serialization.json.JsonArray(
                                            listOf(JsonPrimitive("overworld"))
                                        ),
                                    )
                                    put("data", buildJsonObject { put("area", "Frog's Domain") })
                                }
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("frogs_domain", states.last().selectedMapName)
        assertTrue("Movement selected map" in states.last().connectionLog)
    }

    @Test
    fun groupMovementPayloadTransitionsToFirstChildMap() = runTest {
        val importedPackage = fakeImportedPackage(includeSecondMap = true)
        val groupedPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        mapViews =
                            listOf(
                                TrackerMapView(
                                    title = "City",
                                    children =
                                        listOf(
                                            TrackerMapView("Start", listOf("overworld")),
                                            TrackerMapView("Crossing", listOf("frogs_domain")),
                                        ),
                                )
                            )
                    )
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(groupedPackage),
                        TrackerAction.SelectMap("frogs_domain"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Bounced(buildJsonObject { put("area", "City") })
                        ),
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue("Movement selected map" in states.last().connectionLog)
    }

    @Test
    fun bouncedScreenPayloadTransitionsToMatchingMapView() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Bounced(
                                buildJsonObject { put("screen", "Frog's Domain") }
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("frogs_domain", states.last().selectedMapName)
        assertTrue("Movement selected map" in states.last().connectionLog)
    }

    @Test
    fun storageMovementPayloadTransitionsToMatchingMapName() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.SetReply(
                                key = "tunic:current_map",
                                value = buildJsonObject { put("map", "frogs_domain") },
                                oldValue = null,
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("frogs_domain", states.last().selectedMapName)
    }

    @Test
    fun connectedSeedPreventsNavigationToMapsWithoutActiveLocations() = runTest {
        val importedPackage = fakeImportedPackage(includeSecondMap = true)
        val baseLocation = importedPackage.loadedPackage.locations.single()
        val baseSection = baseLocation.sections.single()
        val seedFilteredPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                baseLocation.copy(
                                    mapLocations = listOf(baseLocation.mapLocations.first()),
                                    sections =
                                        listOf(baseSection.copy(mappedLocationIds = setOf(100))),
                                ),
                                baseLocation.copy(
                                    id = "b-side",
                                    name = "B-Side",
                                    mapLocations = listOf(baseLocation.mapLocations.last()),
                                    sections =
                                        listOf(
                                            baseSection.copy(
                                                fullId = "b-side/clear",
                                                mappedLocationIds = setOf(200),
                                            )
                                        ),
                                ),
                            )
                    )
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(seedFilteredPackage),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = JsonObject(emptyMap()),
                                seedLocationIds = setOf(100),
                            )
                        ),
                        TrackerAction.SelectMap("frogs_domain"),
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue("Map selection ignored" in states.last().connectionLog)
    }

    @Test
    fun storageCurrentScreenPayloadTransitionsToMatchingMapName() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.SetReply(
                                key = "tunic:current_screen",
                                value = buildJsonObject { put("screen", "frogs_domain") },
                                oldValue = null,
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("frogs_domain", states.last().selectedMapName)
    }

    @Test
    fun celesteRoomStorageSubscribesByAliasAndMapsRoomToPackMap() = runTest {
        val base = fakeImportedPackage(includeSecondMap = true)
        val celeste =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        pack = base.loadedPackage.pack.copy(gameName = "Celeste"),
                        movementMapNamesByRoom = mapOf("1_0_6" to "frogs_domain"),
                    )
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(celeste),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 2,
                                teamNumber = 3,
                                seed = "Seed",
                                slotData = JsonObject(emptyMap()),
                                playerNamesById = mapOf(2 to "Madeline (Maddy)"),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.SetReply(
                                key = "Celeste_Open_Room_3_Maddy",
                                value = JsonPrimitive("1_0_6"),
                                oldValue = null,
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("frogs_domain", states.last().selectedMapName)
        val notify =
            archipelagoRepository.sentCommands
                .filterIsInstance<ArchipelagoCommand.SetNotify>()
                .last()
        assertEquals(setOf("Celeste_Open_Room_Maddy", "Celeste_Open_Room_3_Maddy"), notify.keys)
    }

    @Test
    fun celesteEmptyRoomStorageReturnsToSummaryMap() = runTest {
        val base = fakeImportedPackage(includeSecondMap = true)
        val celeste =
            base.copy(
                loadedPackage =
                    base.loadedPackage.copy(
                        pack = base.loadedPackage.pack.copy(gameName = "Celeste"),
                        movementMapNamesByRoom =
                            mapOf("" to "overworld", "1_0_6" to "frogs_domain"),
                    )
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(celeste),
                        TrackerAction.SelectMap("frogs_domain"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.SetReply(
                                key = "Celeste_Open_Room_Maddy",
                                value = JsonPrimitive(""),
                                oldValue = JsonPrimitive("1_0_6"),
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
    }

    @Test
    fun slotScopedCurrentMapPayloadTransitionsToMatchingMapViewTitle() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(
                            fakeImportedPackage(includeSecondMap = true, includeThirdMap = true)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.SetReply(
                                key = "Slot:1:Current Map",
                                value = JsonPrimitive("East Forest"),
                                oldValue = null,
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("east_forest", states.last().selectedMapName)
    }

    @Test
    fun genericNumericMovementPayloadDoesNotForceMapSwitch() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(
                            fakeImportedPackage(includeSecondMap = true, includeThirdMap = true)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.SetReply(
                                key = "tunic:current_area",
                                value = buildJsonObject { put("area", 3) },
                                oldValue = null,
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue("Movement map ignored" in states.last().connectionLog)
    }

    @Test
    fun ignoresUnknownMovementMap() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage(includeSecondMap = true)),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Retrieved(
                                key = "tunic:current_area",
                                value = buildJsonObject { put("area", "Quarry") },
                            )
                        ),
                    )
                )
                .toList()

        assertEquals("overworld", states.last().selectedMapName)
        assertTrue("Movement map ignored" in states.last().connectionLog)
    }
}
