package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TrackerSetupScreenTest {
    @Test
    fun runGroupUsesExistingSpellingAndBlankClearsTheGroup() {
        val groups = listOf("Co-op", "Weekend")
        assertEquals("Co-op", resolveRunGroupName(" co-op ", groups))
        assertEquals("New run", resolveRunGroupName(" New run ", groups))
        assertEquals("", resolveRunGroupName("  ", groups))
    }

    @Test
    fun savedSlotGridUsesTheWidthOfItsPane() {
        assertEquals(1, savedSlotColumnCount(319.dp))
        assertEquals(2, savedSlotColumnCount(324.dp))
        assertEquals(2, savedSlotColumnCount(390.dp))
        assertEquals(3, savedSlotColumnCount(800.dp))
        assertEquals(4, savedSlotColumnCount(1024.dp))
        assertEquals(5, savedSlotColumnCount(1440.dp))
    }

    @Test
    fun splitRequiresRoomForTwoUsablePanes() {
        assertFalse(hasTrackerPaneSpace(719.dp))
        assertTrue(hasTrackerPaneSpace(720.dp))
    }

    @Test
    fun configuredServerlessSavedSlotOpensFullscreenDirectly() {
        assertTrue(
            savedSession(
                    server = "",
                    trackerMode = TrackerMode.PopTracker,
                    packageName = "tracker.zip",
                )
                .opensFullscreenDirectly()
        )
    }

    @Test
    fun serverlessSlotWithoutAPackageOpensTrackerSetupInsteadOfDoingNothing() {
        assertFalse(
            savedSession(server = "", trackerMode = TrackerMode.PopTracker)
                .opensFullscreenDirectly()
        )
    }

    @Test
    fun textClientSavedSlotWithServerDetailsUsesReconnectFlow() {
        val session =
            savedSession(server = "archipelago.gg", trackerMode = TrackerMode.TextClientOnly)

        assertFalse(session.isOfflineSlot())
        assertFalse(session.opensFullscreenDirectly())
    }

    @Test
    fun textClientSavedSlotWithoutServerOpensFullscreenDirectly() {
        assertTrue(
            savedSession(server = "", trackerMode = TrackerMode.TextClientOnly)
                .opensFullscreenDirectly()
        )
    }

    @Test
    fun visualSavedSlotOpensTrackerPreviewWithSavedConnectionDetails() {
        assertTrue(
            savedSession(
                    server = "archipelago.gg",
                    trackerMode = TrackerMode.PopTracker,
                    packageName = "tracker.zip",
                )
                .opensFullscreenDirectly()
        )
    }

    @Test
    fun universalTrackerSavedSlotWithServerUsesReconnectFlow() {
        val session =
            savedSession(server = "archipelago.gg", trackerMode = TrackerMode.UniversalTracker)

        assertFalse(session.isOfflineSlot())
        assertFalse(session.opensFullscreenDirectly())
    }

    @Test
    fun savedSlotAndPortWithoutHostUseDefaultServerReconnectFlow() {
        val session =
            savedSession(
                server = "",
                port = "38281",
                username = "Player",
                trackerMode = TrackerMode.UniversalTracker,
            )

        assertFalse(session.isOfflineSlot())
        assertFalse(session.opensFullscreenDirectly())
    }

    @Test
    fun incompleteVisualTrackerStartsOnTrackerStep() {
        assertEquals(
            TrackerSetupDestination.Tracker,
            initialSetupStage(TrackerMode.PopTracker, importedPackageName = null),
        )
    }

    @Test
    fun configuredTrackerStartsOnConnectionStep() {
        assertEquals(
            TrackerSetupDestination.Connection,
            initialSetupStage(TrackerMode.PopTracker, importedPackageName = "tracker.zip"),
        )
    }

    @Test
    fun textClientStartsOnConnectionStepWithoutPackage() {
        assertEquals(
            TrackerSetupDestination.Connection,
            initialSetupStage(TrackerMode.TextClientOnly, importedPackageName = null),
        )
    }

    @Test
    fun successfulPackageLoadAdvancesTrackerSetupToConnection() {
        assertTrue(
            shouldAdvanceAfterPackageLoad(
                destination = TrackerSetupDestination.Tracker,
                completionCount = 1,
            )
        )
    }

    @Test
    fun packageLoadDoesNotChangeOtherSetupDestinationsOrInitialState() {
        assertFalse(
            shouldAdvanceAfterPackageLoad(
                destination = TrackerSetupDestination.Tracker,
                completionCount = 0,
            )
        )
        assertFalse(
            shouldAdvanceAfterPackageLoad(
                destination = TrackerSetupDestination.SavedSlots,
                completionCount = 1,
            )
        )
    }

    @Test
    fun newSlotConnectionBacktracksThroughTracker() {
        assertEquals(
            TrackerSetupDestination.Tracker,
            previousSetupDestination(
                TrackerSetupDestination.Connection,
                TrackerSetupDestination.Tracker,
            ),
        )
    }

    @Test
    fun savedSlotConnectionBacktracksToSavedSlots() {
        assertEquals(
            TrackerSetupDestination.SavedSlots,
            previousSetupDestination(
                TrackerSetupDestination.Connection,
                TrackerSetupDestination.SavedSlots,
            ),
        )
    }

    @Test
    fun trackerBacktracksToSavedSlots() {
        assertEquals(
            TrackerSetupDestination.SavedSlots,
            previousSetupDestination(
                TrackerSetupDestination.Tracker,
                TrackerSetupDestination.Tracker,
            ),
        )
    }

    @Test
    fun setupStageKeepsTheExistingNullAndEmptyPackageDistinctionForEveryMode() {
        TrackerMode.entries.forEach { mode ->
            assertEquals(
                if (mode == TrackerMode.TextClientOnly) TrackerSetupDestination.Connection
                else TrackerSetupDestination.Tracker,
                initialSetupStage(mode, importedPackageName = null),
            )
            assertEquals(
                TrackerSetupDestination.Connection,
                initialSetupStage(mode, importedPackageName = ""),
            )
        }
    }

    @Test
    fun savedConnectionDetailsAllowPopTrackerPreviewWhilePreservingConnectOption() {
        TrackerMode.entries.forEach { mode ->
            listOf(
                    savedSession("", mode, "pack.zip", username = "Player"),
                    savedSession("", mode, "pack.zip", port = "38281"),
                    savedSession("server.test", mode, "pack.zip"),
                )
                .forEach { session ->
                    assertFalse(session.isOfflineSlot())
                    assertEquals(mode == TrackerMode.PopTracker, session.opensFullscreenDirectly())
                    assertTrue(session.waitsForWorkspaceRestore())
                }
            val offline = savedSession(" ", mode, "pack.zip", port = " ", username = " ")
            assertTrue(offline.isOfflineSlot())
            assertEquals(mode != TrackerMode.UniversalTracker, offline.opensFullscreenDirectly())
        }
    }

    @Test
    fun offlineSavedApworldRequiresConnectionSetup() {
        val session = savedSession("", TrackerMode.UniversalTracker, "world.apworld")

        assertTrue(session.isOfflineSlot())
        assertFalse(session.opensFullscreenDirectly())
        assertEquals(
            TrackerSetupDestination.Connection,
            initialSetupStage(session.trackerMode, session.packageName),
        )
    }

    @Test
    fun replacingMissingOfflinePackWithApworldDoesNotInheritOfflineRuntimeAccess() {
        assertTrue(canOpenOfflineRuntime(TrackerMode.PopTracker, "deleted.zip"))
        assertFalse(canOpenOfflineRuntime(TrackerMode.PopTracker, null))
        assertFalse(canOpenOfflineRuntime(TrackerMode.UniversalTracker, "replacement.apworld"))
        assertEquals(
            TrackerSetupDestination.Connection,
            initialSetupStage(TrackerMode.UniversalTracker, "replacement.apworld"),
        )
    }

    @Test
    fun savedSlotsHaveNoBackDestinationAndCompletionOnlyAdvancesTheTrackerStage() {
        assertEquals(
            null,
            previousSetupDestination(
                TrackerSetupDestination.SavedSlots,
                TrackerSetupDestination.Connection,
            ),
        )
        TrackerSetupDestination.entries.forEach { destination ->
            listOf(-1, 0, 1, 2).forEach { completionCount ->
                assertEquals(
                    destination == TrackerSetupDestination.Tracker && completionCount > 0,
                    shouldAdvanceAfterPackageLoad(destination, completionCount),
                )
            }
        }
    }

    @Test
    fun savedPackWithOnlyADefaultPortWaitsForRestoreAndOpensPreview() {
        val session = savedSession("", TrackerMode.PopTracker, "emerald.zip", port = "38281")

        assertTrue(session.waitsForWorkspaceRestore())
        assertTrue(session.opensFullscreenDirectly())
    }

    @Test
    fun missingSavedPackageReturnsToTrackerSelection() {
        assertFalse(savedSession("server.test", TrackerMode.PopTracker).waitsForWorkspaceRestore())
        assertFalse(savedSession("server.test", TrackerMode.PopTracker).opensFullscreenDirectly())
    }

    private fun savedSession(
        server: String,
        trackerMode: TrackerMode,
        packageName: String? = null,
        port: String = "",
        username: String = "",
    ) =
        SavedTrackerSession(
            id = "slot",
            displayName = "Saved slot",
            server = server,
            port = port,
            username = username,
            trackerMode = trackerMode,
            packageName = packageName,
            lastUsedEpochMillis = 0,
        )
}
