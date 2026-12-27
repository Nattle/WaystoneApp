package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.waystone.core.ui.asUiText
import kotlin.test.Test
import kotlin.test.assertEquals
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.tracker_error_approval_package_failed
import waystone.shared.generated.resources.tracker_error_command_disconnected
import waystone.shared.generated.resources.tracker_error_command_failed
import waystone.shared.generated.resources.tracker_error_connection_failed
import waystone.shared.generated.resources.tracker_error_connection_refused
import waystone.shared.generated.resources.tracker_error_connection_timeout
import waystone.shared.generated.resources.tracker_error_game_incompatible
import waystone.shared.generated.resources.tracker_error_map_image
import waystone.shared.generated.resources.tracker_error_package_required
import waystone.shared.generated.resources.tracker_error_password_rejected
import waystone.shared.generated.resources.tracker_error_port_rejected
import waystone.shared.generated.resources.tracker_error_server_unreachable
import waystone.shared.generated.resources.tracker_error_slot_rejected
import waystone.shared.generated.resources.tracker_error_slot_required
import waystone.shared.generated.resources.tracker_error_ut_unavailable
import waystone.shared.generated.resources.tracker_error_version_incompatible

class TrackerErrorPresentationTest {
    @Test
    fun fixedErrorsUseTheirTranslationResources() {
        val errors =
            listOf(
                "Couldn’t connect to Archipelago. Check the server and port, then try again." to
                    Res.string.tracker_error_connection_failed,
                "Archipelago refused the connection. Check your slot name and password, then try again." to
                    Res.string.tracker_error_connection_refused,
                "Archipelago rejected the password. Check it and try again." to
                    Res.string.tracker_error_password_rejected,
                "Archipelago rejected the slot name. Check its spelling and capitalization, then try again." to
                    Res.string.tracker_error_slot_rejected,
                "This tracker package is not compatible with the game on that Archipelago server." to
                    Res.string.tracker_error_game_incompatible,
                "Archipelago rejected Waystone’s client version. Check the server’s version requirements and update Waystone if needed." to
                    Res.string.tracker_error_version_incompatible,
                "Couldn’t reach that server. Check the host name and your network connection." to
                    Res.string.tracker_error_server_unreachable,
                "The server rejected the network connection. Check that the port is open and correct." to
                    Res.string.tracker_error_port_rejected,
                "The server did not respond in time. Check the host, port, and your network connection." to
                    Res.string.tracker_error_connection_timeout,
                "Connect to Archipelago before sending a command." to
                    Res.string.tracker_error_command_disconnected,
                "Could not send Archipelago command." to Res.string.tracker_error_command_failed,
                "Choose no tracker or import a tracker package before connecting." to
                    Res.string.tracker_error_package_required,
                "Enter your slot name before connecting." to Res.string.tracker_error_slot_required,
                "Could not load approval test tracker." to
                    Res.string.tracker_error_approval_package_failed,
                "Universal Tracker runtime is unavailable on this platform." to
                    Res.string.tracker_error_ut_unavailable,
            )
        errors.forEach { (message, resource) ->
            assertEquals(resource.asUiText(), message.toTrackerErrorUiText())
        }
    }

    @Test
    fun mapErrorsPreserveMultilineFailureDetailsAndPath() {
        assertEquals(
            Res.string.tracker_error_map_image.asUiText(
                "maps/world.png",
                "decode: failed\nAt offset 4",
            ),
            "Could not load map image maps/world.png: decode: failed\nAt offset 4"
                .toTrackerErrorUiText(),
        )
        assertEquals(
            "Server-owned failure".asUiText(),
            "Server-owned failure".toTrackerErrorUiText(),
        )
    }

    @Test
    fun reducerLocalizesRuntimeFailureAtEveryDiagnosticPresentationBoundary() {
        val message = "Universal Tracker runtime is unavailable on this platform."
        val state =
            TrackerDomainState(
                visibleError = message,
                universalTrackerDiagnostic =
                    UniversalTrackerDiagnostic(
                        UniversalTrackerDiagnosticCode.RUNTIME_FAILED,
                        message,
                    ),
            )
        val view = TrackerReducer().reduce(state)
        val expected = Res.string.tracker_error_ut_unavailable.asUiText()
        assertEquals(expected, view.visibleError)
        assertEquals(expected, view.universalTrackerDiagnostic)
        assertEquals(listOf(expected), reduceUniversalTrackerContent(state).diagnostics)
        assertEquals(expected, reduceUniversalTrackerContent(state).body)
    }
}
