package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import org.jetbrains.compose.resources.StringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.pack_diagnostic_item_mappings
import waystone.shared.generated.resources.pack_diagnostic_location_mappings
import waystone.shared.generated.resources.pack_diagnostic_map_asset_missing
import waystone.shared.generated.resources.pack_diagnostic_map_missing_image
import waystone.shared.generated.resources.pack_diagnostic_map_missing_name
import waystone.shared.generated.resources.pack_diagnostic_missing_file
import waystone.shared.generated.resources.pack_diagnostic_parent_unresolved
import waystone.shared.generated.resources.pack_diagnostic_parse_failed
import waystone.shared.generated.resources.pack_diagnostic_poptracker_version
import waystone.shared.generated.resources.pack_diagnostic_section_unresolved
import waystone.shared.generated.resources.pack_error_invalid_manifest
import waystone.shared.generated.resources.pack_error_missing_manifest

/** Preserves pack diagnostic payloads while localizing their fixed presentation templates. */
internal fun String.toPackDiagnosticUiText(): UiText {
    for ((pattern, resource) in packDiagnosticTemplates) {
        val match = pattern.matchEntire(this) ?: continue
        return UiText.Resource(resource, match.groupValues.drop(1))
    }
    return asUiText()
}

private val packDiagnosticTemplates: List<Pair<Regex, StringResource>> =
    listOf(
        Regex(
            """Pack requests PopTracker (.*); (?:PackSanity|Waystone) implements the (.*) mobile API subset""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.pack_diagnostic_poptracker_version,
        Regex("""Missing optional pack file: (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_missing_file,
        Regex("""Could not parse (.*?): (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_parse_failed,
        Regex("""Loaded (\d+) Archipelago location mappings\.""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_location_mappings,
        Regex("""Loaded (\d+) Archipelago item mappings\.""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_item_mappings,
        Regex("""Skipped map with missing name""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_map_missing_name,
        Regex("""Skipped map (.*) with missing image""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_map_missing_image,
        Regex("""Map image missing for (.*?): (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_diagnostic_map_asset_missing,
        Regex(
            """Could not resolve location parent '(.*)' for '(.*)'""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.pack_diagnostic_parent_unresolved,
        Regex(
            """Could not resolve referenced location section: (.*)""",
            RegexOption.DOT_MATCHES_ALL,
        ) to Res.string.pack_diagnostic_section_unresolved,
        Regex("""Missing or invalid manifest\.json: (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_error_invalid_manifest,
        Regex("""Missing manifest\.json\. Entries: (.*)""", RegexOption.DOT_MATCHES_ALL) to
            Res.string.pack_error_missing_manifest,
    )
