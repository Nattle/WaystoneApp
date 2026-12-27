package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject

class TrackerSessionControllerTest {
    private val store = RecordingSessionStore()
    private val imported = fakeImportedPackage()
    private val source = GameTrackerSource("Tunic", "fixtures/tracker")
    private val controller =
        TrackerSessionController(
            savedSession = store,
            loadedPackage = { imported.loadedPackage },
            catalogSource = { source },
            onSavedSessionsChanged = {},
            logger = NoOpPopLogger,
        )

    @Test
    fun setupAndVariantChangesSaveTheCurrentSourceAndRespectTextMode() {
        controller.handle(
            TrackerViewEvent.PackageImportCompleted(imported.copy(selectedVariantUid = "alternate"))
        )
        assertEquals("alternate", store.variant)
        assertEquals(source.packageId, store.sourceId)
        controller.handle(TrackerViewEvent.SetupConnectClicked("Group"))
        assertEquals("Tunic" to "Group", store.setup)
        controller.handle(TrackerViewEvent.TrackerModeSelected(TrackerMode.TextClientOnly))
        controller.handle(TrackerViewEvent.ConnectClicked)
        assertNull(store.variant)
        assertNull(store.setup?.first)
    }

    @Test
    fun progressMigratesToTheSavedSlotAndOnlyAcceptedChangesWriteToIt() {
        val identity = TrackerSessionIdentity("wss://example.test", "Tunic", "seed", 0, 1)
        val savedKey = identity.copy(savedSessionId = "saved").storageKey()
        val original = TrackerSessionSnapshot(selectedMapName = "old")
        store.snapshots[identity.storageKey()] = original
        val connected =
            TrackerViewEvent.ArchipelagoEventObserved(
                ArchipelagoEvent.Connected(1, 0, "seed", JsonObject(emptyMap()))
            )
        assertEquals(
            original,
            assertIs<TrackerViewEvent.SessionRestored>(controller.handle(connected)).snapshot,
        )
        assertEquals(original, store.snapshots[savedKey])
        val map = TrackerViewEvent.MapSelected("new")
        controller.handle(map)
        assertEquals(original, store.snapshots[savedKey])
        controller.handleAccepted(TrackerAcceptanceReceipt(1, 1, map))
        controller.handleAccepted(
            TrackerAcceptanceReceipt(1, 1, TrackerViewEvent.ResetTrackerStateClicked)
        )
        assertEquals("new", store.snapshots[savedKey]?.selectedMapName)
        assertEquals(2, store.writes)
        controller.handle(TrackerViewEvent.SavedSessionWorkspaceReset)
        controller.handleAccepted(
            TrackerAcceptanceReceipt(2, 2, TrackerViewEvent.ResetTrackerStateClicked)
        )
        assertEquals(2, store.writes)
        assertEquals(original, store.snapshots[identity.storageKey()])
    }

    private class RecordingSessionStore : TrackerSessionStore {
        val snapshots = mutableMapOf<String, TrackerSessionSnapshot>()
        var writes = 0
        var variant: String? = null
        var sourceId: String? = null
        var setup: Pair<String?, String?>? = null

        override fun saveActiveSession(
            gameName: String?,
            connection: SavedTrackerConnection?,
            groupName: String?,
        ): String {
            setup = gameName to groupName
            return "saved"
        }

        override fun savePackage(
            file: AppFileRef,
            variantUid: String?,
            gameName: String?,
            downloadSourceId: String?,
        ): Boolean {
            variant = variantUid
            sourceId = downloadSourceId
            return false
        }

        override fun clearPackage() {
            variant = null
        }

        override fun restoreSnapshot(sessionKey: String) =
            snapshots[sessionKey] ?: TrackerSessionSnapshot()

        override fun saveSnapshot(sessionKey: String, snapshot: TrackerSessionSnapshot) {
            writes++
            snapshots[sessionKey] = snapshot
        }

        override fun restoreConnectionServerUri() = "wss://example.test"

        override fun saveServer(value: String) = Unit

        override fun saveServerProtocol(value: String) = Unit

        override fun savePort(value: String) = Unit

        override fun saveSlot(value: String) = Unit

        override fun savePassword(value: String) = Unit

        override fun saveTrackerMode(mode: TrackerMode) = Unit
    }
}
