package dev.nattle.waystone.feature.tracker.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class CommunityEventsSheetTest {
    private val event =
        CommunityEvent(
            title = "Event",
            description = "Description",
            websiteUrl = "https://example.com",
            charity = null,
            dates = "August 14–17, 2026",
            month = "August 2026",
            startEpochMillis = 5_000L,
            endExclusiveEpochMillis = 10_000L,
        )

    @Test
    fun eventIsUpcomingUntilItsEnd() {
        assertEquals(CommunityEventState.Upcoming, event.stateAt(9_999L))
    }

    @Test
    fun eventIsRecentlyEndedForThirtyDays() {
        assertEquals(CommunityEventState.RecentlyEnded, event.stateAt(10_000L))
        assertEquals(
            CommunityEventState.RecentlyEnded,
            event.stateAt(10_000L + (30L * 24L * 60L * 60L * 1_000L) - 1L),
        )
    }

    @Test
    fun eventExpiresAfterThirtyDays() {
        assertEquals(
            CommunityEventState.Expired,
            event.stateAt(10_000L + (30L * 24L * 60L * 60L * 1_000L)),
        )
    }

    @Test
    fun structuredEventDataIsParsedAndSortedByStartDate() {
        val events =
            parseCommunityEvents(
                """
                [
                  {
                    "title": "Later",
                    "description": "Second",
                    "websiteUrl": "https://example.com/later",
                    "dates": "August 28–30, 2026",
                    "month": "August 2026",
                    "startEpochMillis": 20,
                    "endExclusiveEpochMillis": 30
                  },
                  {
                    "title": "Earlier",
                    "description": "First",
                    "websiteUrl": "https://example.com/earlier",
                    "charity": "Example charity",
                    "dates": "August 14–17, 2026",
                    "month": "August 2026",
                    "startEpochMillis": 10,
                    "endExclusiveEpochMillis": 20
                  }
                ]
                """
            )

        assertEquals(listOf("Earlier", "Later"), events.map { it.title })
        assertEquals(null, events.last().charity)
    }
}
