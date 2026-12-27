package dev.nattle.waystone.feature.packagecatalog.domain

data class GameTrackerSource(
    val gameName: String,
    val repository: String,
    /** A visible catalog entry that cannot currently be downloaded through the catalog. */
    val unavailableReason: String? = null,
    /** Null uses the latest stable GitHub release; set when exact release selection is required. */
    val releaseTag: String? = null,
    /** Exact release asset when source archives or unrelated assets must not be selected. */
    val assetName: String? = null,
    val archiveExtension: String = ".zip",
    val sha256: String? = null,
    /** Catalog label when a game has multiple sources. */
    val displayName: String? = null,
    /** Preferred source for the game; alternatives remain available. */
    val isPrimary: Boolean = false,
    /** An immutable APWorld installed with Waystone instead of fetched from a release. */
    val bundledAssetName: String? = null,
    /** Immutable source for repositories that publish no GitHub releases. */
    val sourceCommit: String? = null,
) {
    val isBundled: Boolean
        get() = bundledAssetName != null

    /** Stable ID for analytics and leaderboard documents; never derived from user input. */
    val gameId: String =
        if (archiveExtension.equals(".apworld", ignoreCase = true)) {
            "$repository#${assetName ?: gameName}".lowercase()
        } else {
            repository.lowercase()
        }

    /** Cache identity. Several independently released APWorlds can share one GitHub repository. */
    val packageId: String = gameId
}

/** Game APWorld releases linked by Archipelago's dedicated Universal Tracker support category. */
object UniversalTrackerWorldCatalog {
    val entries: List<GameTrackerSource> = GeneratedTrackerCatalog.worlds
}

/** All curated packages, used by platform cache and storage bookkeeping. */
object TrackerPackageCatalog {
    val entries: List<GameTrackerSource> =
        GameTrackerCatalog.entries + UniversalTrackerWorldCatalog.entries
}

/** Curated PopTracker GitHub sources. */
object GameTrackerCatalog {
    val entries: List<GameTrackerSource> = GeneratedTrackerCatalog.packs
}
