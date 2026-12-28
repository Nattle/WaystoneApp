package dev.nattle.waystone

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.nattle.waystone.feature.support.domain.SupportTipOption
import dev.nattle.waystone.feature.tracker.ui.AboutSheet
import dev.nattle.waystone.feature.tracker.ui.WaystoneTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AboutSupportTipInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun fifthVersionTapRevealsTipsAndSelectionUsesProductId() {
        val selected = mutableListOf<String>()
        compose.setContent { WaystoneTheme { TestAboutSheet(onTip = selected::add) } }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertDoesNotExist()
        repeat(4) { compose.onNodeWithText("Version 1.2.3").performTouchInput { click() } }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertDoesNotExist()
        compose.onNodeWithText("Version 1.2.3").performTouchInput { click() }
        compose.onNodeWithText("Tip $2.00").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("support_tip_2"), selected) }
    }

    @Test
    fun dismissingAndReopeningAboutResetsReveal() {
        val visible = mutableStateOf(true)
        compose.setContent {
            WaystoneTheme {
                if (visible.value) TestAboutSheet(onDismiss = { visible.value = false })
            }
        }
        repeat(5) { compose.onNodeWithText("Version 1.2.3").performTouchInput { click() } }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertExists()
        // Dismiss through the modal's accessible close action.
        compose
            .onAllNodes(
                SemanticsMatcher.keyIsDefined(
                    androidx.compose.ui.semantics.SemanticsActions.Dismiss
                )
            )
            .onFirst()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.Dismiss) {
                assertTrue(it())
            }
        compose.waitUntil(5_000) { !visible.value }
        compose.waitForIdle()
        compose.runOnIdle { visible.value = true }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertDoesNotExist()
        repeat(4) { compose.onNodeWithText("Version 1.2.3").performTouchInput { click() } }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertDoesNotExist()
        compose.onNodeWithText("Version 1.2.3").performTouchInput { click() }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertExists()
    }

    @Test
    fun platformsWithoutTipsStayHiddenAfterRepeatedVersionTaps() {
        compose.setContent { WaystoneTheme { TestAboutSheet(supported = false) } }
        repeat(7) { compose.onNodeWithText("Version 1.2.3").performTouchInput { click() } }
        compose.onNodeWithText("SUPPORT WAYSTONE").assertDoesNotExist()
        compose.onNodeWithText("Tip $2.00").assertDoesNotExist()
    }

    @androidx.compose.runtime.Composable
    private fun TestAboutSheet(
        supported: Boolean = true,
        onDismiss: () -> Unit = {},
        onTip: (String) -> Unit = {},
    ) {
        AboutSheet(
            appVersion = "Version 1.2.3",
            showSupportTipSetting = supported,
            supportTipOptions = listOf(SupportTipOption("support_tip_2", "$2.00")),
            onSupportTipSelected = onTip,
            onDismissed = onDismiss,
            onOpenSourceLicensesRequested = {},
            openExternalUrl = {},
        )
    }
}
