package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.PopTrackerItemGridParser
import dev.nattle.packsanity.feature.packruntime.data.extractItemLayoutGroups
import dev.nattle.packsanity.feature.packruntime.data.extractItemLayoutRows
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class PackCanvasItemPresentationTest {
    @Test
    fun excludesThousandCanvasDecorationsWhilePreservingInventoryTabsAndSettings() = runTest {
        val decorations =
            (0 until 1000).joinToString(",") {
                """{"type":"item","item":"decoration_$it","canvas_left":$it,"canvas_top":10}"""
            }
        val items =
            (0 until 1000).joinToString(",") {
                """{"name":"Decoration $it","type":"static","codes":"decoration_$it"}"""
            }
        val archive =
            ParserTestArchive(
                mapOf(
                    "manifest.json" to
                        """{"name":"Test","game_name":"Test","package_uid":"test"}""",
                    "items/items.json" to
                        """[$items,
                {"name":"Sword","type":"toggle","codes":"sword"},
                {"name":"Extra","type":"toggle","codes":"extra"},
                {"name":"Setting","type":"toggle","codes":"setting"}]""",
                    "layouts/tracker.json" to
                        """{
                "tracker_default":{"type":"dock","content":[
                    {"type":"layout","key":"navigation"},
                    {"type":"itemgrid","rows":[["sword"]]}]},
                "navigation":{"type":"tabbed","tabs":[
                    {"title":"Map","content":{"type":"map","maps":["world"]}},
                    {"title":"Journal","content":{"type":"layout","key":"journal"}},
                    {"title":"Collection","content":{"type":"layout","key":"collection"}}]},
                "journal":{"type":"canvas","width":700,"height":600,"content":[$decorations]},
                "collection":{"type":"tabbed","tabs":[
                    {"title":"Decorations","content":{"type":"layout","key":"journal"}},
                    {"title":"Items","content":{"type":"container","content":[
                        {"type":"layout","key":"journal"},
                        {"type":"itemgrid","rows":[["extra"]]}]}}]},
                "settings_popup":{"type":"container","content":[
                    {"type":"layout","key":"journal"},
                    {"type":"item","item":"setting"}]}
            }""",
                )
            )
        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        // Decorative objects remain available to Lua and pack lookups.
        assertEquals(1003, loaded.items.size)
        assertEquals(listOf(listOf("sword")), loaded.itemLayoutRows)
        assertEquals(listOf(listOf("setting")), loaded.packSettingsLayoutRows)
        val content =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file = AppFileRef("test.zip", "test.zip", "/test.zip"),
                                loadedPackage = loaded,
                            ),
                        receivedItemCounts = mapOf("sword" to 1),
                    )
                )
                .contentState
        assertEquals(
            listOf("sword", "extra", "setting"),
            content.itemGroups.flatMap { it.rows.flatten() }.map { it.id },
        )
        assertTrue(content.itemGroups.first().rows.flatten().single().isActive)
        assertEquals(listOf("Items"), content.itemGroups.mapNotNull { it.tabTitle })
        assertEquals(
            listOf("extra"),
            content.itemGroups
                .mapNotNull { it.grid }
                .flatMap { it.cells }
                .mapNotNull { it.item?.id },
        )
    }

    @Test
    fun preservesPrimaryCanvasCoordinatesInsteadOfInventingRows() {
        val canvas =
            PopJson.parseToJsonElement(
                """{"type":"canvas","content":[
            {"type":"item","item":"decoration","canvas_left":50},
            {"type":"itemgrid","rows":[["helper"]]}]}"""
            )
        val layouts = listOf(PopJson.parseToJsonElement("""{"tracker_default":$canvas}"""))
        assertTrue(extractItemLayoutRows(layouts, includeIndividualItems = true).isEmpty())
        assertEquals(
            listOf("decoration", "helper"),
            extractItemLayoutGroups(layouts, NoOpPopLogger).flatMap { it.rows.flatten() },
        )
        val grid = kotlin.test.assertNotNull(PopTrackerItemGridParser(emptyMap()).parse(canvas))
        assertTrue(grid.isCanvas)
        assertEquals(50, grid.cells.first().x)
        assertEquals(32, grid.cells.first().width)
    }
}
