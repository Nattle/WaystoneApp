package dev.nattle.waystone.feature.tracker.ui

import org.jetbrains.compose.resources.StringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connected_display_mode_allow_dimming_description
import waystone.shared.generated.resources.connected_display_mode_allow_dimming_name
import waystone.shared.generated.resources.connected_display_mode_allow_sleep_description
import waystone.shared.generated.resources.connected_display_mode_allow_sleep_name
import waystone.shared.generated.resources.connected_display_mode_stay_bright_description
import waystone.shared.generated.resources.connected_display_mode_stay_bright_name

enum class ConnectedDisplayMode(
    val displayNameRes: StringResource,
    val descriptionRes: StringResource,
) {
    StayBright(
        displayNameRes = Res.string.connected_display_mode_stay_bright_name,
        descriptionRes = Res.string.connected_display_mode_stay_bright_description,
    ),
    AllowDimming(
        displayNameRes = Res.string.connected_display_mode_allow_dimming_name,
        descriptionRes = Res.string.connected_display_mode_allow_dimming_description,
    ),
    AllowSleep(
        displayNameRes = Res.string.connected_display_mode_allow_sleep_name,
        descriptionRes = Res.string.connected_display_mode_allow_sleep_description,
    ),
}
