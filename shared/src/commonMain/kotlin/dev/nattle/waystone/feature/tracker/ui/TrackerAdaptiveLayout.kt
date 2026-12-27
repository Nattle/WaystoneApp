package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// A 360 dp pane leaves room for forms and runtime controls on an unfolded phone.
internal fun hasTrackerPaneSpace(width: Dp): Boolean = width >= 720.dp

@Composable
internal fun <T : Any> TrackerEndPane(
    destination: T?,
    split: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    AnimatedContent(
        targetState = destination,
        modifier = modifier.fillMaxWidth(if (split) 0.5f else 1f).fillMaxHeight(),
        contentKey = { it != null },
        transitionSpec = {
            if (split) {
                slideInHorizontally { it * direction } togetherWith
                    slideOutHorizontally { it * direction }
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
    ) { current ->
        if (current != null) content(current)
    }
}
