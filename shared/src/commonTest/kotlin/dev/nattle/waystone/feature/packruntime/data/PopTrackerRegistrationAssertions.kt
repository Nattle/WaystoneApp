package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerAction
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntimeFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal suspend fun assertPopTrackerRegistrationContract(factory: LuaPackRuntimeFactory) {
    val files =
        mapOf(
            "manifest.json" to """{"package_uid":"registration-contract"}""",
            "items/first.json" to """[{"name":"First","type":"static","codes":"shared,alias"}]""",
            "items/second.json" to """[{"name":"Second","type":"toggle","codes":"shared,alias"}]""",
            "definitions/room.data" to
                """[{"name":"Room","access_rules":["shared"],"custom_metadata":"treasure"}]""",
            "definitions/unused.json" to """[{"name":"Unused"}]""",
            "definitions/child.json" to
                """[{"name":"Child","parent":"Unused","sections":[{"name":"Check"}]}]""",
            "definitions/annex.json" to
                """[{"name":"Annex","parent":"Room","sections":[{"name":"Chest"}]}]""",
            "definitions/mirror.json" to
                """[{"name":"Mirror","sections":[{"name":"Short","ref":"Annex/Chest"},{"name":"Path","ref":"Room/Annex/Chest"}]}]""",
            "layouts/tracker.json" to "{}",
            "scripts/module/init.lua" to "return ...",
            "scripts/init.lua" to
                """
                assert(require('module') == 'module')
                assert(require('module.init') == 'module.init')
                assert(not Tracker:AddLayouts('layouts/optional.json'))
                assert(Tracker:AddLayouts('layouts/tracker.json'))
                assert(Tracker:AddItems({'items/first.json', 'items/second.json'}))
                assert(Tracker:FindObjectForCode('alias').Type == 'static')
                assert(Tracker:AddLocations({'definitions/room.data', 'definitions/child.json'}))
                assert(Tracker:FindObjectForCode('@Room'))
                assert(not Tracker:FindObjectForCode('@Unused/Child/Check'))
                Tracker:FindObjectForCode('@Child/Check').Highlight = 3
                assert(Tracker:AddLocations({'definitions/annex.json', 'definitions/mirror.json'}))
                assert(not Tracker:FindObjectForCode('@Room/Annex/Chest'))
                local chest = assert(Tracker:FindObjectForCode('@Annex/Chest'))
                assert(Tracker:FindObjectForCode('@Mirror/Short') ~= nil)
                assert(Tracker:FindObjectForCode('@Mirror/Path') ~= nil)
                chest.Highlight = 2
                """
                    .trimIndent(),
        )
    val loaded =
        LuaTrackerPackageLoader(
                createWaystonePackParser(),
                LuaPackRuntimeLoader(runtimeFactory = factory),
            )
            .load(ParserTestArchive(files), "standard")
            .getOrThrow()
    val session = loaded.luaSession
    try {
        val (first, second) = loaded.loadedPackage.items
        val ids = setOf(first.id, second.id)
        assertEquals(2, ids.size)
        assertEquals(
            mapOf(first.id to true, second.id to false),
            session.itemStates(ids).mapValues { it.value.active },
        )
        session.changeItemState(second.id, LuaTrackerAction.Primary)
        assertTrue(session.itemStates(ids).getValue(second.id).active)
        assertEquals(2, session.providerCountForCode("shared"))
        assertEquals(listOf("layouts/tracker.json"), loaded.registrations.layouts)
        val child = loaded.loadedPackage.locations.single { it.name == "Child" }
        assertEquals(3, session.locationHighlights()[child.sections.single().fullId])
        val room = loaded.loadedPackage.locations.single { it.name == "Room" }
        val annex = loaded.loadedPackage.locations.single { it.name == "Annex" }
        assertTrue(room.children.isEmpty())
        assertTrue(room.accessRules.isNotEmpty())
        assertEquals(room.accessRules, annex.accessRules)
        val chest = annex.sections.single()
        val mirror = loaded.loadedPackage.locations.single { it.name == "Mirror" }
        assertTrue(mirror.sections.first().isReferenceResolved)
        assertTrue(!mirror.sections.last().isReferenceResolved)
        assertEquals(chest.fullId, mirror.sections.first().fullId)
        assertEquals(2, session.locationHighlights()[chest.fullId])
    } finally {
        session.close()
    }
}
