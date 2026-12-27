package dev.nattle.waystone

import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.feature.tracker.domain.platformPackageErrorExamples
import dev.nattle.waystone.feature.tracker.domain.toAppVersionUiText
import dev.nattle.waystone.feature.tracker.domain.toTrackerErrorUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.jetbrains.compose.resources.getString

class IosPackagePresentationTest {
    @Test
    fun fixedNativeErrorResourcesRetainExactEnglishWording() = runTest {
        for (message in platformPackageErrorExamples) {
            assertEquals(message, render(message.toTrackerErrorUiText()), message)
        }
    }

    @Test
    fun nativeVersionLabelsRetainExactEnglishWording() = runTest {
        for (version in listOf("Version 2.1.4 (build 2010004)", "Version 0.0.0-dev")) {
            assertEquals(version, render(version.toAppVersionUiText()))
        }
    }

    private suspend fun render(text: UiText): String =
        when (text) {
            is UiText.Raw -> text.value
            is UiText.Resource -> getString(text.res, *text.args.toTypedArray())
        }
}
