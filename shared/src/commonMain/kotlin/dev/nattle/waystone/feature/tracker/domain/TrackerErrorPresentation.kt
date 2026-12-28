package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoClientVersion
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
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
import waystone.shared.generated.resources.tracker_not_reported
import waystone.shared.generated.resources.tracker_refusal_details

internal fun ArchipelagoEvent.ConnectionRefused.toRefusalUiText(): UiText =
    Res.string.tracker_refusal_details.asUiText(
        connectionRefusedMessage(reasons).toTrackerErrorUiText(),
        reasons.joinToString().takeIf { it.isNotBlank() }
            ?: Res.string.tracker_not_reported.asUiText(),
        ArchipelagoClientVersion.VERSION,
        serverVersion ?: Res.string.tracker_not_reported.asUiText(),
    )

/** Localizes fixed tracker errors without changing domain or server diagnostic payloads. */
internal fun String.toTrackerErrorUiText(): UiText =
    when (this) {
        "Couldn’t connect to Archipelago. Check the server and port, then try again." ->
            Res.string.tracker_error_connection_failed.asUiText()
        "Archipelago refused the connection. Check your slot name and password, then try again." ->
            Res.string.tracker_error_connection_refused.asUiText()
        "Archipelago rejected the password. Check it and try again." ->
            Res.string.tracker_error_password_rejected.asUiText()
        "Archipelago rejected the slot name. Check its spelling and capitalization, then try again." ->
            Res.string.tracker_error_slot_rejected.asUiText()
        GAME_MISMATCH_MESSAGE -> Res.string.tracker_error_game_incompatible.asUiText()
        "Archipelago rejected Waystone’s client version. Check the server’s version requirements and update Waystone if needed." ->
            Res.string.tracker_error_version_incompatible.asUiText()
        "Couldn’t reach that server. Check the host name and your network connection." ->
            Res.string.tracker_error_server_unreachable.asUiText()
        "The server rejected the network connection. Check that the port is open and correct." ->
            Res.string.tracker_error_port_rejected.asUiText()
        "The server did not respond in time. Check the host, port, and your network connection." ->
            Res.string.tracker_error_connection_timeout.asUiText()
        "Connect to Archipelago before sending a command." ->
            Res.string.tracker_error_command_disconnected.asUiText()
        "Could not send Archipelago command." -> Res.string.tracker_error_command_failed.asUiText()
        "Choose no tracker or import a tracker package before connecting." ->
            Res.string.tracker_error_package_required.asUiText()
        "Enter your slot name before connecting." ->
            Res.string.tracker_error_slot_required.asUiText()
        "Could not load approval test tracker." ->
            Res.string.tracker_error_approval_package_failed.asUiText()
        "Universal Tracker runtime is unavailable on this platform." ->
            Res.string.tracker_error_ut_unavailable.asUiText()
        else -> {
            val mapError = mapImageErrorTemplate.matchEntire(this)
            if (mapError != null) {
                Res.string.tracker_error_map_image.asUiText(
                    mapError.groupValues[1],
                    mapError.groupValues[2],
                )
            } else {
                toPlatformPackageDiagnosticUiText()
                    ?: toPackageNetworkDiagnosticUiText()
                    ?: toUniversalTrackerDiagnosticUiText()
                    ?: toPackDiagnosticUiText()
            }
        }
    }

private val mapImageErrorTemplate =
    Regex("""Could not load map image (.*?): (.*)""", RegexOption.DOT_MATCHES_ALL)
