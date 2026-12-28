package dev.nattle.waystone

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerImportViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import dev.nattle.waystone.feature.tracker.ui.SavedSessionActions
import dev.nattle.waystone.feature.tracker.ui.TrackerScreen
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SavedSlotNavigationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private val session =
        SavedTrackerSession(
            id = "offline-slot",
            displayName = "Saved tracker",
            server = "",
            port = "",
            username = "",
            trackerMode = TrackerMode.PopTracker,
            packageName = "tracker.zip",
            lastUsedEpochMillis = 0,
        )
    private val state = mutableStateOf(loadedState(generation = 4))
    private var selectedSessionId: String? = null
    private var cancelCount = 0

    @Test
    fun savedSlotWaitsForItsWorkspaceAndOpensWithoutTrackerSelection() {
        assertDirectRestore(session)
    }

    @Test
    fun savedSlotWithServerAndPortAlsoOpensWithoutTrackerSelection() {
        assertDirectRestore(
            session.copy(server = "archipelago.gg", port = "38281", username = "Player")
        )
    }

    @Test
    fun savedSlotWithOnlyADefaultPortAlsoOpensWithoutTrackerSelection() {
        assertDirectRestore(session.copy(port = "38281"))
    }

    @Test
    fun offlineApWorldSlotRetainsOpenAndReturnsToServerSetup() {
        val imported =
            TrackerImportViewState(
                importedPackageName = "world.apworld",
                trackerMode = TrackerMode.UniversalTracker,
            )
        state.value = TrackerViewState(workspaceGeneration = 4, importState = imported)
        showScreen(
            session.copy(trackerMode = TrackerMode.UniversalTracker, packageName = "world.apworld")
        )
        openSlot()
        assertEquals(session.id, selectedSessionId)
        compose.runOnIdle {
            state.value = TrackerViewState(workspaceGeneration = 5, importState = imported)
        }
        compose.onNodeWithText("Cancel loading").assertDoesNotExist()
        compose.onNodeWithText("Server").assertExists()
        compose.onNodeWithText("Start offline").assertDoesNotExist()
    }

    private fun assertDirectRestore(selectedSession: SavedTrackerSession) {
        showScreen(selectedSession)
        openSlot()

        assertEquals(session.id, selectedSessionId)
        assertRestoringWithoutTrackerSelection()

        // Neither the previous loaded package nor the empty reset frame completes restoration.
        compose.runOnIdle { state.value = TrackerViewState(workspaceGeneration = 5) }
        assertRestoringWithoutTrackerSelection()
        compose.runOnIdle {
            state.value =
                TrackerViewState(
                    workspaceGeneration = 5,
                    importState = TrackerImportViewState(isLoading = true),
                )
        }
        assertRestoringWithoutTrackerSelection()

        compose.runOnIdle { state.value = loadedState(generation = 5) }
        compose.onNodeWithText("Cancel loading").assertDoesNotExist()
        compose.onNodeWithText("01 // TRACKER LOADOUT").assertDoesNotExist()
        compose.onNodeWithText("Back to saved slots").assertExists()
    }

    @Test
    fun cancellingSavedSlotRestoreKeepsSavedSlotsAndDoesNotOpenLateCompletion() {
        showScreen()
        openSlot()
        compose.onNodeWithText("Cancel loading").performClick()

        assertEquals(1, cancelCount)
        compose.onNodeWithText("Cancel loading").assertDoesNotExist()
        compose.onNodeWithText("New slot").assertExists()
        compose.runOnIdle { state.value = loadedState(generation = 5) }
        compose.onNodeWithText("New slot").assertExists()
        compose.onNodeWithText("Back to saved slots").assertDoesNotExist()
    }

    @Test
    fun failedSavedSlotRestoreEndsLoadingAndAllowsTrackerSelection() {
        showScreen()
        openSlot()
        compose.runOnIdle {
            state.value =
                TrackerViewState(
                    workspaceGeneration = 5,
                    visibleError = "Restore failed".asUiText(),
                )
        }
        compose.onNodeWithText("Cancel loading").assertDoesNotExist()
        compose.runOnIdle { state.value = TrackerViewState(workspaceGeneration = 5) }
        compose.onNodeWithText("01 // TRACKER LOADOUT").assertExists()
    }

    private fun showScreen(selectedSession: SavedTrackerSession = session) {
        compose.setContent {
            WaystoneTheme {
                TrackerScreen(
                    state = state.value,
                    savedTrackerSessions = listOf(selectedSession),
                    sessionActions = SavedSessionActions(open = { selectedSessionId = it }),
                    onEvent = {},
                    onImportPackageRequested = {},
                    onCancelPackageImportRequested = { cancelCount++ },
                    onDownloadPackageRequested = {},
                    onMapImageRequested = {},
                    onItemImagesRequested = {},
                )
            }
        }
    }

    private fun openSlot() {
        compose.onNodeWithText(session.displayName).performClick()
        compose.onNodeWithText("Open slot").performScrollTo().performClick()
    }

    private fun assertRestoringWithoutTrackerSelection() {
        compose.onNodeWithText("Cancel loading").assertExists()
        compose.onNodeWithText("01 // TRACKER LOADOUT").assertDoesNotExist()
    }

    private fun loadedState(generation: Int) =
        TrackerViewState(
            workspaceGeneration = generation,
            importState = TrackerImportViewState(importedPackageName = session.packageName),
        )
}
