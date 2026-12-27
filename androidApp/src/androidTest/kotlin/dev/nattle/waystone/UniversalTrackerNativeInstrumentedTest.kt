package dev.nattle.waystone

import androidx.test.platform.app.InstrumentationRegistry
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntime
import dev.nattle.packsanity.runtime.AndroidUniversalTrackerJsonRuntime
import dev.nattle.packsanity.ut.PythonRuntimeAssets
import java.io.File
import java.util.zip.ZipInputStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Exercises the installed app's assets, JNI library and worker, never a recording bridge. */
class UniversalTrackerNativeInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    internal fun runtime(): UniversalTrackerJsonRuntime =
        AndroidUniversalTrackerJsonRuntime.fromAssets(context)

    internal fun load(bridge: UniversalTrackerJsonRuntime, root: String): JSONObject {
        return JSONObject(
            bridge.loadWorld(
                JSONObject()
                    .put("apworld_path", bundledApWorld(context, "$root.apworld").absolutePath)
                    .put("package_root", root)
                    .toString()
            )
        )
    }

    internal fun initialize(bridge: UniversalTrackerJsonRuntime, game: String): JSONObject {
        val yaml = File.createTempFile("ut-regression-", ".yaml", context.cacheDir)
        try {
            // Non-default generation: include the Celeste signs, exclude friends and cars.
            yaml.writeText(
                if (game == "Celeste 64")
                    "game: $game\nname: Fixture\n$game:\n  friendsanity: false\n  signsanity: true\n  carsanity: false\n  checkpointsanity: false\n"
                else "game: $game\nname: Fixture\n"
            )
            return JSONObject(
                bridge.initializeTracker(
                    JSONObject()
                        .put("game", game)
                        .put("slot", 1)
                        .put("slot_name", "Fixture")
                        .put("slot_data", JSONObject())
                        .put("yaml_path", yaml.path)
                        .toString()
                )
            )
        } finally {
            yaml.delete()
        }
    }

    private fun packagedAdapterSource(): String =
        ZipInputStream(context.assets.open("packsanity/runtime.zip")).use { archive ->
            while (true) {
                val entry = archive.nextEntry ?: error("Missing packaged tracker adapter")
                if (entry.name == "modules/packsanity_ut_adapter.py") {
                    return@use archive.bufferedReader().readText()
                }
            }
            @Suppress("UNREACHABLE_CODE") error("Missing packaged tracker adapter")
        }

    private fun objects(array: JSONArray) = (0 until array.length()).map(array::getJSONObject)

    private fun ids(result: JSONObject) =
        objects(result.getJSONArray("locations")).map { it.getLong("id") }.toSet()

    @Test
    fun switchesGamesAndReconnectsWithoutLeakingCheckedStateOrInventory() {
        for ((root, game) in
            listOf(
                "celeste64" to "Celeste 64",
                "dlcquest" to "DLCQuest",
                "celeste64" to "Celeste 64",
            )) {
            runtime().use { bridge ->
                assertTrue(load(bridge, root).getJSONArray("games").toString().contains(game))
                val initial = initialize(bridge, game)
                val expected = ids(initial)
                if (root == "celeste64") {
                    // From the locked AP core's Locations.py; independent of runtime output.
                    assertEquals(
                        ((0L..29L) + (0x200L..0x204L) + (0x400L..0x409L))
                            .map { 0xCA0000L + it }
                            .toSet(),
                        expected,
                    )
                }
                assertTrue(expected.isNotEmpty())
                assertEquals(
                    0,
                    objects(initial.getJSONArray("locations")).count { it.getBoolean("checked") },
                )
                assertEquals(
                    0,
                    objects(initial.getJSONArray("inventory")).sumOf { it.getInt("count") },
                )
                val item = initial.getJSONArray("inventory").getJSONObject(0).getLong("id")
                val checked = expected.first()
                val updated =
                    JSONObject(
                        bridge.updateState(
                            JSONObject()
                                .put("checked_locations", JSONArray(listOf(checked)))
                                .put(
                                    "missing_locations",
                                    JSONArray(expected.filter { it != checked }),
                                )
                                .put(
                                    "received_items",
                                    JSONArray()
                                        .put(
                                            JSONObject()
                                                .put("item_id", item)
                                                .put("location_id", -1)
                                                .put("player", 1)
                                                .put("flags", 1)
                                        ),
                                )
                                .put("slot_data", JSONObject().put("validation_metadata", 1))
                                .toString()
                        )
                    )
                assertEquals(expected, ids(updated))
                assertEquals(
                    setOf(checked),
                    objects(updated.getJSONArray("locations"))
                        .filter { it.getBoolean("checked") }
                        .map { it.getLong("id") }
                        .toSet(),
                )
                assertEquals(
                    1,
                    objects(updated.getJSONArray("inventory"))
                        .single { it.getLong("id") == item }
                        .getInt("count"),
                )
                val completeIds = expected - expected.last()
                val snapshot =
                    JSONObject()
                        .put("checked_locations", JSONArray(completeIds.toList()))
                        .put("missing_locations", JSONArray())
                val complete = JSONObject(bridge.updateState(snapshot.toString()))
                assertEquals(completeIds, ids(complete))
                assertTrue(
                    objects(complete.getJSONArray("locations")).all { it.getBoolean("checked") }
                )

                val serverOnly = (1L shl 53) - 1
                snapshot.put("missing_locations", JSONArray(listOf(serverOnly)))
                val incomplete = JSONObject(bridge.updateState(snapshot.toString()))
                assertEquals(completeIds + serverOnly, ids(incomplete))
                val unmatched =
                    objects(incomplete.getJSONArray("locations")).single {
                        it.getLong("id") == serverOnly
                    }
                assertTrue(unmatched.isNull("reachable"))
                assertEquals(false, unmatched.getBoolean("checked"))
            }
        }
    }

    @Test
    fun failedInitializationCanBeClosedAndReplacedWhileAnotherRuntimeStaysUsable() {
        runtime().use { survivor ->
            load(survivor, "celeste64")
            runtime().use { failed ->
                load(failed, "dlcquest")
                assertThrows(IllegalStateException::class.java) {
                    failed.initializeTracker(
                        """{"game":"Not a registered game","slot":1,"slot_data":{}}"""
                    )
                }
            }
            assertEquals(45, ids(initialize(survivor, "Celeste 64")).size)
            val closed = runtime()
            load(closed, "dlcquest")
            closed.close()
            closed.close()
            assertThrows(IllegalStateException::class.java) { closed.updateState("{}") }
            runtime().use { replacement ->
                load(replacement, "dlcquest")
                assertTrue(ids(initialize(replacement, "DLCQuest")).isNotEmpty())
            }
        }
    }

    @Test
    fun installerIgnoresOldCacheRetriesPartialExtractionAndReusesCompletedCache() {
        val id =
            context.assets.open("packsanity/packsanity-runtime-id.txt").bufferedReader().use {
                it.readText()
            }
        val root = File(context.noBackupFilesDir, id)
        val previousRuntime = id.substringAfterLast('-').toInt() - 1
        val old = File(context.noBackupFilesDir, "waystone-ut-runtime-$previousRuntime")
        val sentinel = File(old, "modules/obsolete-regression.txt")
        sentinel.parentFile!!.mkdirs()
        sentinel.writeText("old payload")
        try {
            root.deleteRecursively()
            val partial = File(root, "modules/packsanity_ut_adapter.py")
            partial.parentFile!!.mkdirs()
            partial.writeText("interrupted extraction")
            val paths = PythonRuntimeAssets(context).install()
            assertEquals(root.canonicalFile, File(paths.modulePath).parentFile!!.canonicalFile)
            assertEquals(id, File(paths.modulePath, "packsanity-runtime-id.txt").readText())
            assertEquals(
                packagedAdapterSource(),
                partial.readText(),
            )
            assertEquals("old payload", sentinel.readText())
            val installed = File(root, ".installed-aarch64-linux-android")
            assertTrue(installed.isFile)
            val modified = partial.lastModified()
            assertEquals(paths.modulePath, PythonRuntimeAssets(context).install().modulePath)
            assertEquals(modified, partial.lastModified())
            runtime().use { bridge ->
                load(bridge, "celeste64")
                assertEquals(45, ids(initialize(bridge, "Celeste 64")).size)
            }
        } finally {
            sentinel.delete()
        }
    }
}
