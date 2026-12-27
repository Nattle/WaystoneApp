package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource

internal data class CatalogGameOption(
    val gameName: String,
    val popTrackerSources: List<GameTrackerSource>,
    val universalTrackerSources: List<GameTrackerSource>,
) {
    val searchKey = gameName.catalogSearchKey()
}

internal fun List<CatalogGameOption>.matchingGames(query: String): List<CatalogGameOption> {
    val key = query.trim().catalogSearchKey()
    return if (key.isEmpty()) this else filter { key in it.searchKey }
}

// Fold Latin accents only for matching. Keep names, identifiers and non-Latin marks intact.
private fun String.catalogSearchKey(): String =
    composeCatalogText(
        buildString {
            var latin = false
            for (char in decomposeCatalogText(this@catalogSearchKey.lowercase())) {
                if (char.category == CharCategory.NON_SPACING_MARK) {
                    if (!latin) append(char)
                } else {
                    latin = char in 'a'..'z'
                    append(char)
                }
            }
        }
    )

internal expect fun composeCatalogText(text: String): String

internal expect fun decomposeCatalogText(text: String): String

internal fun catalogGameOptions(
    popTrackerSources: List<GameTrackerSource>,
    universalTrackerSources: List<GameTrackerSource>,
): List<CatalogGameOption> =
    (popTrackerSources + universalTrackerSources)
        .groupBy { it.gameName.trim().lowercase() }
        .values
        .map { sources ->
            CatalogGameOption(
                gameName =
                    sources.firstOrNull { !it.archiveExtension.equals(".apworld", true) }?.gameName
                        ?: sources.first().gameName,
                popTrackerSources =
                    sources.filterNot { it.archiveExtension.equals(".apworld", true) },
                universalTrackerSources =
                    sources.filter { it.archiveExtension.equals(".apworld", true) },
            )
        }
        .sortedBy { it.gameName.lowercase() }
