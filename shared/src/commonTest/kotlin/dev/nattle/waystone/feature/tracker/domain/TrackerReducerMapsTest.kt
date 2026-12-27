package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMap
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPresentationSettings
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleExpression
import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleTerm
import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.content_body_format
import waystone.shared.generated.resources.content_diag_map_unavailable
import waystone.shared.generated.resources.content_diag_missing_asset
import waystone.shared.generated.resources.map_er_legend

class TrackerReducerMapsTest : TrackerReducerTestFixture() {
    @Test
    fun propagatesCrispMapScalingFromPackSettings() {
        val importedPackage = fakeImportedPackage()
        val crispPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        presentationSettings = TrackerPresentationSettings(smoothMapScaling = false)
                    )
            )

        val mapImage =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = crispPackage,
                        selectedMapName = "overworld",
                    )
                )
                .contentState
                .mapImage

        assertEquals(false, mapImage?.smoothScaling)
    }

    @Test
    fun surfacesMissingSelectedMapAsset() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = fakeImportedPackage(mapImageAssets = emptyMap()),
                    selectedMapName = "overworld",
                )
            )

        assertTrue(
            viewState.contentState.diagnostics.contains(
                Res.string.content_diag_missing_asset.asUiText("maps/overworld.png")
            )
        )
    }

    @Test
    fun highlightsSelectedMarker() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = fakeImportedPackage(),
                    selectedMapName = "overworld",
                    selectedMarkerId = "secret",
                )
            )

        assertEquals("secret", viewState.contentState.selectedMarkerId)
        assertTrue(viewState.contentState.markers.single().isSelected)
    }

    @Test
    fun usesPackCheckIconsForClosedAndOpenedSections() {
        val basePackage = fakeImportedPackage()
        val location = basePackage.loadedPackage.locations.single()
        val section =
            location.sections
                .single()
                .copy(
                    chestUnopenedImagePath = "images/chest-closed.png",
                    chestOpenedImagePath = "images/chest-open.png",
                )
        val importedPackage =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        locations = listOf(location.copy(sections = listOf(section)))
                    ),
                mapImageAssets =
                    basePackage.mapImageAssets +
                        ("images/chest-closed.png" to byteArrayOf(4)) +
                        ("images/chest-open.png" to byteArrayOf(5)),
            )

        val closed =
            reducer.reduce(
                TrackerDomainState(loadedPackage = importedPackage, selectedMapName = "overworld")
            )
        val opened =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = importedPackage,
                    selectedMapName = "overworld",
                    checkedLocationKeys = setOf("Secret Chest"),
                )
            )

        assertEquals(
            "images/chest-closed.png",
            closed.contentState.markers.single().segments.single().iconPath,
        )
        assertEquals(
            byteArrayOf(4).toList(),
            closed.contentState.markers.single().segments.single().iconBytes?.toList(),
        )
        assertEquals(
            "images/chest-open.png",
            opened.contentState.markers.single().segments.single().iconPath,
        )
        assertEquals(
            byteArrayOf(5).toList(),
            opened.contentState.markers.single().segments.single().iconBytes?.toList(),
        )
    }

    @Test
    fun ignoresUnavailableSelectedMapNames() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = fakeImportedPackage(),
                    selectedMapName = "missing-map",
                )
            )

        assertEquals("overworld", viewState.contentState.selectedMapName)
        assertEquals(listOf("Overworld"), viewState.contentState.mapOptions.map { it.label })
        assertTrue(
            viewState.contentState.diagnostics.contains(
                Res.string.content_diag_map_unavailable.asUiText("missing-map")
            )
        )
    }

    @Test
    fun defaultsToTheFirstImageBearingMapInsteadOfAnEmbeddedLegend() {
        val basePackage = fakeImportedPackage()
        val packageWithLegend =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        maps = listOf(TrackerMap("legend", null)) + basePackage.loadedPackage.maps,
                        mapViews =
                            listOf(
                                TrackerMapView("Legend", mapNames = listOf("legend")),
                                TrackerMapView("Overworld", mapNames = listOf("overworld")),
                            ),
                    )
            )

        val viewState = reducer.reduce(TrackerDomainState(loadedPackage = packageWithLegend))

        assertEquals("overworld", viewState.contentState.selectedMapName)
    }

    @Test
    fun rendersAnImageBearingEmbeddedLegendOutsideTheMapPicker() {
        val basePackage = fakeImportedPackage()
        val packageWithLegend =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        maps =
                            listOf(TrackerMap("legend", "maps/legend.png")) +
                                basePackage.loadedPackage.maps,
                        mapViews =
                            listOf(
                                TrackerMapView("ER Legend", mapNames = listOf("legend")),
                                TrackerMapView("Overworld", mapNames = listOf("overworld")),
                            ),
                    )
            )

        val viewState = reducer.reduce(TrackerDomainState(loadedPackage = packageWithLegend))

        assertEquals("overworld", viewState.contentState.selectedMapName)
        assertEquals(listOf("Overworld"), viewState.contentState.mapOptions.map { it.label })
        assertEquals(Res.string.map_er_legend.asUiText(), viewState.contentState.mapLegend?.title)
        assertEquals("maps/legend.png", viewState.contentState.mapLegend?.image?.path)
    }

    @Test
    fun keepsOnlyAlttpWorldMapsInThePickerAndRendersItsLegendSeparately() {
        val basePackage = fakeImportedPackage()
        val alttpPackage =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        maps =
                            listOf(
                                TrackerMap("legend", "maps/legend.png"),
                                TrackerMap("light_world", "maps/light-world.png"),
                                TrackerMap("dark_world", "maps/dark-world.png"),
                                TrackerMap("dungeon_entrances", "maps/dungeon-entrances.png"),
                                TrackerMap("underworld", "maps/underworld.png"),
                            ),
                        mapViews =
                            listOf(
                                TrackerMapView("Legend", mapNames = listOf("legend")),
                                TrackerMapView("Light World", mapNames = listOf("light_world")),
                                TrackerMapView("Dark World", mapNames = listOf("dark_world")),
                            ),
                    )
            )

        val content =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = alttpPackage,
                        selectedMapName = "dark_world",
                        seedLocationIds = setOf(123L),
                    )
                )
                .contentState

        assertEquals("dark_world", content.selectedMapName)
        assertEquals(listOf("Light World", "Dark World"), content.mapOptions.map { it.label })
        assertTrue(content.mapOptions.last().isSelected)
        assertTrue(content.mapLegend != null)
        assertEquals("maps/legend.png", content.mapLegend.image.path)
    }

    @Test
    fun rendersPrettyStageNamesFromMapViews() {
        val viewState =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = fakeImportedPackage(includeSecondMap = true),
                    selectedMapName = "frogs_domain",
                )
            )

        assertEquals(
            Res.string.content_body_format.asUiText("Frog's Domain", 1, 0),
            viewState.contentState.body,
        )
        assertEquals(
            listOf("Overworld", "Frog's Domain"),
            viewState.contentState.mapOptions.map { it.label },
        )
        assertTrue(
            viewState.contentState.mapOptions.single { it.name == "frogs_domain" }.isSelected
        )
    }

    @Test
    fun preservesMapGroupsInViewState() {
        val importedPackage = fakeImportedPackage(includeSecondMap = true)
        val groupedPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        mapViews =
                            listOf(
                                TrackerMapView(
                                    title = "Chapter Select",
                                    mapNames = listOf("overworld"),
                                ),
                                TrackerMapView(
                                    title = "City",
                                    children =
                                        listOf(TrackerMapView("Start", listOf("frogs_domain"))),
                                ),
                            )
                    )
            )

        val viewState =
            reducer.reduce(
                TrackerDomainState(loadedPackage = groupedPackage, selectedMapName = "frogs_domain")
            )

        assertEquals(
            listOf("Chapter Select", "City"),
            viewState.contentState.mapOptions.map { it.label },
        )
        val city = viewState.contentState.mapOptions.last()
        assertTrue(city.isSelected)
        assertEquals(listOf("Start"), city.children.map { it.label })
        assertEquals("frogs_domain", city.children.single().name)
        assertTrue(city.children.single().isSelected)
    }

    @Test
    fun keepsPopTrackerMapsWhoseMappedChecksAreAbsentFromTheConnectedSeed() {
        val importedPackage = fakeImportedPackage(includeSecondMap = true)
        val baseLocation = importedPackage.loadedPackage.locations.single()
        val baseSection = baseLocation.sections.single()
        val seedFilteredPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                baseLocation.copy(
                                    mapLocations = listOf(baseLocation.mapLocations.first()),
                                    sections =
                                        listOf(baseSection.copy(mappedLocationIds = setOf(100))),
                                ),
                                baseLocation.copy(
                                    id = "b-side",
                                    name = "B-Side",
                                    mapLocations = listOf(baseLocation.mapLocations.last()),
                                    sections =
                                        listOf(
                                            baseSection.copy(
                                                fullId = "b-side/clear",
                                                name = "B-Side Clear",
                                                mappedLocationIds = setOf(200),
                                            )
                                        ),
                                ),
                            )
                    )
            )

        val content =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = seedFilteredPackage,
                        selectedMapName = "frogs_domain",
                        seedLocationIds = setOf(100),
                    )
                )
                .contentState

        assertEquals("frogs_domain", content.selectedMapName)
        assertEquals(listOf("Overworld", "Frog's Domain"), content.mapOptions.map { it.label })
        assertEquals(listOf("B-Side Clear"), content.markers.single().segments.map { it.label })
    }

    @Test
    fun keepsUnmappedMapsAsACompatibilityFallback() {
        val importedPackage = fakeImportedPackage(includeSecondMap = true)

        val content =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = importedPackage,
                        selectedMapName = "frogs_domain",
                        seedLocationIds = emptySet(),
                    )
                )
                .contentState

        assertEquals("frogs_domain", content.selectedMapName)
        assertEquals(listOf("Overworld", "Frog's Domain"), content.mapOptions.map { it.label })
    }

    @Test
    fun preservesPackMarkerGeometryAndSectionStatesForGroupedMarkers() {
        val importedPackage = fakeImportedPackage()
        val location = importedPackage.loadedPackage.locations.single()
        val section = location.sections.single()
        val groupedPackage =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    mapLocations =
                                        listOf(
                                            location.mapLocations
                                                .single()
                                                .copy(
                                                    sizePx = 10,
                                                    borderThicknessPx = 1,
                                                    shape = MapMarkerShape.Diamond,
                                                )
                                        ),
                                    sections =
                                        listOf(
                                            section,
                                            section.copy(
                                                fullId = "secret/locked",
                                                name = "Locked",
                                                itemCount = 3,
                                                accessRules =
                                                    listOf(
                                                        RuleExpression.And(
                                                            listOf(RuleTerm("lantern"))
                                                        )
                                                    ),
                                            ),
                                        ),
                                )
                            )
                    )
            )

        val marker =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = groupedPackage,
                        selectedMapName = "overworld",
                    )
                )
                .contentState
                .markers
                .single()

        assertEquals(10, marker.sizePx)
        assertEquals(1, marker.borderThicknessPx)
        assertEquals(MapMarkerShape.Diamond, marker.shape)
        assertEquals(4, marker.checkCount)
        assertEquals(
            listOf(TrackerCheckStateViewState.Available, TrackerCheckStateViewState.Unavailable),
            marker.segments.map { it.state },
        )
        assertEquals(listOf("Chest", "Locked"), marker.segments.map { it.label })
        assertEquals(TrackerCheckStateViewState.Mixed, marker.state)
    }
}
