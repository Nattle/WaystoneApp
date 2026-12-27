package dev.nattle.waystone

import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults

class IosTrackerSessionStoreTest {
    @Test
    fun savesMovesAndClearsRunGroupAcrossSessionSaves() = withDefaults { _, store ->
        val id =
            store.saveActiveSession(
                connection =
                    SavedTrackerConnection("wss://", "", "", "", "", groupName = " First run ")
            )
        assertEquals("First run", store.savedSessions().single().groupName)

        store.saveActiveSession()
        assertEquals("First run", store.savedSessions().single().groupName)

        assertEquals(id, store.saveActiveSession(groupName = "Second run"))
        assertEquals("Second run", store.savedSessions().single().groupName)

        assertEquals(id, store.saveActiveSession(groupName = "  "))
        store.saveActiveSession()
        assertEquals(null, store.savedSessions().single().groupName)
    }

    @Test
    fun restoresConnectionEventsInOrderAndRetainsNativeUriNormalization() =
        withDefaults { defaults, store ->
            store.saveTrackerMode(TrackerMode.TextClientOnly)
            store.saveServerProtocol("ws://")
            store.saveServer(" wss://example.test/ ")
            store.savePort(" 38281 ")
            store.saveSlot(" Slot ")
            store.savePassword(" secret ")
            assertEquals(
                listOf(
                    TrackerViewEvent.TrackerModeRestored(TrackerMode.TextClientOnly),
                    TrackerViewEvent.ServerProtocolChanged("ws://"),
                    TrackerViewEvent.ServerChanged(" wss://example.test/ "),
                    TrackerViewEvent.PortChanged(" 38281 "),
                    TrackerViewEvent.SlotChanged(" Slot "),
                    TrackerViewEvent.PasswordChanged(" secret "),
                ),
                store.restoreFieldEvents(),
            )
            assertEquals("ws://example.test:38281", store.restoreConnectionServerUri())
            store.savePassword(" \t")
            assertNull(defaults.objectForKey("tracker-session-password"))
            defaults.setObject("unknown", forKey = "tracker-session-tracker-mode")
            assertFalse(
                store.restoreFieldEvents().any { it is TrackerViewEvent.TrackerModeRestored }
            )
        }

    @Test
    fun migratesLegacyWorkspaceOnlyOnceAndHonorsExistingEmptyIndex() =
        withDefaults { defaults, store ->
            store.saveSlot(" Legacy ")
            val first = store.savedSessions().single()
            assertEquals("Legacy", first.displayName)
            assertEquals(first.id, store.activeSavedSessionId())
            assertEquals(listOf(first), store.savedSessions())
            defaults.setObject("{}", forKey = "tracker-saved-sessions")
            assertEquals(emptyList(), store.savedSessions())
        }

    @Test
    fun savesExplicitConnectionWithoutChangingPasswordWhitespaceAndKeepsCustomName() =
        withDefaults { defaults, store ->
            val id =
                store.saveActiveSession(
                    "Game",
                    SavedTrackerConnection("ws://", " host ", " 123 ", " Player ", " secret "),
                )
            val first = store.savedSessions().single()
            assertEquals("Player · Game", first.displayName)
            assertEquals("host", first.server)
            assertEquals("123", first.port)
            assertTrue(store.renameSavedSession(id, " Custom "))
            assertFalse(store.renameSavedSession(id, " \t"))
            assertEquals(id, store.saveActiveSession("Other"))
            assertEquals("Custom", store.savedSessions().single().displayName)
            assertEquals(" secret ", defaults.stringForKey("tracker-session-password"))
            assertNull(store.selectSavedSession("missing"))
        }

    @Test
    fun selectionRestoresPackageMetadataAndTrimmedPortOverride() = withDefaults { _, store ->
        store.savePackage(
            AppFileRef("original", "Pack.zip", "/tmp/Pack.zip"),
            "variant",
            "Game",
            "source",
        )
        store.saveTrackerMode(TrackerMode.UniversalTracker)
        val id = store.saveActiveSession()
        store.beginNewSession()
        assertNull(store.restorePackageRef())
        val events = assertNotNull(store.selectSavedSession(id, " 456 "))
        assertEquals(TrackerViewEvent.SavedSessionWorkspaceReset, events.first())
        assertTrue(events.contains(TrackerViewEvent.PortChanged("456")))
        assertEquals(AppFileRef("Pack.zip", "Pack.zip", "/tmp/Pack.zip"), store.restorePackageRef())
        assertEquals("variant", store.restoreVariantUid())
        assertEquals("source", store.restorePackageDownloadSourceId())
        assertEquals("Game", store.restorePackageGameName())
        assertEquals("456", store.savedSessions().single().port)
    }

    @Test
    fun newWorkspaceAndPackageClearingPreserveSavedSessionsAndProgress() =
        withDefaults { _, store ->
            store.savePackage(
                AppFileRef("pack", "Pack.zip", "/tmp/Pack.zip"),
                "standard",
                "Game",
                "source",
            )
            val id = store.saveActiveSession()
            val snapshot = TrackerSessionSnapshot(selectedMapName = "map")
            store.saveSnapshot("key", snapshot)
            store.clearPackage()
            assertNull(store.restorePackageRef())
            assertNull(store.restoreVariantUid())
            assertNull(store.restorePackageGameName())
            assertNull(store.restorePackageDownloadSourceId())
            assertEquals(
                listOf(TrackerViewEvent.SavedSessionWorkspaceReset),
                store.beginNewSession(),
            )
            assertEquals(emptyList(), store.restoreFieldEvents())
            assertNull(store.activeSavedSessionId())
            assertEquals(id, store.savedSessions().single().id)
            assertEquals(snapshot, store.restoreSnapshot("key"))
            assertTrue(store.deleteSavedSession(id))
            assertFalse(store.deleteSavedSession(id))
        }

    @Test
    fun snapshotsRoundTripIndependentlyAndUnreadableDataIsRemoved() =
        withDefaults { defaults, store ->
            val first =
                TrackerSessionSnapshot(
                    receivedItemCodes = setOf("item"),
                    receivedItemCounts = mapOf("item" to 2),
                    receivedItemIndexes = setOf(0, 1),
                    selectedMapName = "map",
                    selectedMarkerId = "marker",
                )
            val second = TrackerSessionSnapshot(checkedLocationKeys = setOf("location"))
            store.saveSnapshot("first", first)
            store.saveSnapshot("second", second)
            assertEquals(first, store.restoreSnapshot("first"))
            assertEquals(second, store.restoreSnapshot("second"))
            assertEquals(TrackerSessionSnapshot(), store.restoreSnapshot("missing"))
            defaults.setObject("not JSON", forKey = "tracker-session-snapshots")
            assertEquals(TrackerSessionSnapshot(), store.restoreSnapshot("first"))
            assertNull(defaults.objectForKey("tracker-session-snapshots"))
            defaults.setObject("not JSON", forKey = "tracker-session-snapshots")
            store.saveSnapshot("second", second)
            assertEquals(second, store.restoreSnapshot("second"))
        }

    @Test
    fun malformedSessionIndexIsIgnoredWithoutRepeatedLegacyMigration() =
        withDefaults { defaults, store ->
            store.saveSlot("Legacy")
            defaults.setObject("not JSON", forKey = "tracker-saved-sessions")
            assertEquals(emptyList(), store.savedSessions())
            assertNull(store.activeSavedSessionId())
            assertEquals("not JSON", defaults.stringForKey("tracker-saved-sessions"))
        }

    @Test
    fun preferencesDefaultsAndExplicitOptOutSurviveNewStoreInstances() =
        withDefaults { defaults, _ ->
            val preferences = IosAppPreferences(defaults)
            assertEquals(WaystoneThemeStyle.Sleek, preferences.themeStyle())
            assertEquals(WaystoneThemeMode.System, preferences.themeMode())
            assertTrue(preferences.areLeaderboardContributionsEnabled())
            assertFalse(preferences.isOnboardingDismissed())
            preferences.setThemeStyle(WaystoneThemeStyle.entries.last())
            preferences.setThemeMode(WaystoneThemeMode.entries.last())
            preferences.setLeaderboardContributionsEnabled(false)
            preferences.markOnboardingDismissed()
            val restored = IosAppPreferences(defaults)
            assertEquals(WaystoneThemeStyle.entries.last(), restored.themeStyle())
            assertEquals(WaystoneThemeMode.entries.last(), restored.themeMode())
            assertFalse(restored.areLeaderboardContributionsEnabled())
            assertTrue(restored.isOnboardingDismissed())
            defaults.setObject("unknown", forKey = "theme-style")
            assertEquals(WaystoneThemeStyle.Sleek, restored.themeStyle())
        }

    private fun withDefaults(block: (NSUserDefaults, IosTrackerSessionStore) -> Unit) {
        val suite = "waystone.refactor-test.${NSUUID.UUID().UUIDString}"
        val defaults = NSUserDefaults(suiteName = suite)
        try {
            block(defaults, IosTrackerSessionStore(defaults))
        } finally {
            defaults.removePersistentDomainForName(suite)
        }
    }
}
