package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.UiText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class PlatformPackagePresentationTest {
    @Test
    fun fixedPlatformErrorsUseTranslationResourcesAndRetainDynamicArguments() {
        for (message in platformPackageErrorExamples) {
            assertIs<UiText.Resource>(message.toTrackerErrorUiText(), message)
        }
        assertEquals(
            listOf("A/B\nPack.zip"),
            assertIs<UiText.Resource>(
                    "Could not download A/B\nPack.zip. Try connecting again.".toTrackerErrorUiText()
                )
                .args,
        )
        assertEquals(
            listOf("Example game", "v1.2", "world.apworld"),
            assertIs<UiText.Resource>(
                    "Example game v1.2 does not provide world.apworld".toTrackerErrorUiText()
                )
                .args,
        )
        assertEquals(
            listOf("Example game", "403"),
            assertIs<UiText.Resource>(
                    "GitHub could not load releases for Example game (403)".toTrackerErrorUiText()
                )
                .args,
        )
    }

    @Test
    fun opaquePackErrorsRemainUntouched() {
        assertEquals(
            UiText.Raw("pack-owned: @A/B\ncustom failure"),
            "pack-owned: @A/B\ncustom failure".toTrackerErrorUiText(),
        )
    }

    @Test
    fun versionLabelsPreserveValuesAndOpaqueMetadata() {
        assertEquals(
            listOf("2.1.4", "2010004"),
            assertIs<UiText.Resource>("Version 2.1.4 (build 2010004)".toAppVersionUiText()).args,
        )
        assertEquals(
            listOf("0.0.0-dev"),
            assertIs<UiText.Resource>("Version 0.0.0-dev".toAppVersionUiText()).args,
        )
        assertEquals(
            UiText.Raw("custom build metadata"),
            "custom build metadata".toAppVersionUiText(),
        )
        assertEquals(UiText.Raw(""), "".toAppVersionUiText())
    }
}

internal val platformPackageErrorExamples =
    listOf(
        "This saved slot needs its tracker package selected again.",
        "Could not download Pack.zip. Try connecting again.",
        "Could not reload Pack.zip. Select the pack again.",
        "Package selection canceled",
        "Bundled package world.apworld is missing from this Waystone build",
        "Invalid pinned release tag for Example game",
        "GitHub could not load releases for Example game (403)",
        "No stable GitHub release is available for Example game",
        "Example game v1.2 does not provide world.apworld",
        "GitHub could not download Pack.zip (404)",
        "Pack.zip is too large to import",
        "GitHub returned an invalid ZIP for Pack.zip",
        "Pack.zip did not match Waystone's pinned checksum",
        "Could not locate saved tracker package",
        "Unsupported tracker package compatibility level",
        "No companion map pack is available",
        "The companion map pack is not installed",
        "Missing companion map image: maps/example.png",
        "No tracker package is loaded",
        "Could not locate selected package",
        "Could not determine selected package size",
        "Could not read selected package",
        "Could not copy selected package into app storage",
        "Downloaded package is no longer available",
    )
