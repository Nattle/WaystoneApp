package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerConnectionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerImportViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapOptionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerHighlight
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerSegmentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerTextClientViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerTextMessageViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerVariantViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState

object TrackerPreviewState {
    val state =
        TrackerViewState(
            title = "Waystone".asUiText(),
            importState =
                TrackerImportViewState(
                    body = "TUNIC tracker loaded and ready to connect.".asUiText(),
                    importedPackageName = "TUNIC",
                    variants =
                        listOf(
                            TrackerVariantViewState("standard", "Standard"),
                            TrackerVariantViewState("entrance-rando", "Entrance Randomizer"),
                        ),
                    selectedVariantUid = "standard",
                ),
            connectionState =
                TrackerConnectionViewState(
                    body = "Connected as Natalie to archipelago.gg.".asUiText(),
                    actionLabel = "Disconnect".asUiText(),
                    isConnected = true,
                    server = "archipelago.gg",
                    port = "38281",
                    slot = "Natalie",
                    logLines = listOf("Connected to Archipelago", "Received 24 items"),
                ),
            contentState =
                TrackerContentViewState(
                    title = "Overworld".asUiText(),
                    body = "12 of 27 checks remaining".asUiText(),
                    selectedMapName = "Overworld",
                    canNavigateBack = true,
                    selectedMarkerId = "east-bell",
                    mapOptions =
                        listOf(
                            TrackerMapOptionViewState(
                                id = "overworld",
                                label = "Overworld",
                                name = "Overworld",
                                isSelected = true,
                            ),
                            TrackerMapOptionViewState(
                                id = "east-forest",
                                label = "East Forest",
                                children =
                                    listOf(
                                        TrackerMapOptionViewState(
                                            id = "guard-captain-room",
                                            label = "Guard Captain Room",
                                            name = "Guard Captain Room",
                                        )
                                    ),
                            ),
                        ),
                    markers =
                        listOf(
                            TrackerMarkerViewState(
                                id = "east-bell",
                                label = "East Bell",
                                xPx = 150,
                                yPx = 110,
                                state = TrackerCheckStateViewState.Available,
                                highlight = TrackerMarkerHighlight.Priority,
                                shape = MapMarkerShape.Diamond,
                                isSelected = true,
                            ),
                            TrackerMarkerViewState(
                                id = "guard-house",
                                label = "Guard House",
                                xPx = 315,
                                yPx = 185,
                                state = TrackerCheckStateViewState.Inspectable,
                                shape = MapMarkerShape.Trapezoid,
                            ),
                            TrackerMarkerViewState(
                                id = "old-house",
                                label = "Old House",
                                xPx = 245,
                                yPx = 310,
                                state = TrackerCheckStateViewState.Mixed,
                                segments =
                                    listOf(
                                        TrackerMarkerSegmentViewState(
                                            label = "Chest",
                                            state = TrackerCheckStateViewState.Complete,
                                        ),
                                        TrackerMarkerSegmentViewState(
                                            label = "Page",
                                            state = TrackerCheckStateViewState.Available,
                                        ),
                                    ),
                            ),
                        ),
                    itemGroups =
                        listOf(
                            TrackerItemGroupViewState(
                                title = "Abilities".asUiText(),
                                rows =
                                    listOf(
                                        listOf(
                                            TrackerItemViewState(
                                                "laurels",
                                                "Laurels",
                                                "Acquired".asUiText(),
                                                null,
                                                null,
                                                isActive = true,
                                                applyDisabledImageFilter = false,
                                            ),
                                            TrackerItemViewState(
                                                "lantern",
                                                "Lantern",
                                                "Not found".asUiText(),
                                                null,
                                                null,
                                                isActive = false,
                                                applyDisabledImageFilter = true,
                                            ),
                                        )
                                    ),
                            )
                        ),
                ),
            textClientState =
                TrackerTextClientViewState(
                    messages =
                        listOf(
                            TrackerTextMessageViewState("Welcome to **TUNIC**!", false),
                            TrackerTextMessageViewState("!hint laurels", true),
                            TrackerTextMessageViewState("Your Laurel is at East Bell.", false),
                        ),
                    canSend = true,
                ),
        )

    val disconnected =
        state.copy(
            connectionState =
                state.connectionState.copy(
                    body = "Enter your server details to begin tracking.".asUiText(),
                    actionLabel = "Connect".asUiText(),
                    isConnected = false,
                )
        )
}
