package dev.nattle.waystone

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardEntry
import dev.nattle.waystone.feature.leaderboard.domain.GameLeaderboardState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckStateViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerCheckViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksFilter
import dev.nattle.waystone.feature.tracker.domain.TrackerChecksViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceAccess
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceDirection
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceDiscovery
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceEligibility
import dev.nattle.waystone.feature.tracker.domain.TrackerEntrancePairing
import dev.nattle.waystone.feature.tracker.domain.TrackerEntranceViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerEntrancesViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemGroupViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapImageViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapOptionViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerHighlight
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerSegmentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMarkerViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerPackSettingControl
import dev.nattle.waystone.feature.tracker.domain.TrackerTextClientViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerTextMessageViewState
import dev.nattle.waystone.feature.tracker.ui.ChecksPanel
import dev.nattle.waystone.feature.tracker.ui.EntrancesPanel
import dev.nattle.waystone.feature.tracker.ui.ItemTrackerPanel
import dev.nattle.waystone.feature.tracker.ui.LeaderboardSheet
import dev.nattle.waystone.feature.tracker.ui.MapCanvas
import dev.nattle.waystone.feature.tracker.ui.PackSettingsPanel
import dev.nattle.waystone.feature.tracker.ui.TextClientPanel
import kotlinx.coroutines.runBlocking
import waystone.shared.generated.resources.Res

internal val googleTestItemViews =
    listOf(
        TrackerItemViewState(
            id = "lantern",
            label = "Lantern",
            status = "Acquired".asUiText(),
            imagePath = null,
            imageBytes = null,
            isActive = true,
            applyDisabledImageFilter = false,
            canToggleActiveState = true,
        ),
        TrackerItemViewState(
            id = "keys",
            label = "Small Keys",
            status = "2 collected".asUiText(),
            imagePath = null,
            imageBytes = null,
            isActive = true,
            applyDisabledImageFilter = false,
            quantity = 2,
        ),
    )

private val googleTestPackSettings =
    listOf(
        TrackerItemGroupViewState(
            title = "Pack Settings".asUiText(),
            isPackSettings = true,
            rows =
                listOf(
                    listOf(
                        TrackerItemViewState(
                            id = "difficulty",
                            label = "Difficulty",
                            status = "Expert".asUiText(),
                            imagePath = null,
                            imageBytes = null,
                            isActive = true,
                            applyDisabledImageFilter = false,
                            isPackSetting = true,
                            packSettingControl = TrackerPackSettingControl.Stage,
                            packSettingCanDecrease = true,
                            packSettingCanIncrease = false,
                        )
                    )
                ),
        )
    )

@Composable
internal fun GoogleTestMapScreenshotContent() {
    val googleTestMapBytes = remember {
        runBlocking { Res.readBytes("drawable/testing_overworld.png") }
    }
    val googleTestMapImage =
        remember(googleTestMapBytes) {
            BitmapFactory.decodeByteArray(googleTestMapBytes, 0, googleTestMapBytes.size)
                .asImageBitmap()
        }
    MapCanvas(
        state =
            TrackerContentViewState(
                title = "Google Approval Test".asUiText(),
                selectedMapName = "overworld",
                mapOptions =
                    listOf(
                        TrackerMapOptionViewState(
                            id = "overworld",
                            label = "Overworld",
                            name = "overworld",
                            isSelected = true,
                        )
                    ),
                mapImage =
                    TrackerMapImageViewState(
                        mapName = "overworld",
                        path = "maps/testing-overworld.png",
                        bytes = googleTestMapBytes,
                    ),
                markers =
                    listOf(
                        TrackerMarkerViewState(
                            id = "overworld-north",
                            label = "North Check",
                            xPx = 292,
                            yPx = 214,
                            state = TrackerCheckStateViewState.Available,
                            highlight = TrackerMarkerHighlight.Priority,
                        ),
                        TrackerMarkerViewState(
                            id = "overworld-east",
                            label = "East Check",
                            xPx = 954,
                            yPx = 438,
                            state = TrackerCheckStateViewState.Inspectable,
                        ),
                        TrackerMarkerViewState(
                            id = "overworld-entrance",
                            label = "North trail gate",
                            xPx = 660,
                            yPx = 320,
                            state = TrackerCheckStateViewState.Available,
                            segments =
                                listOf(
                                    TrackerMarkerSegmentViewState(
                                        id = "overworld-entrance/check",
                                        label = "Leads to Dungeon antechamber",
                                        state = TrackerCheckStateViewState.Available,
                                    )
                                ),
                            isSelected = true,
                        ),
                    ),
            ),
        canLoadMapImage = true,
        onMapSelected = {},
        onMapImageRequested = {},
        onMarkerSelected = {},
        decodedMapImage = googleTestMapImage,
    )
}

@Composable
internal fun GoogleTestChecksScreenshotContent() {
    ChecksPanel(
        state =
            TrackerChecksViewState(
                filter = TrackerChecksFilter(),
                totalCheckCount = 3,
                mapGroups =
                    listOf(
                        TrackerCheckGroupViewState(
                            mapId = "overworld",
                            mapLabel = "Overworld",
                            checks =
                                listOf(
                                    googleTestCheck(
                                        "North Check",
                                        TrackerCheckStateViewState.Available,
                                    ),
                                    googleTestCheck(
                                        "East Check",
                                        TrackerCheckStateViewState.Inspectable,
                                    ),
                                    googleTestCheck(
                                        "South Check",
                                        TrackerCheckStateViewState.Complete,
                                    ),
                                ),
                        )
                    ),
            ),
        onFilterSelected = {},
    )
}

@Composable
internal fun EntranceTrackingScreenshotContent() {
    EntrancesPanel(
        state =
            TrackerEntrancesViewState(
                links =
                    listOf(
                        TrackerEntranceViewState(
                            id = "grove",
                            label = "Grove doorway",
                            sourceRegion = "Grove of Spirits",
                            destinationLabel = "Crypt doorway",
                            pairing = TrackerEntrancePairing.Known,
                            discovery = TrackerEntranceDiscovery.Discovered,
                            access = TrackerEntranceAccess.Reachable,
                            eligibility = TrackerEntranceEligibility.Active,
                            direction = TrackerEntranceDirection.Coupled,
                        ),
                        TrackerEntranceViewState(
                            id = "crypt",
                            label = "Old Crypt entrance",
                            sourceRegion = "Grove of Spirits",
                            pairing = TrackerEntrancePairing.Hidden,
                            discovery = TrackerEntranceDiscovery.Undiscovered,
                            access = TrackerEntranceAccess.Blocked,
                            eligibility = TrackerEntranceEligibility.Active,
                            direction = TrackerEntranceDirection.OneWay,
                        ),
                        TrackerEntranceViewState(
                            id = "tower",
                            label = "Tower exit",
                            sourceRegion = "Tower",
                            pairing = TrackerEntrancePairing.Unknown,
                            access = TrackerEntranceAccess.Unknown,
                            eligibility = TrackerEntranceEligibility.Unknown,
                        ),
                    ),
                canRevealSeedPairings = true,
            ),
        onRevealChanged = {},
    )
}

@Composable
internal fun GoogleTestItemsScreenshotContent() {
    ItemTrackerPanel(
        groups =
            listOf(
                TrackerItemGroupViewState(
                    "Google Approval Test".asUiText(),
                    listOf(googleTestItemViews),
                )
            ),
        onImagesRequested = {},
    )
}

@Composable
internal fun GoogleTestPackSettingsScreenshotContent() {
    PackSettingsPanel(
        groups = googleTestPackSettings,
        onImagesRequested = {},
        onItemStateChanged = { _, _ -> },
        modifier = Modifier,
    )
}

internal val screenshotTextClientState =
    TrackerTextClientViewState(
        messages =
            listOf(
                TrackerTextMessageViewState("Welcome to **Google Approval Test**!", false),
                TrackerTextMessageViewState("!hint Lantern", true),
                TrackerTextMessageViewState("Your Lantern is at North Check.", false),
            ),
        canSend = true,
    )

@Composable
internal fun TextClientScreenshotContent() {
    TextClientPanel(state = screenshotTextClientState, onSubmit = {})
}

@Composable
internal fun PopularGamesLeaderboardScreenshotContent() {
    LeaderboardSheet(
        state =
            GameLeaderboardState.Available(
                updatedAtMillis = 1_789_075_200_000,
                entries =
                    listOf(
                        GameLeaderboardEntry("tunic", "TUNIC", 92),
                        GameLeaderboardEntry("celeste", "Celeste", 64),
                        GameLeaderboardEntry("hades", "Hades", 37),
                        GameLeaderboardEntry("balatro", "Balatro", 18),
                    ),
            ),
        onRefresh = {},
    )
}

private fun googleTestCheck(label: String, state: TrackerCheckStateViewState) =
    TrackerCheckViewState(
        id = label.lowercase().replace(' ', '-'),
        label = label,
        mapLabel = "Overworld",
        state = state,
    )
