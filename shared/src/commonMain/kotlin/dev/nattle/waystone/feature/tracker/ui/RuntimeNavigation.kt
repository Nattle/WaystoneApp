package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.tracker.domain.TrackerContentViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_reconnect_confirm
import waystone.shared.generated.resources.menu_checks
import waystone.shared.generated.resources.menu_entrances
import waystone.shared.generated.resources.menu_items
import waystone.shared.generated.resources.menu_map
import waystone.shared.generated.resources.menu_settings
import waystone.shared.generated.resources.menu_text_client
import waystone.shared.generated.resources.runtime_navigation_minimize
import waystone.shared.generated.resources.runtime_navigation_show

@Composable
internal fun RuntimeNavigation(
    selected: RuntimeDestination,
    mapState: TrackerContentViewState,
    hasMaps: Boolean,
    hasItems: Boolean,
    hasChecks: Boolean,
    hasEntrances: Boolean,
    hasTracker: Boolean,
    hasTextClient: Boolean,
    minimized: Boolean,
    isConnected: Boolean,
    isConnecting: Boolean,
    canReconnect: Boolean,
    showReconnect: Boolean,
    onMinimizedChanged: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onMapSelected: (String) -> Unit,
    onDestinationSelected: (RuntimeDestination) -> Unit,
    mapSelectorInitiallyExpanded: Boolean = false,
    showMapSelectorInNavigation: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = waystoneColors
    val minimizeLabel = stringResource(Res.string.runtime_navigation_minimize)
    val showLabel = stringResource(Res.string.runtime_navigation_show)
    Box(
        modifier =
            modifier
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Start + WindowInsetsSides.End
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (minimized) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (shouldShowRuntimeReconnect(isConnected, showReconnect)) {
                    RuntimeReconnectButton(
                        isConnecting = isConnecting,
                        canReconnect = canReconnect,
                        onReconnect = onReconnect,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    modifier = Modifier.alpha(RuntimeNavigationMinimizedPullHandleAlpha),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, colors.outline),
                    shadowElevation = 6.dp,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    NavigationPullHandle(
                        pointsDown = false,
                        label = showLabel,
                        onClick = { onMinimizedChanged(false) },
                        modifier = Modifier.width(64.dp).height(38.dp),
                    )
                }
            }
        } else {
            Surface(
                modifier =
                    Modifier.fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .height(RuntimeNavigationBarHeight),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, colors.outline),
                shadowElevation = 8.dp,
                shape = MaterialTheme.shapes.large,
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val compactLabels =
                        shouldUseCompactRuntimeNavigationLabels(
                            selected,
                            maxWidth,
                            hasEntrances,
                        )
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .align(Alignment.Center)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (
                            hasMaps &&
                                selected == RuntimeDestination.Map &&
                                showMapSelectorInNavigation
                        ) {
                            MapSelector(
                                state = mapState,
                                onMapSelected = onMapSelected,
                                floating = false,
                                initiallyExpanded = mapSelectorInitiallyExpanded,
                                modifier = Modifier.weight(1.8f).padding(2.dp),
                            )
                        } else if (hasMaps) {
                            val selectedMap = selected == RuntimeDestination.Map
                            RuntimeNavigationButton(
                                label = stringResource(Res.string.menu_map),
                                symbol = "⌖",
                                selected = selectedMap,
                                onClick = { onDestinationSelected(RuntimeDestination.Map) },
                                compactLabels = compactLabels,
                                modifier =
                                    Modifier.weight(
                                        runtimeNavigationButtonWeight(selectedMap, compactLabels)
                                    ),
                            )
                        }
                        if (hasTracker && hasItems) {
                            val selectedItems = selected == RuntimeDestination.Items
                            RuntimeNavigationButton(
                                label = stringResource(Res.string.menu_items),
                                symbol = "◇",
                                selected = selectedItems,
                                onClick = { onDestinationSelected(RuntimeDestination.Items) },
                                compactLabels = compactLabels,
                                modifier =
                                    Modifier.weight(
                                        runtimeNavigationButtonWeight(selectedItems, compactLabels)
                                    ),
                            )
                        }
                        if (hasChecks) {
                            val selectedChecks = selected == RuntimeDestination.Checks
                            RuntimeNavigationButton(
                                label = stringResource(Res.string.menu_checks),
                                symbol = "✓",
                                selected = selectedChecks,
                                onClick = { onDestinationSelected(RuntimeDestination.Checks) },
                                compactLabels = compactLabels,
                                modifier =
                                    Modifier.weight(
                                        runtimeNavigationButtonWeight(selectedChecks, compactLabels)
                                    ),
                            )
                        }
                        if (hasEntrances) {
                            val selectedEntrances = selected == RuntimeDestination.Entrances
                            RuntimeNavigationButton(
                                label = stringResource(Res.string.menu_entrances),
                                symbol = "⇄",
                                selected = selectedEntrances,
                                onClick = { onDestinationSelected(RuntimeDestination.Entrances) },
                                compactLabels = compactLabels,
                                modifier =
                                    Modifier.weight(
                                        runtimeNavigationButtonWeight(
                                            selectedEntrances,
                                            compactLabels,
                                        )
                                    ),
                            )
                        }
                        if (hasTextClient) {
                            val selectedTextClient = selected == RuntimeDestination.TextClient
                            RuntimeNavigationButton(
                                label = stringResource(Res.string.menu_text_client),
                                symbol = "≡",
                                selected = selectedTextClient,
                                onClick = { onDestinationSelected(RuntimeDestination.TextClient) },
                                compactLabels = compactLabels,
                                modifier =
                                    Modifier.weight(
                                        runtimeNavigationButtonWeight(
                                            selectedTextClient,
                                            compactLabels,
                                        )
                                    ),
                            )
                        }
                        val selectedSettings = selected == RuntimeDestination.Settings
                        RuntimeNavigationButton(
                            label = stringResource(Res.string.menu_settings),
                            symbol = "⚙",
                            selected = selectedSettings,
                            onClick = { onDestinationSelected(RuntimeDestination.Settings) },
                            compactLabels = compactLabels,
                            modifier =
                                Modifier.weight(
                                    runtimeNavigationButtonWeight(selectedSettings, compactLabels)
                                ),
                        )
                    }
                }
            }
            if (shouldShowRuntimeReconnect(isConnected, showReconnect)) {
                RuntimeReconnectButton(
                    isConnecting = isConnecting,
                    canReconnect = canReconnect,
                    onReconnect = onReconnect,
                    modifier =
                        Modifier.align(Alignment.BottomStart)
                            .offset(y = -RuntimeNavigationBarHeight)
                            .padding(start = 6.dp),
                )
            }
            if (canMinimizeRuntimeNavigation(selected)) {
                Surface(
                    modifier =
                        Modifier.align(Alignment.BottomEnd)
                            .offset(y = -RuntimeNavigationBarHeight)
                            .alpha(RuntimeNavigationExpandedPullHandleAlpha),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, colors.outline),
                    shadowElevation = 6.dp,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    NavigationPullHandle(
                        pointsDown = true,
                        label = minimizeLabel,
                        onClick = { onMinimizedChanged(true) },
                        modifier = Modifier.width(64.dp).height(38.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RuntimeReconnectButton(
    isConnecting: Boolean,
    canReconnect: Boolean,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onReconnect,
        enabled = canReconnect && !isConnecting,
        modifier = modifier.shadow(6.dp, MaterialTheme.shapes.small),
        shape = MaterialTheme.shapes.small,
        colors =
            ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
            ),
    ) {
        if (isConnecting) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        } else {
            Text(stringResource(Res.string.connection_reconnect_confirm))
        }
    }
}

@Composable
private fun NavigationPullHandle(
    pointsDown: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.secondary
    Box(
        modifier =
            modifier.clickable(onClick = onClick).semantics {
                contentDescription = label
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = 30.dp, height = 14.dp)) {
            val centerY = if (pointsDown) size.height * 0.7f else size.height * 0.3f
            val edgeY = if (pointsDown) size.height * 0.3f else size.height * 0.7f
            drawLine(
                color = color,
                start = Offset(size.width * 0.16f, edgeY),
                end = Offset(size.width * 0.5f, centerY),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = color,
                start = Offset(size.width * 0.5f, centerY),
                end = Offset(size.width * 0.84f, edgeY),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun RuntimeNavigationButton(
    label: String,
    symbol: String,
    selected: Boolean,
    onClick: () -> Unit,
    compactLabels: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color =
            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            else Color.Transparent,
        shape = MaterialTheme.shapes.medium,
    ) {
        TextButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(symbol, style = MaterialTheme.typography.titleMedium)
                if (shouldShowRuntimeNavigationLabel(selected, compactLabels)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

internal val RuntimeNavigationExpandedHeight = 96.dp
internal val RuntimeNavigationMinimizedHeight = 48.dp
internal val RuntimeNavigationBarHeight = 56.dp
internal val RuntimeNavigationVerticalPadding = 16.dp
internal const val RuntimeNavigationExpandedPullHandleAlpha = 0.66f
internal const val RuntimeNavigationMinimizedPullHandleAlpha = 0.33f
