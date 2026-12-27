package dev.nattle.waystone

import android.util.Log
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import java.io.File

/** Restores saved workspaces; the composition root retains event and package-job ownership. */
internal class AndroidSavedSessionNavigation(
    private val savedSession: SavedTrackerSessionStore,
    private val packageController: AndroidTrackerPackageController,
    private val savedTrackerSessions: () -> List<SavedTrackerSession>,
    private val cancelPackageLoads: () -> Unit,
    private val launchPackageLoad: (suspend () -> Unit) -> Unit,
    private val emitEvents: (List<TrackerViewEvent>) -> Unit,
    private val refreshSavedSessions: () -> Unit,
) {
    private fun restoreImportedPackage(
        ref: dev.nattle.waystone.core.files.AppFileRef?,
        selectedVariantUid: String?,
        connectAfterLoad: Boolean = false,
    ) {
        ref ?: return
        launchPackageLoad {
            val event =
                packageController
                    .restorePackage(ref, selectedVariantUid)
                    .fold(
                        onSuccess = { TrackerViewEvent.PackageImportCompleted(it) },
                        onFailure = { error ->
                            savedSession.clearPackageAndSnapshots()
                            packageController.clearLoadedPackage()
                            Log.w(
                                TAG,
                                "Discarded unavailable saved tracker package ${ref.displayName}",
                                error,
                            )
                            TrackerViewEvent.StartupErrorObserved(
                                "Could not reload ${ref.displayName}. Select the pack again."
                            )
                        },
                    )
            emitEvents(
                listOf(event) +
                    listOfNotNull(
                        TrackerViewEvent.ConnectClicked.takeIf {
                            connectAfterLoad && event is TrackerViewEvent.PackageImportCompleted
                        }
                    )
            )
        }
    }

    fun selectSavedTrackerSession(
        id: String,
        port: String? = null,
        connect: Boolean = false,
    ): Boolean {
        cancelPackageLoads()
        packageController.clearLoadedPackage()
        val events = savedSession.selectSavedSession(id, port) ?: return false
        emitEvents(events)
        refreshSavedSessions()
        if (connect) {
            Log.i(TAG, "Reconnecting saved tracker session $id")
        } else {
            Log.i(TAG, "Opening saved tracker session $id")
        }
        val ref = savedSession.restorePackageRef()
        if (ref?.platformPath?.let(::File)?.isFile == true) {
            emitEvent(TrackerViewEvent.PackageImportStarted(ref.displayName))
            restoreImportedPackage(
                ref,
                savedSession.restoreVariantUid(),
                connectAfterLoad = connect,
            )
        } else if (ref != null && connect) {
            val source =
                packageController.sourceForPackage(ref)
                    ?: packageController.sourceForPackageId(
                        savedSession.restorePackageDownloadSourceId()
                    )
                    ?: packageController.sourceForGameName(
                        savedSession.restorePackageGameName(),
                        savedTrackerSessions().firstOrNull { it.id == id }?.trackerMode
                            ?: TrackerMode.PopTracker,
                    )
            if (source == null) {
                emitEvent(
                    TrackerViewEvent.StartupErrorObserved(
                        "This saved slot needs its tracker package selected again."
                    )
                )
                Log.w(TAG, "Saved tracker session $id has no downloadable tracker source")
                return false
            }
            emitEvent(TrackerViewEvent.SavedSessionPackageDownloadStarted(ref.displayName))
            launchPackageLoad {
                val event =
                    packageController
                        .downloadLatestGithubPackage(source)
                        .fold(
                            onSuccess = { TrackerViewEvent.PackageImportCompleted(it) },
                            onFailure = { error ->
                                Log.w(
                                    TAG,
                                    "Could not redownload ${source.repository} for saved session $id",
                                    error,
                                )
                                TrackerViewEvent.StartupErrorObserved(
                                    "Could not download ${ref.displayName}. Try connecting again."
                                )
                            },
                        )
                packageController.refreshInventory()
                emitEvent(event)
                if (event is TrackerViewEvent.PackageImportCompleted) {
                    emitEvent(TrackerViewEvent.ConnectClicked)
                }
            }
        } else if (ref != null) {
            emitEvent(
                TrackerViewEvent.StartupErrorObserved(
                    "This saved slot needs its tracker package selected again."
                )
            )
            Log.w(TAG, "Saved tracker session $id has an unavailable tracker package")
        } else if (connect) {
            val selectedSession = savedTrackerSessions().firstOrNull { it.id == id }
            if (selectedSession?.trackerMode == TrackerMode.TextClientOnly) {
                emitEvent(TrackerViewEvent.ConnectClicked)
            } else {
                emitEvent(
                    TrackerViewEvent.StartupErrorObserved(
                        "This saved slot needs its tracker package selected again."
                    )
                )
                Log.w(TAG, "Saved tracker session $id has no restorable tracker package")
                return false
            }
        }
        return true
    }

    fun beginNewTrackerSession() {
        cancelPackageLoads()
        packageController.clearLoadedPackage()
        emitEvents(savedSession.beginNewSession())
        refreshSavedSessions()
    }

    private fun emitEvent(event: TrackerViewEvent) = emitEvents(listOf(event))

    private companion object {
        const val TAG = "Waystone"
    }
}
