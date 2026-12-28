package dev.nattle.waystone.feature.tracker.ui

import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerCatalog
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.UniversalTrackerWorldCatalog
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import kotlin.test.Test
import kotlin.test.assertEquals

class PackageImportScreenTest {
    @Test
    fun heartGoldUsesOneCatalogTitleAndKeepsAllSourceIdentities() {
        val title = "Pokémon HeartGold & SoulSilver"
        val game =
            catalogGameOptions(GameTrackerCatalog.entries, UniversalTrackerWorldCatalog.entries)
                .single { it.gameName == title }
        val pack = game.popTrackerSources.single()
        assertEquals(title, pack.gameName)
        assertEquals("painseer/hgss-ap-poptracker-pack", pack.packageId)
        assertEquals(listOf(title, title), game.universalTrackerSources.map { it.gameName })
        assertEquals(
            setOf(
                "singekiller/pok-heartgold_apworld#pokemon_heartgold.apworld",
                "ljtpetersen/hgss_archipelago#pokemon_hgss.apworld",
            ),
            game.universalTrackerSources.map { it.packageId }.toSet(),
        )
    }

    @Test
    fun searchMatchesBothSpellingsWithoutChangingCatalogNamesOrSources() {
        val sources =
            listOf(
                GameTrackerSource("Pokémon Snap", "Owner/Snap"),
                GameTrackerSource("Pokemon Emerald", "Owner/Emerald"),
                GameTrackerSource("Other", "Owner/Other"),
            )
        val games = catalogGameOptions(sources, emptyList())
        for (query in listOf("pokemon", " POKÉMON ", "Poke\u0301mon")) {
            val matches = games.matchingGames(query)
            assertEquals(
                setOf("Pokémon Snap", "Pokemon Emerald"),
                matches.map { it.gameName }.toSet(),
            )
            assertEquals(sources.take(2).toSet(), matches.flatMap { it.popTrackerSources }.toSet())
        }
    }

    @Test
    fun searchPreservesPunctuationAndNonLatinMarks() {
        val games =
            catalogGameOptions(listOf(GameTrackerSource("Crème + ガ", "owner/game")), emptyList())
        assertEquals(games, games.matchingGames("creme + ガ"))
        assertEquals(emptyList(), games.matchingGames("creme + カ"))
        assertEquals(emptyList(), games.matchingGames("creme ガ"))
    }

    @Test
    fun downloadedPackageMatchesItsCatalogSource() {
        val downloaded =
            DownloadedTrackerPackage(
                id = "/cache/b.zip",
                displayName = "b.zip",
                sizeBytes = 100,
                repository = "owner/b",
            )

        assertEquals(
            downloaded,
            downloadedPackageFor(GameTrackerSource("B Game", "owner/b"), listOf(downloaded)),
        )
        assertEquals(
            null,
            downloadedPackageFor(GameTrackerSource("A Game", "owner/a"), listOf(downloaded)),
        )
    }

    @Test
    fun catalogGameOptionsMergePackAndWorldEntriesWithoutCaseSensitiveDuplicates() {
        val gameOptions =
            catalogGameOptions(
                popTrackerSources =
                    listOf(
                        GameTrackerSource("Example Game", "owner/example-pack"),
                        GameTrackerSource("example game", "another/example-pack"),
                    ),
                universalTrackerSources =
                    listOf(
                        GameTrackerSource(
                            "EXAMPLE GAME",
                            "owner/example-world",
                            archiveExtension = ".apworld",
                        )
                    ),
            )

        assertEquals(1, gameOptions.size)
        assertEquals("Example Game", gameOptions.single().gameName)
        assertEquals(2, gameOptions.single().popTrackerSources.size)
        assertEquals(1, gameOptions.single().universalTrackerSources.size)
    }
}
