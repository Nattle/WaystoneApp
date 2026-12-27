package dev.nattle.waystone

import androidx.compose.runtime.Composable
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerCatalog
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerConnectionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerImportViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerVariantViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import dev.nattle.waystone.feature.tracker.ui.ConnectedDisplayMode
import dev.nattle.waystone.feature.tracker.ui.ConnectionPanel
import dev.nattle.waystone.feature.tracker.ui.HomeSettingsPanel
import dev.nattle.waystone.feature.tracker.ui.PackageImportScreen
import dev.nattle.waystone.feature.tracker.ui.TrackerScreen
import dev.nattle.waystone.feature.tracker.ui.TrackerSetupDestination
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle

@Composable
internal fun OutOfGameSettingsScreenshotContent() {
    HomeSettingsPanel(
        themeStyle = WaystoneThemeStyle.Sleek,
        themeMode = WaystoneThemeMode.Dark,
        onThemeStyleSelected = {},
        onThemeModeSelected = {},
        connectedDisplayMode = ConnectedDisplayMode.StayBright,
        isConnectedDisplayModeSupported = true,
        onConnectedDisplayModeSelected = {},
        leaderboardContributionsEnabled = true,
        onLeaderboardContributionsEnabledChanged = {},
    )
}

@Composable
internal fun GameFirstTrackerSetupScreenshotContent() {
    PackageImportScreen(
        state = TrackerImportViewState(),
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
    )
}

@Composable
internal fun CelestePopTrackerChoiceScreenshotContent() {
    PackageImportScreen(
        state = TrackerImportViewState(),
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        initialGameName = "Celeste (Open World)",
    )
}

@Composable
internal fun CachedTrackerChoiceScreenshotContent() {
    val celesteSource =
        GameTrackerCatalog.entries.first { it.repository == "seto10987/Celeste-AP-Tracker" }
    val cachedPackage =
        DownloadedTrackerPackage(
            id = "/packages/celeste.zip",
            displayName = "celeste.zip",
            sizeBytes = 1024,
            repository = celesteSource.packageId,
        )
    PackageImportScreen(
        state = TrackerImportViewState(),
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        cachedPackageRepositories = setOf(celesteSource.packageId),
        downloadedPackages = listOf(cachedPackage),
        initialGameName = celesteSource.gameName,
    )
}

@Composable
internal fun World2048ApworldChoiceScreenshotContent() {
    PackageImportScreen(
        state = TrackerImportViewState(),
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        initialGameName = "2048",
    )
}

@Composable
internal fun TunicTrackerChoicesScreenshotContent() {
    PackageImportScreen(
        state = TrackerImportViewState(),
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        initialGameName = "TUNIC",
    )
}

@Composable
internal fun ServerSetupAfterPackageLoadScreenshotContent() {
    TrackerScreen(
        state =
            TrackerViewState(
                importState =
                    TrackerImportViewState(
                        importedPackageName = "TUNIC",
                        trackerMode = TrackerMode.PopTracker,
                        variants =
                            listOf(
                                TrackerVariantViewState("standard", "Standard"),
                                TrackerVariantViewState("keysanity", "Keysanity"),
                            ),
                        selectedVariantUid = "standard",
                    ),
                connectionState =
                    TrackerConnectionViewState(
                        body = "Enter your Archipelago room details.".asUiText(),
                        server = "archipelago.gg",
                        port = "38281",
                        slot = "Player",
                    ),
            ),
        onEvent = {},
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        onMapImageRequested = {},
        onItemImagesRequested = {},
        initialSetupDestination = TrackerSetupDestination.Connection,
    )
}

@Composable
internal fun ServerConnectionScreenshotContent() {
    ConnectionPanel(
        state =
            TrackerConnectionViewState(
                body = "Connect Google Approval Test to preview a live tracker.".asUiText(),
                server = "archipelago.gg",
                port = "38281",
                slot = "google-test",
                password = "google-?-test-42",
            ),
        onServerChanged = {},
        onServerProtocolChanged = {},
        onPortChanged = {},
        onSlotChanged = {},
        onPasswordChanged = {},
        onConnectionAction = {},
    )
}

@Composable
internal fun SavedTrackerSessionsScreenshotContent() {
    TrackerScreen(
        state = TrackerViewState(),
        onEvent = {},
        onImportPackageRequested = {},
        onDownloadPackageRequested = {},
        onMapImageRequested = {},
        onItemImagesRequested = {},
        savedTrackerSessions =
            listOf(
                SavedTrackerSession(
                    id = "celeste",
                    displayName = "Celeste 2026-09-10",
                    server = "archipelago.gg",
                    port = "38281",
                    username = "Natalie",
                    trackerMode = TrackerMode.PopTracker,
                    gameName = "Celeste",
                    packageName = "Celeste AP Tracker",
                    lastUsedEpochMillis = 1_789_075_200_000,
                ),
                SavedTrackerSession(
                    id = "tunic",
                    displayName = "TUNIC co-op",
                    server = "archipelago.gg",
                    port = "38281",
                    username = "Alex",
                    trackerMode = TrackerMode.PopTracker,
                    gameName = "TUNIC",
                    packageName = "TUNIC Tracker",
                    lastUsedEpochMillis = 1_789_072_800_000,
                ),
                SavedTrackerSession(
                    id = "text-client",
                    displayName = "Community room",
                    server = "archipelago.gg",
                    port = "38281",
                    username = "Natalie",
                    trackerMode = TrackerMode.TextClientOnly,
                    lastUsedEpochMillis = 1_789_068_400_000,
                ),
            ),
        activeSavedTrackerSessionId = "celeste",
    )
}
