package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.check_location_fallback

class TrackerReducerChecksHistoryTest : TrackerReducerTestFixture() {
    @Test
    fun groupsChecksOnExactlyTwoMapsOnlyWhenGroupingIsEnabled() {
        val domain =
            TrackerDomainState(loadedPackage = fakeImportedPackage(includeSecondMap = true))
        val grouped = reducer.reduce(domain).contentState.checks
        assertEquals(1, grouped.totalCheckCount)
        assertEquals(1, grouped.mapGroups.size)
        assertTrue(grouped.mapGroups.single().isSharedChecksGroup)
        assertEquals(2, grouped.mapGroups.single().checks.single().occurrenceMapLabels.size)
        val ungrouped =
            reducer
                .reduce(
                    domain.copy(checksFilter = TrackerChecksFilter(groupDuplicateChecks = false))
                )
                .contentState
                .checks
        assertEquals(1, ungrouped.totalCheckCount)
        assertEquals(2, ungrouped.mapGroups.size)
    }

    @Test
    fun showsOnlyServerReportedChecksWhenNoPackOrMapMetadataIsAvailable() {
        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        serverMissingLocationIds = setOf(20L),
                        serverCheckedLocationIds = setOf(10L),
                        serverLocationNamesById = mapOf(10L to "Finished check"),
                    )
                )
                .contentState
                .checks

        assertEquals(2, checks.totalCheckCount)
        assertTrue(checks.mapGroups.single().isServerSupplied)
        assertEquals(
            listOf("Finished check", "Location #20"),
            checks.mapGroups.single().checks.map { it.label },
        )
        assertEquals(
            listOf(
                TrackerCheckStateViewState.Complete,
                TrackerCheckStateViewState.Unknown,
            ),
            checks.mapGroups.single().checks.map { it.state },
        )

        assertEquals(
            Res.string.check_location_fallback.asUiText(20L),
            checks.mapGroups.single().checks.last().labelText,
        )
        assertEquals(null, checks.mapGroups.single().checks.first().labelText)

        val incompleteMembership =
            reducer
                .reduce(TrackerDomainState(serverMissingLocationIds = setOf(20L)))
                .contentState
                .checks
        assertEquals(0, incompleteMembership.totalCheckCount)
    }

    @Test
    fun reducesMapChecksAndAppliesChecksFiltersWithoutInventingServerHistory() {
        val packageWithTwoMaps = fakeImportedPackage(includeSecondMap = true)
        val completeState =
            TrackerDomainState(
                loadedPackage = packageWithTwoMaps,
                receivedItemCodes = setOf("dash"),
                checkedLocationKeys = setOf("100", "Secret Chest"),
                observedLocationChecks = listOf(ObservedLocationCheck(100L, "Secret Chest")),
            )

        val allChecks = reducer.reduce(completeState).contentState.checks
        assertEquals(1, allChecks.totalCheckCount)
        assertTrue(allChecks.mapGroups.single().isSharedChecksGroup)
        assertEquals(
            listOf("Overworld", "Frog's Domain"),
            allChecks.mapGroups.single().checks.single().occurrenceMapLabels,
        )
        assertTrue(
            allChecks.mapGroups
                .flatMap { it.checks }
                .all {
                    it.state == TrackerCheckStateViewState.Complete && it.completionOrder == 1
                }
        )
        assertEquals(1, allChecks.completedChecks.size)

        val hiddenChecks =
            reducer
                .reduce(
                    completeState.copy(
                        checksFilter =
                            TrackerChecksFilter(
                                statusFilters = setOf(TrackerChecksStatusFilter.Open)
                            )
                    )
                )
                .contentState
                .checks
        assertTrue(hiddenChecks.mapGroups.isEmpty())
        assertEquals(1, hiddenChecks.totalCheckCount)

        val mapOverview =
            reducer
                .reduce(
                    completeState.copy(
                        checksFilter = TrackerChecksFilter(view = TrackerChecksView.MapSummary)
                    )
                )
                .contentState
                .checks
        assertEquals(TrackerChecksView.MapSummary, mapOverview.filter.view)
        assertEquals(
            listOf("Overworld", "Frog's Domain"),
            mapOverview.mapGroups.map { it.mapLabel },
        )

        val initialSyncChecks =
            reducer
                .reduce(completeState.copy(observedLocationChecks = emptyList()))
                .contentState
                .checks
        assertTrue(initialSyncChecks.completedChecks.all { it.completionOrder == null })
    }

    @Test
    fun completedHistoryKeepsOneRowWhenListShowsEveryMapOccurrence() {
        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = fakeImportedPackage(includeSecondMap = true),
                        checkedLocationKeys = setOf("100", "Secret Chest"),
                        checksFilter = TrackerChecksFilter(groupDuplicateChecks = false),
                    )
                )
                .contentState
                .checks

        assertEquals(2, checks.mapGroups.flatMap { it.checks }.size)
        assertEquals(1, checks.totalCheckCount)
        assertEquals(listOf("secret/chest"), checks.completedChecks.map { it.id })
    }

    @Test
    fun multipleMarkersOnOneMapKeepCheckInItsArea() {
        val imported = fakeImportedPackage()
        val location = imported.loadedPackage.locations.single()
        val marker = location.mapLocations.single()
        val withTwoMarkers =
            imported.copy(
                loadedPackage =
                    imported.loadedPackage.copy(
                        locations =
                            listOf(
                                location.copy(
                                    mapLocations =
                                        listOf(marker, marker.copy(xPx = marker.xPx + 20))
                                )
                            )
                    )
            )

        val checks =
            reducer.reduce(TrackerDomainState(loadedPackage = withTwoMarkers)).contentState.checks

        assertEquals(1, checks.mapGroups.size)
        assertFalse(checks.mapGroups.single().isSharedChecksGroup)
        assertEquals("overworld", checks.mapGroups.single().mapId)
        assertEquals(listOf("secret/chest"), checks.mapGroups.single().checks.map { it.id })
    }

    @Test
    fun combinesOpenAndReachableFiltersWithoutChangingTheMapTotal() {
        val basePackage = fakeImportedPackage()
        val packageWithoutDash =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        items =
                            basePackage.loadedPackage.items.map { it.copy(initiallyActive = false) }
                    )
            )

        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithoutDash,
                        checksFilter =
                            TrackerChecksFilter(
                                statusFilters =
                                    setOf(
                                        TrackerChecksStatusFilter.Open,
                                        TrackerChecksStatusFilter.Reachable,
                                    )
                            ),
                    )
                )
                .contentState
                .checks

        assertEquals(
            setOf(TrackerChecksStatusFilter.Open, TrackerChecksStatusFilter.Reachable),
            checks.filter.statusFilters,
        )
        assertEquals(1, checks.totalCheckCount)
        assertTrue(checks.mapGroups.isEmpty())
    }

    @Test
    fun flattensMapSectionsAndOrdersObservedCompletedChecksMostRecentFirst() {
        val basePackage = fakeImportedPackage()
        val originalLocation = basePackage.loadedPackage.locations.single()
        val packageWithTwoChecks =
            basePackage.copy(
                loadedPackage =
                    basePackage.loadedPackage.copy(
                        locations =
                            listOf(
                                originalLocation.copy(
                                    sections =
                                        listOf(
                                            originalLocation.sections
                                                .single()
                                                .copy(
                                                    fullId = "secret/first",
                                                    name = "First chest",
                                                    mappedLocationIds = setOf(201L),
                                                ),
                                            originalLocation.sections
                                                .single()
                                                .copy(
                                                    fullId = "secret/second",
                                                    name = "Second chest",
                                                    mappedLocationIds = setOf(202L),
                                                ),
                                        )
                                )
                            )
                    )
            )

        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = packageWithTwoChecks,
                        checkedLocationKeys = setOf("201", "202"),
                        observedLocationChecks =
                            listOf(
                                ObservedLocationCheck(201L, "First chest"),
                                ObservedLocationCheck(202L, "Second chest"),
                            ),
                        checksFilter = TrackerChecksFilter(view = TrackerChecksView.History),
                    )
                )
                .contentState
                .checks

        assertEquals(
            listOf("First chest", "Second chest"),
            checks.mapGroups.single().checks.map { it.label },
        )
        assertEquals(listOf("Second chest", "First chest"), checks.completedChecks.map { it.label })
        assertEquals(listOf(2, 1), checks.completedChecks.map { it.completionOrder })
    }
}
