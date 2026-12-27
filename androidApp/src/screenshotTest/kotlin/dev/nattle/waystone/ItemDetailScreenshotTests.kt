package dev.nattle.waystone

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.tracker.domain.TrackerItemViewState
import dev.nattle.waystone.feature.tracker.domain.TrackerPackSettingControl
import dev.nattle.waystone.feature.tracker.ui.TrackerItemDetailDialog
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeMode
import dev.nattle.waystone.feature.tracker.ui.WaystoneThemeStyle
import org.jetbrains.compose.resources.PreviewContextConfigurationEffect

@PreviewTest
@Preview(name = "Narrow item popup", widthDp = 320, heightDp = 640)
@Composable
fun narrowItemDetailPopup() = ItemDetailPopupFixture()

@PreviewTest
@Preview(name = "Large text item popup", widthDp = 320, heightDp = 640, fontScale = 1.6f)
@Composable
fun largeTextItemDetailPopup() = ItemDetailPopupFixture()

@PreviewTest
@Preview(name = "Landscape item popup", widthDp = 700, heightDp = 360)
@Composable
fun landscapeItemDetailPopup() = ItemDetailPopupFixture()

@PreviewTest
@Preview(name = "Short large text item popup", widthDp = 320, heightDp = 360, fontScale = 1.6f)
@Composable
fun shortLargeTextItemDetailPopup() = ItemDetailPopupFixture()

@Composable
private fun ItemDetailPopupFixture() {
    PreviewContextConfigurationEffect()
    WaystoneTheme(style = WaystoneThemeStyle.Sleek, mode = WaystoneThemeMode.Light) {
        Surface {
            TrackerItemDetailDialog(
                item =
                    TrackerItemViewState(
                        id = "rat-class-5",
                        label = "Rat - Class 5",
                        status = "Rat - Class 5 · stage 2 / 8".asUiText(),
                        imagePath = null,
                        imageBytes = null,
                        isActive = true,
                        applyDisabledImageFilter = false,
                        packSettingControl = TrackerPackSettingControl.Stage,
                    ),
                onDismissed = {},
                onImagesRequested = {},
                onItemStateChanged = { _, _ -> },
            )
        }
    }
}
