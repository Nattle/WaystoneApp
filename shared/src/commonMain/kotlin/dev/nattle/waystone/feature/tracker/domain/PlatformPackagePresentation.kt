package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import org.jetbrains.compose.resources.StringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.app_version_with_build
import waystone.shared.generated.resources.app_version_without_build
import waystone.shared.generated.resources.platform_error_bundled_package_missing
import waystone.shared.generated.resources.platform_error_companion_image_missing
import waystone.shared.generated.resources.platform_error_companion_not_installed
import waystone.shared.generated.resources.platform_error_companion_unavailable
import waystone.shared.generated.resources.platform_error_downloaded_package_unavailable
import waystone.shared.generated.resources.platform_error_github_asset_unavailable
import waystone.shared.generated.resources.platform_error_github_download_failed
import waystone.shared.generated.resources.platform_error_github_invalid_zip
import waystone.shared.generated.resources.platform_error_github_no_stable_release
import waystone.shared.generated.resources.platform_error_github_releases_failed
import waystone.shared.generated.resources.platform_error_package_checksum
import waystone.shared.generated.resources.platform_error_package_compatibility
import waystone.shared.generated.resources.platform_error_package_not_loaded
import waystone.shared.generated.resources.platform_error_package_selection_canceled
import waystone.shared.generated.resources.platform_error_package_too_large
import waystone.shared.generated.resources.platform_error_package_variant_missing
import waystone.shared.generated.resources.platform_error_release_tag_invalid
import waystone.shared.generated.resources.platform_error_saved_package_download
import waystone.shared.generated.resources.platform_error_saved_package_path
import waystone.shared.generated.resources.platform_error_saved_package_reload
import waystone.shared.generated.resources.platform_error_saved_package_required
import waystone.shared.generated.resources.platform_error_selected_package_copy
import waystone.shared.generated.resources.platform_error_selected_package_path
import waystone.shared.generated.resources.platform_error_selected_package_read
import waystone.shared.generated.resources.platform_error_selected_package_size

/** Keeps native package/connection payloads intact while localizing their fixed UI wording. */
internal fun String.toPlatformPackageDiagnosticUiText(): UiText? {
    for ((pattern, resource) in platformPackageDiagnosticTemplates) {
        val match = pattern.matchEntire(this) ?: continue
        return UiText.Resource(resource, match.groupValues.drop(1))
    }
    return null
}

/** Platform version values remain opaque strings; only the application's label is translated. */
internal fun String.toAppVersionUiText(): UiText {
    versionWithBuild.matchEntire(this)?.let { match ->
        return Res.string.app_version_with_build.asUiText(
            match.groupValues[1],
            match.groupValues[2],
        )
    }
    versionWithoutBuild.matchEntire(this)?.let { match ->
        return Res.string.app_version_without_build.asUiText(match.groupValues[1])
    }
    return asUiText()
}

private val versionWithBuild = Regex("""Version (.*) \(build (.*)\)""", RegexOption.DOT_MATCHES_ALL)
private val versionWithoutBuild = Regex("""Version (.*)""", RegexOption.DOT_MATCHES_ALL)

private val platformPackageDiagnosticTemplates: List<Pair<Regex, StringResource>> =
    listOf(
        Regex(
            """This saved slot needs its tracker package selected again\.""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.platform_error_saved_package_required,
        Regex(
            """Could not download (.*)\. Try connecting again\.""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.platform_error_saved_package_download,
        Regex("""Could not reload (.*)\. Select the pack again\.""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_saved_package_reload,
        Regex("""Package selection canceled""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_package_selection_canceled,
        Regex(
            """Bundled package (.*) is missing from this Waystone build""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.platform_error_bundled_package_missing,
        Regex("""Invalid pinned release tag for (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_release_tag_invalid,
        Regex(
            """GitHub could not load releases for (.*) \((\d+)\)""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.platform_error_github_releases_failed,
        Regex("""No stable GitHub release is available for (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_github_no_stable_release,
        Regex("""(.*) ([^ ]+) does not provide (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_github_asset_unavailable,
        Regex("""GitHub could not download (.*) \((\d+)\)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_github_download_failed,
        Regex("""(.*) is too large to import""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_package_too_large,
        Regex("""GitHub returned an invalid ZIP for (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_github_invalid_zip,
        Regex("""(.*) did not match Waystone's pinned checksum""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_package_checksum,
        Regex("""Could not locate saved tracker package""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_saved_package_path,
        Regex("""Unsupported tracker package compatibility level""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_package_compatibility,
        Regex("""Pack does not contain variant (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_package_variant_missing,
        Regex("""No companion map pack is available""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_companion_unavailable,
        Regex("""The companion map pack is not installed""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_companion_not_installed,
        Regex("""Missing companion map image: (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_companion_image_missing,
        Regex("""No tracker package is loaded""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_package_not_loaded,
        Regex("""Could not locate selected package""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_selected_package_path,
        Regex("""Could not determine selected package size""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_selected_package_size,
        Regex("""Could not read selected package""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_selected_package_read,
        Regex(
            """Could not copy selected package into app storage""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.platform_error_selected_package_copy,
        Regex("""Downloaded package is no longer available""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.platform_error_downloaded_package_unavailable,
    )
