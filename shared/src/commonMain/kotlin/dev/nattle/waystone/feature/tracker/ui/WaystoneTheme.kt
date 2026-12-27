package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.StringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.theme_mode_dark
import waystone.shared.generated.resources.theme_mode_light
import waystone.shared.generated.resources.theme_mode_system
import waystone.shared.generated.resources.theme_style_cozy_desc
import waystone.shared.generated.resources.theme_style_cozy_name
import waystone.shared.generated.resources.theme_style_stylish_desc
import waystone.shared.generated.resources.theme_style_stylish_name
import waystone.shared.generated.resources.theme_style_tech_desc
import waystone.shared.generated.resources.theme_style_tech_name

enum class WaystoneThemeStyle(
    val displayNameRes: StringResource,
    val descriptionRes: StringResource,
) {
    Sleek(
        displayNameRes = Res.string.theme_style_tech_name,
        descriptionRes = Res.string.theme_style_tech_desc,
    ),
    Cozy(
        displayNameRes = Res.string.theme_style_cozy_name,
        descriptionRes = Res.string.theme_style_cozy_desc,
    ),
    Stylish(
        displayNameRes = Res.string.theme_style_stylish_name,
        descriptionRes = Res.string.theme_style_stylish_desc,
    ),
}

enum class WaystoneThemeMode(val displayNameRes: StringResource) {
    System(Res.string.theme_mode_system),
    Light(Res.string.theme_mode_light),
    Dark(Res.string.theme_mode_dark),
}

internal fun WaystoneThemeMode.resolveIsDark(systemIsDark: Boolean): Boolean =
    when (this) {
        WaystoneThemeMode.System -> systemIsDark
        WaystoneThemeMode.Light -> false
        WaystoneThemeMode.Dark -> true
    }

internal data class WaystonePalette(
    val ink: Color,
    val backdrop: Color,
    val panel: Color,
    val raisedPanel: Color,
    val paper: Color,
    val mutedPaper: Color,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val pattern: Color,
    val outline: Color,
    val backdropPattern: BackdropPattern,
)

internal data class WaystoneThemeLanguage(
    val subtitle: String,
    val packagePanel: String,
    val connectionPanel: String,
    val mapPanel: String,
    val connectedBadge: String,
    val disconnectedBadge: String,
    val settingsTitle: String,
    val textClientTitle: String,
    val mapPrefix: String,
    val mapDetailPrefix: String,
    val selectedMarkerLabel: String,
    val waitingForMap: String,
)

internal enum class BackdropPattern {
    Grid,
    Dots,
    Diagonal,
}

private val LocalWaystonePalette = staticCompositionLocalOf { TechDarkPalette }
private val LocalWaystoneMapPalette = staticCompositionLocalOf { TechDarkPalette }
private val LocalWaystoneLanguage =
    staticCompositionLocalOf<WaystoneThemeLanguage> { error("No WaystoneThemeLanguage provided") }

internal val waystoneColors: WaystonePalette
    @Composable get() = LocalWaystonePalette.current

internal val waystoneMapColors: WaystonePalette
    @Composable get() = LocalWaystoneMapPalette.current

internal val waystoneLanguage: WaystoneThemeLanguage
    @Composable get() = LocalWaystoneLanguage.current

@Composable
fun WaystoneTheme(
    style: WaystoneThemeStyle = WaystoneThemeStyle.Sleek,
    mode: WaystoneThemeMode = WaystoneThemeMode.System,
    onDarkThemeChanged: (Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val isDark = mode.resolveIsDark(isSystemInDarkTheme())
    val language = style.resolveLanguage()
    val spec = style.themeSpec(isDark)
    LaunchedEffect(isDark, onDarkThemeChanged) { onDarkThemeChanged(isDark) }
    CompositionLocalProvider(
        LocalWaystonePalette provides spec.palette,
        LocalWaystoneMapPalette provides style.darkPalette(),
        LocalWaystoneLanguage provides language,
    ) {
        MaterialTheme(
            colorScheme = spec.palette.colorScheme(isDark),
            typography = spec.typography,
            shapes = spec.shapes,
            content = content,
        )
    }
}
