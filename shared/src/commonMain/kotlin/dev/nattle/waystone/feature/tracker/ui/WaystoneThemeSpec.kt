package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.theme_cozy_connected_badge
import waystone.shared.generated.resources.theme_cozy_connection_panel
import waystone.shared.generated.resources.theme_cozy_disconnected_badge
import waystone.shared.generated.resources.theme_cozy_map_detail_prefix
import waystone.shared.generated.resources.theme_cozy_map_panel
import waystone.shared.generated.resources.theme_cozy_map_prefix
import waystone.shared.generated.resources.theme_cozy_package_panel
import waystone.shared.generated.resources.theme_cozy_selected_marker_label
import waystone.shared.generated.resources.theme_cozy_settings_title
import waystone.shared.generated.resources.theme_cozy_subtitle
import waystone.shared.generated.resources.theme_cozy_text_client_title
import waystone.shared.generated.resources.theme_cozy_waiting_for_map
import waystone.shared.generated.resources.theme_stylish_connected_badge
import waystone.shared.generated.resources.theme_stylish_connection_panel
import waystone.shared.generated.resources.theme_stylish_disconnected_badge
import waystone.shared.generated.resources.theme_stylish_map_detail_prefix
import waystone.shared.generated.resources.theme_stylish_map_panel
import waystone.shared.generated.resources.theme_stylish_map_prefix
import waystone.shared.generated.resources.theme_stylish_package_panel
import waystone.shared.generated.resources.theme_stylish_selected_marker_label
import waystone.shared.generated.resources.theme_stylish_settings_title
import waystone.shared.generated.resources.theme_stylish_subtitle
import waystone.shared.generated.resources.theme_stylish_text_client_title
import waystone.shared.generated.resources.theme_stylish_waiting_for_map
import waystone.shared.generated.resources.theme_tech_connected_badge
import waystone.shared.generated.resources.theme_tech_connection_panel
import waystone.shared.generated.resources.theme_tech_disconnected_badge
import waystone.shared.generated.resources.theme_tech_map_detail_prefix
import waystone.shared.generated.resources.theme_tech_map_panel
import waystone.shared.generated.resources.theme_tech_map_prefix
import waystone.shared.generated.resources.theme_tech_package_panel
import waystone.shared.generated.resources.theme_tech_selected_marker_label
import waystone.shared.generated.resources.theme_tech_settings_title
import waystone.shared.generated.resources.theme_tech_subtitle
import waystone.shared.generated.resources.theme_tech_text_client_title
import waystone.shared.generated.resources.theme_tech_waiting_for_map

internal data class WaystoneThemeSpec(
    val palette: WaystonePalette,
    val typography: Typography,
    val shapes: Shapes,
)

internal val TechDarkPalette =
    WaystonePalette(
        ink = Color(0xFF0B1320),
        backdrop = Color(0xFF101C2E),
        panel = Color(0xFF17263B),
        raisedPanel = Color(0xFF20344D),
        paper = Color(0xFFF6E9CA),
        mutedPaper = Color(0xFFB8B9AD),
        primary = Color(0xFFFFB45E),
        secondary = Color(0xFF61DCC6),
        tertiary = Color(0xFFFF7B72),
        pattern = Color(0xFF29405A),
        outline = Color(0xFF60738B),
        backdropPattern = BackdropPattern.Grid,
    )

internal val TechLightPalette =
    WaystonePalette(
        ink = Color(0xFF132238),
        backdrop = Color(0xFFEAF2F8),
        panel = Color(0xFFFFFFFF),
        raisedPanel = Color(0xFFD9E7F2),
        paper = Color(0xFF172536),
        mutedPaper = Color(0xFF526374),
        primary = Color(0xFF984C00),
        secondary = Color(0xFF006B60),
        tertiary = Color(0xFFA33A35),
        pattern = Color(0xFFB8CBDC),
        outline = Color(0xFF71869A),
        backdropPattern = BackdropPattern.Grid,
    )

internal val CozyFantasyDarkPalette =
    WaystonePalette(
        ink = Color(0xFF172019),
        backdrop = Color(0xFF202A21),
        panel = Color(0xFF303A2D),
        raisedPanel = Color(0xFF3D4938),
        paper = Color(0xFFF5E7C8),
        mutedPaper = Color(0xFFC8BDA6),
        primary = Color(0xFFE5B968),
        secondary = Color(0xFFA7C98E),
        tertiary = Color(0xFFD58A78),
        pattern = Color(0xFF68765A),
        outline = Color(0xFF81886F),
        backdropPattern = BackdropPattern.Dots,
    )

internal val CozyFantasyLightPalette =
    WaystonePalette(
        ink = Color(0xFF20291F),
        backdrop = Color(0xFFF3EBD8),
        panel = Color(0xFFFFFBF2),
        raisedPanel = Color(0xFFE8DDC4),
        paper = Color(0xFF2E332B),
        mutedPaper = Color(0xFF67675D),
        primary = Color(0xFF755A16),
        secondary = Color(0xFF3F6635),
        tertiary = Color(0xFF98483B),
        pattern = Color(0xFFC8BCA1),
        outline = Color(0xFF897E69),
        backdropPattern = BackdropPattern.Dots,
    )

internal val StylishAnimeDarkPalette =
    WaystonePalette(
        ink = Color(0xFF15131E),
        backdrop = Color(0xFF1C1928),
        panel = Color(0xFF272334),
        raisedPanel = Color(0xFF353047),
        paper = Color(0xFFFFF8F0),
        mutedPaper = Color(0xFFC9C2D1),
        primary = Color(0xFFFF7198),
        secondary = Color(0xFF66D9EE),
        tertiary = Color(0xFFFFCF5C),
        pattern = Color(0xFF47405F),
        outline = Color(0xFF77708B),
        backdropPattern = BackdropPattern.Diagonal,
    )

internal val StylishAnimeLightPalette =
    WaystonePalette(
        ink = Color(0xFF211C2D),
        backdrop = Color(0xFFF4EFFA),
        panel = Color(0xFFFFFBFF),
        raisedPanel = Color(0xFFE7DDF0),
        paper = Color(0xFF292333),
        mutedPaper = Color(0xFF686071),
        primary = Color(0xFFAA2C59),
        secondary = Color(0xFF00677A),
        tertiary = Color(0xFF735B00),
        pattern = Color(0xFFC9BBD8),
        outline = Color(0xFF81758E),
        backdropPattern = BackdropPattern.Diagonal,
    )

internal val TechShapes =
    Shapes(
        extraSmall = CutCornerShape(topEnd = 5.dp, bottomStart = 5.dp),
        small = CutCornerShape(topEnd = 7.dp, bottomStart = 7.dp),
        medium = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
        large = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
        extraLarge = CutCornerShape(topEnd = 18.dp, bottomStart = 18.dp),
    )

@Composable
internal fun WaystoneThemeStyle.resolveLanguage(): WaystoneThemeLanguage =
    when (this) {
        WaystoneThemeStyle.Sleek ->
            WaystoneThemeLanguage(
                subtitle = stringResource(Res.string.theme_tech_subtitle),
                packagePanel = stringResource(Res.string.theme_tech_package_panel),
                connectionPanel = stringResource(Res.string.theme_tech_connection_panel),
                mapPanel = stringResource(Res.string.theme_tech_map_panel),
                connectedBadge = stringResource(Res.string.theme_tech_connected_badge),
                disconnectedBadge = stringResource(Res.string.theme_tech_disconnected_badge),
                settingsTitle = stringResource(Res.string.theme_tech_settings_title),
                textClientTitle = stringResource(Res.string.theme_tech_text_client_title),
                mapPrefix = stringResource(Res.string.theme_tech_map_prefix),
                mapDetailPrefix = stringResource(Res.string.theme_tech_map_detail_prefix),
                selectedMarkerLabel = stringResource(Res.string.theme_tech_selected_marker_label),
                waitingForMap = stringResource(Res.string.theme_tech_waiting_for_map),
            )
        WaystoneThemeStyle.Cozy ->
            WaystoneThemeLanguage(
                subtitle = stringResource(Res.string.theme_cozy_subtitle),
                packagePanel = stringResource(Res.string.theme_cozy_package_panel),
                connectionPanel = stringResource(Res.string.theme_cozy_connection_panel),
                mapPanel = stringResource(Res.string.theme_cozy_map_panel),
                connectedBadge = stringResource(Res.string.theme_cozy_connected_badge),
                disconnectedBadge = stringResource(Res.string.theme_cozy_disconnected_badge),
                settingsTitle = stringResource(Res.string.theme_cozy_settings_title),
                textClientTitle = stringResource(Res.string.theme_cozy_text_client_title),
                mapPrefix = stringResource(Res.string.theme_cozy_map_prefix),
                mapDetailPrefix = stringResource(Res.string.theme_cozy_map_detail_prefix),
                selectedMarkerLabel = stringResource(Res.string.theme_cozy_selected_marker_label),
                waitingForMap = stringResource(Res.string.theme_cozy_waiting_for_map),
            )
        WaystoneThemeStyle.Stylish ->
            WaystoneThemeLanguage(
                subtitle = stringResource(Res.string.theme_stylish_subtitle),
                packagePanel = stringResource(Res.string.theme_stylish_package_panel),
                connectionPanel = stringResource(Res.string.theme_stylish_connection_panel),
                mapPanel = stringResource(Res.string.theme_stylish_map_panel),
                connectedBadge = stringResource(Res.string.theme_stylish_connected_badge),
                disconnectedBadge = stringResource(Res.string.theme_stylish_disconnected_badge),
                settingsTitle = stringResource(Res.string.theme_stylish_settings_title),
                textClientTitle = stringResource(Res.string.theme_stylish_text_client_title),
                mapPrefix = stringResource(Res.string.theme_stylish_map_prefix),
                mapDetailPrefix = stringResource(Res.string.theme_stylish_map_detail_prefix),
                selectedMarkerLabel =
                    stringResource(Res.string.theme_stylish_selected_marker_label),
                waitingForMap = stringResource(Res.string.theme_stylish_waiting_for_map),
            )
    }

internal val CozyFantasyShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(30.dp),
    )

internal val StylishAnimeShapes =
    Shapes(
        extraSmall =
            RoundedCornerShape(
                topStart = 7.dp,
                topEnd = 2.dp,
                bottomEnd = 7.dp,
                bottomStart = 2.dp,
            ),
        small =
            RoundedCornerShape(
                topStart = 10.dp,
                topEnd = 3.dp,
                bottomEnd = 10.dp,
                bottomStart = 3.dp,
            ),
        medium =
            RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 4.dp,
                bottomEnd = 16.dp,
                bottomStart = 4.dp,
            ),
        large =
            RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 5.dp,
                bottomEnd = 20.dp,
                bottomStart = 5.dp,
            ),
        extraLarge =
            RoundedCornerShape(
                topStart = 26.dp,
                topEnd = 6.dp,
                bottomEnd = 26.dp,
                bottomStart = 6.dp,
            ),
    )

internal fun WaystoneThemeStyle.themeSpec(isDark: Boolean): WaystoneThemeSpec =
    when (this) {
        WaystoneThemeStyle.Sleek ->
            WaystoneThemeSpec(
                palette = if (isDark) TechDarkPalette else TechLightPalette,
                typography =
                    trackerTypography(
                        headingFamily = FontFamily.Monospace,
                        headingWeight = FontWeight.Black,
                        labelFamily = FontFamily.Monospace,
                        headlineLetterSpacing = (-0.5).sp,
                    ),
                shapes = TechShapes,
            )
        WaystoneThemeStyle.Cozy ->
            WaystoneThemeSpec(
                palette = if (isDark) CozyFantasyDarkPalette else CozyFantasyLightPalette,
                typography =
                    trackerTypography(
                        headingFamily = FontFamily.Serif,
                        headingWeight = FontWeight.Bold,
                        labelFamily = FontFamily.Serif,
                        headlineLetterSpacing = 0.sp,
                    ),
                shapes = CozyFantasyShapes,
            )
        WaystoneThemeStyle.Stylish ->
            WaystoneThemeSpec(
                palette = if (isDark) StylishAnimeDarkPalette else StylishAnimeLightPalette,
                typography =
                    trackerTypography(
                        headingFamily = FontFamily.SansSerif,
                        headingWeight = FontWeight.Black,
                        labelFamily = FontFamily.SansSerif,
                        headlineLetterSpacing = (-0.4).sp,
                    ),
                shapes = StylishAnimeShapes,
            )
    }

internal fun WaystoneThemeStyle.darkPalette(): WaystonePalette =
    when (this) {
        WaystoneThemeStyle.Sleek -> TechDarkPalette
        WaystoneThemeStyle.Cozy -> CozyFantasyDarkPalette
        WaystoneThemeStyle.Stylish -> StylishAnimeDarkPalette
    }

internal fun WaystonePalette.colorScheme(isDark: Boolean) =
    if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = ink,
            primaryContainer = raisedPanel,
            onPrimaryContainer = paper,
            secondary = secondary,
            onSecondary = ink,
            secondaryContainer = raisedPanel,
            onSecondaryContainer = paper,
            tertiary = tertiary,
            onTertiary = ink,
            background = backdrop,
            onBackground = paper,
            surface = panel,
            onSurface = paper,
            surfaceVariant = raisedPanel,
            onSurfaceVariant = mutedPaper,
            outline = outline,
            outlineVariant = pattern,
            error = Color(0xFFFF7B72),
            onError = ink,
            errorContainer = Color(0xFF5D292A),
            onErrorContainer = Color(0xFFFFDAD7),
            scrim = Color.Black,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = raisedPanel,
            onPrimaryContainer = paper,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = raisedPanel,
            onSecondaryContainer = paper,
            tertiary = tertiary,
            onTertiary = Color.White,
            background = backdrop,
            onBackground = paper,
            surface = panel,
            onSurface = paper,
            surfaceVariant = raisedPanel,
            onSurfaceVariant = mutedPaper,
            outline = outline,
            outlineVariant = pattern,
            error = Color(0xFFBA1A1A),
            onError = Color.White,
            errorContainer = Color(0xFFFFDAD6),
            onErrorContainer = Color(0xFF410002),
            scrim = Color.Black,
        )
    }
