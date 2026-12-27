package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackFileKind
import dev.nattle.packsanity.feature.packruntime.data.LuaPackLoadEvent
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRegistrations
import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class WaystonePackParserLayoutSelectionTest {
    @Test
    fun itemOnlyTrackerRootDoesNotPromoteAuxiliaryMaps() = runTest {
        val archive =
            ParserTestArchive(
                files =
                    mapOf(
                        "manifest.json" to
                            """{"name":"Test","game_name":"Test","package_uid":"test"}""",
                        "maps/maps.json" to """[{"name":"world","img":"world.png"}]""",
                        "layouts/tracker.json" to
                            """{"tracker_default":{"type":"layout","key":"items"},
                                "items":{"type":"itemgrid","rows":[["tool"]]},
                                "auxiliary":{"type":"map","maps":["world"]}}""",
                    )
            )
        val loaded =
            createWaystonePackParser(logger = NoOpPopLogger)
                .load(
                    archive,
                    registeredPaths =
                        LuaPackRegistrations(
                            listOf(
                                LuaPackLoadEvent(LuaPackFileKind.Maps, "maps/maps.json"),
                                LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/tracker.json"),
                            )
                        ),
                )
                .getOrThrow()
        assertEquals(emptyList(), loaded.mapViews)
        val content =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file = AppFileRef("test.zip", "test.zip", "/test.zip"),
                                loadedPackage = loaded,
                            )
                    )
                )
                .contentState
        assertEquals(emptyList(), content.mapOptions)
        assertEquals(null, content.mapImage)
        val staticallyDiscovered =
            createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        assertEquals(listOf("world"), staticallyDiscovered.mapViews.mapNamesDepthFirst())
    }

    @Test
    fun usesTheActiveTrackerLayoutInsteadOfAuxiliaryMapLayouts() = runTest {
        val archive =
            ParserTestArchive(
                files =
                    mapOf(
                        "manifest.json" to
                            """{"name":"Test","game_name":"Test","package_uid":"test"}""",
                        "maps/maps.json" to
                            """
                            [
                              {"name":"overworld","img":"images/overworld.png"},
                              {"name":"helper","img":"images/helper.png"}
                            ]
                            """
                                .trimIndent(),
                        "layouts/tracker.json" to
                            """
                            {"tracker_default":{"type":"layout","key":"tabbed_maps"}}
                            """
                                .trimIndent(),
                        "layouts/tabs_er.json" to
                            """
                            {"tabbed_maps":{"type":"map","maps":["helper"]}}
                            """
                                .trimIndent(),
                        "layouts/tabs.json" to
                            """
                            {"tabbed_maps":{"type":"map","maps":["overworld"]}}
                            """
                                .trimIndent(),
                        "layouts/auxiliary.json" to
                            """
                            {"entrance_helpers":{"type":"map","maps":["helper"]}}
                            """
                                .trimIndent(),
                        "images/overworld.png" to "",
                        "images/helper.png" to "",
                    )
            )

        val loaded =
            createWaystonePackParser(logger = NoOpPopLogger)
                .load(
                    archive = archive,
                    registeredPaths =
                        LuaPackRegistrations(
                            listOf(
                                LuaPackLoadEvent(LuaPackFileKind.Maps, "maps/maps.json"),
                                LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/tracker.json"),
                                LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/tabs_er.json"),
                                LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/tabs.json"),
                                LuaPackLoadEvent(LuaPackFileKind.Layouts, "layouts/auxiliary.json"),
                            )
                        ),
                )
                .getOrThrow()

        assertEquals(listOf("overworld"), loaded.mapViews.mapNamesDepthFirst())
        val mapOptions =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file = AppFileRef("test.zip", "test.zip", "/test.zip"),
                                loadedPackage = loaded,
                            )
                    )
                )
                .contentState
                .mapOptions
        assertEquals(listOf("overworld"), mapOptions.mapNotNull { it.name })
    }
}
