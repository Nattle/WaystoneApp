package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp

@Composable
internal fun SetupDirectionIcon(
    pointsRight: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 2.2.dp.toPx()
        val centerY = size.height / 2f
        val tailX = if (pointsRight) size.width * 0.12f else size.width * 0.88f
        val tipX = if (pointsRight) size.width * 0.88f else size.width * 0.12f
        val headX = if (pointsRight) size.width * 0.52f else size.width * 0.48f
        drawLine(
            color = tint,
            start = Offset(tailX, centerY),
            end = Offset(tipX, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(headX, size.height * 0.18f),
            end = Offset(tipX, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = tint,
            start = Offset(tipX, centerY),
            end = Offset(headX, size.height * 0.82f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
    }
}
