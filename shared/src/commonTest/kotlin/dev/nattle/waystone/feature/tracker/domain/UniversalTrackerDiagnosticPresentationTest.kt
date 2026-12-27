package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.ut_error_game_mismatch
import waystone.shared.generated.resources.ut_error_incompatible
import waystone.shared.generated.resources.ut_error_invalid_yaml
import waystone.shared.generated.resources.ut_error_missing_dependency
import waystone.shared.generated.resources.ut_error_missing_yaml
import waystone.shared.generated.resources.ut_error_reconstruction_failed
import waystone.shared.generated.resources.ut_error_runtime_failed
import waystone.shared.generated.resources.ut_error_server_version
import waystone.shared.generated.resources.ut_error_version_mismatch
import waystone.shared.generated.resources.ut_error_world_load_failed

class UniversalTrackerDiagnosticPresentationTest {
    @Test
    fun runtimeSummariesUseResourcesAtTheTrackerPresentationBoundary() {
        val messages =
            listOf(
                "This tracker needs the original player YAML to reconstruct the game." to
                    Res.string.ut_error_missing_yaml,
                "The selected player YAML could not be used for this game." to
                    Res.string.ut_error_invalid_yaml,
                "This APWorld needs Python dependencies that are not included in this app." to
                    Res.string.ut_error_missing_dependency,
                "This APWorld does not match the connected game." to
                    Res.string.ut_error_game_mismatch,
                "This APWorld could not be loaded." to Res.string.ut_error_world_load_failed,
                "The tracker could not reconstruct this game from the server data." to
                    Res.string.ut_error_reconstruction_failed,
                "The tracker encountered a runtime error." to Res.string.ut_error_runtime_failed,
                "This APWorld is not compatible with Universal Tracker." to
                    Res.string.ut_error_incompatible,
            )
        messages.forEach { (message, resource) ->
            val view = TrackerReducer().reduce(TrackerDomainState(visibleError = message))
            assertEquals(resource.asUiText(), view.visibleError)
        }
    }

    @Test
    fun versionDiagnosticsKeepVersionsAndUnknownWorldMessages() {
        assertEquals(
            Res.string.ut_error_version_mismatch.asUiText("v0.3.0", "v0.2.1"),
            "The connected server requires APWorld v0.3.0, but the installed APWorld is v0.2.1. Import the matching APWorld version."
                .toTrackerErrorUiText(),
        )
        assertEquals(
            Res.string.ut_error_server_version.asUiText("1.2.3"),
            "This APWorld could not be loaded. The connected server reports APWorld version 1.2.3; import a matching APWorld version."
                .toTrackerErrorUiText(),
        )
        assertEquals(
            "APWorld-owned failure detail".asUiText(),
            "APWorld-owned failure detail".toTrackerErrorUiText(),
        )
    }
}
