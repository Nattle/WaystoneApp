package dev.nattle.waystone.feature.universaltracker.data

import dev.nattle.packsanity.runtime.IosUniversalTrackerJsonRuntime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.*
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID

/** Uses the actual dispatch queue, C bridge, staged AP core, and statically linked extensions. */
class IosUniversalTrackerJsonRuntimeTest {
    private fun runtimeRoot(): String {
        val executable = NSProcessInfo.processInfo.arguments.first() as String
        val root = FileSystem.SYSTEM.canonicalize(executable.toPath()).parent!! / "UTRuntime"
        check(FileSystem.SYSTEM.exists(root / "modules/packsanity-runtime-id.txt")) {
            "Simulator tests require stageIosSimulatorArm64TestPythonResources"
        }
        return root.toString()
    }

    private fun runtime(): IosUniversalTrackerJsonRuntime {
        val root = runtimeRoot()
        return IosUniversalTrackerJsonRuntime(root, "$root/modules")
    }

    private fun worldRequest(packageRoot: String): String = buildJsonObject {
        put("apworld_path", "${runtimeRoot()}/modules/bundled-apworlds/$packageRoot.apworld")
        put("package_root", packageRoot)
    }
        .toString()

    @Test
    fun switchesRealArchivesAndReplaysLiveStateAfterReconnect() {
        val yaml = "${NSTemporaryDirectory()}waystone-ut-${NSUUID.UUID().UUIDString}.yaml".toPath()
        try {
            for ((packageRoot, game) in
                listOf(
                    "dlcquest" to "DLCQuest",
                    "celeste64" to "Celeste 64",
                    "dlcquest" to "DLCQuest",
                )) {
                FileSystem.SYSTEM.write(yaml) { writeUtf8("game: $game\nname: Fixture\n") }
                runtime().use { bridge ->
                    val loaded =
                        Json.parseToJsonElement(bridge.loadWorld(worldRequest(packageRoot)))
                            .jsonObject
                    assertTrue(loaded["games"]!!.jsonArray.contains(JsonPrimitive(game)))
                    val initial =
                        Json.parseToJsonElement(
                                bridge.initializeTracker(
                                    buildJsonObject {
                                        put("game", game)
                                        put("slot", 1)
                                        put("slot_name", "Fixture")
                                        put("slot_data", buildJsonObject {})
                                        put("yaml_path", yaml.toString())
                                    }
                                        .toString()
                                )
                            )
                            .jsonObject
                    FileSystem.SYSTEM.delete(yaml)
                    val locations = initial["locations"]!!.jsonArray
                    val ids = locations.map { it.jsonObject["id"]!! }
                    assertTrue(ids.isNotEmpty())
                    val itemId = initial["inventory"]!!.jsonArray.first().jsonObject["id"]!!
                    val updated =
                        Json.parseToJsonElement(
                                bridge.updateState(
                                    buildJsonObject {
                                        put(
                                            "received_items",
                                            buildJsonArray {
                                                add(
                                                    buildJsonObject {
                                                        put("item_id", itemId)
                                                        put("location_id", -1)
                                                        put("player", 1)
                                                        put("flags", 1)
                                                    }
                                                )
                                            },
                                        )
                                        put(
                                            "checked_locations",
                                            buildJsonArray { add(ids.first()) },
                                        )
                                        put("missing_locations", JsonArray(ids.drop(1)))
                                        put(
                                            "slot_data",
                                            buildJsonObject { put("validation_metadata", 1) },
                                        )
                                    }
                                        .toString()
                                )
                            )
                            .jsonObject
                    assertEquals(game, updated["game"]!!.jsonPrimitive.content)
                    assertEquals(
                        ids.toSet(),
                        updated["locations"]!!.jsonArray.map { it.jsonObject["id"]!! }.toSet(),
                    )
                    assertEquals(
                        1,
                        updated["locations"]!!.jsonArray.count {
                            it.jsonObject["checked"]!!.jsonPrimitive.boolean
                        },
                    )
                    assertEquals(
                        1,
                        updated["inventory"]!!.jsonArray.sumOf {
                            it.jsonObject["count"]!!.jsonPrimitive.int
                        },
                    )
                    val completed = ids.dropLast(1)
                    fun replayMembership(missing: List<JsonElement>) =
                        Json.parseToJsonElement(
                                bridge.updateState(
                                    buildJsonObject {
                                        put("checked_locations", JsonArray(completed))
                                        put("missing_locations", JsonArray(missing))
                                    }
                                        .toString()
                                )
                            )
                            .jsonObject
                            .getValue("locations")
                            .jsonArray
                            .map { it.jsonObject }
                    val finished = replayMembership(emptyList())
                    assertEquals(completed.toSet(), finished.map { it["id"] }.toSet())
                    assertTrue(finished.all { it.getValue("checked").jsonPrimitive.boolean })
                    val serverOnly = JsonPrimitive((1L shl 53) - 1)
                    val incomplete = replayMembership(listOf(serverOnly))
                    assertEquals(
                        completed.toSet() + serverOnly,
                        incomplete.map { it["id"] }.toSet(),
                    )
                    assertEquals(
                        JsonNull,
                        incomplete.single { it["id"] == serverOnly }["reachable"],
                    )
                }
            }
        } finally {
            FileSystem.SYSTEM.delete(yaml, mustExist = false)
        }
    }

    @Test
    fun closingOneRuntimeLeavesAnotherUsableAndClosedCallsFail() {
        val first = runtime()
        val second = runtime()
        try {
            first.loadWorld(worldRequest("dlcquest"))
            first.close()
            first.close()
            assertFailsWith<IllegalStateException> { first.loadWorld(worldRequest("dlcquest")) }
            val loaded =
                Json.parseToJsonElement(second.loadWorld(worldRequest("celeste64"))).jsonObject
            assertTrue(loaded["games"]!!.jsonArray.contains(JsonPrimitive("Celeste 64")))
        } finally {
            first.close()
            second.close()
        }
    }

    @Test
    fun failedWorldLoadCanBeClosedAndReplaced() {
        runtime().use { bridge ->
            assertFailsWith<IllegalStateException> {
                bridge.loadWorld("""{"apworld_path":"/missing.apworld","package_root":"missing"}""")
            }
        }
        runtime().use { bridge ->
            val loaded =
                Json.parseToJsonElement(bridge.loadWorld(worldRequest("dlcquest"))).jsonObject
            assertTrue(loaded["games"]!!.jsonArray.contains(JsonPrimitive("DLCQuest")))
        }
    }
}
