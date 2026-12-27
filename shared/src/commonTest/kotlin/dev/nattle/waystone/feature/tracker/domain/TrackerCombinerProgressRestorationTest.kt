package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class TrackerCombinerProgressRestorationTest : TrackerCombinerTestFixture() {
    @Test
    fun restoresCachedTrackerSessionWithoutRestoringMarkerSelection() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.RestoreSession(
                            TrackerSessionSnapshot(
                                receivedItemCodes = setOf("dash"),
                                receivedItemCounts = mapOf("dash" to 1),
                                receivedItemIndexes = setOf(0),
                                serverLocationNamesById = mapOf(100L to "Secret Chest"),
                                checkedLocationKeys = setOf("100"),
                                pendingLocationKeys = setOf("101"),
                                selectedMapName = "overworld",
                                selectedMarkerId = "secret",
                            )
                        ),
                    )
                )
                .toList()

        assertTrue("dash" in states.last().receivedItemCodes)
        assertEquals(1, states.last().receivedItemCounts["dash"])
        assertTrue("Secret Chest" in states.last().checkedLocationKeys)
        assertNull(states.last().selectedMarkerId)
    }

    @Test
    fun connectPreservesCachedTrackerProgress() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(100, "Secret Chest")
                        ),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.Connect,
                    )
                )
                .toList()

        assertTrue("dash" in states.last().receivedItemCodes)
        assertTrue("Secret Chest" in states.last().checkedLocationKeys)
        assertEquals(TrackerConnectionStatus.Connecting, states.last().connectionStatus)
    }

    @Test
    fun connectionStartClearsProgressFromPreviousSession() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(100, "Secret Chest")
                        ),
                        TrackerAction.ArchipelagoEventReceived(ArchipelagoEvent.Connecting),
                    )
                )
                .toList()

        assertTrue(states.last().receivedItemCodes.isEmpty())
        assertTrue(states.last().checkedLocationKeys.isEmpty())
        assertEquals("overworld", states.last().selectedMapName)
    }

    @Test
    fun connectingEventKeepsTheResolvedServerUri() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(TrackerAction.ArchipelagoEventReceived(ArchipelagoEvent.Connecting))
                )
                .toList()

        assertEquals(TrackerConnectionStatus.Connecting, states.last().connectionStatus)
        assertEquals("wss://archipelago.gg", states.last().connectionDetail)
    }

    @Test
    fun lateSessionRestoreMergesWithFreshServerProgress() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(1, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(101, "Other Chest")
                        ),
                        TrackerAction.RestoreSession(
                            TrackerSessionSnapshot(
                                receivedItemCodes = setOf("dash"),
                                receivedItemCounts = mapOf("dash" to 1),
                                receivedItemIndexes = setOf(0),
                                checkedLocationKeys = setOf("100"),
                            )
                        ),
                    )
                )
                .toList()

        assertEquals(setOf(0, 1), states.last().receivedItemIndexes)
        assertEquals(1, states.last().receivedItemCounts["dash"])
        assertTrue("100" in states.last().checkedLocationKeys)
        assertTrue("Other Chest" in states.last().checkedLocationKeys)
    }

    @Test
    fun resetClearsTrackerProgressButKeepsPackageAndConnectionFields() = runTest {
        val states =
            combiner
                .interact(
                    flowOf(
                        TrackerAction.PackageImported(fakeImportedPackage()),
                        TrackerAction.UpdateServer("localhost:38281"),
                        TrackerAction.UpdateSlot("Player1"),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1)
                        ),
                        TrackerAction.ArchipelagoEventReceived(
                            ArchipelagoEvent.LocationChecked(100, "Secret Chest")
                        ),
                        TrackerAction.ResetTrackerState,
                    )
                )
                .toList()

        assertEquals("TunicTracker.zip", states.last().importedPackageName)
        assertEquals("localhost:38281", states.last().server)
        assertTrue(states.last().receivedItemCodes.isEmpty())
        assertTrue(states.last().checkedLocationKeys.isEmpty())
    }

    @Test
    fun resetClearsLocalLuaOverrides() = runTest {
        val runtime = RecordingPackRuntime()
        val imported = fakeImportedPackage().copy(luaSession = LuaPackSession(runtime))

        combiner
            .interact(
                flowOf(
                    TrackerAction.PackageImported(imported),
                    TrackerAction.ChangeItemState("dash", TrackerInteractionAction.Primary),
                    TrackerAction.ResetTrackerState,
                )
            )
            .toList()

        assertTrue(
            runtime.executedChunks.any {
                it.contains("PackSanityResetTrackerObjects(); PackSanityRunFrame()")
            }
        )
    }
}
