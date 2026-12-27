package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMap
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerMapView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrackerReducerChecksGroupingTest : TrackerReducerTestFixture() {
    @Test
    fun groupsResolvedReferenceWithCanonicalCheckRegardlessOfMapOrder() {
        val importedPackage = fakeImportedPackage(includeSecondMap = true)
        val canonicalLocation = importedPackage.loadedPackage.locations.single()
        val canonicalSection = canonicalLocation.sections.single()
        val canonicalMapLocation = canonicalLocation.mapLocations.first()
        val referenceMapLocation = canonicalLocation.mapLocations.last()
        val packageWithReferenceFirst =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        maps = importedPackage.loadedPackage.maps.reversed(),
                        locations =
                            listOf(
                                canonicalLocation.copy(mapLocations = listOf(canonicalMapLocation)),
                                canonicalLocation.copy(
                                    id = "summary",
                                    name = "Summary chest",
                                    mapLocations = listOf(referenceMapLocation),
                                    sections =
                                        listOf(canonicalSection.copy(ref = "Secret Chest/Chest")),
                                ),
                            ),
                        mapViews = importedPackage.loadedPackage.mapViews.reversed(),
                    )
            )

        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithReferenceFirst,
                        checkedLocationKeys = setOf("Secret Chest"),
                    )
                )
                .contentState
                .checks

        assertEquals(1, checks.totalCheckCount)
        assertTrue(checks.mapGroups.single().isSharedChecksGroup)
        val check = checks.mapGroups.single().checks.single()
        assertEquals("secret/chest", check.id)
        assertEquals("Chest", check.label)
        assertEquals(TrackerCheckStateViewState.Complete, check.state)
        assertEquals(listOf("Frog's Domain", "Overworld"), check.occurrenceMapLabels)
    }

    @Test
    fun excludesNearlyCompleteOverviewAndGroupsOnlyChecksRepeatedOnAreaMaps() {
        val importedPackage = fakeImportedPackage()
        val original = importedPackage.loadedPackage.locations.single()
        val section = original.sections.single()
        val mapPlacement = original.mapLocations.single()
        val areaMapIds = listOf("north", "east", "south", "west")
        val locations =
            (0 until 21).map { index ->
                original.copy(
                    id = "check-$index",
                    name = if (index == 0) "Three coins" else "Check $index",
                    mapLocations =
                        buildList {
                            if (index < 20) add(mapPlacement.copy(mapName = "overview"))
                            add(mapPlacement.copy(mapName = areaMapIds[index % areaMapIds.size]))
                            if (index == 0) {
                                add(mapPlacement.copy(mapName = "east"))
                                add(mapPlacement.copy(mapName = "south"))
                            }
                            if (index == 1) add(mapPlacement.copy(mapName = "south"))
                        },
                    sections =
                        listOf(
                            section.copy(
                                fullId = "check-$index/section",
                                name = if (index == 0) "Three coins" else "Check $index",
                            )
                        ),
                )
            }
        val packageWithOverview =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        maps =
                            (listOf("overview") + areaMapIds).map { mapId ->
                                TrackerMap(mapId, null)
                            },
                        mapViews =
                            (listOf("overview") + areaMapIds).map { mapId ->
                                TrackerMapView(mapId, listOf(mapId))
                            },
                        locations = locations,
                    )
            )

        val grouped =
            reducer
                .reduce(TrackerDomainState(loadedPackage = packageWithOverview))
                .contentState
                .checks
        assertEquals(21, grouped.totalCheckCount)
        assertEquals(
            listOf("waystone:shared-checks") + areaMapIds,
            grouped.mapGroups.map { it.mapId },
        )
        assertEquals(
            listOf("check-0/section", "check-1/section"),
            grouped.mapGroups.first().checks.map { it.id },
        )
        assertEquals(
            listOf("north", "east", "south"),
            grouped.mapGroups.first().checks.first().occurrenceMapLabels,
        )
        assertEquals(
            0,
            grouped.mapGroups
                .filterNot { it.isSharedChecksGroup }
                .flatMap { it.checks }
                .count { it.id == "check-1/section" },
        )

        val ungrouped =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithOverview,
                        checksFilter = TrackerChecksFilter(groupDuplicateChecks = false),
                    )
                )
                .contentState
                .checks
        assertEquals(20, ungrouped.mapGroups.first().checks.size)
        assertEquals("overview", ungrouped.mapGroups.first().mapId)
    }

    @Test
    fun placesOverviewReferencesOnTheirDetailedMaps() {
        val importedPackage = fakeImportedPackage()
        val original = importedPackage.loadedPackage.locations.single()
        val section = original.sections.single()
        val placement = original.mapLocations.single()
        val canonicalLocations =
            (0 until 5).map { index ->
                original.copy(
                    id = "check-$index",
                    name = "Check $index",
                    mapLocations = listOf(placement.copy(mapName = "overview")),
                    sections =
                        listOf(
                            section.copy(
                                fullId = "check-$index/section",
                                name = "Check $index",
                            )
                        ),
                )
            }
        val referenceLocations =
            canonicalLocations.take(4).mapIndexed { index, canonical ->
                canonical.copy(
                    id = "reference-$index",
                    name = "Reference $index",
                    mapLocations =
                        listOf(placement.copy(mapName = if (index % 2 == 0) "city" else "ridge")),
                    sections =
                        listOf(canonical.sections.single().copy(ref = "Check $index/Check $index")),
                )
            }
        val mapIds = listOf("overview", "city", "ridge")
        val packageWithReferences =
            importedPackage.copy(
                loadedPackage =
                    importedPackage.loadedPackage.copy(
                        maps = mapIds.map { TrackerMap(it, null) },
                        mapViews = mapIds.map { TrackerMapView(it, listOf(it)) },
                        locations = canonicalLocations + referenceLocations,
                    )
            )

        val checks =
            reducer
                .reduce(TrackerDomainState(loadedPackage = packageWithReferences))
                .contentState
                .checks

        assertEquals(5, checks.totalCheckCount)
        assertEquals(mapIds, checks.mapGroups.map { it.mapId })
        assertEquals(listOf("check-4/section"), checks.mapGroups.first().checks.map { it.id })
        assertEquals(
            listOf("check-0/section", "check-2/section"),
            checks.mapGroups[1].checks.map { it.id },
        )
        assertEquals(
            listOf("check-1/section", "check-3/section"),
            checks.mapGroups[2].checks.map { it.id },
        )
    }
}
