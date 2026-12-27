package dev.nattle.waystone

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode

@PreviewTest
@Preview(name = "Settings outside game", widthDp = 360, heightDp = 640)
@Composable
fun outOfGameSettings() = ScreenshotSurface {
    OutOfGameSettingsScreenshotContent()
}

@PreviewTest
@Preview(name = "Game selection", widthDp = 360, heightDp = 640)
@Composable
fun gameFirstTrackerSetup() = ScreenshotSurface {
    GameFirstTrackerSetupScreenshotContent()
}

@PreviewTest
@Preview(name = "Celeste PopTracker choice", widthDp = 360, heightDp = 640)
@Composable
fun celestePopTrackerChoice() = ScreenshotSurface {
    CelestePopTrackerChoiceScreenshotContent()
}

@PreviewTest
@Preview(name = "Cached tracker choice", widthDp = 360, heightDp = 640)
@Composable
fun cachedTrackerChoice() = ScreenshotSurface {
    CachedTrackerChoiceScreenshotContent()
}

@PreviewTest
@Preview(name = "2048 APWorld choice", widthDp = 360, heightDp = 640)
@Composable
fun world2048ApworldChoice() = ScreenshotSurface {
    World2048ApworldChoiceScreenshotContent()
}

@PreviewTest
@Preview(name = "TUNIC tracker choices", widthDp = 360, heightDp = 640)
@Composable
fun tunicTrackerChoices() = ScreenshotSurface {
    TunicTrackerChoicesScreenshotContent()
}

@PreviewTest
@Preview(name = "Server setup after package load", widthDp = 360, heightDp = 640)
@Composable
fun serverSetupAfterPackageLoad() = ScreenshotSurface {
    ServerSetupAfterPackageLoadScreenshotContent()
}

@PreviewTest
@Preview(name = "Server connection", widthDp = 360, heightDp = 640)
@Composable
fun serverConnection() = ScreenshotSurface {
    ServerConnectionScreenshotContent()
}

@PreviewTest
@Preview(name = "Saved tracker sessions", widthDp = 360, heightDp = 640)
@Composable
fun savedTrackerSessions() = ScreenshotSurface {
    SavedTrackerSessionsScreenshotContent()
}

@PreviewTest
@Preview(name = "Google test map", widthDp = 360, heightDp = 640)
@Composable
fun googleTestMap() = ScreenshotSurface {
    GoogleTestMapScreenshotContent()
}

@PreviewTest
@Preview(name = "Google test checks", widthDp = 360, heightDp = 640)
@Composable
fun googleTestChecks() = ScreenshotSurface {
    GoogleTestChecksScreenshotContent()
}

@PreviewTest
@Preview(name = "Entrance tracking", widthDp = 360, heightDp = 640)
@Composable
fun entranceTracking() = ScreenshotSurface {
    EntranceTrackingScreenshotContent()
}

@PreviewTest
@Preview(name = "Google test items", widthDp = 360, heightDp = 640)
@Composable
fun googleTestItems() = ScreenshotSurface {
    GoogleTestItemsScreenshotContent()
}

@PreviewTest
@Preview(name = "Google test pack settings", widthDp = 360, heightDp = 640)
@Composable
fun googleTestPackSettings() = ScreenshotSurface {
    GoogleTestPackSettingsScreenshotContent()
}

@PreviewTest
@Preview(name = "Text client", widthDp = 360, heightDp = 640)
@Composable
fun textClient() = ScreenshotSurface {
    TextClientScreenshotContent()
}

@PreviewTest
@Preview(name = "Popular games leaderboard", widthDp = 360, heightDp = 640)
@Composable
fun popularGamesLeaderboard() = ScreenshotSurface {
    PopularGamesLeaderboardScreenshotContent()
}

@PreviewTest
@Preview(name = "Store home 1080x2400", device = "spec:width=1080px,height=2400px,dpi=420")
@Composable
fun storeHome1080x2400() = StorePreviewSurface {
    StoreHome()
}

@PreviewTest
@Preview(name = "Store home 1242x2688", device = "spec:width=1242px,height=2688px,dpi=440")
@Composable
fun storeHome1242x2688() = StorePreviewSurface {
    StoreHome()
}

@PreviewTest
@Preview(
    name = "Store tracker selection 1080x2400",
    device = "spec:width=1080px,height=2400px,dpi=420",
)
@Composable
fun storeTrackerSelection1080x2400() = StorePreviewSurface {
    StoreTrackerSelection()
}

@PreviewTest
@Preview(
    name = "Store tracker selection 1242x2688",
    device = "spec:width=1242px,height=2688px,dpi=440",
)
@Composable
fun storeTrackerSelection1242x2688() = StorePreviewSurface {
    StoreTrackerSelection()
}

@PreviewTest
@Preview(name = "Store dungeon map 1080x2400", device = "spec:width=1080px,height=2400px,dpi=420")
@Composable
fun storeDungeonMap1080x2400() = StorePreviewSurface {
    StoreDungeonMap()
}

@PreviewTest
@Preview(name = "Store dungeon map 1242x2688", device = "spec:width=1242px,height=2688px,dpi=440")
@Composable
fun storeDungeonMap1242x2688() = StorePreviewSurface {
    StoreDungeonMap()
}

@PreviewTest
@Preview(name = "Store leaderboard 1080x2400", device = "spec:width=1080px,height=2400px,dpi=420")
@Composable
fun storeLeaderboard1080x2400() = StorePreviewSurface {
    StoreLeaderboard()
}

@PreviewTest
@Preview(name = "Store leaderboard 1242x2688", device = "spec:width=1242px,height=2688px,dpi=440")
@Composable
fun storeLeaderboard1242x2688() = StorePreviewSurface {
    StoreLeaderboard()
}

@PreviewTest
@Preview(
    name = "Store configuration light 1080x2400",
    device = "spec:width=1080px,height=2400px,dpi=420",
)
@Composable
fun storeConfigurationLight1080x2400() =
    StorePreviewSurface(mode = WaystoneThemeMode.Light) {
        StoreConfiguration()
    }

@PreviewTest
@Preview(
    name = "Store configuration light 1242x2688",
    device = "spec:width=1242px,height=2688px,dpi=440",
)
@Composable
fun storeConfigurationLight1242x2688() =
    StorePreviewSurface(mode = WaystoneThemeMode.Light) {
        StoreConfiguration()
    }

@PreviewTest
@Preview(
    name = "Store configuration dark 1080x2400",
    device = "spec:width=1080px,height=2400px,dpi=420",
)
@Composable
fun storeConfigurationDark1080x2400() =
    StorePreviewSurface(mode = WaystoneThemeMode.Dark) {
        StoreConfiguration()
    }

@PreviewTest
@Preview(
    name = "Store configuration dark 1242x2688",
    device = "spec:width=1242px,height=2688px,dpi=440",
)
@Composable
fun storeConfigurationDark1242x2688() =
    StorePreviewSurface(mode = WaystoneThemeMode.Dark) {
        StoreConfiguration()
    }

@PreviewTest
@Preview(name = "Store full map 1800x1800", device = "spec:width=1800px,height=1800px,dpi=320")
@Composable
fun storeWideMapSquare() = StorePreviewSurface {
    StoreDungeonMap(showStoreMapSelector = false)
}

@PreviewTest
@Preview(
    name = "Store map and text client 1800x1800",
    device = "spec:width=1800px,height=1800px,dpi=320",
)
@Composable
fun storeWideMapTextClientSquare() = StorePreviewSurface {
    StoreDungeonMap(showTextClient = true, showStoreMapSelector = false)
}

@PreviewTest
@Preview(
    name = "Store saved slots and settings 1800x1800",
    device = "spec:width=1800px,height=1800px,dpi=320",
)
@Composable
fun storeWideHomeSettingsSquare() = StorePreviewSurface {
    StoreHome(showSettings = true)
}

@PreviewTest
@Preview(name = "Store full map 1920x1440", device = "spec:width=1920px,height=1440px,dpi=320")
@Composable
fun storeWideMapLandscape() = StorePreviewSurface {
    StoreDungeonMap(showStoreMapSelector = false)
}

@PreviewTest
@Preview(
    name = "Store map and text client 1920x1440",
    device = "spec:width=1920px,height=1440px,dpi=320",
)
@Composable
fun storeWideMapTextClientLandscape() = StorePreviewSurface {
    StoreDungeonMap(showTextClient = true, showStoreMapSelector = false)
}

@PreviewTest
@Preview(
    name = "Store saved slots and settings 1920x1440",
    device = "spec:width=1920px,height=1440px,dpi=320",
)
@Composable
fun storeWideHomeSettingsLandscape() = StorePreviewSurface {
    StoreHome(showSettings = true)
}
