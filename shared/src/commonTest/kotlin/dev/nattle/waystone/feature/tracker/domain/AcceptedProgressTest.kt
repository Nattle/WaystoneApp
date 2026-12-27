package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AcceptedProgressTest {
    @Test
    fun savesAcceptedOnceAndDropsStale() {
        val progress = AcceptedProgress()
        val first =
            TrackerAcceptanceReceipt(
                1,
                1,
                TrackerViewEvent.ArchipelagoEventObserved(
                    ArchipelagoEvent.LocationChecked(42, "check")
                ),
            )
        val saved = progress.apply(first, true, TrackerSessionSnapshot(), null)!!
        assertEquals(setOf("42", "check"), saved.checkedLocationKeys)
        assertNull(progress.apply(first, true, saved, null))
        assertNull(
            progress.apply(
                TrackerAcceptanceReceipt(2, 1, TrackerViewEvent.MapSelected("old")),
                false,
                saved,
                null,
            )
        )
        assertEquals(
            "new",
            progress
                .apply(
                    TrackerAcceptanceReceipt(3, 2, TrackerViewEvent.MapSelected("new")),
                    true,
                    saved,
                    null,
                )
                ?.selectedMapName,
        )
    }
}
