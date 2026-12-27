package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime

/** Exercises production parsing and staging against PackSanity’s native Lua host. */
internal suspend fun assertSectionlessParentLookup(runtime: LuaPackRuntime) {
    val archive =
        ParserTestArchive(
            mapOf(
                "manifest.json" to """{"name":"Parent precedence","package_uid":"parents"}""",
                "scripts/init.lua" to "Tracker:AddLocations('locations/checks.json')",
                "locations/checks.json" to
                    """[
                {"name":"Group"},
                {"name":"Root","children":[{"name":"Group","sections":[{"name":"Checks","item_count":1}]}]},
                {"name":"First","children":[{"name":"Distinct"}]},
                {"name":"Later","children":[{"name":"Distinct","sections":[{"name":"Checks","item_count":2}]}]},
                {"name":"Area","children":[{"name":"Anonymous","sections":[{"item_count":1}]},
                  {"name":"Named","sections":[{"name":"Section 0","item_count":2}]}]}
            ]""",
            )
        )
    val loaded = createWaystonePackParser().load(archive).getOrThrow()
    val session = LuaPackRuntimeLoader {
        runtime
    }
        .load(archive, loadedPackage = loaded)
        .getOrThrow()
    session.withRefresh {
        runtime.execute(
            """
            assert(Tracker:FindObjectForCode('@Group') ~= nil)
            assert(Tracker:FindObjectForCode('@Group/Checks') == nil, 'exact sectionless parent must win')
            assert(Tracker:FindObjectForCode('@Distinct/Checks') == nil, 'first sectionless suffix parent must win')
            local check = assert(Tracker:FindObjectForCode('@Root/Group/Checks'))
            assert(check.AvailableChestCount == 1)
            assert(Tracker:FindObjectForCode('@Later/Distinct/Checks').AvailableChestCount == 2)
            local unnamed = assert(Tracker:FindObjectForCode('@Area/Anonymous/'))
            assert(Tracker:FindObjectForCode('@Anonymous/').FullID == unnamed.FullID)
            unnamed.AvailableChestCount = 0
            assert(Tracker:FindObjectForCode('@Area/Anonymous/').AvailableChestCount == 0)
            assert(Tracker:FindObjectForCode('@Area/Named/') == nil)
            assert(Tracker:FindObjectForCode('@Area/Named/Section 0').AvailableChestCount == 2)
            """
                .trimIndent(),
            "@test/sectionless_parents.lua",
        )
    }
}
