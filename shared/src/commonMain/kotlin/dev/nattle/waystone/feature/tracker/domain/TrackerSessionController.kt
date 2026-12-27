package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource

/** Setup fields persist on observation. Progress waits for the combiner's acceptance receipt. */
class TrackerSessionController(
    private val savedSession: TrackerSessionStore,
    private val loadedPackage: () -> LoadedTrackerPackage?,
    private val catalogSource: () -> GameTrackerSource?,
    private val onSavedSessionsChanged: () -> Unit,
    private val onReset: () -> Unit = {},
    private val onConnected: (ArchipelagoEvent.Connected, GameTrackerSource?) -> Unit = { _, _ -> },
    private val logger: PopLogger = createPlatformLogger(),
) {
    private val acceptedProgress = AcceptedProgress()
    private var cachedSessionSnapshot = TrackerSessionSnapshot()
    private var activeSessionKey: String? = null
    private var currentPackageSuppressed = false

    fun handle(event: TrackerViewEvent): TrackerViewEvent? {
        when (event) {
            is TrackerViewEvent.ServerChanged -> savedSession.saveServer(event.value)
            is TrackerViewEvent.ServerProtocolChanged ->
                savedSession.saveServerProtocol(event.value)
            is TrackerViewEvent.PortChanged -> savedSession.savePort(event.value)
            is TrackerViewEvent.SlotChanged -> savedSession.saveSlot(event.value)
            is TrackerViewEvent.PasswordChanged -> savedSession.savePassword(event.value)
            TrackerViewEvent.ConnectClicked,
            is TrackerViewEvent.SetupConnectClicked -> {
                savedSession.saveActiveSession(
                    gameName = activeLoadedPackage()?.pack?.gameName,
                    groupName = (event as? TrackerViewEvent.SetupConnectClicked)?.groupName,
                )
                onSavedSessionsChanged()
                logger.info("Saved tracker session before connection attempt")
                resetActiveSession()
            }
            is TrackerViewEvent.TrackerModeSelected -> {
                savedSession.saveTrackerMode(event.mode)
                savedSession.clearPackage()
                currentPackageSuppressed = true
                resetActiveSession()
                logger.info("Saved tracker selection cleared after mode change")
            }
            is TrackerViewEvent.PackageImportCompleted -> {
                savedSession.saveTrackerMode(
                    if (event.importedPackage.universalTrackerWorld != null) {
                        TrackerMode.UniversalTracker
                    } else {
                        TrackerMode.PopTracker
                    }
                )
                savedSession.savePackage(
                    event.importedPackage.file,
                    event.importedPackage.selectedVariantUid,
                    event.importedPackage.loadedPackage.pack.gameName,
                    catalogSource()?.packageId,
                )
                currentPackageSuppressed = false
                resetActiveSession()
            }

            TrackerViewEvent.SavedSessionWorkspaceReset -> resetActiveSession()
            is TrackerViewEvent.ArchipelagoEventObserved ->
                if (event.event is ArchipelagoEvent.Connected) return activateSession(event.event)

            else -> Unit
        }
        return null
    }

    fun handleAccepted(receipt: TrackerAcceptanceReceipt) {
        val updated =
            acceptedProgress.apply(receipt, true, cachedSessionSnapshot, activeLoadedPackage())
                ?: return
        if (
            receipt.event != TrackerViewEvent.ResetTrackerStateClicked &&
                updated == cachedSessionSnapshot
        )
            return
        cachedSessionSnapshot = updated
        activeSessionKey?.let { savedSession.saveSnapshot(it, updated) }
    }

    fun resetActiveSession() {
        activeSessionKey = null
        cachedSessionSnapshot = TrackerSessionSnapshot()
        onReset()
    }

    private fun activateSession(
        event: ArchipelagoEvent.Connected
    ): TrackerViewEvent.SessionRestored {
        val seed = event.seed?.takeIf(String::isNotBlank)
        val game = activeLoadedPackage()?.pack?.gameName?.takeIf(String::isNotBlank)
        val sessionId = savedSession.saveActiveSession(game)
        onSavedSessionsChanged()
        val sessionIdentity =
            if (seed != null && game != null) {
                TrackerSessionIdentity(
                    serverUri = savedSession.restoreConnectionServerUri(),
                    game = game,
                    seed = seed,
                    teamNumber = event.teamNumber,
                    playerNumber = event.playerNumber,
                    savedSessionId = sessionId,
                )
            } else {
                null
            }
        activeSessionKey = sessionIdentity?.storageKey()
        onConnected(event, catalogSource())
        cachedSessionSnapshot = sessionIdentity?.let(::restoreProgress) ?: TrackerSessionSnapshot()
        logger.info("Tracker session activated")
        return TrackerViewEvent.SessionRestored(cachedSessionSnapshot)
    }

    private fun restoreProgress(identity: TrackerSessionIdentity): TrackerSessionSnapshot {
        val key = identity.storageKey()
        val current = savedSession.restoreSnapshot(key)
        if (current != TrackerSessionSnapshot()) return current
        val legacy = savedSession.restoreSnapshot(identity.copy(savedSessionId = null).storageKey())
        if (legacy != TrackerSessionSnapshot()) {
            savedSession.saveSnapshot(key, legacy)
            logger.info("Migrated tracker progress into saved session")
        }
        return legacy
    }

    private fun activeLoadedPackage() = loadedPackage().takeUnless { currentPackageSuppressed }
}
