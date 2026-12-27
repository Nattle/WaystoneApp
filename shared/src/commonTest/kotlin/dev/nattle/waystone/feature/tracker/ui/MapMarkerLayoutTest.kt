package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerSegmentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapMarkerLayoutTest {
    @Test
    fun bothPackSizesStayReadableOnPhoneAndTabletAtEachZoomAndDensity() {
        for ((imageSize, marker) in
            listOf(
                IntSize(6691, 5301) to mapTestMarker("East Coast Chest", 3867, 3883, sizePx = 40),
                IntSize(573, 506) to
                    mapTestMarker("Library Lab Chest by Shrine 3", 406, 255, sizePx = 45),
            )) {
            for (widthDp in listOf(360, 800)) {
                for (densityFactor in listOf(1f, 2f, 3f)) {
                    val density = Density(densityFactor)
                    val viewport =
                        IntSize((widthDp * densityFactor).toInt(), (900 * densityFactor).toInt())
                    for (zoom in listOf(1f, 2f, 7f)) {
                        for (selected in listOf(false, true)) {
                            val group =
                                layoutMapMarkers(
                                        listOf(marker.copy(isSelected = selected)),
                                        imageSize,
                                        viewport,
                                        zoom,
                                        density,
                                        groupOverlaps = true,
                                    )
                                    .single()
                            val expected = if (selected) 18f else 12f
                            assertEquals(expected, group.radiusPx(density) * 2 / densityFactor)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun nearbyChecksFanOutWithZoomAndSelectionFollowsItsCheck() {
        val imageSize = IntSize(6691, 5301)
        val checks =
            listOf(
                mapTestMarker("Hawk Peak West Chest", 2793, 3411, sizePx = 40),
                mapTestMarker("Meteor Lake Cliff Golden Feather", 2841, 3389, sizePx = 40),
            )
        for (densityFactor in listOf(1f, 3f)) {
            val viewport = IntSize((360 * densityFactor).toInt(), (600 * densityFactor).toInt())
            val density = Density(densityFactor)
            val fitted =
                layoutMapMarkers(checks, imageSize, viewport, 1f, density, groupOverlaps = true)
                    .single()
            val pan = Offset(40f, -20f)
            val touchRadius = 24f * densityFactor
            val tapped = listOf(fitted).hitMapMarker(fitted.center + pan, pan, touchRadius)
            assertEquals(checks.map { it.id }, tapped?.markers?.map { it.id })
            assertEquals(checks.first().id, tapped?.selectionId)
            assertNull(
                listOf(fitted)
                    .hitMapMarker(
                        fitted.center + pan + Offset(touchRadius + 1f, 0f),
                        pan,
                        touchRadius,
                    )
            )

            val selectedChecks = checks.map { it.copy(isSelected = it.id == tapped?.selectionId) }
            val zoomed =
                layoutMapMarkers(
                    selectedChecks,
                    imageSize,
                    viewport,
                    5f,
                    density,
                    groupOverlaps = true,
                )
            assertEquals(2, zoomed.size)
            assertEquals(tapped?.selectionId, zoomed.single { it.selected }.selectionId)

            val regrouped =
                layoutMapMarkers(
                        checks.map { it.copy(isSelected = it == checks.last()) },
                        imageSize,
                        viewport,
                        1f,
                        density,
                        groupOverlaps = true,
                    )
                    .single()
            assertTrue(regrouped.selected)
            assertEquals(checks.last().id, regrouped.selectionId)
        }
    }

    @Test
    fun groupsKeepCheckWeightsAndUseTheZoomedLetterboxedPosition() {
        val available = mapTestMarker("Available", 125, 35)
        val complete = mapTestMarker("Complete", 126, 35)
        val groups =
            layoutMapMarkers(
                listOf(
                    available,
                    complete.copy(
                        segments =
                            listOf(
                                complete.segments
                                    .single()
                                    .copy(state = TrackerCheckStateViewState.Complete, weight = 3)
                            )
                    ),
                ),
                imageSize = IntSize(200, 100),
                viewportSize = IntSize(400, 600),
                zoom = 2f,
                density = Density(1f),
                groupOverlaps = true,
            )
        assertEquals(Offset(300f, 240f), groups.single().center)
        assertEquals(
            mapOf(
                TrackerCheckStateViewState.Available to 1,
                TrackerCheckStateViewState.Complete to 3,
            ),
            groups.single().pieWeights,
        )
        assertEquals(4, groups.single().pieTotalWeight)
    }

    @Test
    fun overlapGroupsStayLocalAndKeepAllDistinctChecks() {
        val markers =
            listOf(
                mapTestMarker("A", 10, 100),
                mapTestMarker("B", 19, 100),
                mapTestMarker("C", 28, 100),
                mapTestMarker("C", 29, 100),
                mapTestMarker("Graph", 10, 100).copy(isMapOnly = true),
                mapTestMarker("Hosted only", 19, 100).copy(segments = emptyList()),
            )
        val size = IntSize(200, 200)
        val groups = layoutMapMarkers(markers, size, size, 1f, Density(1f), groupOverlaps = true)
        assertEquals(
            listOf(listOf("A", "B"), listOf("C"), listOf("Graph"), listOf("Hosted only")),
            groups.map { group -> group.markers.map { it.id } },
        )
    }
}

internal fun mapTestMarker(id: String, x: Int, y: Int, sizePx: Int = 32): TrackerMarkerViewState =
    TrackerMarkerViewState(
        id = id,
        label = id,
        xPx = x,
        yPx = y,
        state = TrackerCheckStateViewState.Available,
        sizePx = sizePx,
        segments =
            listOf(TrackerMarkerSegmentViewState(id, state = TrackerCheckStateViewState.Available)),
    )
