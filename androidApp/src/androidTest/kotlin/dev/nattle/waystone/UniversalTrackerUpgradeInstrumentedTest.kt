package dev.nattle.waystone

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import dev.nattle.packsanity.ut.PythonRuntimeAssets
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.TrackerSessionSnapshot
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Two separately invoked phases surrounding adb install -r on the same disposable device. */
class UniversalTrackerUpgradeInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val record
        get() = File(context.filesDir, "ut-upgrade-regression.json")

    private val preferences
        get() = context.getSharedPreferences("ut-upgrade-regression", Context.MODE_PRIVATE)

    private val native = UniversalTrackerNativeInstrumentedTest()
    private val snapshot =
        TrackerSessionSnapshot(
            receivedItemCodes = setOf("مفتاح-١", "sword"),
            selectedMapName = "خريطة البداية",
        )

    @Test
    fun seedBeforeUpgrade() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("upgradePhase") == "seed")
        val paths = PythonRuntimeAssets(context).install()
        native.runtime().use { bridge ->
            native.load(bridge, "celeste64")
            assertEquals(
                45,
                native.initialize(bridge, "Celeste 64").getJSONArray("locations").length(),
            )
        }
        val archive = bundledApWorld(context, "celeste64.apworld")
        val retained = File(context.filesDir, "upgrade-celeste64.apworld")
        archive.copyTo(retained, overwrite = true)
        val store = SavedTrackerSessionStore(preferences)
        store.savePackage(AppFileRef(retained.name, "Celeste 64", retained.path))
        store.saveSlot("لاعب-١")
        val session = store.saveActiveSession(gameName = "Celeste 64")
        store.saveSnapshot(session, snapshot)
        assertTrue(preferences.edit().commit()) // Flush async writes before package replacement.
        record.writeText(
            JSONObject()
                .put("modulePath", paths.modulePath)
                .put("session", session)
                .put("archive", retained.path)
                .toString()
        )
    }

    @Test
    fun verifyAfterUpgrade() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("upgradePhase") == "verify")
        assertTrue("Upgrade seed was not run or application data was cleared", record.isFile)
        val before = JSONObject(record.readText())
        val paths = PythonRuntimeAssets(context).install()
        val packagedId =
            context.assets.open("packsanity/packsanity-runtime-id.txt").bufferedReader().use {
                it.readText()
            }
        assertEquals(packagedId, File(paths.modulePath).parentFile!!.name)
        assertEquals(packagedId, File(paths.modulePath, "packsanity-runtime-id.txt").readText())
        assertTrue(File(before.getString("modulePath")).isDirectory)
        val store = SavedTrackerSessionStore(preferences)
        assertEquals(before.getString("session"), store.savedSessions().single().id)
        assertEquals("لاعب-١", store.savedSessions().single().username)
        assertEquals(snapshot, store.restoreSnapshot(before.getString("session")))
        assertEquals(before.getString("archive"), store.restorePackageRef()!!.platformPath)
        native.runtime().use { bridge ->
            bridge.loadWorld(
                JSONObject()
                    .put("apworld_path", before.getString("archive"))
                    .put("package_root", "celeste64")
                    .toString()
            )
            assertEquals(
                45,
                native.initialize(bridge, "Celeste 64").getJSONArray("locations").length(),
            )
        }
    }
}
