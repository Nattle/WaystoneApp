package dev.nattle.waystone

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import dev.nattle.waystone.feature.tracker.domain.TrackerActionMapper
import dev.nattle.waystone.feature.tracker.domain.TrackerCombiner
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import dev.nattle.waystone.feature.tracker.ui.ConnectedDisplayMode
import dev.nattle.waystone.feature.tracker.ui.ConnectedTrackerScreen
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Rule
import org.junit.Test

class GoogleApprovalRuntimeInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun bundledPackItemAndSettingUpdateTheRenderedChecks() {
        val events = Channel<TrackerViewEvent>(Channel.UNLIMITED)
        val mapper = TrackerActionMapper()
        val reducer = TrackerReducer()
        val tracker =
            TrackerCombiner(NoOpPopLogger, ArchipelagoInteractor(OfflinePackProbeRepository))
        val state = tracker.interact(events.receiveAsFlow().map(mapper::map)).map(reducer::reduce)
        try {
            compose.setContent {
                val view by state.collectAsState(TrackerViewState())
                WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
                    ConnectedTrackerScreen(
                        state = view,
                        themeStyle = WaystoneThemeStyle.Sleek,
                        themeMode = WaystoneThemeMode.Dark,
                        onThemeStyleSelected = {},
                        onThemeModeSelected = {},
                        connectedDisplayMode = ConnectedDisplayMode.StayBright,
                        isConnectedDisplayModeSupported = false,
                        onConnectedDisplayModeSelected = {},
                        onEvent = { events.trySend(it).getOrThrow() },
                        onExitRuntime = {},
                        onMapImageRequested = {},
                        onItemImagesRequested = {},
                    )
                }
            }
            events
                .trySend(TrackerViewEvent.TrackerModeSelected(TrackerMode.TextClientOnly))
                .getOrThrow()
            events.trySend(TrackerViewEvent.SlotChanged("google-test")).getOrThrow()
            events.trySend(TrackerViewEvent.PasswordChanged("google-?-test-42")).getOrThrow()
            events.trySend(TrackerViewEvent.ConnectClicked).getOrThrow()

            waitForDescription("Items")
            compose.onNodeWithContentDescription("Items").performClick()
            compose.onNodeWithContentDescription("Lantern · acquired").performClick()
            compose.onNodeWithText("Off").performClick()
            waitForDescription("Lantern · not acquired")
            compose.onNodeWithText("On").performClick()
            waitForDescription("Lantern · acquired")

            compose.onNodeWithContentDescription("Checks").performClick()
            compose.onNodeWithContentDescription("Small Key Cache, Unavailable").assertIsDisplayed()
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Pack").performClick()
            compose.onNodeWithText("Next").performClick()
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithText("Expert").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Expert").assertIsDisplayed()
            compose.onNodeWithContentDescription("Checks").performClick()
            waitForDescription("Small Key Cache, Available")
            compose.onNodeWithContentDescription("Small Key Cache, Available").assertIsDisplayed()
        } finally {
            events.close()
        }
    }

    private fun waitForDescription(description: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
