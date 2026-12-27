package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerInteractionAction
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerPackSettingControl
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.button_activate
import waystone.shared.generated.resources.button_deactivate
import waystone.shared.generated.resources.button_minus
import waystone.shared.generated.resources.button_next
import waystone.shared.generated.resources.button_off
import waystone.shared.generated.resources.button_on
import waystone.shared.generated.resources.button_plus
import waystone.shared.generated.resources.button_previous
import waystone.shared.generated.resources.pack_setting_side_left
import waystone.shared.generated.resources.pack_setting_side_right

@Composable
internal fun TrackerItemStateControls(
    item: TrackerItemViewState,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
) {
    when (item.packSettingControl) {
        TrackerPackSettingControl.Toggle ->
            PackSettingToggleButtons(
                isOn = item.isActive,
                itemId = item.id,
                onItemStateChanged = onItemStateChanged,
            )

        TrackerPackSettingControl.ProgressiveToggle,
        TrackerPackSettingControl.ToggleBadged ->
            Column {
                val toggleAction =
                    if (item.packSettingControl == TrackerPackSettingControl.ProgressiveToggle)
                        TrackerInteractionAction.Primary
                    else TrackerInteractionAction.Secondary
                TextButton(onClick = { onItemStateChanged(item.id, toggleAction) }) {
                    Text(
                        stringResource(
                            if (item.isActive) Res.string.button_deactivate
                            else Res.string.button_activate
                        )
                    )
                }
                TextButton(
                    enabled = item.packSettingCanIncrease,
                    onClick = {
                        onItemStateChanged(
                            item.id,
                            if (toggleAction == TrackerInteractionAction.Primary)
                                TrackerInteractionAction.Secondary
                            else TrackerInteractionAction.Primary,
                        )
                    },
                ) {
                    Text(stringResource(Res.string.button_next))
                }
            }
        null -> Unit
        TrackerPackSettingControl.Composite ->
            PackSettingCompositeButtons(
                leftEnabled = item.packSettingLeftEnabled,
                rightEnabled = item.packSettingRightEnabled,
                itemId = item.id,
                onItemStateChanged = onItemStateChanged,
            )

        TrackerPackSettingControl.Quantity ->
            PackSettingActionButtons(
                previous = stringResource(Res.string.button_minus),
                next = stringResource(Res.string.button_plus),
                itemId = item.id,
                canGoPrevious = item.packSettingCanDecrease,
                canGoNext = item.packSettingCanIncrease,
                onItemStateChanged = onItemStateChanged,
            )

        TrackerPackSettingControl.Stage,
        TrackerPackSettingControl.Advance ->
            PackSettingActionButtons(
                previous = stringResource(Res.string.button_previous),
                next = stringResource(Res.string.button_next),
                itemId = item.id,
                canGoPrevious = item.packSettingCanDecrease,
                canGoNext = item.packSettingCanIncrease,
                onItemStateChanged = onItemStateChanged,
            )
    }
}

@Composable
private fun PackSettingActionButtons(
    previous: String,
    next: String,
    itemId: String,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TextButton(
                onClick = { onItemStateChanged(itemId, TrackerInteractionAction.Secondary) },
                enabled = canGoPrevious,
            ) {
                Text(previous)
            }
            TextButton(
                onClick = { onItemStateChanged(itemId, TrackerInteractionAction.Primary) },
                enabled = canGoNext,
            ) {
                Text(next)
            }
        }
    }
}

@Composable
private fun PackSettingToggleButtons(
    isOn: Boolean,
    itemId: String,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
) {
    val indicatorOffset by animateDpAsState(if (isOn) PackSettingToggleButtonWidth else 0.dp)
    val selectedColor = MaterialTheme.colorScheme.primaryContainer
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp)) {
        Box(modifier = Modifier.height(PackSettingToggleButtonHeight)) {
            Box(
                modifier =
                    Modifier.offset(x = indicatorOffset)
                        .width(PackSettingToggleButtonWidth)
                        .height(PackSettingToggleButtonHeight)
                        .padding(2.dp)
                        .background(selectedColor, RoundedCornerShape(6.dp))
            )
            Row {
                TextButton(
                    onClick = {
                        onItemStateChanged(itemId, TrackerInteractionAction.Secondary)
                    },
                    enabled = isOn,
                    modifier = Modifier.width(PackSettingToggleButtonWidth),
                ) {
                    Text(
                        stringResource(Res.string.button_off),
                        color =
                            if (!isOn) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { onItemStateChanged(itemId, TrackerInteractionAction.Primary) },
                    enabled = !isOn,
                    modifier = Modifier.width(PackSettingToggleButtonWidth),
                ) {
                    Text(
                        stringResource(Res.string.button_on),
                        color =
                            if (isOn) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * PopTracker composite toggles encode two independent flags: primary clicks toggle the left item,
 * and secondary clicks toggle the right item. They are not a single on/off control.
 */
@Composable
private fun PackSettingCompositeButtons(
    leftEnabled: Boolean,
    rightEnabled: Boolean,
    itemId: String,
    onItemStateChanged: (String, TrackerInteractionAction) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            TextButton(onClick = { onItemStateChanged(itemId, TrackerInteractionAction.Primary) }) {
                Text(
                    stringResource(
                        Res.string.pack_setting_side_left,
                        stringResource(
                            if (leftEnabled) Res.string.button_on else Res.string.button_off
                        ),
                    )
                )
            }
            TextButton(
                onClick = { onItemStateChanged(itemId, TrackerInteractionAction.Secondary) }
            ) {
                Text(
                    stringResource(
                        Res.string.pack_setting_side_right,
                        stringResource(
                            if (rightEnabled) Res.string.button_on else Res.string.button_off
                        ),
                    )
                )
            }
        }
    }
}

private val PackSettingToggleButtonWidth = 56.dp
private val PackSettingToggleButtonHeight = 40.dp
