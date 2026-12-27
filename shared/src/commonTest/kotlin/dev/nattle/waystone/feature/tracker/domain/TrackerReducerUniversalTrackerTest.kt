package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerGraphMarker
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInventoryItem
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerLocation
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerMapAsset
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerMapLocation
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerMapMarker
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerMapState
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerState
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.item_status_acquired
import waystone.shared.generated.resources.item_status_not_acquired
import waystone.shared.generated.resources.ut_checks_remaining
import waystone.shared.generated.resources.ut_connect_prompt
import waystone.shared.generated.resources.ut_error_missing_yaml
import waystone.shared.generated.resources.ut_logic_loading

class TrackerReducerUniversalTrackerTest : TrackerReducerTestFixture() {
    @Test
    fun awaitingUniversalTrackerExplainsWhetherAConnectionIsNeeded() {
        val world = UniversalTrackerWorldPackage("game", "/game.apworld", "game")
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("game", "game.apworld", "/game.apworld"),
                world,
            )
        val domain = TrackerDomainState(loadedPackage = imported)

        assertEquals(
            Res.string.ut_connect_prompt.asUiText(),
            reducer.reduce(domain).contentState.body,
        )
        assertEquals(
            Res.string.ut_logic_loading.asUiText(),
            reducer
                .reduce(domain.copy(connectionStatus = TrackerConnectionStatus.Connected))
                .contentState
                .body,
        )
    }

    @Test
    fun rendersUniversalTrackerMapsChecksAndInventory() {
        val world = UniversalTrackerWorldPackage("game", "/game.apworld", "game")
        val imported =
            universalTrackerImportedPackage(
                    AppFileRef("game", "game.apworld", "/game.apworld"),
                    world,
                )
                .copy(mapOverlayImageAssets = mapOf("game/tracker/player.png" to byteArrayOf(4, 2)))
        val view =
            reducer.reduce(
                TrackerDomainState(
                    loadedPackage = imported,
                    selectedMapName = "Overworld",
                    universalTrackerState =
                        UniversalTrackerState(
                            game = "Test Game",
                            slot = 1,
                            slotName = "Player",
                            locations =
                                listOf(
                                    UniversalTrackerLocation(
                                        10,
                                        "Open Chest",
                                        "Start",
                                        checked = false,
                                        reachable = true,
                                    )
                                ),
                            inventory =
                                listOf(
                                    UniversalTrackerInventoryItem(20, "Key", 2),
                                    UniversalTrackerInventoryItem(21, "Sword", 0),
                                ),
                            regions = emptyList(),
                            map =
                                UniversalTrackerMapState(
                                    maps =
                                        listOf(
                                            UniversalTrackerMapAsset(
                                                "Overworld",
                                                "game/tracker/map.png",
                                                listOf(
                                                    UniversalTrackerMapLocation(
                                                        10,
                                                        50.0,
                                                        75.0,
                                                        18.0,
                                                    )
                                                ),
                                                locationIconSize = 28.0,
                                                locationSize = 12.0,
                                                locationBorderThickness = 2.0,
                                                graphMarkers =
                                                    listOf(
                                                        UniversalTrackerGraphMarker(
                                                            UniversalTrackerGraphMarker.Kind
                                                                .Entrance,
                                                            70.5,
                                                            35.0,
                                                            null,
                                                            listOf(
                                                                UniversalTrackerGraphMarker.Entry(
                                                                    "North to Hall",
                                                                    "North Door",
                                                                    UniversalTrackerGraphMarker
                                                                        .Status
                                                                        .Blocked,
                                                                )
                                                            ),
                                                        ),
                                                        UniversalTrackerGraphMarker(
                                                            UniversalTrackerGraphMarker.Kind.Event,
                                                            90.0,
                                                            80.0,
                                                            10.0,
                                                            listOf(
                                                                UniversalTrackerGraphMarker.Entry(
                                                                    "Garden Action",
                                                                    "Garden Action",
                                                                    UniversalTrackerGraphMarker
                                                                        .Status
                                                                        .Complete,
                                                                ),
                                                                UniversalTrackerGraphMarker.Entry(
                                                                    "Garden Gate",
                                                                    "Garden Gate",
                                                                    UniversalTrackerGraphMarker
                                                                        .Status
                                                                        .Available,
                                                                ),
                                                            ),
                                                        ),
                                                    ),
                                            )
                                        ),
                                    activeMapId = "Overworld",
                                    playerMarkers =
                                        listOf(
                                            UniversalTrackerMapMarker(
                                                x = 14.5,
                                                y = 22.25,
                                                mapId = "Overworld",
                                                iconPath = "game/tracker/player.png",
                                                size = 28.0,
                                            )
                                        ),
                                ),
                        ),
                )
            )

        assertEquals(Res.string.ut_checks_remaining.asUiText(1), view.contentState.body)
        assertEquals("game/tracker/map.png", view.contentState.mapImage?.path)
        val (check, entrance, event) = view.contentState.markers
        assertEquals(TrackerCheckStateViewState.Available, check.state)
        assertEquals(MapMarkerShape.Rect, check.shape)
        assertEquals(18, check.sizePx)
        assertEquals(2f, check.resolvedBorderThicknessPx)
        assertEquals("North Door", entrance.label)
        assertEquals(MapMarkerShape.Diamond, entrance.shape)
        assertEquals(TrackerCheckStateViewState.Unavailable, entrance.state)
        assertEquals(12, entrance.sizePx)
        assertEquals(71, entrance.xPx)
        assertEquals(MapMarkerShape.Diamond, event.shape)
        assertEquals(TrackerCheckStateViewState.Available, event.state)
        assertEquals(10, event.sizePx)
        assertEquals(0, event.checkCount)
        assertEquals(2, event.popupRowCount)
        assertEquals(TrackerCheckStateViewState.Complete, event.segments.first().state)
        assertEquals(1, view.contentState.checks.totalCheckCount)
        assertTrue(view.contentState.entrances.links.isEmpty())
        val playerMarker = view.contentState.playerMarkers.single()
        assertEquals(14.5, playerMarker.xPx)
        assertEquals(22.25, playerMarker.yPx)
        assertEquals(28.0, playerMarker.sizePx)
        assertEquals(TrackerMapCoordinateOrigin.TopLeft, playerMarker.coordinateOrigin)
        assertFalse(playerMarker.scalesWithMap)
        assertTrue(byteArrayOf(4, 2).contentEquals(playerMarker.iconBytes!!))
        assertEquals("Key", view.contentState.itemRows.single().first().label)
        assertEquals(2, view.contentState.itemRows.single().first().quantity)
        assertEquals(
            Res.string.item_status_acquired.asUiText("Key"),
            view.contentState.itemRows.single().first().status,
        )
        assertEquals("Sword", view.contentState.itemRows.single()[1].label)
        assertEquals(0, view.contentState.itemRows.single()[1].quantity)
        assertEquals(
            Res.string.item_status_not_acquired.asUiText("Sword"),
            view.contentState.itemRows.single()[1].status,
        )
    }

    @Test
    fun universalTrackerKeepsChecksWithoutMapCoordinatesInRegionList() {
        val world = UniversalTrackerWorldPackage("game", "/game.apworld", "game")
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("game", "game.apworld", "/game.apworld"),
                world,
            )
        val state =
            UniversalTrackerState(
                game = "Example",
                slot = 1,
                slotName = "Player",
                locations =
                    listOf(
                        UniversalTrackerLocation(
                            10,
                            "Mapped check",
                            "Grove",
                            checked = false,
                            reachable = true,
                        ),
                        UniversalTrackerLocation(
                            11,
                            "Unmapped check",
                            "Crypt",
                            checked = false,
                            reachable = false,
                        ),
                        UniversalTrackerLocation(12, "", "", checked = false, reachable = null),
                        UniversalTrackerLocation(13, "", "", checked = true, reachable = null),
                    ),
                inventory = emptyList(),
                regions = emptyList(),
                map =
                    UniversalTrackerMapState(
                        maps =
                            listOf(
                                UniversalTrackerMapAsset(
                                    "Overworld",
                                    "external-pack/maps/overworld.png",
                                    listOf(UniversalTrackerMapLocation(10, 20.0, 30.0)),
                                )
                            ),
                        activeMapId = "Overworld",
                    ),
            )

        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = imported,
                        universalTrackerState = state,
                        serverLocationNamesById = mapOf(12L to "Server-only check"),
                    )
                )
                .contentState
                .checks

        assertEquals(4, checks.totalCheckCount)
        assertEquals(
            listOf("Overworld", "region/Crypt", "region/Example"),
            checks.mapGroups.map { it.mapId },
        )
        val serverChecks = checks.mapGroups.last().checks
        assertEquals("Server-only check", serverChecks.first().label)
        assertEquals(TrackerCheckStateViewState.Unknown, serverChecks.first().state)
        assertEquals(TrackerCheckStateViewState.Complete, checks.completedChecks.single().state)
    }

    @Test
    fun universalTrackerHistoryCountsOneCheckAcrossMultipleMaps() {
        val world = UniversalTrackerWorldPackage("game", "/game.apworld", "game")
        val imported =
            universalTrackerImportedPackage(
                AppFileRef("game", "game.apworld", "/game.apworld"),
                world,
            )
        val state =
            UniversalTrackerState(
                game = "Example",
                slot = 1,
                slotName = "Player",
                locations =
                    listOf(
                        UniversalTrackerLocation(
                            10,
                            "Shared check",
                            "Grove",
                            checked = true,
                            reachable = true,
                        )
                    ),
                inventory = emptyList(),
                regions = emptyList(),
                map =
                    UniversalTrackerMapState(
                        maps =
                            listOf("West", "East").map { mapId ->
                                UniversalTrackerMapAsset(
                                    mapId,
                                    "external-pack/maps/$mapId.png",
                                    listOf(UniversalTrackerMapLocation(10, 20.0, 30.0)),
                                )
                            },
                        activeMapId = "West",
                    ),
            )

        val checks =
            reducer
                .reduce(
                    TrackerDomainState(
                        loadedPackage = imported,
                        universalTrackerState = state,
                        checksFilter = TrackerChecksFilter(groupDuplicateChecks = false),
                    )
                )
                .contentState
                .checks

        assertEquals(2, checks.mapGroups.flatMap { it.checks }.size)
        assertEquals(1, checks.totalCheckCount)
        assertEquals(listOf("10"), checks.completedChecks.map { it.id })
    }

    @Test
    fun retainsUniversalTrackerDiagnosticAfterItsErrorBannerIsDismissed() {
        val diagnostic =
            UniversalTrackerDiagnostic(
                code = UniversalTrackerDiagnosticCode.MISSING_YAML,
                message = "Player YAML was not provided; support is not available yet.",
            )

        val viewState = reducer.reduce(TrackerDomainState(universalTrackerDiagnostic = diagnostic))

        assertEquals(null, viewState.visibleError)
        assertEquals(
            Res.string.ut_error_missing_yaml.asUiText(),
            viewState.universalTrackerDiagnostic,
        )
    }
}
