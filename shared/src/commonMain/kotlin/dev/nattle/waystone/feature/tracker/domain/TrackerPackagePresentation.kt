package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.approval_test_connection_detail
import waystone.shared.generated.resources.connection_status_connected
import waystone.shared.generated.resources.connection_status_connected_no_detail
import waystone.shared.generated.resources.connection_status_connecting
import waystone.shared.generated.resources.connection_status_disconnected
import waystone.shared.generated.resources.connection_status_downloading_saved_pack
import waystone.shared.generated.resources.package_loading_detail_copy_progress
import waystone.shared.generated.resources.package_loading_detail_discovering_files
import waystone.shared.generated.resources.package_loading_detail_files_progress
import waystone.shared.generated.resources.package_loading_detail_reading_files
import waystone.shared.generated.resources.package_loading_detail_reading_manifest
import waystone.shared.generated.resources.package_loading_stage_copying
import waystone.shared.generated.resources.package_loading_stage_initializing
import waystone.shared.generated.resources.package_loading_stage_parsing
import waystone.shared.generated.resources.package_loading_stage_preinitializing
import waystone.shared.generated.resources.package_loading_stage_preparing
import waystone.shared.generated.resources.package_loading_stage_preparing_update

internal fun TrackerDomainState.connectionBody(): UiText =
    when (connectionStatus) {
        TrackerConnectionStatus.Disconnected -> Res.string.connection_status_disconnected.asUiText()
        TrackerConnectionStatus.Connecting ->
            if (isRecoveringSavedPackage) {
                Res.string.connection_status_downloading_saved_pack.asUiText(
                    connectionDetail.orEmpty()
                )
            } else {
                Res.string.connection_status_connecting.asUiText(connectionDetail ?: server)
            }
        TrackerConnectionStatus.Connected ->
            if (isGoogleApprovalTestSession) {
                Res.string.approval_test_connection_detail.asUiText()
            } else if (connectionDetail != null) {
                Res.string.connection_status_connected.asUiText(connectionDetail)
            } else {
                Res.string.connection_status_connected_no_detail.asUiText()
            }
    }

internal fun ImportedTrackerPackage.displayLabel(): String {
    val pack = loadedPackage.pack
    val name =
        pack.name.trim().takeIf { it.isNotEmpty() && !it.equals(pack.uid, ignoreCase = true) }
            ?: pack.gameName.trim().takeIf(String::isNotEmpty)
            ?: file.displayName
    val version = pack.packageVersion?.trim()?.takeIf(String::isNotEmpty) ?: return name
    val displayVersion = if (version.startsWith("v", ignoreCase = true)) version else "v$version"
    return "$name · $displayVersion"
}

internal fun String.toPackageLoadingStage(): UiText =
    when (this) {
        "Preparing tracker package" -> Res.string.package_loading_stage_preparing.asUiText()
        "Preparing tracker update" -> Res.string.package_loading_stage_preparing_update.asUiText()
        "Copying tracker package" -> Res.string.package_loading_stage_copying.asUiText()
        "Parsing tracker data" -> Res.string.package_loading_stage_parsing.asUiText()
        "Pre-initializing pack" -> Res.string.package_loading_stage_preinitializing.asUiText()
        "Initializing pack" -> Res.string.package_loading_stage_initializing.asUiText()
        else -> Res.string.package_loading_stage_preparing.asUiText()
    }

internal fun String.toPackageLoadingDetail(): UiText {
    when (this) {
        "Reading pack manifest" ->
            return Res.string.package_loading_detail_reading_manifest.asUiText()
        "Discovering registered files" ->
            return Res.string.package_loading_detail_discovering_files.asUiText()
        "Reading registered files" ->
            return Res.string.package_loading_detail_reading_files.asUiText()
    }
    FILES_PROGRESS.matchEntire(this)?.let { match ->
        val completed = match.groupValues[1].toIntOrNull()
        val total = match.groupValues[2].toIntOrNull()
        if (completed != null && total != null) {
            return Res.string.package_loading_detail_files_progress.asUiText(completed, total)
        }
    }
    COPY_PROGRESS.matchEntire(this)?.let { match ->
        val copied = match.groupValues[1].toIntOrNull()
        val total = match.groupValues[2].toIntOrNull()
        if (copied != null && total != null) {
            return Res.string.package_loading_detail_copy_progress.asUiText(copied, total)
        }
    }
    return asUiText()
}

private val FILES_PROGRESS = Regex("(\\d+)/(\\d+)(?: files)?")

private val COPY_PROGRESS = Regex("(\\d+)/(\\d+) MB")
