package dev.nattle.waystone

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemTab
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.*
import dev.nattle.waystone.feature.tracker.ui.ItemTrackerPanel
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Actual pointer and dialog wiring through the shared production item panel. */
class ItemPresentationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private fun item(id: String, active: Boolean = false) =
        TrackerItemViewState(
            id = id,
            label = id,
            status = "$id ${if (active) "active" else "inactive"}".asUiText(),
            imagePath = null,
            imageBytes = null,
            isActive = active,
            applyDisabledImageFilter = false,
            packSettingControl = TrackerPackSettingControl.Toggle,
        )

    @Test
    fun pointerOpensOverlapChooserAndEveryLayerCanChangeIndependently() {
        val active = mutableStateOf(emptySet<String>())
        val actions = mutableListOf<Pair<String, TrackerInteractionAction>>()
        compose.setContent {
            WaystoneTheme {
                Surface(Modifier.fillMaxSize()) {
                    ItemTrackerPanel(
                        groups =
                            listOf(
                                TrackerItemGroupViewState(
                                    null,
                                    emptyList(),
                                    grid =
                                        TrackerItemGridViewState(
                                            180,
                                            100,
                                            listOf("Lower layer", "Upper layer").mapIndexed {
                                                index,
                                                id ->
                                                TrackerItemGridCellViewState(
                                                    0,
                                                    0,
                                                    180,
                                                    100,
                                                    null,
                                                    item(id, id in active.value),
                                                    index,
                                                )
                                            },
                                            isCanvas = true,
                                        ),
                                )
                            ),
                        onImagesRequested = {},
                        onItemStateChanged = { id, action ->
                            actions.add(id to action)
                            active.value =
                                if (action == TrackerInteractionAction.Primary) active.value + id
                                else active.value - id
                        },
                    )
                }
            }
        }
        for (id in listOf("Lower layer", "Upper layer")) {
            val upperStatus =
                "Upper layer ${if ("Upper layer" in active.value) "active" else "inactive"}"
            compose.onNodeWithContentDescription(upperStatus).performTouchInput { click(center) }
            compose.onNodeWithText("Choose an item").assertIsDisplayed()
            compose.onNodeWithText(id).performClick()
            compose.onNodeWithText("On").performClick()
            compose.onAllNodesWithContentDescription("$id active").assertCountEquals(2)
            compose.onNodeWithText("Close").performClick()
        }
        compose.runOnIdle {
            assertEquals(
                listOf(
                    "Lower layer" to TrackerInteractionAction.Primary,
                    "Upper layer" to TrackerInteractionAction.Primary,
                ),
                actions,
            )
            assertEquals(setOf("Lower layer", "Upper layer"), active.value)
        }
    }

    @Test
    fun ancestorSelectionChangesLeafAndRetainsMovementAndSettings() {
        fun path(chapter: String, page: String) =
            listOf(
                TrackerItemTab("directory", null, "logic", "Logic Directory", 0),
                TrackerItemTab("chapters", null, chapter, chapter, 0),
                TrackerItemTab("rooms-$chapter", null, "room-$chapter", "Room", 0),
                TrackerItemTab("pages-$chapter", null, page, page, 0),
            )
        val groups =
            listOf(
                TrackerItemGroupViewState("Movement".asUiText(), listOf(listOf(item("Dash")))),
                TrackerItemGroupViewState(
                    "Pack Settings".asUiText(),
                    listOf(listOf(item("Setting"))),
                    isPackSettings = true,
                ),
                TrackerItemGroupViewState(
                    null,
                    listOf(listOf(item("Prologue content"))),
                    tabPath = path("Prologue", "Page 1"),
                ),
                TrackerItemGroupViewState(
                    null,
                    listOf(listOf(item("Epilogue content"))),
                    tabPath = path("Epilogue", "Page 1"),
                ),
            )
        compose.setContent {
            WaystoneTheme {
                Surface(Modifier.fillMaxSize()) {
                    ItemTrackerPanel(groups, onImagesRequested = {})
                }
            }
        }
        compose
            .onNodeWithContentDescription("Prologue content inactive")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("Epilogue").performScrollTo().performClick()
        compose
            .onNodeWithContentDescription("Epilogue content inactive")
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithContentDescription("Prologue content inactive").assertDoesNotExist()
        compose.onNodeWithText("Movement").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Pack Settings").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Prologue").performScrollTo().performClick()
        compose
            .onNodeWithContentDescription("Prologue content inactive")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
