package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
internal fun GameGridBackdrop(
    modifier: Modifier = Modifier,
    colors: WaystonePalette = waystoneColors,
    content: @Composable () -> Unit,
) {
    val patternColor = colors.pattern.copy(alpha = 0.46f)
    Box(
        modifier =
            modifier.background(colors.backdrop).drawBehind {
                when (colors.backdropPattern) {
                    BackdropPattern.Grid -> {
                        val step = 32.dp.toPx()
                        var x = 0f
                        while (x <= size.width) {
                            drawLine(
                                patternColor,
                                Offset(x, 0f),
                                Offset(x, size.height),
                                strokeWidth = 1f,
                            )
                            x += step
                        }
                        var y = 0f
                        while (y <= size.height) {
                            drawLine(
                                patternColor,
                                Offset(0f, y),
                                Offset(size.width, y),
                                strokeWidth = 1f,
                            )
                            y += step
                        }
                    }
                    BackdropPattern.Dots -> {
                        val step = 28.dp.toPx()
                        var row = 0
                        var y = step / 2f
                        while (y <= size.height) {
                            var x = if (row % 2 == 0) step / 2f else step
                            while (x <= size.width) {
                                drawCircle(
                                    patternColor,
                                    radius = 1.25.dp.toPx(),
                                    center = Offset(x, y),
                                )
                                x += step
                            }
                            row += 1
                            y += step
                        }
                    }
                    BackdropPattern.Diagonal -> {
                        val step = 34.dp.toPx()
                        var x = -size.height
                        while (x <= size.width) {
                            drawLine(
                                patternColor,
                                start = Offset(x, 0f),
                                end = Offset(x + size.height, size.height),
                                strokeWidth = 1f,
                            )
                            x += step
                        }
                    }
                }
            }
    ) {
        content()
    }
}

@Composable
internal fun GamePanel(
    label: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    content: @Composable () -> Unit,
) {
    val colors = waystoneColors
    val resolvedAccent = accent ?: colors.primary
    val accentContentColor = contentColorFor(resolvedAccent)
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 3.dp,
    ) {
        Column {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .background(resolvedAccent)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    color = accentContentColor,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Box(modifier = Modifier.padding(20.dp)) { content() }
        }
    }
}

@Composable
internal fun GameStatusBadge(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    val colors = waystoneColors
    val resolvedColor = color ?: colors.secondary
    Row(
        modifier =
            modifier
                .border(1.dp, resolvedColor, MaterialTheme.shapes.extraSmall)
                .background(colors.backdrop, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 9.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.background(resolvedColor).padding(3.dp))
        Text(text, color = resolvedColor, style = MaterialTheme.typography.labelSmall)
    }
}
