package dev.nattle.waystone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.packsanity.runtime.AndroidUniversalTrackerJsonRuntime
import dev.nattle.waystone.core.files.AndroidFileStore
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionController
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.ui.PackageLoadJob
import dev.nattle.waystone.feature.tracker.ui.SavedSessionActions
import dev.nattle.waystone.feature.tracker.ui.TrackerEventQueue
import dev.nattle.waystone.feature.tracker.ui.TrackerPackageActions
import kotlinx.coroutines.launch

internal class WaystoneAppCoordinator(private val activity: ComponentActivity) {
    private val applicationContext
        get() = activity.applicationContext

    private val lifecycleScope
        get() = activity.lifecycleScope

    private val trackerRuntimeDiagnostics by lazy { AndroidTrackerRuntimeDiagnostics() }
    private val savedSession by lazy {
        SavedTrackerSessionStore(
            preferences = activity.getSharedPreferences("tracker-session", Context.MODE_PRIVATE),
            passwordPreferences = openTrackerPasswordPreferences(applicationContext),
        )
    }
    private val displayController by lazy { AndroidDisplayController(activity) }
    private val leaderboardController by lazy {
        AndroidLeaderboardController(applicationContext, lifecycleScope)
    }
    private lateinit var sessionController: TrackerSessionController
    private val packageController by lazy {
        val githubCache =
            activity.getSharedPreferences(
                "github-tracker-download-cache",
                Context.MODE_PRIVATE,
            )
        val packageStore =
            DownloadedTrackerPackageStore(
                filesDir = activity.filesDir,
                githubCachePreferences = githubCache,
                savedSession = savedSession,
            )
        val fileStore = AndroidFileStore(applicationContext)
        AndroidTrackerPackageController(
            context = applicationContext,
            contentResolver = activity.contentResolver,
            fileStore = fileStore,
            savedSession = savedSession,
            loader = AndroidTrackerPackageLoader(fileStore.userOverrideRoot),
            store = packageStore,
            httpClient =
                AndroidPackageHttpClient(
                    activity.getSharedPreferences(
                        "package-update-trust",
                        Context.MODE_PRIVATE,
                    )
                ),
            onPackageUpdated = { sessionController.resetActiveSession() },
        )
    }
    private val savedSessionNavigation by lazy {
        AndroidSavedSessionNavigation(
            savedSession = savedSession,
            packageController = packageController,
            savedTrackerSessions = { savedTrackerSessions },
            cancelPackageLoads = packageLoad::cancel,
            launchPackageLoad = packageLoad::start,
            emitEvents = eventQueue::sendAll,
            refreshSavedSessions = ::refreshSavedSessions,
        )
    }
    private val onboardingPreferences by lazy {
        activity.getSharedPreferences("onboarding", Context.MODE_PRIVATE)
    }
    private val openSourceLicenseGroups by lazy { applicationContext.openSourceLicenseGroups() }
    private var onPackageImportResult: ((Result<ImportedTrackerPackage>) -> Unit)? = null
    private val packageLoad by lazy { PackageLoadJob(lifecycleScope) }
    private val eventQueue = TrackerEventQueue()
    private var savedTrackerSessions by mutableStateOf(emptyList<SavedTrackerSession>())
    private var activeSavedTrackerSessionId by mutableStateOf<String?>(null)
    private var supportTipOptions by mutableStateOf(emptyList<SupportTipOption>())
    private var isSupportTipLoading by mutableStateOf(true)
    private val supportTipBillingController by lazy {
        AndroidSupportTipBillingController(activity) { isLoading, options ->
            isSupportTipLoading = isLoading
            supportTipOptions = options
        }
    }
    private val packagePicker =
        activity.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                importPackage(uri)
            } else {
                onPackageImportResult?.invoke(
                    Result.failure(IllegalStateException("Package selection canceled"))
                )
                onPackageImportResult = null
            }
        }
    private val localNetworkPermissionLauncher =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                Log.i(TAG, "Local network access granted")
            } else {
                Log.w(TAG, "Local network access denied; LAN server connections will not work")
            }
        }

    fun onCreate() {
        // Android 15 enforces edge-to-edge for our target SDK. The compatibility helper
        // configures older releases, but itself calls deprecated bar APIs on Android 15.
        if (Build.VERSION.SDK_INT < 35) {
            WindowCompat.enableEdgeToEdge(activity.window)
            if (Build.VERSION.SDK_INT >= 29) {
                @Suppress("DEPRECATION")
                activity.window.isNavigationBarContrastEnforced = true
            }
        }
        requestLocalNetworkPermissionIfNeeded()
        displayController.initialize()
        leaderboardController.initialize()
        supportTipBillingController.refresh()
        sessionController =
            TrackerSessionController(
                savedSession = savedSession,
                loadedPackage = { packageController.currentLoadedPackage },
                catalogSource = packageController::sourceForCurrentPackage,
                onReset = leaderboardController::resetConnectedSession,
                onConnected = leaderboardController::recordGameStarted,
                onSavedSessionsChanged = ::refreshSavedSessions,
            )

        refreshSavedSessions()

        eventQueue.sendAll(savedSession.restoreFieldEvents())
        packageController.onPackageLoadProgress = ::emitPackageLoadProgress
        packageController.refreshInventory()
        lifecycleScope.launch { packageController.deduplicateDownloads() }

        activity.setContent {
            App(
                packageActions =
                    TrackerPackageActions(
                        pickArchive = { onResult ->
                            onPackageImportResult = onResult
                            packagePicker.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/octet-stream",
                                    "application/x-zip-compressed",
                                    "application/vnd.archipelago.apworld",
                                )
                            )
                        },
                        cancel = {
                            onPackageImportResult = null
                            packageLoad.cancel()
                        },
                        download = { source, onResult ->
                            packageLoad.start {
                                val result = packageController.downloadLatestGithubPackage(source)
                                packageController.refreshInventory()
                                onResult(result)
                            }
                        },
                        requestReview = packageController::review,
                        delete = { downloadedPackage ->
                            lifecycleScope.launch {
                                packageController.deleteDownloadedPackage(downloadedPackage)
                            }
                        },
                        loadImage = packageController::loadMapImage,
                        loadVariant = packageController::selectVariant,
                    ),
                packageUpdateRepository = packageController.updateRepository,
                trackerRuntimeDiagnostics = trackerRuntimeDiagnostics,
                universalTrackerRuntimeFactory =
                    UniversalTrackerJsonRuntimeFactory {
                        AndroidUniversalTrackerJsonRuntime.fromAssets(applicationContext)
                    },
                cachedPackageRepositories = packageController.cachedPackageRepositories,
                downloadedPackages = packageController.downloadedPackages,
                platformEvents = eventQueue.events,
                onTrackerEvent = sessionController::handle,
                onAcceptedTrackerEvent = sessionController::handleAccepted,
                savedTrackerSessions = savedTrackerSessions,
                activeSavedTrackerSessionId = activeSavedTrackerSessionId,
                sessionActions =
                    SavedSessionActions(
                        open = { id ->
                            savedSessionNavigation.selectSavedTrackerSession(id)
                        },
                        connect = { id, port ->
                            savedSessionNavigation.selectSavedTrackerSession(
                                id,
                                port,
                                connect = true,
                            )
                        },
                        create = savedSessionNavigation::beginNewTrackerSession,
                        rename = { id, name ->
                            if (savedSession.renameSavedSession(id, name)) refreshSavedSessions()
                        },
                        delete = { id ->
                            if (savedSession.deleteSavedSession(id)) {
                                if (activeSavedTrackerSessionId == id)
                                    savedSessionNavigation.beginNewTrackerSession()
                                refreshSavedSessions()
                            }
                        },
                        save = { connection ->
                            savedSession.saveActiveSession(
                                gameName = packageController.currentLoadedPackage?.pack?.gameName,
                                connection = connection,
                            )
                            refreshSavedSessions()
                        },
                    ),
                isConnectedDisplayModeSupported = true,
                initialThemeStyle = displayController.themeStyle,
                initialThemeMode = displayController.themeMode,
                onThemeStyleChanged = displayController::setThemeStyle,
                onThemeModeChanged = displayController::setThemeMode,
                initialConnectedDisplayMode = displayController.connectedDisplayMode,
                onConnectionDisplayStateChanged = displayController::setConnectionDisplayState,
                onDarkThemeChanged = displayController::setDarkTheme,
                showOnboardingOnLaunch =
                    !onboardingPreferences.getBoolean(ONBOARDING_DISMISSED_KEY, false),
                onOnboardingDismissed = ::markOnboardingDismissed,
                appVersion =
                    "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                openSourceLicenseGroups = openSourceLicenseGroups,
                onOpenSourceLicensesOpened = {
                    Log.i(TAG, "Opening open source license notice")
                },
                openExternalUrl = ::openExternalUrl,
                leaderboardState = leaderboardController.state,
                onLeaderboardRefreshRequested = leaderboardController::refresh,
                initialLeaderboardContributionsEnabled = leaderboardController.contributionsEnabled,
                onLeaderboardContributionsEnabledChanged =
                    leaderboardController::setContributionsEnabled,
                showSupportTipSetting = BuildConfig.GOOGLE_PLAY_SERVICES,
                supportTipOptions = supportTipOptions,
                isSupportTipLoading = isSupportTipLoading,
                onSupportTipSelected = supportTipBillingController::launchTip,
            )
        }
    }

    fun onStart() {
        eventQueue.send(TrackerViewEvent.AppForegrounded)
        displayController.onStart()
        supportTipBillingController.refresh()
    }

    fun onStop() {
        eventQueue.send(TrackerViewEvent.AppBackgrounded)
        displayController.onStop()
    }

    fun onDestroy() {
        packageLoad.cancel()
        eventQueue.close()
        supportTipBillingController.close()
        packageController.close()
    }

    private fun importPackage(uri: Uri) {
        val onResult = onPackageImportResult ?: return
        packageLoad.start {
            val result = packageController.importPackage(uri)
            onResult(result)
            onPackageImportResult = null
        }
    }

    private fun emitPackageLoadProgress(progress: PackageLoadProgress) {
        lifecycleScope.launch {
            eventQueue.send(TrackerViewEvent.PackageLoadProgressChanged(progress))
        }
    }

    private fun refreshSavedSessions() {
        savedTrackerSessions = savedSession.savedSessions()
        activeSavedTrackerSessionId = savedSession.activeSavedSessionId()
    }

    private fun openExternalUrl(url: String) {
        Log.i(TAG, "Opening external URL: $url")
        activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }

    private fun requestLocalNetworkPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 37) return
        if (
            ContextCompat.checkSelfPermission(
                activity,
                android.Manifest.permission.ACCESS_LOCAL_NETWORK,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "Local network access already granted")
            return
        }
        Log.i(TAG, "Requesting local network access for LAN server connections")
        localNetworkPermissionLauncher.launch(android.Manifest.permission.ACCESS_LOCAL_NETWORK)
    }

    private fun markOnboardingDismissed() {
        onboardingPreferences.edit { putBoolean(ONBOARDING_DISMISSED_KEY, true) }
        Log.i(TAG, "First-run onboarding dismissed")
    }

    private companion object {
        const val TAG = "Waystone"
        const val ONBOARDING_DISMISSED_KEY = "onboarding-dismissed"
    }
}
