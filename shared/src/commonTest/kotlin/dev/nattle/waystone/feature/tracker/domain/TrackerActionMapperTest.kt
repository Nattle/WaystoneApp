package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonObject

class TrackerActionMapperTest {
    private val mapper = TrackerActionMapper()

    @Test
    fun mapsStartupEvent() {
        assertEquals(TrackerAction.AppStarted, mapper.map(TrackerViewEvent.AppStarted))
    }

    @Test
    fun mapsStartupErrorEvent() {
        assertEquals(
            TrackerAction.SurfaceStartupError("Missing dependency"),
            mapper.map(TrackerViewEvent.StartupErrorObserved("Missing dependency")),
        )
    }

    @Test
    fun mapsPackageImportEvent() {
        val importedPackage = fakeImportedPackage()

        assertEquals(
            TrackerAction.StartPackageImport("TunicTracker.zip"),
            mapper.map(TrackerViewEvent.PackageImportStarted("TunicTracker.zip")),
        )
        assertEquals(
            TrackerAction.PackageImported(importedPackage),
            mapper.map(TrackerViewEvent.PackageImportCompleted(importedPackage)),
        )
        assertEquals(
            TrackerAction.PackageImported(importedPackage, fromSetup = true),
            mapper.map(TrackerViewEvent.PackageImportCompleted(importedPackage, fromSetup = true)),
        )
        assertEquals(
            TrackerAction.CancelPackageImport,
            mapper.map(TrackerViewEvent.PackageImportCancelled),
        )
    }

    @Test
    fun mapsConnectionTextEvents() {
        assertEquals(
            TrackerAction.UpdateServer("localhost:38281"),
            mapper.map(TrackerViewEvent.ServerChanged("localhost:38281")),
        )
        assertEquals(
            TrackerAction.UpdateServerProtocol("ws://"),
            mapper.map(TrackerViewEvent.ServerProtocolChanged("ws://")),
        )
        assertEquals(
            TrackerAction.UpdatePort("38281"),
            mapper.map(TrackerViewEvent.PortChanged("38281")),
        )
        assertEquals(
            TrackerAction.UpdateSlot("Player1"),
            mapper.map(TrackerViewEvent.SlotChanged("Player1")),
        )
        assertEquals(
            TrackerAction.UpdatePassword("secret"),
            mapper.map(TrackerViewEvent.PasswordChanged("secret")),
        )
    }

    @Test
    fun mapsConnectionActionEvents() {
        assertEquals(TrackerAction.Connect, mapper.map(TrackerViewEvent.ConnectClicked))
        assertEquals(
            TrackerAction.Connect,
            mapper.map(TrackerViewEvent.SetupConnectClicked("Co-op")),
        )
        assertEquals(TrackerAction.Disconnect, mapper.map(TrackerViewEvent.DisconnectClicked))
        assertEquals(
            TrackerAction.ResetTrackerState,
            mapper.map(TrackerViewEvent.ResetTrackerStateClicked),
        )
    }

    @Test
    fun mapsTrackerModeSelection() {
        assertEquals(
            TrackerAction.SelectTrackerMode(TrackerMode.TextClientOnly),
            mapper.map(TrackerViewEvent.TrackerModeSelected(TrackerMode.TextClientOnly)),
        )
        assertEquals(
            TrackerAction.SelectTrackerMode(TrackerMode.UniversalTracker),
            mapper.map(TrackerViewEvent.TrackerModeRestored(TrackerMode.UniversalTracker)),
        )
    }

    @Test
    fun mapsArchipelagoEvent() {
        val event = ArchipelagoEvent.Connected(1, 0, "Seed", JsonObject(emptyMap()))

        assertEquals(
            TrackerAction.ArchipelagoEventReceived(event),
            mapper.map(TrackerViewEvent.ArchipelagoEventObserved(event)),
        )
    }

    @Test
    fun mapsArchipelagoEventBatch() {
        val events =
            listOf(
                ArchipelagoEvent.ItemReceived(0, 1, "Laurels", 1),
                ArchipelagoEvent.LocationChecked(100, "Secret Chest"),
            )

        assertEquals(
            TrackerAction.ArchipelagoEventsReceived(events),
            mapper.map(TrackerViewEvent.ArchipelagoEventsObserved(events)),
        )
    }

    @Test
    fun mapsMapSelectionEvent() {
        assertEquals(
            TrackerAction.SelectMap("overworld"),
            mapper.map(TrackerViewEvent.MapSelected("overworld")),
        )
        assertEquals(TrackerAction.NavigateBack, mapper.map(TrackerViewEvent.BackRequested))
        assertEquals(
            TrackerAction.SelectPreviousMap,
            mapper.map(TrackerViewEvent.PreviousMapRequested),
        )
        assertEquals(TrackerAction.SelectNextMap, mapper.map(TrackerViewEvent.NextMapRequested))
    }

    @Test
    fun mapsChecksFilterEvent() {
        val openFilter = TrackerChecksFilter(statusFilters = setOf(TrackerChecksStatusFilter.Open))
        val mapSummaryFilter = TrackerChecksFilter(view = TrackerChecksView.MapSummary)
        val reachableFilter =
            TrackerChecksFilter(statusFilters = setOf(TrackerChecksStatusFilter.Reachable))
        assertEquals(
            TrackerAction.SelectChecksFilter(openFilter),
            mapper.map(TrackerViewEvent.ChecksFilterSelected(openFilter)),
        )
        assertEquals(
            TrackerAction.SelectChecksFilter(mapSummaryFilter),
            mapper.map(TrackerViewEvent.ChecksFilterSelected(mapSummaryFilter)),
        )
        assertEquals(
            TrackerAction.SelectChecksFilter(reachableFilter),
            mapper.map(TrackerViewEvent.ChecksFilterSelected(reachableFilter)),
        )
    }

    @Test
    fun mapsMapImageEvents() {
        val bytes = byteArrayOf(1, 2, 3)

        assertEquals(
            TrackerAction.MapImageLoaded("maps/overworld.png", bytes),
            mapper.map(TrackerViewEvent.MapImageLoaded("maps/overworld.png", bytes)),
        )
        assertEquals(
            TrackerAction.MapImageLoadFailed("maps/overworld.png", "missing"),
            mapper.map(TrackerViewEvent.MapImageLoadFailed("maps/overworld.png", "missing")),
        )
        assertEquals(
            TrackerAction.MapOverlayImageLoaded("icons/player.png", bytes),
            mapper.map(TrackerViewEvent.MapOverlayImageLoaded("icons/player.png", bytes)),
        )
        assertEquals(
            TrackerAction.MapOverlayImageLoadFailed("icons/player.png", "missing"),
            mapper.map(TrackerViewEvent.MapOverlayImageLoadFailed("icons/player.png", "missing")),
        )
    }

    @Test
    fun mapsItemImageEvents() {
        val bytes = byteArrayOf(4, 5, 6)

        assertEquals(
            TrackerAction.ItemImageLoaded("images/dash.png", bytes),
            mapper.map(TrackerViewEvent.ItemImageLoaded("images/dash.png", bytes)),
        )
        assertEquals(
            TrackerAction.ItemImageLoadFailed("images/dash.png", "missing"),
            mapper.map(TrackerViewEvent.ItemImageLoadFailed("images/dash.png", "missing")),
        )
    }

    @Test
    fun mapsBatchedItemImageEvents() {
        val assets = mapOf("images/dash.png" to byteArrayOf(4, 5, 6))

        assertEquals(
            TrackerAction.ItemImagesLoaded(assets),
            mapper.map(TrackerViewEvent.ItemImagesLoaded(assets)),
        )
    }

    @Test
    fun mapsMarkerSelectionEvent() {
        assertEquals(
            TrackerAction.SelectMarker("secret"),
            mapper.map(TrackerViewEvent.MarkerSelected("secret")),
        )
    }

    @Test
    fun mapsPopTrackerPrimaryAndSecondaryInteractions() {
        assertEquals(
            TrackerAction.ChangeItemState("castle_skip", TrackerInteractionAction.Primary),
            mapper.map(
                TrackerViewEvent.ItemStateChangeRequested(
                    "castle_skip",
                    TrackerInteractionAction.Primary,
                )
            ),
        )
        assertEquals(
            TrackerAction.ChangeLocationSectionState(
                "celadon/stones",
                TrackerInteractionAction.Secondary,
            ),
            mapper.map(
                TrackerViewEvent.LocationSectionStateChangeRequested(
                    "celadon/stones",
                    TrackerInteractionAction.Secondary,
                )
            ),
        )
    }

    @Test
    fun mapsTextCommandSubmission() {
        assertEquals(
            TrackerAction.SendTextCommand("!hint Laurels"),
            mapper.map(TrackerViewEvent.TextCommandSubmitted("!hint Laurels")),
        )
    }
}
