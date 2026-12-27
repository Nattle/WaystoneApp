package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerHighlight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.marker_hint_avoid
import waystone.shared.generated.resources.marker_hint_no_priority
import waystone.shared.generated.resources.marker_hint_priority
import waystone.shared.generated.resources.marker_hint_unspecified

class MarkerOverlayTest {
    @Test
    fun mapsMarkerStatesToTrackerColors() {
        assertEquals(Color(0xFF2E7D32), TrackerCheckStateViewState.Available.markerColor())
        assertEquals(
            Color(0xFFFFFF20),
            TrackerCheckStateViewState.AvailableWithSequenceBreak.markerColor(),
        )
        assertEquals(Color(0xFFF9A825), TrackerCheckStateViewState.Mixed.markerColor())
        assertEquals(Color(0xFF757575), TrackerCheckStateViewState.Complete.markerColor())
        assertEquals(Color(0xFFC62828), TrackerCheckStateViewState.Unavailable.markerColor())
    }

    @Test
    fun mapsPopTrackerHighlightsToIndependentGlowColors() {
        assertEquals(Color(0xFFFFD700), TrackerMarkerHighlight.Priority.colorOrNull())
        assertEquals(Color(0xFFFF0000), TrackerMarkerHighlight.Avoid.colorOrNull())
        assertEquals(Color(0xFF6A7FF8), TrackerMarkerHighlight.NoPriority.colorOrNull())
        assertEquals(Color.White, TrackerMarkerHighlight.Unspecified.colorOrNull())
        assertEquals(null, TrackerMarkerHighlight.None.colorOrNull())

        // A hint highlight must not replace the location's accessibility fill.
        assertEquals(Color(0xFFC62828), TrackerCheckStateViewState.Unavailable.markerColor())
    }

    @Test
    fun exposesPopTrackerHintLabelsForCheckDetails() {
        assertEquals(Res.string.marker_hint_priority, TrackerMarkerHighlight.Priority.labelRes)
        assertEquals(Res.string.marker_hint_avoid, TrackerMarkerHighlight.Avoid.labelRes)
        assertEquals(
            Res.string.marker_hint_no_priority,
            TrackerMarkerHighlight.NoPriority.labelRes,
        )
        assertEquals(
            Res.string.marker_hint_unspecified,
            TrackerMarkerHighlight.Unspecified.labelRes,
        )
        assertEquals(null, TrackerMarkerHighlight.None.labelRes)
    }

    @Test
    fun shimmerOnlyHighlightsNormallyAvailableChecks() {
        assertTrue(TrackerCheckStateViewState.Available.hasAvailableShimmer())
        assertFalse(TrackerCheckStateViewState.AvailableWithSequenceBreak.hasAvailableShimmer())
        assertFalse(TrackerCheckStateViewState.Inspectable.hasAvailableShimmer())
        assertFalse(TrackerCheckStateViewState.Mixed.hasAvailableShimmer())
        assertFalse(TrackerCheckStateViewState.Complete.hasAvailableShimmer())
        assertFalse(TrackerCheckStateViewState.Unavailable.hasAvailableShimmer())
    }

    @Test
    fun capsGroupedCheckPopupAtThreeAndAHalfRows() {
        assertEquals(144.dp, groupCheckListHeight(2))
        assertEquals(252.dp, groupCheckListHeight(4))
        assertEquals(252.dp, groupCheckListHeight(12))
    }

    @Test
    fun markerBordersScaleWithTheSymbolAndKeepTheStatusFillVisible() {
        val marker = mapTestMarker("marker", 0, 0, sizePx = 40)
        assertEquals(1.2f, markerBorderWidth(marker.copy(borderThicknessPx = 4), 6f, 0.75f))
        assertEquals(0f, markerBorderWidth(marker.copy(resolvedBorderThicknessPx = 0f), 6f, 0.75f))
        assertEquals(
            2.4f,
            markerBorderWidth(marker.copy(resolvedBorderThicknessPx = 80f), 6f, 0.75f),
        )
    }
}
