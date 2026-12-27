package dev.nattle.waystone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.waystone.di.appModule
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.licenses.domain.OssLicenseGroup
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.NoOpPackageUpdateRepository
import dev.nattle.waystone.feature.tracker.domain.NoOpTrackerRuntimeDiagnostics
import dev.nattle.waystone.feature.tracker.domain.PackageUpdateRepository
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerAcceptanceReceipt
import dev.nattle.waystone.feature.tracker.domain.TrackerRuntimeDiagnostics
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.ui.ConnectedDisplayMode
import dev.nattle.waystone.feature.tracker.ui.SavedSessionActions
import dev.nattle.waystone.feature.tracker.ui.TrackerApp
import dev.nattle.waystone.feature.tracker.ui.TrackerPackageActions
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import kotlinx.coroutines.flow.Flow
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.dsl.koinConfiguration
import org.koin.dsl.module

@Composable
fun App(
    packageActions: TrackerPackageActions,
    packageUpdateRepository: PackageUpdateRepository = NoOpPackageUpdateRepository,
    trackerRuntimeDiagnostics: TrackerRuntimeDiagnostics = NoOpTrackerRuntimeDiagnostics,
    universalTrackerRuntimeFactory: UniversalTrackerJsonRuntimeFactory? = null,
    isUniversalTrackerSupported: Boolean = true,
    cachedPackageRepositories: Set<String> = emptySet(),
    downloadedPackages: List<DownloadedTrackerPackage> = emptyList(),
    platformEvents: Flow<TrackerViewEvent>,
    onTrackerEvent: (TrackerViewEvent) -> TrackerViewEvent? = { null },
    onAcceptedTrackerEvent: (TrackerAcceptanceReceipt) -> Unit = {},
    savedTrackerSessions: List<SavedTrackerSession> = emptyList(),
    activeSavedTrackerSessionId: String? = null,
    sessionActions: SavedSessionActions,
    isConnectedDisplayModeSupported: Boolean = false,
    initialThemeStyle: WaystoneThemeStyle = WaystoneThemeStyle.Sleek,
    initialThemeMode: WaystoneThemeMode = WaystoneThemeMode.System,
    onThemeStyleChanged: (WaystoneThemeStyle) -> Unit = {},
    onThemeModeChanged: (WaystoneThemeMode) -> Unit = {},
    initialConnectedDisplayMode: ConnectedDisplayMode = ConnectedDisplayMode.StayBright,
    onConnectionDisplayStateChanged: (Boolean, ConnectedDisplayMode) -> Unit = { _, _ -> },
    onDarkThemeChanged: (Boolean) -> Unit = {},
    showOnboardingOnLaunch: Boolean = false,
    onOnboardingDismissed: () -> Unit = {},
    appVersion: String = "",
    openSourceLicenseGroups: List<OssLicenseGroup> = emptyList(),
    onOpenSourceLicensesOpened: () -> Unit = {},
    openExternalUrl: (String) -> Unit,
    leaderboardState: GameLeaderboardState = GameLeaderboardState.Unavailable,
    onLeaderboardRefreshRequested: () -> Unit = {},
    initialLeaderboardContributionsEnabled: Boolean = true,
    onLeaderboardContributionsEnabledChanged: (Boolean) -> Unit = {},
    showSupportTipSetting: Boolean = false,
    supportTipOptions: List<SupportTipOption> = emptyList(),
    isSupportTipLoading: Boolean = false,
    onSupportTipSelected: (String) -> Unit = {},
) {
    KoinApplication(
        koinConfiguration {
            modules(
                appModule,
                module {
                    single<PackageUpdateRepository> { packageUpdateRepository }
                    single<TrackerRuntimeDiagnostics> { trackerRuntimeDiagnostics }
                    universalTrackerRuntimeFactory?.let { factory ->
                        single<UniversalTrackerJsonRuntimeFactory> { factory }
                    }
                },
            )
        }
    ) {
        val logger = koinInject<PopLogger>()
        var themeName by rememberSaveable { mutableStateOf(initialThemeStyle.name) }
        var themeModeName by rememberSaveable { mutableStateOf(initialThemeMode.name) }
        var connectedDisplayModeName by rememberSaveable {
            mutableStateOf(initialConnectedDisplayMode.name)
        }
        var leaderboardContributionsEnabled by rememberSaveable {
            mutableStateOf(initialLeaderboardContributionsEnabled)
        }
        val themeStyle =
            WaystoneThemeStyle.entries.firstOrNull { it.name == themeName }
                ?: WaystoneThemeStyle.Sleek
        val themeMode =
            WaystoneThemeMode.entries.firstOrNull { it.name == themeModeName }
                ?: WaystoneThemeMode.System
        val connectedDisplayMode =
            ConnectedDisplayMode.entries.firstOrNull { it.name == connectedDisplayModeName }
                ?: ConnectedDisplayMode.StayBright
        WaystoneTheme(
            style = themeStyle,
            mode = themeMode,
            onDarkThemeChanged = onDarkThemeChanged,
        ) {
            TrackerApp(
                themeStyle = themeStyle,
                themeMode = themeMode,
                onThemeStyleSelected = {
                    logger.info("Theme style selected: ${it.name}")
                    themeName = it.name
                    onThemeStyleChanged(it)
                },
                onThemeModeSelected = {
                    logger.info("Theme mode selected: ${it.name}")
                    themeModeName = it.name
                    onThemeModeChanged(it)
                },
                connectedDisplayMode = connectedDisplayMode,
                isConnectedDisplayModeSupported = isConnectedDisplayModeSupported,
                onConnectedDisplayModeSelected = {
                    logger.info("Connected display mode selected: ${it.name}")
                    connectedDisplayModeName = it.name
                },
                packageActions = packageActions,
                isUniversalTrackerSupported = isUniversalTrackerSupported,
                cachedPackageRepositories = cachedPackageRepositories,
                downloadedPackages = downloadedPackages,
                platformEvents = platformEvents,
                onTrackerEvent = onTrackerEvent,
                onAcceptedTrackerEvent = onAcceptedTrackerEvent,
                savedTrackerSessions = savedTrackerSessions,
                activeSavedTrackerSessionId = activeSavedTrackerSessionId,
                sessionActions = sessionActions,
                onConnectionDisplayStateChanged = onConnectionDisplayStateChanged,
                showOnboardingOnLaunch = showOnboardingOnLaunch,
                onOnboardingDismissed = onOnboardingDismissed,
                appVersion = appVersion,
                openSourceLicenseGroups = openSourceLicenseGroups,
                onOpenSourceLicensesOpened = onOpenSourceLicensesOpened,
                openExternalUrl = openExternalUrl,
                leaderboardState = leaderboardState,
                onLeaderboardRefreshRequested = onLeaderboardRefreshRequested,
                leaderboardContributionsEnabled = leaderboardContributionsEnabled,
                onLeaderboardContributionsEnabledChanged = {
                    leaderboardContributionsEnabled = it
                    onLeaderboardContributionsEnabledChanged(it)
                },
                showSupportTipSetting = showSupportTipSetting,
                supportTipOptions = supportTipOptions,
                isSupportTipLoading = isSupportTipLoading,
                onSupportTipSelected = onSupportTipSelected,
            )
        }
    }
}
