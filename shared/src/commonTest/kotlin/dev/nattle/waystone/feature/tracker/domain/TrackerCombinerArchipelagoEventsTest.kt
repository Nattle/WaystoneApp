package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItem
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemKind
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TrackerCombinerArchipelagoEventsTest : TrackerCombinerTestFixture() {
    @Test
    fun storesArchipelagoDebugLog() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.DebugLog("Opening WebSocket ws://localhost:38281")
                        )
                    )
                )
                .toList()

        assertEquals(listOf("Server diagnostic received"), states.last().connectionLog)
        assertFalse(states.last().connectionLog.joinToString().contains("localhost"))
    }

    @Test
    fun storesArchipelagoItemAndLocationUpdates() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(1, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(1, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(100, "Secret Chest")
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationScouted(101, "Other Chest", 1, "Sword", 1)
                        ),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertTrue("dash" in states[2].receivedItemCodes)
        assertEquals(2, states[3].receivedItemCounts["dash"])
        assertEquals(2, states[4].receivedItemCounts["dash"])
        assertTrue("Secret Chest" in states[5].checkedLocationKeys)
        assertEquals(listOf(100L), states[5].observedLocationChecks.map { it.locationId })
        assertTrue("Other Chest" in states.last().pendingLocationKeys)
    }

    @Test
    fun doesNotTreatTheConnectedPacketCheckedLocationsAsCompletionOrder() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.Connected(
                                playerNumber = 1,
                                teamNumber = 0,
                                seed = "Seed",
                                slotData = JsonObject(emptyMap()),
                                checkedLocationIds = setOf(100L),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(100L, "Secret Chest")
                        ),
                    )
                )
                .toList()

        assertTrue(states.last().checkedLocationKeys.contains("100"))
        assertTrue(states.last().observedLocationChecks.isEmpty())
    }

    @Test
    fun usesPackItemIdMappingsWhenServerItemNamesDoNotMatchTrackerItems() = runTest {
        val basePackage = fakeImportedPackage()
        val mappedPackage =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        items =
                            listOf(
                                TrackerItem(
                                    "powerup",
                                    "Power Up",
                                    setOf("powerup"),
                                    null,
                                    TrackerItemKind.Toggle,
                                    null,
                                    false,
                                ),
                                TrackerItem(
                                    "wishes",
                                    "Golden Coin",
                                    setOf("wishes", "throwy"),
                                    null,
                                    TrackerItemKind.Consumable,
                                    17,
                                    false,
                                ),
                                TrackerItem(
                                    "manual",
                                    "Manual Pages",
                                    setOf("manual"),
                                    null,
                                    TrackerItemKind.Consumable,
                                    28,
                                    false,
                                ),
                            ),
                        archipelagoItemCodesById =
                            mapOf(
                                509342480L to setOf("powerup"),
                                509342439L to setOf("wishes"),
                                509342502L to setOf("manual"),
                            ),
                    )
            )
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(mappedPackage),
                        TrackerAction.RestoreSession(
                            TrackerSessionSnapshot(
                                receivedItemCodes = setOf("manual"),
                                receivedItemCounts = mapOf("manual" to 3),
                                receivedItemIndexes = setOf(0, 1, 2, 3),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ReceivedItemsSync(0, 4)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 509342480, "509342480", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(1, 509342439, "509342439", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(2, 509342439, "509342439", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(3, 509342502, "509342502", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ReceivedItemsSync(0, 4)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 509342480, "509342480", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(1, 509342439, "509342439", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(2, 509342439, "509342439", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(3, 509342502, "509342502", 1)
                        ),
                    )
                )
                .toList()

        assertEquals(1, states.last().receivedItemCounts["powerup"])
        assertEquals(2, states.last().receivedItemCounts["wishes"])
        assertEquals(2, states.last().receivedItemCounts["throwy"])
        assertEquals(1, states.last().receivedItemCounts["manual"])
    }

    @Test
    fun storesBatchedArchipelagoUpdatesWithOneEmission() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventsReceived(
                            listOf(
                                ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1),
                                ArchipelagoEvent.LocationChecked(100, "Secret Chest"),
                                ArchipelagoEvent.LocationScouted(101, "Other Chest", 1, "Sword", 1),
                            )
                        ),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertEquals(3, states.size)
        assertTrue("dash" in states.last().receivedItemCodes)
        assertTrue("Secret Chest" in states.last().checkedLocationKeys)
        assertTrue("Other Chest" in states.last().pendingLocationKeys)
        assertTrue("Processed 3 Archipelago updates" in states.last().connectionLog)
    }

    @Test
    fun emptyFullItemSyncClearsRestoredInventory() = runTest {
        val runtime = RecordingPackRuntime().apply { providerBackedCodes += "dash" }
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(imported),
                        TrackerAction.RestoreSession(
                            TrackerSessionSnapshot(
                                receivedItemCodes = setOf("dash"),
                                receivedItemCounts = mapOf("dash" to 2),
                                receivedItemIndexes = setOf(0, 1),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ReceivedItemsSync(0, 0)
                        ),
                    )
                )
                .toList()

        assertTrue(states.last().receivedItemCodes.isEmpty())
        assertTrue(states.last().receivedItemCounts.isEmpty())
        assertTrue(states.last().receivedItemIndexes.isEmpty())
        assertEquals(0, states.last().luaItemCounts["dash"])
    }

    @Test
    fun roomUpdateRefreshesSessionMetadataAndLuaIdentity() = runTest {
        val runtime = RecordingPackRuntime()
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
                                seed = "Old Seed",
                                slotData = buildJsonObject { put("entrance_rando", 1) },
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.RoomUpdated(
                                playerNumber = 2,
                                teamNumber = 1,
                                seed = "New Seed",
                                slotData = buildJsonObject { put("mode", 2) },
                                playerNamesById = mapOf(2 to "New Alias"),
                                playerGamesById = mapOf(2 to "Satisfactory"),
                            )
                        ),
                    )
                )
                .toList()

        assertEquals(2, states.last().playerNumber)
        assertEquals(1, states.last().teamNumber)
        assertEquals("2", states.last().slotDataValues["mode"])
        assertTrue("entrance_rando" in states.last().slotDataCodes)
        assertTrue(
            runtime.executedChunks.any { source ->
                source.contains("PackSanityDispatchClear(") &&
                    source.contains("[\"entrance_rando\"]=1") &&
                    source.contains("[\"mode\"]=2")
            }
        )
        assertTrue(
            runtime.executedChunks.any { source ->
                source.contains("Archipelago.PlayerNumber=2") &&
                    source.contains("Archipelago.TeamNumber=1")
            }
        )
    }

    @Test
    fun storesBatchedDebugLogsWithoutProgressSummary() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.ArchipelagoEventsReceived(
                            listOf(
                                ArchipelagoEvent.DebugLog("Opening WebSocket"),
                                ArchipelagoEvent.DebugLog("Waiting for room"),
                            )
                        )
                    )
                )
                .toList()

        assertEquals(
            listOf("Server diagnostic received", "Server diagnostic received"),
            states.last().connectionLog,
        )
    }

    @Test
    fun usesServerDataPackageNamesForItemAndLocationUpdates() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.DataPackage(
                                itemNamesById = mapOf(1L to "Laurels"),
                                locationNamesById =
                                    mapOf(100L to "Secret Chest", 101L to "Other Chest"),
                            )
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1, "1", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(100, "100")
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationScouted(101, "101", 2, "2", 1)
                        ),
                    )
                )
                .toList()
                .filterNot { it.isPackageLoading }

        assertTrue("dash" in states[3].receivedItemCodes)
        assertTrue("Secret Chest" in states[4].checkedLocationKeys)
        assertTrue("Other Chest" in states.last().pendingLocationKeys)
    }
}
