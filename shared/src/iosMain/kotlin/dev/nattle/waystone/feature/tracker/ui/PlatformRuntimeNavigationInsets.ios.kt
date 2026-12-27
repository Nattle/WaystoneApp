package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The iOS safe-area bridge positions the bottom navigation slightly higher than Android. */
@Composable internal actual fun platformRuntimeNavigationContentInset(): Dp = 12.dp
