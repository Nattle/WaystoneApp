package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

@Composable
internal fun SubmissionLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
    ) {
        Text(
            text,
            color =
                if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
                    Color(0xFF005EA8)
                } else {
                    Color(0xFF75B7FF)
                },
            textDecoration = TextDecoration.Underline,
        )
    }
}
