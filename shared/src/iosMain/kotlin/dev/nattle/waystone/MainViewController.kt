package dev.nattle.waystone

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.packsanity.runtime.IosUniversalTrackerJsonRuntime
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardInteractor
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardReducer
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardRepository
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.leaderboard.domain.anonymousRunKey
import dev.nattle.waystone.feature.licenses.domain.bundledArchipelagoLicense
import dev.nattle.waystone.feature.licenses.domain.iosOpenSourceLicenseGroups
import dev.nattle.waystone.feature.licenses.domain.iosUniversalTrackerLicenseGroups
import dev.nattle.waystone.feature.packagecatalog.domain.PackageReview
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionController
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.ui.PackageLoadJob
import dev.nattle.waystone.feature.tracker.ui.SavedSessionActions
import dev.nattle.waystone.feature.tracker.ui.TrackerEventQueue
import dev.nattle.waystone.feature.tracker.ui.TrackerPackageActions
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSLog
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController

fun MainViewController(leaderboardRepository: GameLeaderboardRepository): UIViewController {
    val coroutineScope = MainScope()
    val packageLoader = IosPackageLoader()
    val preferences = IosAppPreferences()
    val savedSession = IosTrackerSessionStore()
    val leaderboardInteractor = GameLeaderboardInteractor(leaderboardRepository)
    val leaderboardReducer = GameLeaderboardReducer()
    var cachedPackageRepositories by mutableStateOf(packageLoader.cachedGithubRepositories())
    var downloadedPackages by mutableStateOf(packageLoader.downloadedPackages())
    var leaderboardState by mutableStateOf<GameLeaderboardState>(GameLeaderboardState.Unavailable)
    var leaderboardContributionsEnabled = preferences.areLeaderboardContributionsEnabled()
    var loggedGameSessionKey: String? = null
    var retainedPickerDelegate: ZipDocumentPickerDelegate? = null
    val eventQueue = TrackerEventQueue()
    eventQueue.sendAll(savedSession.restoreFieldEvents())
    var savedTrackerSessions by mutableStateOf(savedSession.savedSessions())
    var activeSavedTrackerSessionId by mutableStateOf(savedSession.activeSavedSessionId())
    val packageLoad = PackageLoadJob(coroutineScope)
    lateinit var viewController: UIViewController

    fun refreshSavedSessions() {
        savedTrackerSessions = savedSession.savedSessions()
        activeSavedTrackerSessionId = savedSession.activeSavedSessionId()
    }

    val sessionController =
        TrackerSessionController(
            savedSession,
            loadedPackage = { packageLoader.currentLoadedPackage },
            catalogSource = { packageLoader.currentCatalogSource },
            onSavedSessionsChanged = ::refreshSavedSessions,
        )

    packageLoader.onPackageLoadProgress = { progress ->
        coroutineScope.launch {
            eventQueue.send(TrackerViewEvent.PackageLoadProgressChanged(progress))
        }
    }

    fun restoreCurrentPackage(connectAfterLoad: Boolean = false) {
        val ref = savedSession.restorePackageRef() ?: return
        val packageExists = FileSystem.SYSTEM.exists(requireNotNull(ref.platformPath).toPath())
        if (!packageExists && connectAfterLoad) {
            val mode =
                savedTrackerSessions
                    .firstOrNull { it.id == activeSavedTrackerSessionId }
                    ?.trackerMode ?: TrackerMode.PopTracker
            val source =
                packageLoader.sourceForPackage(ref)
                    ?: packageLoader.sourceForPackageId(
                        savedSession.restorePackageDownloadSourceId()
                    )
                    ?: packageLoader.sourceForGameName(savedSession.restorePackageGameName(), mode)
            if (source == null) {
                eventQueue.send(
                    TrackerViewEvent.StartupErrorObserved(
                        "This saved slot needs its tracker package selected again."
                    )
                )
                NSLog(
                    "Waystone: saved tracker package ${ref.displayName} has no downloadable source"
                )
                return
            }
            eventQueue.send(TrackerViewEvent.SavedSessionPackageDownloadStarted(ref.displayName))
            packageLoad.start {
                packageLoader
                    .downloadLatestGithubPackage(source)
                    .fold(
                        onSuccess = {
                            eventQueue.send(TrackerViewEvent.PackageImportCompleted(it))
                            eventQueue.send(TrackerViewEvent.ConnectClicked)
                        },
                        onFailure = { error ->
                            eventQueue.send(
                                TrackerViewEvent.StartupErrorObserved(
                                    "Could not download ${ref.displayName}. Try connecting again."
                                )
                            )
                            NSLog(
                                "Waystone: could not redownload ${source.repository}: ${error.message}"
                            )
                        },
                    )
                cachedPackageRepositories = packageLoader.cachedGithubRepositories()
                downloadedPackages = packageLoader.downloadedPackages()
            }
            return
        }
        if (!packageExists) {
            // Keep the source metadata intact: selecting the saved slot to inspect it must not
            // prevent the later reconnect action from recovering a deleted catalog download.
            NSLog("Waystone: saved tracker package ${ref.displayName} is unavailable")
            eventQueue.send(
                TrackerViewEvent.StartupErrorObserved(
                    "This saved slot needs its tracker package selected again."
                )
            )
            return
        }
        eventQueue.send(TrackerViewEvent.PackageImportStarted(ref.displayName))
        packageLoad.start {
            val source =
                packageLoader.sourceForPackageId(savedSession.restorePackageDownloadSourceId())
                    ?: packageLoader.sourceForPackage(ref)
            packageLoader
                .restorePackage(ref, savedSession.restoreVariantUid(), source)
                .fold(
                    onSuccess = {
                        eventQueue.send(TrackerViewEvent.PackageImportCompleted(it))
                        if (connectAfterLoad) eventQueue.send(TrackerViewEvent.ConnectClicked)
                    },
                    onFailure = { error ->
                        savedSession.clearPackage()
                        eventQueue.send(
                            TrackerViewEvent.StartupErrorObserved(
                                "Could not reload ${ref.displayName}. Select the pack again."
                            )
                        )
                        NSLog(
                            "Waystone: saved tracker package could not be restored: ${error.message}"
                        )
                    },
                )
        }
    }

    fun selectSavedTrackerSession(
        id: String,
        port: String? = null,
        connect: Boolean = false,
    ): Boolean {
        packageLoad.cancel()
        packageLoader.clearLoadedPackage()
        val events = savedSession.selectSavedSession(id, port) ?: return false
        eventQueue.sendAll(events)
        refreshSavedSessions()
        if (connect) NSLog("Waystone: reconnecting saved tracker session $id")
        if (savedSession.restorePackageRef() != null) {
            restoreCurrentPackage(connectAfterLoad = connect)
        } else if (connect) {
            val selectedSession = savedTrackerSessions.firstOrNull { it.id == id }
            if (selectedSession?.trackerMode == TrackerMode.TextClientOnly) {
                eventQueue.send(TrackerViewEvent.ConnectClicked)
            } else {
                eventQueue.send(
                    TrackerViewEvent.StartupErrorObserved(
                        "This saved slot needs its tracker package selected again."
                    )
                )
                NSLog("Waystone: saved tracker session $id has no restorable tracker package")
                return false
            }
        }
        return true
    }

    fun beginNewTrackerSession() {
        packageLoad.cancel()
        packageLoader.clearLoadedPackage()
        eventQueue.sendAll(savedSession.beginNewSession())
        refreshSavedSessions()
    }

    viewController = ComposeUIViewController {
        App(
            trackerRuntimeDiagnostics = IosTrackerRuntimeDiagnostics,
            universalTrackerRuntimeFactory =
                UniversalTrackerJsonRuntimeFactory {
                    IosUniversalTrackerJsonRuntime.fromMainBundle()
                },
            packageActions =
                TrackerPackageActions(
                    pickArchive = { onResult ->
                        val pickerDelegate =
                            ZipDocumentPickerDelegate(
                                onSelected = { url ->
                                    retainedPickerDelegate = null
                                    packageLoad.start { onResult(packageLoader.importPackage(url)) }
                                },
                                onCancelled = {
                                    retainedPickerDelegate = null
                                    onResult(
                                        Result.failure(
                                            IllegalStateException("Package selection canceled")
                                        )
                                    )
                                },
                            )
                        retainedPickerDelegate = pickerDelegate
                        val picker =
                            UIDocumentPickerViewController(
                                    documentTypes = listOf("public.zip-archive", "public.data"),
                                    inMode = UIDocumentPickerMode.UIDocumentPickerModeOpen,
                                )
                                .apply {
                                    delegate = pickerDelegate
                                    allowsMultipleSelection = false
                                }
                        viewController.presentViewController(
                            picker,
                            animated = true,
                            completion = null,
                        )
                    },
                    cancel = {
                        retainedPickerDelegate = null
                        packageLoad.cancel()
                    },
                    download = { source, onResult ->
                        packageLoad.start {
                            val result = packageLoader.downloadLatestGithubPackage(source)
                            cachedPackageRepositories = packageLoader.cachedGithubRepositories()
                            downloadedPackages = packageLoader.downloadedPackages()
                            onResult(result)
                        }
                    },
                    requestReview = { source ->
                        if (source.isBundled)
                            PackageReview(source, runCatching { bundledArchipelagoLicense() })
                        else packageLoader.review(source)
                    },
                    delete = { downloadedPackage ->
                        packageLoader.deleteDownloadedPackage(downloadedPackage)
                        cachedPackageRepositories = packageLoader.cachedGithubRepositories()
                        downloadedPackages = packageLoader.downloadedPackages()
                    },
                    loadImage = packageLoader::loadMapImage,
                    loadVariant = packageLoader::selectVariant,
                ),
            cachedPackageRepositories = cachedPackageRepositories,
            downloadedPackages = downloadedPackages,
            platformEvents = eventQueue.events,
            savedTrackerSessions = savedTrackerSessions,
            activeSavedTrackerSessionId = activeSavedTrackerSessionId,
            sessionActions =
                SavedSessionActions(
                    open = { id -> selectSavedTrackerSession(id) },
                    connect = { id, port ->
                        selectSavedTrackerSession(id, port, connect = true)
                    },
                    create = ::beginNewTrackerSession,
                    rename = { id, name ->
                        if (savedSession.renameSavedSession(id, name)) refreshSavedSessions()
                    },
                    delete = { id ->
                        if (savedSession.deleteSavedSession(id)) {
                            if (activeSavedTrackerSessionId == id) beginNewTrackerSession()
                            refreshSavedSessions()
                        }
                    },
                    save = { connection ->
                        savedSession.saveActiveSession(
                            gameName = packageLoader.currentLoadedPackage?.pack?.gameName,
                            connection = connection,
                        )
                        refreshSavedSessions()
                    },
                ),
            onAcceptedTrackerEvent = sessionController::handleAccepted,
            onTrackerEvent = { event ->
                val followUpEvent = sessionController.handle(event)
                if (
                    event == TrackerViewEvent.ConnectClicked ||
                        event is TrackerViewEvent.SetupConnectClicked ||
                        event is TrackerViewEvent.PackageImportCompleted
                ) {
                    loggedGameSessionKey = null
                }
                event.connectedEvent()?.let { connected ->
                    val source = packageLoader.currentCatalogSource
                    val runKey =
                        anonymousRunKey(
                            connected.seed,
                            connected.teamNumber,
                            connected.playerNumber,
                        )
                    if (!leaderboardContributionsEnabled) {
                        NSLog("Waystone: anonymous leaderboard contribution disabled by user")
                    } else if (source == null) {
                        NSLog("Waystone: connected with an uncurated pack; contribution omitted")
                    } else if (runKey == null) {
                        NSLog(
                            "Waystone: connected room did not provide a seed name; contribution omitted"
                        )
                    } else if (runKey != loggedGameSessionKey) {
                        loggedGameSessionKey = runKey
                        coroutineScope.launch {
                            leaderboardInteractor
                                .interact(
                                    flowOf(
                                        GameLeaderboardInteractor.Request.RecordGameStarted(
                                            source.gameId,
                                            runKey,
                                        )
                                    )
                                )
                                .collect { result ->
                                    if (result is GameLeaderboardInteractor.Result.Failed) {
                                        NSLog(
                                            "Waystone: game start recording failed: ${result.message}"
                                        )
                                    }
                                }
                        }
                    }
                }
                followUpEvent
            },
            initialThemeStyle = preferences.themeStyle(),
            initialThemeMode = preferences.themeMode(),
            onThemeStyleChanged = preferences::setThemeStyle,
            onThemeModeChanged = preferences::setThemeMode,
            onConnectionDisplayStateChanged = { isConnected, _ ->
                UIApplication.sharedApplication.idleTimerDisabled = isConnected
                NSLog(
                    "Waystone: idle timer ${if (isConnected) "disabled" else "enabled"} " +
                        "for tracker connection"
                )
            },
            showOnboardingOnLaunch = !preferences.isOnboardingDismissed(),
            onOnboardingDismissed = preferences::markOnboardingDismissed,
            appVersion = iosAppVersion(),
            openSourceLicenseGroups =
                iosOpenSourceLicenseGroups(iosUniversalTrackerLicenseGroups()),
            onOpenSourceLicensesOpened = {
                NSLog("Waystone: opening open source license notice")
            },
            openExternalUrl = ::openExternalUrl,
            initialLeaderboardContributionsEnabled = leaderboardContributionsEnabled,
            onLeaderboardContributionsEnabledChanged = { enabled ->
                leaderboardContributionsEnabled = enabled
                preferences.setLeaderboardContributionsEnabled(enabled)
            },
            leaderboardState = leaderboardState,
            onLeaderboardRefreshRequested = {
                coroutineScope.launch {
                    leaderboardInteractor
                        .interact(flowOf(GameLeaderboardInteractor.Request.LoadLeaderboard))
                        .collect { result ->
                            leaderboardState = leaderboardReducer.reduce(result, leaderboardState)
                            if (result is GameLeaderboardInteractor.Result.Failed) {
                                NSLog("Waystone: leaderboard load failed: ${result.message}")
                            }
                        }
                }
            },
        )
    }
    restoreCurrentPackage()
    return viewController
}

private fun TrackerViewEvent.connectedEvent(): ArchipelagoEvent.Connected? =
    when (this) {
        is TrackerViewEvent.ArchipelagoEventObserved -> event as? ArchipelagoEvent.Connected
        is TrackerViewEvent.ArchipelagoEventsObserved ->
            events.filterIsInstance<ArchipelagoEvent.Connected>().firstOrNull()
        else -> null
    }
