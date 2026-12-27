package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.feature.tracker.domain.resolveLocationAccessibility
import dev.nattle.waystone.feature.tracker.domain.resolveLuaLocationRules
import kotlin.test.assertEquals

internal fun locationAliasPriorityArchive() =
    ParserTestArchive(
        mapOf(
            "manifest.json" to
                """{"name":"Alias priority regression","game_name":"Test","package_uid":"alias_priority"}""",
            "items/items.json" to """[{"name":"Gate","type":"toggle","codes":"gate"}]""",
            "locations/locations.json" to
                """[
      {"name":"Alias source","sections":[{"name":"Alias","ref":"@A/B/Check"}]},
      {"name":"First","children":[{"name":"D"}]},
      {"name":"Conflicting alias source","sections":[{"name":"Alias","ref":"@C/D/Check"}]},
      {"name":"Conflicting alias dependent","access_rules":["@D/Check"],"sections":[{"name":"Check"}]},
      {"name":"Alias dependent","access_rules":["@B/Check"],"sections":[{"name":"Check"}]},
      {"name":"Room","access_rules":["gate"]},
      {"name":"Other","children":[{"name":"Room","sections":[{"name":"Check"}]}]},
      {"name":"Left","children":[{"name":"Gate","access_rules":["gate"]}]},
      {"name":"Right","children":[{"name":"Gate","sections":[{"name":"Check"}]}]},
      {"name":"Exact parent dependent","access_rules":["@Room"],"sections":[{"name":"Check"}]},
      {"name":"Exact sectionless parent dependent","access_rules":["@Room/Check"],"sections":[{"name":"Check"}]},
      {"name":"First suffix parent dependent","access_rules":["@Gate/Check"],"sections":[{"name":"Check"}]},
      {"name":"Lua parent dependent","access_rules":["^${'$'}ExactRoomLevel"],"sections":[{"name":"Check"}]}
    ]""",
            "scripts/init.lua" to
                """
                Tracker:AddItems('items/items.json')
                Tracker:AddLocations('locations/locations.json')
                function ExactRoomLevel(_) return Tracker:FindObjectForCode('@Room').AccessibilityLevel end
                """
                    .trimIndent(),
        )
    )

internal suspend fun assertPopTrackerLocationAliasPriority(runtimeFactory: () -> LuaPackRuntime) {
    val runtimes = mutableListOf<LuaPackRuntime>()
    try {
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader {
                        runtimeFactory().also { runtimes += it }
                    },
                )
                .load(locationAliasPriorityArchive(), "standard")
                .getOrThrow()
        val session = loaded.luaSession
        val values =
            loaded.loadedPackage.resolveLuaLocationRules(
                session,
                mapOf("gate" to 0),
                setOf("^${'$'}ExactRoomLevel"),
                setOf("gate"),
                RuleEvaluator(),
                NoOpPopLogger,
            )
        assertEquals(
            0,
            runtimes.last().callInteger("ExactRoomLevel", ""),
            "An accessible suffix cannot overwrite an inaccessible exact parent in Lua",
        )
        val access = loaded.loadedPackage.resolveLocationAccessibility(values, RuleEvaluator())
        assertEquals(0, access["@Lua parent dependent/Check"] ?: 0)
        assertEquals(emptyList(), session.drainCallbackErrors())
    } finally {
        runtimes.forEach { it.close() }
    }
}
