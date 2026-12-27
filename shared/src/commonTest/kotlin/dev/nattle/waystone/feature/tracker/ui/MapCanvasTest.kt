package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import dev.nattle.waystone.feature.tracker.domain.TrackerMapCoordinateOrigin
import kotlin.test.Test
import kotlin.test.assertEquals

class MapCanvasTest {
    @Test
    fun givesLargeDetailedMapsAdditionalZoom() {
        assertEquals(
            5f,
            maximumMapScale(
                imageSize = IntSize(1_000, 1_000),
                viewportSize = IntSize(1_000, 1_000),
            ),
        )
        assertEquals(
            6f,
            maximumMapScale(
                imageSize = IntSize(3_000, 3_000),
                viewportSize = IntSize(1_000, 1_000),
            ),
        )
        assertEquals(
            7f,
            maximumMapScale(
                imageSize = IntSize(5_000, 5_000),
                viewportSize = IntSize(1_000, 1_000),
            ),
        )
    }

    @Test
    fun constrainsPanSoViewportCenterStaysNearMap() {
        assertEquals(
            Offset(1_048f, -548f),
            constrainMapOffset(
                requestedOffset = Offset(2_000f, -900f),
                scale = 2f,
                imageSize = IntSize(2_000, 1_000),
                viewportSize = IntSize(1_000, 1_000),
                panAllowancePx = 48f,
            ),
        )
    }

    @Test
    fun returnsMapToCenterAtMinimumZoom() {
        assertEquals(
            Offset.Zero,
            constrainMapOffset(
                requestedOffset = Offset(200f, -100f),
                scale = 1f,
                imageSize = IntSize(2_000, 1_000),
                viewportSize = IntSize(1_000, 1_000),
                panAllowancePx = 48f,
            ),
        )
    }

    @Test
    fun preservesUniversalTrackerTopLeftIconPosition() {
        assertEquals(
            PlayerMarkerBounds(left = 90f, top = 190f, size = 20f),
            playerMarkerBounds(
                markerX = 100.0,
                markerY = 200.0,
                markerSize = 20.0,
                imageWidth = 1_000,
                imageHeight = 500,
                canvasWidth = 1_000,
                canvasHeight = 500,
                coordinateOrigin = TrackerMapCoordinateOrigin.TopLeft,
            ),
        )
    }

    @Test
    fun preservesPopTrackerTopLeftMapMarkerCoordinates() {
        assertEquals(
            PlayerMarkerBounds(left = 90f, top = 190f, size = 20f),
            playerMarkerBounds(
                markerX = 100.0,
                markerY = 200.0,
                markerSize = 20.0,
                imageWidth = 1_000,
                imageHeight = 500,
                canvasWidth = 1_000,
                canvasHeight = 500,
                coordinateOrigin = TrackerMapCoordinateOrigin.TopLeft,
            ),
        )
    }

    @Test
    fun positionsPlayerIconInsideLetterboxedMapBounds() {
        assertEquals(
            PlayerMarkerBounds(left = 350f, top = 380f, size = 20f),
            playerMarkerBounds(
                markerX = 100.0,
                markerY = 100.0,
                markerSize = 20.0,
                imageWidth = 500,
                imageHeight = 500,
                canvasWidth = 1_000,
                canvasHeight = 500,
            ),
        )
    }
}
