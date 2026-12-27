package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.pack_diagnostic_parse_failed
import waystone.shared.generated.resources.pack_diagnostic_poptracker_version
import waystone.shared.generated.resources.pack_diagnostic_section_unresolved
import waystone.shared.generated.resources.pack_error_missing_manifest

class TrackerPackDiagnosticPresentationTest {
    @Test
    fun localizesNewerPopTrackerVersionWarnings() {
        assertEquals(
            Res.string.pack_diagnostic_poptracker_version.asUiText("0.37.0", "0.36.0"),
            "Pack requests PopTracker 0.37.0; Waystone implements the 0.36.0 mobile API subset"
                .toPackDiagnosticUiText(),
        )
    }

    @Test
    fun parseDiagnosticsKeepColonPathsAndMultilineDecoderDetails() {
        assertEquals(
            Res.string.pack_diagnostic_parse_failed.asUiText(
                "layouts/a:b.json",
                "Unexpected token: value\nAt offset 12",
            ),
            "Could not parse layouts/a:b.json: Unexpected token: value\nAt offset 12"
                .toPackDiagnosticUiText(),
        )
    }

    @Test
    fun reducerLocalizesPackDiagnosticsAndManifestErrorsAtPresentationOnly() {
        val imported = fakeImportedPackage()
        val view =
            TrackerReducer()
                .reduce(
                    TrackerDomainState(
                        loadedPackage =
                            imported.copy(
                                loadedPackage =
                                    imported.loadedPackage.copy(
                                        diagnostics =
                                            listOf(
                                                "Could not resolve referenced location section: @Area/Check",
                                                "Pack-owned diagnostic",
                                            )
                                    )
                            ),
                        visibleError = "Missing manifest.json. Entries: items/items.json",
                    )
                )

        assertEquals(
            listOf(
                Res.string.pack_diagnostic_section_unresolved.asUiText("@Area/Check"),
                "Pack-owned diagnostic".asUiText(),
            ),
            view.contentState.diagnostics,
        )
        assertEquals(
            Res.string.pack_error_missing_manifest.asUiText("items/items.json"),
            view.visibleError,
        )
    }

    @Test
    fun unrecognizedMessagesRemainPackOwnedText() {
        assertEquals(
            "Skipped map with missing name: pack detail".asUiText(),
            "Skipped map with missing name: pack detail".toPackDiagnosticUiText(),
        )
    }
}
