package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnosticCode
import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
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

internal fun UniversalTrackerDiagnostic.toUiText(): UiText =
    when (code) {
        UniversalTrackerDiagnosticCode.MISSING_YAML -> Res.string.ut_error_missing_yaml.asUiText()
        else -> message.toTrackerErrorUiText()
    }

/**
 * Python exception details stay opaque; only the native runtime's fixed summaries are localized.
 */
internal fun String.toUniversalTrackerDiagnosticUiText(): UiText? =
    when (this) {
        "This tracker needs the original player YAML to reconstruct the game." ->
            Res.string.ut_error_missing_yaml.asUiText()
        "The selected player YAML could not be used for this game." ->
            Res.string.ut_error_invalid_yaml.asUiText()
        "This APWorld needs Python dependencies that are not included in this app." ->
            Res.string.ut_error_missing_dependency.asUiText()
        "This APWorld does not match the connected game." ->
            Res.string.ut_error_game_mismatch.asUiText()
        "This APWorld could not be loaded." -> Res.string.ut_error_world_load_failed.asUiText()
        "The tracker could not reconstruct this game from the server data." ->
            Res.string.ut_error_reconstruction_failed.asUiText()
        "The tracker encountered a runtime error." -> Res.string.ut_error_runtime_failed.asUiText()
        "This APWorld is not compatible with Universal Tracker." ->
            Res.string.ut_error_incompatible.asUiText()
        else -> {
            val mismatch = versionMismatchTemplate.matchEntire(this)
            val loadFailure = serverVersionTemplate.matchEntire(this)
            when {
                mismatch != null ->
                    Res.string.ut_error_version_mismatch.asUiText(
                        mismatch.groupValues[1],
                        mismatch.groupValues[2],
                    )
                loadFailure != null ->
                    Res.string.ut_error_server_version.asUiText(loadFailure.groupValues[1])
                else -> null
            }
        }
    }

private val versionMismatchTemplate =
    Regex(
        """The connected server requires APWorld (.*?), but the installed APWorld is (.*?)\. Import the matching APWorld version\.""",
        RegexOption.DOT_MATCHES_ALL,
    )
private val serverVersionTemplate =
    Regex(
        """This APWorld could not be loaded\. The connected server reports APWorld version (.*?); import a matching APWorld version\.""",
        RegexOption.DOT_MATCHES_ALL,
    )
