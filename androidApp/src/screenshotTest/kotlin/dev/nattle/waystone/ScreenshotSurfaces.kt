package dev.nattle.waystone

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect

@Composable
internal fun ScreenshotSurface(content: @Composable () -> Unit) {
    PreviewContextConfigurationEffect()
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Dark) {
        Surface { content() }
    }
}

@Composable
internal fun StorePreviewSurface(
    mode: WaystoneThemeMode = WaystoneThemeMode.Dark,
    content: @Composable () -> Unit,
) {
    PreviewContextConfigurationEffect()
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = mode) {
        Surface(modifier = Modifier.fillMaxSize()) { content() }
    }
}
