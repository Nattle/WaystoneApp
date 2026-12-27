package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

internal suspend fun assertApprovalItemControls() {
    val states =
        approvalSnapshots(
            listOf(changeItem("lantern", false), changeItem("lantern", true)) +
                List(4) { changeItem("keys", true) } +
                List(6) { changeItem("keys", false) }
        )
    assertTrue(states[0].item("lantern").isActive)
    assertFalse(states[1].item("lantern").isActive)
    assertEquals(TrackerCheckStateViewState.Unavailable, states[1].check("overworld-north").state)
    assertTrue(states[2].item("lantern").isActive)
    assertEquals(TrackerCheckStateViewState.Available, states[2].check("overworld-north").state)
    assertEquals(
        listOf(2, 3, 4, 5, 5, 4, 3, 2, 1, 0, 0),
        states.drop(2).map { it.item("keys").quantity },
    )
    assertEquals(TrackerCheckStateViewState.Unavailable, states[2].check("dungeon-depths").state)
    assertEquals(TrackerCheckStateViewState.Available, states[3].check("dungeon-depths").state)
    assertEquals(
        TrackerCheckStateViewState.Unavailable,
        states.last().check("dungeon-depths").state,
    )
}

internal suspend fun assertApprovalSettingAndChecks() {
    val openAndReachable =
        TrackerChecksFilter(
            statusFilters =
                setOf(TrackerChecksStatusFilter.Open, TrackerChecksStatusFilter.Reachable)
        )
    val states =
        approvalSnapshots(
            listOf(
                TrackerViewEvent.ChecksFilterSelected(openAndReachable),
                changeItem("difficulty", true),
                changeCache(true),
                TrackerViewEvent.ChecksFilterSelected(
                    TrackerChecksFilter(view = TrackerChecksView.History)
                ),
                changeCache(false),
                TrackerViewEvent.ChecksFilterSelected(TrackerChecksFilter()),
                changeItem("difficulty", false),
            )
        )
    assertEquals(7, states[0].checks.totalCheckCount)
    assertEquals("Standard", states[0].item("difficulty").label)
    assertEquals(TrackerCheckStateViewState.Unavailable, states[0].check("overworld-east").state)
    assertTrue(states[1].visibleChecks().none { it.id == CACHE_CHECK })
    assertEquals("Expert", states[2].item("difficulty").label)
    assertEquals(TrackerCheckStateViewState.Available, states[2].check("overworld-east").state)
    assertEquals(
        TrackerCheckStateViewState.Available,
        states[2].markers.single { it.id == "overworld-east" }.segments.single().state,
    )
    assertTrue(states[3].visibleChecks().none { it.id == CACHE_CHECK })
    assertEquals(TrackerChecksView.History, states[4].checks.filter.view)
    assertEquals(listOf(CACHE_CHECK), states[4].checks.completedChecks.map { it.id })
    assertTrue(states[5].checks.completedChecks.isEmpty())
    assertEquals(TrackerCheckStateViewState.Available, states[6].check("overworld-east").state)
    assertEquals("Standard", states[7].item("difficulty").label)
    assertEquals(TrackerCheckStateViewState.Unavailable, states[7].check("overworld-east").state)
}

internal suspend fun assertApprovalReset() {
    val states =
        approvalSnapshots(
            listOf(
                changeItem("lantern", false),
                changeItem("keys", true),
                changeItem("difficulty", true),
                changeCache(true),
                TrackerViewEvent.ResetTrackerStateClicked,
            )
        )
    val changed = states[4]
    assertFalse(changed.item("lantern").isActive)
    assertEquals(3, changed.item("keys").quantity)
    assertEquals("Expert", changed.item("difficulty").label)
    assertEquals(TrackerCheckStateViewState.Complete, changed.check("overworld-east").state)
    val reset = states[5]
    assertTrue(reset.item("lantern").isActive)
    assertEquals(2, reset.item("keys").quantity)
    assertEquals("Standard", reset.item("difficulty").label)
    assertEquals(TrackerCheckStateViewState.Unavailable, reset.check("overworld-east").state)
    assertTrue(reset.checks.completedChecks.isEmpty())
}

private suspend fun approvalSnapshots(
    events: List<TrackerViewEvent>
): List<TrackerContentViewState> {
    val repository = FakeArchipelagoRepository()
    val combiner = TrackerCombiner(NoOpPopLogger, ArchipelagoInteractor(repository))
    val mapper = TrackerActionMapper()
    val reducer = TrackerReducer()
    val states =
        combiner
            .interact(
                (listOf(
                        TrackerViewEvent.TrackerModeSelected(TrackerMode.TextClientOnly),
                        TrackerViewEvent.SlotChanged(GOOGLE_APPROVAL_TEST_SLOT),
                        TrackerViewEvent.PasswordChanged(GOOGLE_APPROVAL_TEST_PASSWORD),
                        TrackerViewEvent.ConnectClicked,
                    ) + events)
                    .asFlow()
                    .map(mapper::map)
            )
            .toList()
    val connected = states.filter { it.isGoogleApprovalTestSession }
    assertEquals(events.size + 1, connected.size)
    assertNotNull(connected.first().loadedPackage?.luaSession)
    assertTrue(repository.connectRequests.isEmpty())
    assertTrue(repository.sentCommands.isEmpty())
    return connected.map {
        assertEquals(TrackerMode.PopTracker, it.trackerMode)
        assertNull(it.visibleError)
        assertNull(it.packProtection)
        reducer.reduce(it).contentState
    }
}

private const val CACHE_CHECK = "overworld-east/check"

private fun changeItem(id: String, primary: Boolean) =
    TrackerViewEvent.ItemStateChangeRequested(id, interaction(primary))

private fun changeCache(primary: Boolean) =
    TrackerViewEvent.LocationSectionStateChangeRequested(CACHE_CHECK, interaction(primary))

private fun interaction(primary: Boolean) =
    if (primary) TrackerInteractionAction.Primary else TrackerInteractionAction.Secondary

private fun TrackerContentViewState.item(id: String) =
    itemGroups.flatMap { it.rows }.flatten().single { it.id == id }

private fun TrackerContentViewState.visibleChecks() = checks.mapGroups.flatMap { it.checks }

private fun TrackerContentViewState.check(locationId: String) =
    visibleChecks().single { it.id == "$locationId/check" }
