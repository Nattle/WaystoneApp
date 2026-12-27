package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.UiText
import org.jetbrains.compose.resources.StringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.package_network_error_archive_download
import waystone.shared.generated.resources.package_network_error_archive_save
import waystone.shared.generated.resources.package_network_error_github_license
import waystone.shared.generated.resources.package_network_error_network_https
import waystone.shared.generated.resources.package_network_error_network_limit
import waystone.shared.generated.resources.package_network_error_package_unavailable
import waystone.shared.generated.resources.package_network_error_redirect_https
import waystone.shared.generated.resources.package_network_error_redirect_limit
import waystone.shared.generated.resources.package_network_error_redirect_missing
import waystone.shared.generated.resources.package_network_error_redirect_path_limit
import waystone.shared.generated.resources.package_network_error_redirect_trust
import waystone.shared.generated.resources.package_network_error_update_check
import waystone.shared.generated.resources.package_network_error_update_checksum
import waystone.shared.generated.resources.package_network_error_update_download_https
import waystone.shared.generated.resources.package_network_error_update_invalid_zip
import waystone.shared.generated.resources.package_network_error_update_metadata_size
import waystone.shared.generated.resources.package_network_error_update_request
import waystone.shared.generated.resources.package_network_error_update_source_https
import waystone.shared.generated.resources.package_network_error_update_source_missing

/** Localizes app-owned network wording while preserving raw package/HTTP diagnostics. */
internal fun String.toPackageNetworkDiagnosticUiText(): UiText? {
    for ((pattern, resource) in packageNetworkDiagnosticTemplates) {
        val match = pattern.matchEntire(this) ?: continue
        return UiText.Resource(resource, match.groupValues.drop(1))
    }
    return null
}

private val packageNetworkDiagnosticTemplates: List<Pair<Regex, StringResource>> =
    listOf(
        Regex("""(.*) is not currently supported: (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_package_unavailable,
        Regex(
            """GitHub could not load the license for (.*) \((\d+)\)""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.package_network_error_github_license,
        Regex("""Tracker pack has no update source""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_update_source_missing,
        Regex("""Could not check (.*) for updates \((\d+)\)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_update_check,
        Regex("""(.*) update metadata is too large""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_update_metadata_size,
        Regex("""Update server returned an invalid ZIP for (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_update_invalid_zip,
        Regex("""Tracker update checksum did not match""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_update_checksum,
        Regex("""Could not download (.*) \((\d+)\)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_archive_download,
        Regex("""Could not save (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_archive_save,
        Regex("""Network request must use a valid HTTPS URL""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_network_https,
        Regex("""Redirect target must use a valid HTTPS URL""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_redirect_https,
        Regex(
            """Tracker update source must use a valid HTTPS URL""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.package_network_error_update_source_https,
        Regex(
            """Tracker update download must use a valid HTTPS URL""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.package_network_error_update_download_https,
        Regex("""Redirect response did not include a location""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_redirect_missing,
        Regex("""Too many network redirects""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_redirect_limit,
        Regex("""Too many network redirects: (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_redirect_path_limit,
        Regex(
            """Redirect target is not a trusted tracker update host""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.package_network_error_redirect_trust,
        Regex("""Network response exceeded (\d+) MiB""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_network_limit,
        Regex("""Tracker update request failed""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.package_network_error_update_request,
    )
