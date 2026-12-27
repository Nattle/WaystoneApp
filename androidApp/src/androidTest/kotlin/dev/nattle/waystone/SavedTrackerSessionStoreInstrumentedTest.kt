package dev.nattle.waystone

import android.content.Context
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import java.security.ProviderException
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedTrackerSessionStoreInstrumentedTest {
    private val preferences =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getSharedPreferences("saved-tracker-session-store-test", Context.MODE_PRIVATE)

    private val passwordPreferences =
        InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getSharedPreferences("saved-tracker-session-password-test", Context.MODE_PRIVATE)

    @After
    fun clearPreferences() {
        preferences.edit().clear().commit()
        passwordPreferences.edit().clear().commit()
    }

    @Test
    fun keystoreFailureAllowsSavingSlotsWithoutWritingPlaintextPasswords() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val unavailable =
            openTrackerPasswordPreferences(context) {
                throw ProviderException("Injected Keystore failure")
            }
        assertEquals(null, unavailable)
        val store = SavedTrackerSessionStore(preferences, unavailable)
        store.savePassword("workspace-secret")
        val id =
            store.saveActiveSession(
                connection =
                    SavedTrackerConnection(
                        "wss://",
                        "example.test",
                        "38281",
                        "player",
                        "slot-secret",
                    )
            )

        assertEquals(id, store.savedSessions().single().id)
        assertTrue(store.restoreFieldEvents().none { it is TrackerViewEvent.PasswordChanged })
        assertTrue(!preferences.all.toString().contains("-secret"))
    }

    @Test
    fun unreadableActivePasswordLeavesEncryptedPreferencesUntouched() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        passwordPreferences
            .edit()
            .putString(SavedTrackerSessionKeys.KEY_PASSWORD, "stored")
            .commit()
        val unreadable =
            object : SharedPreferences by passwordPreferences {
                override fun getString(key: String?, defValue: String?): String? =
                    throw SecurityException("Injected decryption failure")
            }

        assertEquals(null, openTrackerPasswordPreferences(context) { unreadable })
        assertEquals(
            "stored",
            passwordPreferences.getString(SavedTrackerSessionKeys.KEY_PASSWORD, null),
        )
    }

    @Test
    fun savesMovesAndClearsRunGroupAcrossSessionSaves() {
        val store = SavedTrackerSessionStore(preferences)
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
    fun restoresValidVersionedSnapshot() {
        val snapshot = TrackerSessionSnapshot(receivedItemCodes = setOf("sword"))
        val store = SavedTrackerSessionStore(preferences)

        store.saveSnapshot("session", snapshot)

        assertEquals(snapshot, store.restoreSnapshot("session"))
    }

    @Test
    fun migratesLegacySnapshotWhenItCanBeRead() {
        preferences
            .edit()
            .putString(
                "trackerSnapshotsBySession",
                """{"session":{"receivedItemCodes":["sword"]}}""",
            )
            .commit()
        val store = SavedTrackerSessionStore(preferences)

        assertEquals(
            TrackerSessionSnapshot(receivedItemCodes = setOf("sword")),
            store.restoreSnapshot("session"),
        )
        assertTrue(
            preferences
                .getString("trackerSnapshotsBySession", "")
                .orEmpty()
                .contains("\"version\":1")
        )
    }

    @Test
    fun discardsOnlyCorruptSnapshotEntry() {
        preferences
            .edit()
            .putString(
                "trackerSnapshotsBySession",
                """
                {
                  "good":{"version":1,"snapshot":{"receivedItemCodes":["sword"]}},
                  "bad":{"version":99,"snapshot":{}}
                }
                """
                    .trimIndent(),
            )
            .commit()
        val store = SavedTrackerSessionStore(preferences)

        assertEquals(TrackerSessionSnapshot(), store.restoreSnapshot("bad"))
        assertEquals(
            TrackerSessionSnapshot(receivedItemCodes = setOf("sword")),
            store.restoreSnapshot("good"),
        )
        assertTrue(
            preferences.getString("trackerSnapshotsBySession", "").orEmpty().contains("\"good\"")
        )
        assertTrue(
            !preferences.getString("trackerSnapshotsBySession", "").orEmpty().contains("\"bad\"")
        )
    }

    @Test
    fun restoresPackConnectionAndRtlIdentifiersAfterStoreRecreation() {
        val packageRef =
            AppFileRef(
                id = "أطلس.poptracker",
                displayName = "حزمة أطلس",
                platformPath = "/packs/أطلس.poptracker",
            )
        val snapshot =
            TrackerSessionSnapshot(
                receivedItemCodes = setOf("مفتاح-١", "sword"),
                serverItemNamesById = mapOf(42L to "مفتاح-١"),
                serverLocationNamesById = mapOf(84L to "غرفة البداية"),
                selectedMapName = "خريطة البداية",
                selectedMarkerId = "علامة-١",
            )
        val original = SavedTrackerSessionStore(preferences)

        original.saveServer("wss://example.test")
        original.savePort("38281")
        original.saveSlot("لاعب-١")
        original.savePackage(packageRef)
        original.saveSnapshot("seed-١", snapshot)

        val recreated = SavedTrackerSessionStore(preferences)

        assertEquals(
            listOf(
                TrackerViewEvent.ServerProtocolChanged("wss://"),
                TrackerViewEvent.ServerChanged("example.test"),
                TrackerViewEvent.PortChanged("38281"),
                TrackerViewEvent.SlotChanged("لاعب-١"),
            ),
            recreated.restoreFieldEvents(),
        )
        assertEquals(packageRef, recreated.restorePackageRef())
        assertEquals(snapshot, recreated.restoreSnapshot("seed-١"))
        assertEquals("wss://example.test:38281", recreated.restoreConnectionServerUri())
    }

    @Test
    fun clearsUnavailablePackageWithoutClearingConnectionSettings() {
        val store = SavedTrackerSessionStore(preferences)
        store.saveServer("wss://example.test")
        store.savePort("38281")
        store.saveSlot("player")
        store.savePackage(
            AppFileRef(
                id = "ahit-poptracker.zip",
                displayName = "A Hat in Time",
                platformPath = "/sdcard/Download/ahit-poptracker.zip",
            )
        )
        store.saveSnapshot("session", TrackerSessionSnapshot(receivedItemCodes = setOf("hookshot")))

        store.clearPackageAndSnapshots()

        assertEquals(null, store.restorePackageRef())
        assertEquals(TrackerSessionSnapshot(), store.restoreSnapshot("session"))
        assertEquals("wss://example.test:38281", store.restoreConnectionServerUri())
        assertEquals(
            listOf(
                TrackerViewEvent.ServerProtocolChanged("wss://"),
                TrackerViewEvent.ServerChanged("example.test"),
                TrackerViewEvent.PortChanged("38281"),
                TrackerViewEvent.SlotChanged("player"),
            ),
            store.restoreFieldEvents(),
        )
    }

    @Test
    fun savesDownloadedPackageSourceWithTheSavedSession() {
        val store = SavedTrackerSessionStore(preferences)
        val packageRef =
            AppFileRef(
                id = "tunic.zip",
                displayName = "Tunic",
                platformPath = "/files/tunic.zip",
            )

        store.saveSlot("player")
        store.savePackage(packageRef, downloadSourceId = "poptracker/tunic")
        val id = store.saveActiveSession()
        store.beginNewSession()

        assertTrue(store.selectSavedSession(id) != null)
        assertEquals("poptracker/tunic", store.restorePackageDownloadSourceId())
    }

    @Test
    fun persistsInsecureProtocolAndMigratesSchemePrefixedServer() {
        preferences
            .edit()
            .putInt("storage-version", 1)
            .putString("server", "WS://example.test:38281")
            .commit()

        val store = SavedTrackerSessionStore(preferences)

        assertEquals(
            listOf(
                TrackerViewEvent.ServerProtocolChanged("ws://"),
                TrackerViewEvent.ServerChanged("example.test"),
                TrackerViewEvent.PortChanged("38281"),
            ),
            store.restoreFieldEvents(),
        )
        assertEquals("ws://example.test:38281", store.restoreConnectionServerUri())

        store.saveServerProtocol("wss://")
        assertEquals("wss://example.test:38281", store.restoreConnectionServerUri())
    }

    @Test
    fun roundTripsEverySnapshotFieldAndDiscardsOnlyInvalidEnvelopes() {
        val snapshot =
            TrackerSessionSnapshot(
                receivedItemCodes = setOf("sword", "مفتاح"),
                receivedItemCounts = mapOf("sword" to 3),
                receivedItemIndexes = setOf(0, 4),
                serverItemNamesById = mapOf(9007199254740993L to "Large item"),
                serverLocationNamesById = mapOf(-42L to "Negative location"),
                checkedLocationKeys = setOf("checked"),
                pendingLocationKeys = setOf("pending"),
                selectedMapName = "Map",
                selectedMarkerId = "Marker",
            )
        val store = SavedTrackerSessionStore(preferences)
        store.saveSnapshot("good", snapshot)
        val encoded = JSONObject(preferences.getString("trackerSnapshotsBySession", null)!!)
        encoded.put("wrong-type", 12)
        encoded.put("missing-payload", JSONObject().put("version", 1))
        encoded.put(
            "string-version",
            JSONObject().put("version", "1").put("snapshot", JSONObject()),
        )
        preferences.edit().putString("trackerSnapshotsBySession", encoded.toString()).commit()

        val recreated = SavedTrackerSessionStore(preferences)
        for (key in listOf("wrong-type", "missing-payload", "string-version")) {
            assertEquals(TrackerSessionSnapshot(), recreated.restoreSnapshot(key))
        }
        assertEquals(snapshot, recreated.restoreSnapshot("good"))
        assertEquals(
            setOf("good"),
            JSONObject(preferences.getString("trackerSnapshotsBySession", null)!!)
                .keys()
                .asSequence()
                .toSet(),
        )
    }

    @Test
    fun corruptSnapshotCollectionIsRemovedWhileCorruptSessionIndexReadsEmpty() {
        preferences
            .edit()
            .putInt("storage-version", 3)
            .putString("trackerSnapshotsBySession", "not-json")
            .putString("savedSessions", "not-json")
            .commit()
        val store = SavedTrackerSessionStore(preferences)

        assertEquals(TrackerSessionSnapshot(), store.restoreSnapshot("session"))
        assertTrue(!preferences.contains("trackerSnapshotsBySession"))
        assertEquals(emptyList<Any>(), store.savedSessions())
        assertEquals("not-json", preferences.getString("savedSessions", null))
    }

    @Test
    fun legacyConnectionMigrationKeepsExplicitPortAndRemovesOldUnkeyedSnapshot() {
        preferences
            .edit()
            .putInt("storage-version", 1)
            .putString("server", " WS://legacy.test:1111/ ")
            .putString("port", "2222")
            .putString("trackerSnapshot", "old")
            .commit()
        val store = SavedTrackerSessionStore(preferences)

        assertEquals("ws://legacy.test:2222", store.restoreConnectionServerUri())
        assertEquals("legacy.test", preferences.getString("server", null))
        assertEquals(3, preferences.getInt("storage-version", 0))
        assertTrue(!preferences.contains("trackerSnapshot"))
    }

    @Test
    fun versionTwoUpgradePreservesWorkspaceAndUnknownVersionClearsOwnedStorage() {
        preferences
            .edit()
            .putInt("storage-version", 2)
            .putString("server", "example.test")
            .putString("slot", "Player")
            .putString("trackerMode", TrackerMode.TextClientOnly.name)
            .putString("unrelated-setting", "keep")
            .commit()
        passwordPreferences
            .edit()
            .putString("password", "secret")
            .putString("password:old", "old-secret")
            .commit()
        val store = SavedTrackerSessionStore(preferences, passwordPreferences)
        assertTrue(store.restoreFieldEvents().contains(TrackerViewEvent.SlotChanged("Player")))
        assertEquals(3, preferences.getInt("storage-version", 0))

        preferences
            .edit()
            .putInt("storage-version", 99)
            .putString("savedSessions", "{}")
            .putString("activeSavedSession", "old")
            .putString("packagePath", "/old.zip")
            .commit()
        store.restoreFieldEvents()

        assertEquals("keep", preferences.getString("unrelated-setting", null))
        assertEquals(TrackerMode.TextClientOnly.name, preferences.getString("trackerMode", null))
        for (key in
            listOf("server", "slot", "savedSessions", "activeSavedSession", "packagePath")) {
            assertTrue(!preferences.contains(key))
        }
        assertTrue(!passwordPreferences.contains("password"))
        assertEquals("old-secret", passwordPreferences.getString("password:old", null))
    }

    @Test
    fun passwordsMigrateAndRemainSeparateFromSavedSessionRecords() {
        preferences.edit().putString("password", "legacy-secret").commit()
        val store = SavedTrackerSessionStore(preferences, passwordPreferences)
        assertTrue(
            store.restoreFieldEvents().contains(TrackerViewEvent.PasswordChanged("legacy-secret"))
        )
        assertTrue(!preferences.contains("password"))
        assertEquals("legacy-secret", passwordPreferences.getString("password", null))
        store.saveSlot("Player")
        val id = store.saveActiveSession()

        assertEquals("legacy-secret", passwordPreferences.getString("password:$id", null))
        assertTrue(!preferences.getString("savedSessions", null)!!.contains("legacy-secret"))
        assertEquals(listOf(TrackerViewEvent.SavedSessionWorkspaceReset), store.beginNewSession())
        assertTrue(!passwordPreferences.contains("password"))
        val events = store.selectSavedSession(id, " 38282 ")!!
        assertEquals(TrackerViewEvent.SavedSessionWorkspaceReset, events.first())
        assertTrue(events.contains(TrackerViewEvent.PasswordChanged("legacy-secret")))
        assertTrue(events.contains(TrackerViewEvent.PortChanged("38282")))
        assertEquals(id, store.activeSavedSessionId())
        assertEquals("38282", store.savedSessions().single().port)
    }

    @Test
    fun customNameSurvivesResaveAndDeletingActiveSessionPreservesWorkspaceFields() {
        val store = SavedTrackerSessionStore(preferences, passwordPreferences)
        val id =
            store.saveActiveSession(
                "Game",
                SavedTrackerConnection("ws://", " host.test ", " 1111 ", " Player ", "secret"),
            )
        assertEquals("Player · Game", store.savedSessions().single().displayName)
        assertTrue(store.renameSavedSession(id, " Custom name "))
        assertTrue(!store.renameSavedSession(id, " "))
        assertEquals(id, store.saveActiveSession("New Game"))
        assertEquals("Custom name", store.savedSessions().single().displayName)
        assertTrue(!store.deleteSavedSession("missing"))

        assertTrue(store.deleteSavedSession(id))
        assertEquals(null, store.activeSavedSessionId())
        assertEquals(emptyList<Any>(), store.savedSessions())
        assertTrue(!passwordPreferences.contains("password:$id"))
        assertEquals("secret", passwordPreferences.getString("password", null))
        assertTrue(store.restoreFieldEvents().contains(TrackerViewEvent.SlotChanged("Player")))
    }

    @Test
    fun sessionIndexFiltersNamelessRecordsAndSortsByLastUseWithModeFallback() {
        preferences
            .edit()
            .putInt("storage-version", 3)
            .putString(
                "savedSessions",
                """
                {"old":{"name":"Old","lastUsed":1,"trackerMode":"Unknown","slot":"A"},
                 "new":{"name":"New","lastUsed":3,"trackerMode":"TextClientOnly","packageGame":"Game"},
                 "nameless":{"lastUsed":9},"not-object":12}
                """
                    .trimIndent(),
            )
            .commit()
        val sessions = SavedTrackerSessionStore(preferences).savedSessions()

        assertEquals(listOf("new", "old"), sessions.map { it.id })
        assertEquals(TrackerMode.TextClientOnly, sessions[0].trackerMode)
        assertEquals("Game", sessions[0].gameName)
        assertEquals(TrackerMode.PopTracker, sessions[1].trackerMode)
        assertEquals("A", sessions[1].username)
    }

    @Test
    fun legacyWorkspaceIsIndexedOnlyOnceAndPackageUnselectionKeepsProgress() {
        preferences.edit().putString("server", "example.test").putString("slot", "Player").commit()
        val store = SavedTrackerSessionStore(preferences)
        val id = store.savedSessions().single().id
        assertEquals(id, store.savedSessions().single().id)
        assertEquals(id, store.activeSavedSessionId())
        val ref = AppFileRef("pack.zip", "Pack", "/packs/pack.zip")
        assertTrue(!store.savePackage(ref, "variant", "Game", "source"))
        assertTrue(store.savePackage(ref.copy(platformPath = "/other/pack.zip")))
        store.saveSnapshot("session", TrackerSessionSnapshot(receivedItemCodes = setOf("sword")))

        store.clearPackage()

        assertEquals(null, store.restorePackageRef())
        assertEquals(
            TrackerSessionSnapshot(receivedItemCodes = setOf("sword")),
            store.restoreSnapshot("session"),
        )
        assertEquals("wss://example.test", store.restoreConnectionServerUri())
    }
}
