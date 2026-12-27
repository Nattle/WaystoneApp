package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class WaystonePackParserMapLayoutsTest {
    @Test
    fun resolvesMapNamesFromDynamicallyAssembledLayoutPaths() = runTest {
        val archive =
            ParserTestArchive(
                files =
                    mapOf(
                        "manifest.json" to
                            """{"name":"Celeste","game_name":"Celeste","package_uid":"celeste"}""",
                        "maps/maps.json" to """[{"name":"1_a_2","img":"images/1_a_2.png"}]""",
                        "scripts/init.lua" to
                            """require("scripts/layout_manager/layout_manager")""",
                        "scripts/layout_manager/layout_manager.lua" to
                            """
                            Tracker:AddLayouts("layouts/tracker.json")
                            Tracker:AddLayouts("layouts/components/maps/tabs/tabbed_maps"..map_tabs_suffix..".json")
                            Tracker:AddLayouts("layouts/components/maps/1/1.json")
                            Tracker:AddLayouts("layouts/components/maps/1/1_a.json")
                            """
                                .trimIndent(),
                        "layouts/tracker.json" to
                            """{"tracker":{"type":"layout","key":"tabbed_maps"}}""",
                        "layouts/components/maps/tabs/tabbed_maps.json" to
                            """
                            {
                              "tabbed_maps":{"type":"tabbed","tabs":[
                                {"title":"Forsaken City","content":{"type":"layout","key":"1"}}
                              ]}
                            }
                            """
                                .trimIndent(),
                        "layouts/components/maps/1/1.json" to
                            """
                            {
                              "1":{"type":"tabbed","tabs":[
                                {"title":"A","content":{"type":"layout","key":"1_a"}}
                              ]}
                            }
                            """
                                .trimIndent(),
                        "layouts/components/maps/1/1_a.json" to
                            """
                            {
                              "1_a":{"type":"tabbed","tabs":[
                                {"title":"Chasm","content":{"type":"map","maps":["1_a_2"]}}
                              ]}
                            }
                            """
                                .trimIndent(),
                        "images/1_a_2.png" to "",
                    )
            )

        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()

        assertEquals(listOf("Forsaken City"), loaded.mapViews.map { it.title })
        assertEquals(listOf("A"), loaded.mapViews.single().children.map { it.title })
        assertEquals(
            listOf("Chasm"),
            loaded.mapViews.single().children.single().children.map { it.title },
        )
        assertEquals(listOf("1_a_2"), loaded.mapViews.mapNamesDepthFirst())

        val mapOptions =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file = AppFileRef("celeste.zip", "celeste.zip", "/celeste.zip"),
                                loadedPackage = loaded,
                                mapImageAssets = emptyMap(),
                            )
                    )
                )
                .contentState
                .mapOptions
        assertEquals(listOf("Forsaken City"), mapOptions.map { it.label })
        assertEquals(listOf("A"), mapOptions.single().children.map { it.label })
        assertEquals(
            listOf("Chasm"),
            mapOptions.single().children.single().children.map { it.label },
        )
    }

    @Test
    fun preservesDuplicateNamedSummaryAndInvisibleDisambiguatedMapMarkers() = runTest {
        val invisible = "\u200b"
        val archive =
            ParserTestArchive(
                files =
                    mapOf(
                        "manifest.json" to
                            """{"name":"KH2","game_name":"Kingdom Hearts 2","package_uid":"kh2"}""",
                        "maps/maps.json" to
                            """[{"name":"Overworld","img":"images/overworld.png"},{"name":"(PR)","img":"images/pr.png"}]""",
                        "locations/canonical.json" to
                            """
                            [{
                              "name":"(PR)",
                              "sections":[
                                {"name":"Rampart Naval Map","visibility_rules":["opt_chests"],"item_count":2},
                                {"name":"Rampart Mythril Stone"},
                                {"name":"Town Dark Stone"}
                              ]
                            }]
                            """
                                .trimIndent(),
                        "scripts/autotracking/location_mapping.lua" to
                            """
                            LOCATION_MAPPING = {
                              [1245423] = {"@(PR)/Rampart Naval Map"},
                              [1245424] = {"@(PR)/Rampart Mythril Stone"},
                              [1245426] = {"@(PR)/Town Dark Stone"}
                            }
                            """
                                .trimIndent(),
                        "locations/overworld.json" to
                            """
                            [{
                              "name":"(PR)",
                              "map_locations":[{"map":"Overworld","x":10,"y":10}],
                              "sections":[
                                {"name":"Rampart Naval Map","ref":"(PR)/Rampart Naval Map"}
                              ]
                            }]
                            """
                                .trimIndent(),
                        "locations/submaps.json" to
                            """
                            [{
                              "name":"All Submap Locations",
                              "children":[
                                {
                                  "name":"(PR)$invisible",
                                  "map_locations":[{"map":"(PR)","x":20,"y":20}],
                                  "sections":[
                                    {"name":"Rampart Naval Map","ref":"(PR)/Rampart Naval Map"},
                                    {"name":"Rampart Mythril Stone","ref":"(PR)/Rampart Mythril Stone"}
                                  ]
                                },
                                {
                                  "name":"(PR)$invisible$invisible",
                                  "map_locations":[{"map":"(PR)","x":30,"y":30}],
                                  "sections":[
                                    {"name":"Town Dark Stone","ref":"(PR)/Town Dark Stone"}
                                  ]
                                }
                              ]
                            }]
                            """
                                .trimIndent(),
                        "images/overworld.png" to "",
                        "images/pr.png" to "",
                    )
            )

        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        val allLocations = loaded.locations.flattenParserTestLocations()
        val overworldMarker = allLocations.single { location ->
            location.mapLocations.any { it.mapName == "Overworld" }
        }
        val portRoyalMarkers = allLocations.filter { location ->
            location.mapLocations.any { it.mapName == "(PR)" }
        }

        assertEquals(listOf("Rampart Naval Map"), overworldMarker.sections.map { it.name })
        assertEquals(2, overworldMarker.sections.single().itemCount)
        assertEquals(setOf(1245423L), overworldMarker.sections.single().mappedLocationIds)
        assertEquals(
            loaded.locations.first { it.name == "(PR)" }.sections.first().visibilityRules,
            overworldMarker.sections.single().visibilityRules,
        )
        assertEquals(2, portRoyalMarkers.size)
        assertEquals(2, portRoyalMarkers.map { it.id }.distinct().size)
        assertEquals(
            listOf(
                listOf("Rampart Naval Map", "Rampart Mythril Stone"),
                listOf("Town Dark Stone"),
            ),
            portRoyalMarkers.map { marker -> marker.sections.map { it.name } },
        )

        val importedPackage =
            ImportedTrackerPackage(
                file = AppFileRef("kh2.zip", "kh2.zip", "/kh2.zip"),
                loadedPackage = loaded,
                mapImageAssets = emptyMap(),
            )
        val reducer = TrackerReducer()
        val baseState =
            TrackerDomainState(
                loadedPackage = importedPackage,
                selectedMapName = "(PR)",
                seedLocationIds = setOf(1245423L, 1245424L, 1245426L),
                checkedLocationKeys = setOf("1245426"),
            )
        val markersWithoutChestSetting = reducer.reduce(baseState).contentState.markers
        val markersWithChestSetting =
            reducer.reduce(baseState.copy(slotDataCodes = setOf("opt_chests"))).contentState.markers

        assertEquals(
            listOf("Rampart Mythril Stone"),
            markersWithoutChestSetting.first { it.xPx == 20 }.segments.map { it.label },
        )
        assertEquals(
            listOf("Rampart Naval Map", "Rampart Mythril Stone"),
            markersWithChestSetting.first { it.xPx == 20 }.segments.map { it.label },
        )
        assertEquals(
            TrackerCheckStateViewState.Complete,
            markersWithChestSetting.single { it.xPx == 30 }.state,
        )
    }
}
