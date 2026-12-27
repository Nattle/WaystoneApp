package dev.nattle.waystone

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardEntry
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerConnectionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerImportViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapImageViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapOptionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerTextClientViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import dev.nattle.waystone.feature.tracker.ui.ConnectedDisplayMode
import dev.nattle.waystone.feature.tracker.ui.ConnectedTrackerScreen
import dev.nattle.waystone.feature.tracker.ui.LeaderboardSheet
import dev.nattle.waystone.feature.tracker.ui.TrackerScreen
import dev.nattle.waystone.feature.tracker.ui.TrackerSetupDestination
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.decodeToImageBitmap
import waystone.shared.generated.resources.Res

@Composable
internal fun StoreHome(showSettings: Boolean = false) {
    TrackerScreen(
        state = TrackerViewState(),
        onEvent = {},
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        onMapImageRequested = {},
        onItemImagesRequested = {},
        savedTrackerSessions = storeSavedSessions,
        initiallyShowHomeSettings = showSettings,
    )
}

@Composable
internal fun StoreTrackerSelection() =
    TrackerScreen(
        state =
            TrackerViewState(
                importState = TrackerImportViewState(trackerMode = TrackerMode.PopTracker)
            ),
        initialSetupDestination = TrackerSetupDestination.Tracker,
        onEvent = {},
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        onMapImageRequested = {},
        onItemImagesRequested = {},
        savedTrackerSessions = storeSavedSessions,
    )

@Composable
internal fun StoreDungeonMap(
    showTextClient: Boolean = false,
    showStoreMapSelector: Boolean = true,
) {
    val mapBytes = remember { runBlocking { Res.readBytes("drawable/testing_overworld.png") } }
    val decodedMapImage = remember(mapBytes) { mapBytes.decodeToImageBitmap() }
    Box(modifier = Modifier.fillMaxSize()) {
        ConnectedTrackerScreen(
            state =
                TrackerViewState(
                    contentState =
                        TrackerContentViewState(
                            title = "Google Approval Test".asUiText(),
                            body = "Dungeon map · 3 checks".asUiText(),
                            selectedMapName = "dungeon",
                            mapOptions =
                                listOf(
                                    TrackerMapOptionViewState(
                                        id = "overworld",
                                        label = "Overworld",
                                        name = "overworld",
                                    ),
                                    TrackerMapOptionViewState(
                                        id = "dungeon",
                                        label = "Dungeon",
                                        name = "dungeon",
                                        isSelected = true,
                                    ),
                                ),
                            // Supplying bytes makes this capture wait for neither file I/O nor a
                            // network load.
                            mapImage =
                                TrackerMapImageViewState(
                                    "dungeon",
                                    "maps/testing-overworld.png",
                                    mapBytes,
                                ),
                            markers =
                                listOf(
                                    TrackerMarkerViewState(
                                        "dungeon-key",
                                        "Big Key",
                                        560,
                                        460,
                                        TrackerCheckStateViewState.Available,
                                    )
                                ),
                            itemGroups =
                                listOf(
                                    TrackerItemGroupViewState(
                                        title = "Dungeon tracker".asUiText(),
                                        rows = listOf(googleTestItemViews),
                                    )
                                ),
                            checks = TrackerChecksViewState(totalCheckCount = 3),
                        ),
                    importState =
                        TrackerImportViewState(importedPackageName = "Google Approval Test"),
                    connectionState = TrackerConnectionViewState(isConnected = true),
                    textClientState =
                        if (showTextClient) screenshotTextClientState
                        else TrackerTextClientViewState(canSend = true),
                ),
            themeStyle = WaystoneThemeStyle.Sleek,
            themeMode = WaystoneThemeMode.Dark,
            onThemeStyleSelected = {},
            onThemeModeSelected = {},
            connectedDisplayMode = ConnectedDisplayMode.StayBright,
            isConnectedDisplayModeSupported = true,
            onConnectedDisplayModeSelected = {},
            onEvent = {},
            onExitRuntime = {},
            onMapImageRequested = {},
            onItemImagesRequested = {},
            showMapSelectorInNavigation = !showStoreMapSelector,
            initiallyShowTextClient = showTextClient,
            decodedMapImage = decodedMapImage,
        )
        if (showStoreMapSelector) {
            StoreMapSelectorOverlay(modifier = Modifier.align(Alignment.BottomStart))
        }
    }
}

@Composable
private fun StoreMapSelectorOverlay(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(start = 18.dp, bottom = 84.dp).width(210.dp),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("MAPS", style = androidx.compose.material3.MaterialTheme.typography.labelLarge)
            Text("Overworld", modifier = Modifier.padding(top = 8.dp))
            Text("●  Dungeon", modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun StoreLeaderboard() {
    Box(modifier = Modifier.fillMaxSize()) {
        StoreHome()
        Box(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.surface)
                    .padding(top = 20.dp)
        ) {
            LeaderboardSheet(
                state = GameLeaderboardState.Available(1_789_075_200_000, storeLeaderboardEntries),
                onRefresh = {},
            )
        }
    }
}

@Composable
internal fun StoreConfiguration() {
    TrackerScreen(
        state =
            TrackerViewState(
                importState = TrackerImportViewState(importedPackageName = "Google Approval Test"),
                connectionState = TrackerConnectionViewState(),
            ),
        initialSetupDestination = TrackerSetupDestination.Connection,
        onEvent = {},
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        onMapImageRequested = {},
        onItemImagesRequested = {},
        savedTrackerSessions = storeSavedSessions,
    )
}

private val storeSavedSessions =
    listOf(
        storeSavedSession("celeste", "Celeste mountain run", "Celeste"),
        storeSavedSession("tunic", "TUNIC co-op", "TUNIC"),
        storeSavedSession("hades", "Hades escape", "Hades"),
        storeSavedSession("balatro", "Balatro cards", "Balatro"),
        storeSavedSession("stardew", "Stardew Valley farm", "Stardew Valley"),
    )

private val storeLeaderboardEntries =
    listOf(
        GameLeaderboardEntry("tunic", "TUNIC", 92),
        GameLeaderboardEntry("celeste", "Celeste", 64),
        GameLeaderboardEntry("hades", "Hades", 37),
        GameLeaderboardEntry("balatro", "Balatro", 18),
    )

private fun storeSavedSession(id: String, displayName: String, gameName: String) =
    SavedTrackerSession(
        id = id,
        displayName = displayName,
        server = "archipelago.gg",
        port = "38281",
        username = "Waystone",
        trackerMode = TrackerMode.PopTracker,
        gameName = gameName,
        packageName = "$gameName Tracker",
        lastUsedEpochMillis = 1_789_075_200_000,
    )
