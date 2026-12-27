package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerMapOptionViewState
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.marker_check_count

@Composable
internal fun MapSelector(
    state: TrackerContentViewState,
    onMapSelected: (String) -> Unit,
    floating: Boolean = true,
    initiallyExpanded: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = waystoneColors
    val language = waystoneLanguage
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val expandedGroups = remember(state.mapOptions) { mutableStateMapOf<String, Boolean>() }
    val selectedMapLabel =
        state.selectedMapName?.let { selected ->
            state.mapOptions
                .findMapOptionPath(selected)
                ?.map { it.label }
                ?.fold(emptyList<String>()) { labels, label ->
                    if (labels.lastOrNull() == label) labels else labels + label
                }
                ?.joinToString(" / ") ?: selected
        } ?: state.title.asString()
    Surface(
        modifier =
            modifier.then(
                if (floating) {
                    Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Top + WindowInsetsSides.Start
                            )
                        )
                        .padding(8.dp)
                } else {
                    Modifier
                }
            ),
        color =
            if (floating) MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(if (floating) 2.dp else 1.dp, colors.primary),
        shadowElevation = if (floating) 8.dp else 0.dp,
        shape = MaterialTheme.shapes.medium,
    ) {
        Box {
            TextButton(
                onClick = {
                    mapSelectorLogger.debug(
                        "Opening map menu with ${state.mapOptions.size} top-level options"
                    )
                    expanded = true
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    Text(
                        if (floating) {
                            "${language.mapPrefix} // ${selectedMapLabel.uppercase()}  ▾"
                        } else {
                            "${selectedMapLabel.uppercase()}  ▾"
                        },
                        style =
                            if (floating) MaterialTheme.typography.labelLarge
                            else MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val checkCountLabel =
                        Res.string.marker_check_count
                            .asUiText(state.markers.count { !it.isMapOnly })
                            .asString()
                    if (floating) {
                        Text(
                            "${language.mapDetailPrefix} // ${
                                state.body.asString().substringAfter(
                                    "·",
                                    missingDelimiterValue = checkCountLabel,
                                ).trim().uppercase()
                            }",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
            TrackerDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                MapOptionTreeItems(
                    options = state.mapOptions,
                    expandedGroups = expandedGroups,
                    onMapSelected = { mapName ->
                        expanded = false
                        onMapSelected(mapName)
                    },
                )
            }
        }
    }
}

@Composable
private fun MapOptionTreeItems(
    options: List<TrackerMapOptionViewState>,
    expandedGroups: MutableMap<String, Boolean>,
    onMapSelected: (String) -> Unit,
    depth: Int = 0,
) {
    options.forEach { option ->
        val indentation = "  ".repeat(depth)
        if (option.children.isEmpty()) {
            val mapName = option.name ?: return@forEach
            DropdownMenuItem(
                text = {
                    Text(
                        "$indentation${if (option.isSelected) "●  " else ""}${option.label}",
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = { onMapSelected(mapName) },
            )
        } else {
            val isExpanded = expandedGroups[option.id] ?: option.isSelected
            DropdownMenuItem(
                text = {
                    Text(
                        "$indentation${if (isExpanded) "▾" else "▸"}  ${option.label}  ${option.leafCount()}",
                        style =
                            if (depth == 0) MaterialTheme.typography.titleSmall
                            else MaterialTheme.typography.labelLarge,
                        color =
                            if (depth == 0) waystoneColors.primary
                            else MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = { expandedGroups[option.id] = !isExpanded },
            )
            if (isExpanded) {
                MapOptionTreeItems(
                    options = option.children,
                    expandedGroups = expandedGroups,
                    onMapSelected = onMapSelected,
                    depth = depth + 1,
                )
            }
        }
    }
}

private fun List<TrackerMapOptionViewState>.findMapOptionPath(
    mapName: String
): List<TrackerMapOptionViewState>? {
    for (option in this) {
        if (option.name == mapName) return listOf(option)
        option.children.findMapOptionPath(mapName)?.let {
            return listOf(option) + it
        }
    }
    return null
}

private fun TrackerMapOptionViewState.leafCount(): Int =
    if (children.isEmpty()) 1 else children.sumOf { it.leafCount() }

private val mapSelectorLogger = createPlatformLogger()
