package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class WaystonePackParserLocationReferencesTest {
    @Test
    fun hidesUnresolvedReferencedSectionsInsteadOfTreatingThemAsAvailable() = runTest {
        val archive =
            ParserTestArchive(
                files =
                    mapOf(
                        "manifest.json" to
                            """{"name":"Test","game_name":"Test","package_uid":"test"}""",
                        "maps/maps.json" to """[{"name":"summary","img":"images/summary.png"}]""",
                        "locations/locations.json" to
                            """
                            [
                              {
                                "name":"Summary",
                                "map_locations":[{"map":"summary","x":10,"y":10}],
                                "sections":[{"name":"Missing check","ref":"Canonical/Missing check"}]
                              }
                            ]
                            """
                                .trimIndent(),
                        "images/summary.png" to "summary",
                    )
            )

        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        val section = loaded.locations.single().sections.single()
        assertEquals(false, section.isReferenceResolved)

        val markers =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            ImportedTrackerPackage(
                                file = AppFileRef("test.zip", "test.zip", "/test.zip"),
                                loadedPackage = loaded,
                                mapImageAssets = emptyMap(),
                            )
                    )
                )
                .contentState
                .markers
        assertEquals(emptyList(), markers)
    }

    @Test
    fun resolvesReferencedSectionsToCanonicalLocationRules() = runTest {
        val archive =
            ParserTestArchive(
                files =
                    mapOf(
                        "manifest.json" to
                            """
                            {"name":"Celeste","game_name":"Celeste","package_uid":"celeste_poptracker"}
                            """
                                .trimIndent(),
                        "maps/summary.json" to
                            """
                            [{"name":"summary","img":"images/summary.png"}]
                            """
                                .trimIndent(),
                        "layouts/tracker.json" to
                            """
                            {"tracker_default":{"type":"map","maps":["summary"]}}
                            """
                                .trimIndent(),
                        "locations/canonical.json" to
                            """
                            [
                              {
                                "name":"Forsaken City A - Level Clear",
                                "sections":[{"access_rules":["dash"]}]
                              },
                              {
                                "name":"Forsaken City B - Level Clear",
                                "visibility_rules":["include_b_sides"],
                                "sections":[{"access_rules":["dash"]}]
                              },
                              {
                                "name":"Forsaken City C - Level Clear",
                                "visibility_rules":["include_c_sides"],
                                "sections":[{"access_rules":["dash"]}]
                              },
                              {
                                "name":"Forsaken City B - Golden Strawberry",
                                "visibility_rules":["include_b_sides,include_goldens"],
                                "sections":[
                                  {"access_rules":["dash"],"item_count":2}
                                ]
                              }
                            ]
                            """
                                .trimIndent(),
                        "locations/summary.json" to
                            """
                            [
                              {
                                "name":"Summary",
                                "children":[
                                  {
                                    "name":"Forsaken City A - Level Clear",
                                    "map_locations":[{"map":"summary","x":10,"y":10}],
                                    "sections":[
                                      {
                                        "name":"Forsaken City A - Level Clear",
                                        "ref":"Forsaken City A - Level Clear/"
                                      }
                                    ]
                                  },
                                  {
                                    "name":"Forsaken City B - Level Clear",
                                    "map_locations":[{"map":"summary","x":20,"y":10}],
                                    "sections":[
                                      {
                                        "name":"Forsaken City B - Level Clear",
                                        "ref":"Forsaken City B - Level Clear/"
                                      }
                                    ]
                                  },
                                  {
                                    "name":"Forsaken City C - Level Clear",
                                    "map_locations":[{"map":"summary","x":30,"y":10}],
                                    "sections":[
                                      {
                                        "name":"Forsaken City C - Level Clear",
                                        "ref":"Forsaken City C - Level Clear/"
                                      }
                                    ]
                                  },
                                  {
                                    "name":"Forsaken City B - Golden Strawberries",
                                    "map_locations":[{"map":"summary","x":40,"y":10}],
                                    "sections":[
                                      {
                                        "name":"Forsaken City B - Golden Strawberry",
                                        "ref":"Forsaken City B - Golden Strawberry/"
                                      }
                                    ]
                                  }
                                ]
                              }
                            ]
                            """
                                .trimIndent(),
                        "images/summary.png" to "summary",
                    )
            )

        val loaded = createWaystonePackParser(logger = NoOpPopLogger).load(archive).getOrThrow()
        val canonicalSection =
            loaded.locations
                .single { it.name == "Forsaken City B - Golden Strawberry" }
                .sections
                .single()
        val referencedSection =
            loaded.locations
                .single { it.name == "Summary" }
                .children
                .single { it.name == "Forsaken City B - Golden Strawberries" }
                .sections
                .single()

        assertEquals(2, referencedSection.itemCount)
        assertEquals(true, referencedSection.isReferenceResolved)
        assertEquals(canonicalSection.fullId, referencedSection.fullId)
        assertEquals("Forsaken City B - Golden Strawberry", referencedSection.name)
        assertEquals(canonicalSection.visibilityRules, referencedSection.visibilityRules)
        assertEquals(canonicalSection.accessRules, referencedSection.accessRules)

        val importedPackage =
            ImportedTrackerPackage(
                file = AppFileRef("celeste.zip", "celeste.zip", "/celeste.zip"),
                loadedPackage = loaded,
                mapImageAssets = emptyMap(),
            )
        val reducer = TrackerReducer()
        val disabledMarkers =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = importedPackage,
                        receivedItemCodes = setOf("dash"),
                    )
                )
                .contentState
                .markers
        val enabledMarkers =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = importedPackage,
                        receivedItemCodes = setOf("dash"),
                        slotDataCodes =
                            setOf("include_b_sides", "include_c_sides", "include_goldens"),
                    )
                )
                .contentState
                .markers

        assertEquals(listOf("Forsaken City A - Level Clear"), disabledMarkers.map { it.label })
        assertEquals(
            listOf(
                "Forsaken City A - Level Clear",
                "Forsaken City B - Level Clear",
                "Forsaken City C - Level Clear",
                "Forsaken City B - Golden Strawberries",
            ),
            enabledMarkers.map { it.label },
        )
    }
}
