package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaRefreshProtectionException
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.feature.tracker.domain.resolveLocationAccessibility
import dev.nattle.waystone.feature.tracker.domain.resolveLuaLocationRules
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Original tiny topology: parsed region -> Lua paired doors -> parsed destination. */
internal suspend fun assertPopTrackerLocationCycles(runtimeFactory: () -> LuaPackRuntime) {
    val archive =
        ParserTestArchive(
            mapOf(
                "manifest.json" to
                    """{"name":"Cycle regression","game_name":"Test","package_uid":"cycle","variants":{"standard":{"display_name":"Map"}}}""",
                "items/items.json" to """[{"name":"Key","type":"toggle","codes":"key"}]""",
                "locations/locations.json" to
                    """[
          {"name":"Start","access_rules":["key"]},
          {"name":"A","access_rules":["@Start","^${'$'}Connected|A"]},
          {"name":"B","access_rules":["^${'$'}Connected|B"]},
          {"name":"Destination","access_rules":["@B"],"sections":[{"name":"Check"}]},
          {"name":"Inspect dependent","sections":[{"name":"Check","access_rules":["@Inspect/Break"]}]},
          {"name":"Inspect","sections":[{"name":"Break","inspectable_sequence_break":true,"access_rules":["key"]}]}
        ]""",
                "scripts/init.lua" to
                    """
                    Tracker:AddItems('items/items.json')
                    Tracker:AddLocations('locations/locations.json')
                    function Connected(door)
                      return Tracker:FindObjectForCode(door == 'A' and '@B' or '@A').AccessibilityLevel
                    end
                    """
                        .trimIndent(),
            )
        )
    val runtimes = mutableListOf<LuaPackRuntime>()
    try {
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { runtimeFactory().also { runtimes += it } },
                )
                .load(archive, "standard")
                .getOrThrow()
        val session = loaded.luaSession
        val rules = setOf("^${'$'}Connected|A", "^${'$'}Connected|B")
        val evaluator = RuleEvaluator()
        fun destination(): Int {
            val values =
                loaded.loadedPackage.resolveLuaLocationRules(
                    session,
                    emptyMap(),
                    rules,
                    setOf("key"),
                    evaluator,
                    NoOpPopLogger,
                )
            val access = loaded.loadedPackage.resolveLocationAccessibility(values, evaluator)
            assertEquals(5, access["@Inspect/Break"] ?: 0)
            assertEquals(5, access["@Inspect dependent/Check"] ?: 0)
            runtimes
                .last()
                .execute(
                    "assert(Tracker:FindObjectForCode('@Inspect dependent/Check').AccessibilityLevel == 5)",
                    "@verification/inspect_dependency.lua",
                )
            return access["@Destination/Check"] ?: 0
        }
        val activeRuntime = runtimes.last()
        activeRuntime.execute(
            """
            changes = 0
            zero_changes = 0
            ScriptHost:AddOnLocationSectionChangedHandler('observe', function(section)
              if section.FullID == 'Destination/Check' then
                changes = changes + 1
                if section.AccessibilityLevel == 0 then zero_changes = zero_changes + 1 end
              end
            end)
            function change_count(_) return changes end
            function zero_count(_) return zero_changes end
            """
                .trimIndent(),
            "@verification/location_changes.lua",
        )
        assertEquals(0, destination())
        activeRuntime.execute(
            "function cycle_inspect_level(_) return Tracker:FindObjectForCode('@Inspect/Break').AccessibilityLevel end",
            "@verification/inspect_level.lua",
        )
        assertEquals(
            5,
            activeRuntime.callInteger("cycle_inspect_level", ""),
            "Preserve the previous section mirror's explicit sequence-break level",
        )
        activeRuntime.execute(
            "Tracker:FindObjectForCode('key').Active = true",
            "@verification/acquire.lua",
        )
        assertEquals(
            6,
            destination(),
            "Lua paired doors must see region access in the same refresh",
        )
        assertEquals(1, activeRuntime.callInteger("change_count", ""))
        assertEquals(6, destination(), "Repeated refresh retains access")
        assertEquals(
            1,
            activeRuntime.callInteger("change_count", ""),
            "Unchanged refresh must not notify",
        )
        assertEquals(
            0,
            activeRuntime.callInteger("zero_count", ""),
            "No intermediate zero notification",
        )
        activeRuntime.execute(
            "Tracker:FindObjectForCode('key').Active = false",
            "@verification/remove.lua",
        )
        assertEquals(
            0,
            destination(),
            "A reciprocal Lua cycle cannot retain access after item removal",
        )
        assertEquals(
            2,
            activeRuntime.callInteger("change_count", ""),
            "One notification for the transition",
        )
        assertEquals(1, activeRuntime.callInteger("zero_count", ""))
        activeRuntime.execute(
            "Tracker:FindObjectForCode('key').Active = true",
            "@verification/acquire.lua",
        )
        assertEquals(6, destination())
        session.resetLocalOverrides()
        activeRuntime.execute(
            "Tracker:FindObjectForCode('key').Active = false",
            "@verification/remove.lua",
        )
        assertEquals(0, destination(), "Reconnect/reset must rebuild the graph")
        assertEquals(emptyList(), session.drainCallbackErrors())
    } finally {
        runtimes.forEach { it.close() }
    }
}

internal suspend fun assertCallbackDependenciesSettle(runtimeFactory: () -> LuaPackRuntime) {
    val archive =
        ParserTestArchive(
            mapOf(
                "manifest.json" to
                    """{"name":"Callbacks","game_name":"Test","package_uid":"callbacks","variants":{"standard":{"display_name":"Map"}}}""",
                "items/items.json" to
                    """[{"name":"Key","type":"toggle","codes":"key"},{"name":"Reward","type":"toggle","codes":"reward"},{"name":"Final","type":"toggle","codes":"final"}]""",
                "locations/locations.json" to
                    """[{"name":"First","access_rules":["key"],"sections":[{"name":"Check"}]},{"name":"Second","access_rules":["reward"],"sections":[{"name":"Check"}]},{"name":"Third","access_rules":["final"],"sections":[{"name":"Check"}]}]""",
                "scripts/init.lua" to
                    """
                    Tracker:AddItems('items/items.json')
                    Tracker:AddLocations('locations/locations.json')
                    changes = 0
                    ScriptHost:AddOnLocationSectionChangedHandler('chain', function(section)
                      if section.FullID == 'First/Check' then
                        changes = changes + 1
                        Tracker:FindObjectForCode('reward').Active = section.AccessibilityLevel > 0
                      elseif section.FullID == 'Second/Check' then
                        changes = changes + 1
                        Tracker:FindObjectForCode('final').Active = section.AccessibilityLevel > 0
                      end
                    end)
                    function change_count(_) return changes end
                    """
                        .trimIndent(),
            )
        )
    val runtimes = mutableListOf<LuaPackRuntime>()
    try {
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { runtimeFactory().also { runtimes += it } },
                )
                .load(archive, "standard")
                .getOrThrow()
        val session = loaded.luaSession
        val evaluator = RuleEvaluator()
        fun refresh(): Map<String, Int> =
            loaded.loadedPackage.resolveLuaLocationRules(
                session,
                emptyMap(),
                emptySet(),
                setOf("key", "reward", "final"),
                evaluator,
                NoOpPopLogger,
            )
        session.setProviderCounts(mapOf("key" to 1))
        val values = refresh()
        assertEquals(1, values["reward"], "Callback provider must be in the same snapshot")
        assertEquals(1, values["final"], "Chained callback provider must be in the same snapshot")
        assertEquals(
            6,
            loaded.loadedPackage.resolveLocationAccessibility(values, evaluator)["@Third/Check"],
        )
        assertEquals(2, runtimes.last().callInteger("change_count", ""))
        refresh()
        assertEquals(
            2,
            runtimes.last().callInteger("change_count", ""),
            "Unchanged access must not notify",
        )
        session.setProviderCounts(mapOf("key" to 0))
        val removed = refresh()
        assertEquals(0, removed["reward"])
        assertEquals(0, removed["final"])
        assertEquals(4, runtimes.last().callInteger("change_count", ""))
        runtimes
            .last()
            .execute(
                """
                heavy_changes = 0
                ScriptHost:AddOnLocationSectionChangedHandler('heavy', function(section)
                  if section.FullID == 'Second/Check' then
                    heavy_changes = heavy_changes + 1
                    if heavy_changes < 301 then
                      Tracker:FindObjectForCode('reward').Active = section.AccessibilityLevel == 0
                    end
                  end
                end)
                function heavy_count(_) return heavy_changes end
                """
                    .trimIndent(),
                "@verification/heavy.lua",
            )
        session.setProviderCounts(mapOf("key" to 1))
        val heavy = session.withRefresh { refresh() }
        assertEquals(301, runtimes.last().callInteger("heavy_count", ""))
        assertEquals(1, heavy["reward"])
        runtimes
            .last()
            .execute(
                "ScriptHost:RemoveOnLocationSectionChangedHandler('heavy')",
                "@verification/remove.lua",
            )
        session.setProviderCounts(mapOf("key" to 0))
        refresh()
        runtimes
            .last()
            .execute(
                """
                oscillations = 0
                ScriptHost:AddOnLocationSectionChangedHandler('oscillate', function(section)
                  if section.FullID == 'Second/Check' then
                    oscillations = oscillations + 1
                    Tracker:FindObjectForCode('reward').Active = section.AccessibilityLevel == 0
                  end
                end)
                function oscillation_count(_) return oscillations end
                """
                    .trimIndent(),
                "@verification/oscillation.lua",
            )
        session.setProviderCounts(mapOf("key" to 1))
        assertFailsWith<LuaRefreshProtectionException> { session.withRefresh { refresh() } }
        val oscillations = runtimes.last().callInteger("oscillation_count", "")
        assertTrue(oscillations <= 1500, "Repeated callback ran $oscillations times")
        assertEquals(emptyList(), session.drainCallbackErrors())
    } finally {
        runtimes.forEach { it.close() }
    }
}

/**
 * A large initial batch can finish, but a callback-triggered batch must stop at the replay limit.
 */
internal suspend fun assertCallbackFanoutStopsBeforeNativeWork(
    runtimeFactory: () -> LuaPackRuntime
) {
    val sectionCount = 5_100
    val initial =
        (1..sectionCount).joinToString(",") {
            """{"name":"Initial $it","access_rules":["start"]}"""
        }
    val replay =
        (1..sectionCount).joinToString(",") {
            """{"name":"Replay $it","access_rules":["gate"]}"""
        }
    val archive =
        ParserTestArchive(
            mapOf(
                "manifest.json" to
                    """{"name":"Fanout regression","game_name":"Test","package_uid":"fanout","variants":{"standard":{"display_name":"Map"}}}""",
                "items/items.json" to """[{"name":"Gate","type":"toggle","codes":"gate"}]""",
                "locations/locations.json" to
                    """[{"name":"Region","sections":[$initial,$replay]}]""",
                "scripts/init.lua" to
                    """
                    Tracker:AddItems('items/items.json')
                    Tracker:AddLocations('locations/locations.json')
                    initial_callbacks, replay_callbacks = 0, 0
                    local gate = Tracker:FindObjectForCode('gate')
                    local first = Tracker:FindObjectForCode('@Region/Initial 1')
                    local replay_sections = {}
                    for i = 1, $sectionCount do
                      replay_sections[assert(Tracker:FindObjectForCode('@Region/Replay '..i)).FullID] = true
                    end
                    ScriptHost:AddOnLocationSectionChangedHandler('count', function(section)
                      if replay_sections[section.FullID] then
                        replay_callbacks = replay_callbacks + 1
                      else
                        initial_callbacks = initial_callbacks + 1
                        if section.FullID == first.FullID then gate.Active = true end
                      end
                    end)
                    function initial_count(_) return initial_callbacks end
                    function replay_count(_) return replay_callbacks end
                    """
                        .trimIndent(),
            )
        )
    val runtimes = mutableListOf<LuaPackRuntime>()
    try {
        val loaded =
            LuaTrackerPackageLoader(
                    createWaystonePackParser(),
                    LuaPackRuntimeLoader { runtimeFactory().also { runtimes += it } },
                )
                .load(archive, "standard")
                .getOrThrow()
        val runtime = runtimes.last()
        loaded.luaSession.setProviderCounts(mapOf("start" to 1))
        val error =
            assertFailsWith<LuaRefreshProtectionException> {
                loaded.luaSession.withRefresh {
                    loaded.loadedPackage.resolveLuaLocationRules(
                        loaded.luaSession,
                        mapOf("start" to 1),
                        emptySet(),
                        setOf("gate"),
                        RuleEvaluator(),
                        NoOpPopLogger,
                    )
                }
            }
        assertEquals("Lua refresh graph work limit exceeded", error.message)
        // Native PopTracker dispatches section callbacks, excluding the region itself.
        assertEquals(sectionCount, runtime.callInteger("initial_count", ""))
        val delivered = runtime.callInteger("replay_count", "")
        assertTrue(delivered > 0, "Fixture must reach the replay callbacks")
        assertTrue(delivered <= 4_882, "Executed $delivered callbacks beyond replay allowance")
    } finally {
        runtimes.forEach { it.close() }
    }
}
