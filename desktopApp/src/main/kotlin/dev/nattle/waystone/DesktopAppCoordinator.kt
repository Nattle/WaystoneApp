package dev.nattle.waystone

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntimeFactory
import dev.nattle.waystone.feature.licenses.domain.universalTrackerLicenseGroups
import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_PROTOCOL
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.ui.PackageLoadJob
import dev.nattle.waystone.feature.tracker.ui.SavedSessionActions
import dev.nattle.waystone.feature.tracker.ui.TrackerEventQueue
import dev.nattle.waystone.feature.tracker.ui.TrackerPackageActions
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.platform_error_package_not_loaded

internal class DesktopAppCoordinator(
    private val scope: CoroutineScope,
    dataDirectory: File,
    private val packages: DesktopPackages = DesktopPackages(dataDirectory.resolve("downloads")),
) : AutoCloseable {
    private val logger = Logger.getLogger(DesktopAppCoordinator::class.java.name)
    private val workspace = DesktopWorkspace(dataDirectory)
    val supportsUniversalTracker = packages.universalTracker != null
    private val universalTrackerRuntimeFactory =
        packages.universalTracker?.let {
            UniversalTrackerJsonRuntimeFactory { it.createRuntime(dataDirectory) }
        }
    private val licenseGroups =
        packages.universalTracker
            ?.let { assets ->
                universalTrackerLicenseGroups(assets::notice)
            }
            .orEmpty()
    private var downloaded by mutableStateOf(packages.inventory())
    private var slots by mutableStateOf(workspace.summaries())
    private var activeSlotId by mutableStateOf<String?>(null)
    private val eventQueue = TrackerEventQueue()
    private var activePackage: DesktopLoadedPackage? = null
    private val packageLoad = PackageLoadJob(scope)
    private var mode = TrackerMode.PopTracker
    private var connection = SavedTrackerConnection(DEFAULT_ARCHIPELAGO_PROTOCOL, "", "", "", "")

    @Composable
    fun Content(pickArchive: suspend () -> File?) {
        App(
            packageActions =
                TrackerPackageActions(
                    pickArchive = { result ->
                        loadPackage(result) {
                            val file = pickArchive()
                            if (file == null) {
                                emit(TrackerViewEvent.PackageImportCancelled)
                                throw CancellationException()
                            }
                            packages.load(file)
                        }
                    },
                    cancel = packageLoad::cancel,
                    download = { source, result ->
                        loadPackage(result) { packages.open(source) }
                    },
                    requestReview = packages::review,
                    delete = { download ->
                        scope.launch {
                            attempt { packages.remove(download) }
                            downloaded = packages.inventory()
                        }
                    },
                    loadImage = { path ->
                        attempt {
                            checkNotNull(activePackage) {
                                    getString(Res.string.platform_error_package_not_loaded)
                                }
                                .readImage(path)
                        }
                    },
                    loadVariant = ::selectVariant,
                ),
            isUniversalTrackerSupported = supportsUniversalTracker,
            universalTrackerRuntimeFactory = universalTrackerRuntimeFactory,
            openSourceLicenseGroups = licenseGroups,
            cachedPackageRepositories = downloaded.mapNotNull { it.repository }.toSet(),
            downloadedPackages = downloaded,
            platformEvents = eventQueue.events,
            onTrackerEvent = ::onTrackerEvent,
            savedTrackerSessions = slots,
            activeSavedTrackerSessionId = activeSlotId,
            sessionActions =
                SavedSessionActions(
                    open = { selectSlot(it) },
                    connect = { id, port -> selectSlot(id, port, connect = true) },
                    create = ::newSlot,
                    rename = { id, name ->
                        saveWorkspace { workspace.rename(id, name) }
                    },
                    delete = { id ->
                        saveWorkspace {
                            workspace.delete(id)
                            if (activeSlotId == id) newSlot()
                        }
                    },
                    save = ::saveSlot,
                ),
            initialThemeStyle =
                WaystoneThemeStyle.entries.firstOrNull {
                    it.name == workspace.preference("themeStyle")
                } ?: WaystoneThemeStyle.Sleek,
            initialThemeMode =
                WaystoneThemeMode.entries.firstOrNull {
                    it.name == workspace.preference("themeMode")
                } ?: WaystoneThemeMode.System,
            onThemeStyleChanged = { style ->
                saveWorkspace { workspace.setPreference("themeStyle", style.name) }
            },
            onThemeModeChanged = { theme ->
                saveWorkspace { workspace.setPreference("themeMode", theme.name) }
            },
            showOnboardingOnLaunch = workspace.preference("onboardingDismissed") != "true",
            onOnboardingDismissed = {
                saveWorkspace { workspace.setPreference("onboardingDismissed", "true") }
            },
            openExternalUrl = ::openDesktopLink,
        )
    }

    private fun onTrackerEvent(event: TrackerViewEvent): TrackerViewEvent? {
        when (event) {
            is TrackerViewEvent.ServerProtocolChanged ->
                connection = connection.copy(serverProtocol = event.value)
            is TrackerViewEvent.ServerChanged -> connection = connection.copy(server = event.value)
            is TrackerViewEvent.PortChanged -> connection = connection.copy(port = event.value)
            is TrackerViewEvent.SlotChanged -> connection = connection.copy(username = event.value)
            is TrackerViewEvent.PasswordChanged ->
                connection = connection.copy(password = event.value)
            is TrackerViewEvent.SetupConnectClicked ->
                saveSlot(connection.copy(groupName = event.groupName))
            is TrackerViewEvent.TrackerModeSelected -> {
                mode = event.mode
                activePackage = null
            }
            is TrackerViewEvent.PackageImportCompleted ->
                mode =
                    if (event.importedPackage.universalTrackerWorld == null) {
                        TrackerMode.PopTracker
                    } else {
                        TrackerMode.UniversalTracker
                    }
            else -> Unit
        }
        return null
    }

    private fun newSlot() {
        packageLoad.cancel()
        activePackage = null
        activeSlotId = null
        mode = TrackerMode.PopTracker
        connection = SavedTrackerConnection(DEFAULT_ARCHIPELAGO_PROTOCOL, "", "", "", "")
        emit(TrackerViewEvent.SavedSessionWorkspaceReset)
    }

    private fun selectSlot(id: String, port: String? = null, connect: Boolean = false): Boolean {
        val slot = workspace.slot(id) ?: return false
        val summary = slot.summary
        newSlot()
        activeSlotId = id
        mode = summary.trackerMode
        connection =
            SavedTrackerConnection(
                slot.protocol,
                summary.server,
                port ?: summary.port,
                summary.username,
                "",
            )
        emit(
            TrackerViewEvent.TrackerModeRestored(mode),
            TrackerViewEvent.ServerProtocolChanged(connection.serverProtocol),
            TrackerViewEvent.ServerChanged(connection.server),
            TrackerViewEvent.PortChanged(connection.port),
            TrackerViewEvent.SlotChanged(connection.username),
            TrackerViewEvent.PasswordChanged(connection.password),
        )
        val file = slot.packageFile
        if (file != null) {
            emit(TrackerViewEvent.PackageImportStarted(file.name))
            loadPackage(
                result = { result ->
                    publishPackage(result)
                    if (connect && result.isSuccess) emit(TrackerViewEvent.ConnectClicked)
                }
            ) {
                packages.restore(file, slot.variantUid, slot.sourceId, downloadMissing = connect)
            }
        } else if (connect && mode == TrackerMode.TextClientOnly) {
            emit(TrackerViewEvent.ConnectClicked)
        }
        return true
    }

    private fun publishPackage(result: Result<ImportedTrackerPackage>) {
        emit(
            result.fold(
                { TrackerViewEvent.PackageImportCompleted(it) },
                { TrackerViewEvent.PackageImportFailed(it.message.orEmpty()) },
            )
        )
    }

    private fun emit(vararg events: TrackerViewEvent) {
        events.forEach(eventQueue::send)
    }

    private fun saveSlot(fields: SavedTrackerConnection) {
        saveWorkspace {
            activeSlotId = workspace.saveSlot(activeSlotId, fields, mode, activePackage)
        }
    }

    private fun saveWorkspace(block: () -> Unit) {
        try {
            block()
            slots = workspace.summaries()
        } catch (error: Exception) {
            logger.log(Level.WARNING, "Could not save Waystone workspace", error)
        }
    }

    private fun loadPackage(
        result: (Result<ImportedTrackerPackage>) -> Unit,
        block: suspend () -> DesktopLoadedPackage,
    ) {
        packageLoad.start {
            val loaded = attempt { block() }
            downloaded = packages.inventory()
            result(
                loaded.map { pack ->
                    activePackage = pack
                    pack.imported
                }
            )
        }
    }

    private suspend fun selectVariant(uid: String): Result<ImportedTrackerPackage> = attempt {
        val pack =
            checkNotNull(activePackage) { getString(Res.string.platform_error_package_not_loaded) }
        val path =
            checkNotNull(pack.imported.file.platformPath) {
                getString(Res.string.platform_error_package_not_loaded)
            }
        val loaded = packages.load(File(path), uid, pack.sourceId)
        activePackage = loaded
        loaded.imported
    }

    override fun close() {
        packageLoad.cancel()
        eventQueue.close()
        activePackage?.imported?.luaSession?.close()
        packages.close()
    }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            logger.log(Level.WARNING, "Waystone desktop operation failed", error)
            Result.failure(error)
        }
}
