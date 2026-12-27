package dev.nattle.waystone.feature.packagecatalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GameTrackerCatalogTest {
    @Test
    fun catalogUsesGithubOwnerRepositoryIdentifiersAndIsSorted() {
        assertTrue(GameTrackerCatalog.entries.size > 100)
        assertTrue(
            GameTrackerCatalog.entries.all {
                it.repository.count { character -> character == '/' } == 1
            }
        )
        assertEquals(
            GameTrackerCatalog.entries.map { it.gameName },
            GameTrackerCatalog.entries.map { it.gameName }.sortedBy { it.lowercase() },
        )
    }

    @Test
    fun catalogIncludesKnownGithubSources() {
        assertTrue(
            GameTrackerCatalog.entries.any {
                it.gameName == "TUNIC" && it.repository == "SapphireSapphic/TunicTracker"
            }
        )
        assertEquals(
            "Konamo-Sorano/AE3-Poptracker-Pack",
            GameTrackerCatalog.entries.single { it.gameName == "Ape Escape 3" }.repository,
        )
    }

    @Test
    fun popTrackerPackNamesUseRegisteredWorldNamesForConfirmedMatches() {
        val packNames = GameTrackerCatalog.entries.map { it.gameName }.toSet()

        assertTrue(
            packNames.containsAll(
                setOf(
                    "A Short Hike",
                    "EarthBound",
                    "Mario & Luigi Superstar Saga",
                    "Custom Robo",
                    "Dark Cloud 1",
                    "Easy Delivery Co.",
                    "Mega Man X: Command Mission",
                    "Momodora 4 - Reverie Under the Moonlight",
                    "Pokemon Emerald",
                    "Pokemon Red and Blue",
                    "Super Mario 64",
                    "Super Smash Bros. Melee",
                    "YS VIII: Lacrimosa of Dana",
                )
            )
        )
    }

    @Test
    fun catalogPinsTestedAssetsAndKeepsAlternateSourcesDistinct() {
        val packs = GameTrackerCatalog.entries
        assertEquals(packs.size, packs.distinctBy { it.packageId }.size)
        assertEquals(
            "archive_too_large",
            packs.single { it.gameName == "Slay the Princess" }.unavailableReason,
        )
        assertEquals(
            "KND_GC_PopTracker_v2.zip",
            packs.single { it.gameName == "Codename: Kids Next Door (GC)" }.assetName,
        )
        val variants = packs.filter { it.gameName == "Kingdom Hearts Dream Drop Distance" }
        assertEquals(
            setOf("jhobz/khddd-ap-tracker", "lallaria/khddd-ap-poptracker"),
            variants.map { it.repository }.toSet(),
        )
        assertEquals("v0.3.3", variants.single { it.repository.startsWith("lallaria/") }.releaseTag)
        val companion = packs.single { it.repository == "MuratDev41/gravity-circuit-ap" }
        val world =
            UniversalTrackerWorldCatalog.entries.single { it.repository == companion.repository }
        assertEquals(companion.gameName, world.gameName)
        assertTrue(companion.packageId != world.packageId)
        assertEquals("gravity_circuit_poptracker.zip", companion.assetName)
        assertEquals("gravity_circuit.apworld", world.assetName)
    }

    @Test
    fun keepsKnownUnsupportedPacksVisibleButDisabled() {
        val hitman =
            GameTrackerCatalog.entries.first {
                it.repository == "BenDipp/HitmanPopTracker"
            }

        assertTrue(hitman.unavailableReason?.contains("Not currently supported") == true)
        assertTrue(
            GameTrackerCatalog.entries
                .single { it.gameName == "Hunie Pop" }
                .unavailableReason
                ?.contains("Not currently supported") == true
        )
        assertTrue(
            GameTrackerCatalog.entries.any {
                it.repository == "silasary/ffxii-poptracker" && it.unavailableReason == null
            }
        )
    }

    @Test
    fun universalTrackerWorldCatalogIncludesWikiSnapshotAndPinsValidatedFixture() {
        val entries = UniversalTrackerWorldCatalog.entries
        val deathsDoor = entries.single { it.gameName == "Death's Door" }

        assertEquals(503, entries.size)
        assertEquals(
            entries.map { it.gameName }.sortedBy { it.lowercase() },
            entries.map { it.gameName },
        )
        entries
            .groupBy { it.packageId }
            .values
            .forEach { aliases ->
                // Game-name aliases may share an archive cache only with identical download policy.
                assertEquals(
                    1,
                    aliases
                        .map {
                            it.copy(
                                gameName = aliases.first().gameName,
                                displayName = null,
                                isPrimary = false,
                            )
                        }
                        .distinct()
                        .size,
                )
            }
        assertTrue(entries.all { it.repository.count { character -> character == '/' } == 1 })
        assertTrue(
            entries
                .filter { it.unavailableReason == null }
                .all { it.assetName?.endsWith(".apworld") == true }
        )
        assertEquals("Death's Door", deathsDoor.gameName)
        assertEquals("Chris-Is-Awesome/DDArchipelagoRandomizer", deathsDoor.repository)
        assertEquals(null, deathsDoor.releaseTag)
        assertEquals("deaths_door.apworld", deathsDoor.assetName)
        assertEquals(".apworld", deathsDoor.archiveExtension)
        assertEquals(null, deathsDoor.unavailableReason)
        assertTrue(deathsDoor in TrackerPackageCatalog.entries)
        val untitledStory = entries.single { it.gameName == "An Untitled Story" }
        assertEquals("ThatOneGuy27/Archipelago-aus", untitledStory.repository)
        assertEquals("v1.5-beta", untitledStory.releaseTag)
        assertEquals("aus.apworld", untitledStory.assetName)
        assertEquals(null, untitledStory.unavailableReason)
        val newlyMatchedWorlds =
            mapOf(
                "FLARE NUINUI QUEST" to
                    Triple("StellatedCUBE/NuinuiArchipelago", "v0.9.3", "fnnq.apworld"),
                "Reus 2" to Triple("chickentuna/Reus2APMod", "v0.1.0", "reus2.apworld"),
                "Mega Man 4" to Triple("Silvris/Archipelago", "mm4_0.1.1", "mm4.apworld"),
                "Custom Robo" to Triple("Metaruler/ArchipelagoCR", "V1.0", "custom_robo.apworld"),
                "Dark Cloud 1" to Triple("Lizardman175/DC1AP", "v0.6.0", "dc1.apworld"),
                "Easy Delivery Co." to
                    Triple("Aeromaze/Archipelago", "v0.2.3", "easy_delivery_co.apworld"),
                "EldenRing" to
                    Triple(
                        "thefifthmatt/SoulsRandomizers",
                        "eldenring-ap-0.2.0",
                        "eldenring.apworld",
                    ),
                "Mega Man X: Command Mission" to
                    Triple("themogulAP/ArchipelagoCM", "V0.1.7", "commandmission.apworld"),
                "Momodora 4 - Reverie Under the Moonlight" to
                    Triple(
                        "ordinary-magic/MomodoraArchipelagoRandomizer",
                        "v1.0.3",
                        "momo4.apworld",
                    ),
                "Super Smash Bros. Melee" to
                    Triple("PinkSwitch/Archipelago", "meleeap2.0.1", "melee.apworld"),
            )
        newlyMatchedWorlds.forEach { (gameName, expected) ->
            val world = entries.single { it.gameName == gameName }
            assertEquals(expected.first, world.repository)
            assertEquals(expected.second, world.releaseTag)
            assertEquals(expected.third, world.assetName)
            assertEquals(null, world.unavailableReason)
        }
        val bundledArchipelagoWorlds = entries.filter {
            it.repository == "ArchipelagoMW/Archipelago"
        }
        assertEquals(
            setOf(
                "adventure.apworld",
                "ahit.apworld",
                "apquest.apworld",
                "aquaria.apworld",
                "cccharles.apworld",
                "celeste64.apworld",
                "civ_6.apworld",
                "dark_souls_3.apworld",
                "dlcquest.apworld",
                "faxanadu.apworld",
                "ff1.apworld",
                "hylics2.apworld",
                "inscryption.apworld",
                "kh1.apworld",
                "mega_man_battle_network_3.apworld",
                "messenger.apworld",
                "mlss.apworld",
                "mm2.apworld",
                "noita.apworld",
                "oot.apworld",
                "old_school_runescape.apworld",
                "pokemon_emerald.apworld",
                "pokemon_rb.apworld",
                "ror2.apworld",
                "sa2b.apworld",
                "shivers.apworld",
                "shorthike.apworld",
                "shapez.apworld",
                "sm64ex.apworld",
                "subnautica.apworld",
                "super_mario_land_2.apworld",
                "timespinner.apworld",
                "undertale.apworld",
                "v6.apworld",
                "witness.apworld",
                "yugioh06.apworld",
            ),
            bundledArchipelagoWorlds.mapNotNullTo(mutableSetOf()) { it.bundledAssetName },
        )
        assertTrue(
            bundledArchipelagoWorlds.filter { it.isBundled }.all { it.unavailableReason == null }
        )
        assertTrue(
            entries
                .single { it.gameName == "A Link to the Past" }
                .unavailableReason
                ?.contains("maseya-z3pr") == true
        )
        assertTrue(
            entries
                .single { it.gameName == "Donkey Kong Country 3" }
                .unavailableReason
                ?.contains("not present") == true
        )
        val tunic = entries.single { it.gameName == "TUNIC" }
        assertEquals("silent-destroyer/tunic-randomizer", tunic.repository)
        assertEquals("tunic.apworld", tunic.assetName)
        assertEquals(null, tunic.unavailableReason)
        assertEquals(null, entries.single { it.gameName == "Hunie Pop" }.unavailableReason)
        assertTrue(
            entries.single { it.gameName == "Bomberman 64" }.unavailableReason?.contains("Patch") ==
                true
        )
        assertTrue(entries.single { it.gameName == "Anodyne" }.releaseTag == null)
        assertEquals(
            "dkc-v1.2.3",
            entries.single { it.gameName == "Donkey Kong Country" }.releaseTag,
        )
        assertEquals(
            "EdricY/Bouncy-Loot-God",
            entries.single { it.gameName == "Borderlands 2" }.repository,
        )
        assertEquals(
            "chesslogic/chessv",
            entries.single { it.gameName == "ChecksMate" }.repository,
        )
        assertEquals(
            "Daxtear/ArchipelagoMMX4",
            entries.single { it.gameName == "Mega Man X4" }.repository,
        )
        assertEquals(
            "Daphoa/ArchipelagoP5RMod",
            entries.single { it.gameName == "Persona 5 Royal" }.repository,
        )
        assertEquals(
            "RecompRando/MMRecompRando",
            entries.single { it.gameName == "Majora's Mask Recompiled" }.repository,
        )
        assertTrue(
            entries
                .single { it.gameName == "Castlevania - Aria of Sorrow" }
                .unavailableReason
                ?.contains("bytemaker") == true
        )
        assertEquals(
            "Pikmin 2",
            GameTrackerCatalog.entries
                .single { it.repository == "Vinaigre1/Pikmin2-PopTracker" }
                .gameName,
        )
        assertEquals(
            "Devil May Cry 3 (Special Edition)",
            GameTrackerCatalog.entries
                .single { it.repository == "DanielSchaack/DMC3-PopTracker" }
                .gameName,
        )
        assertTrue(
            entries
                .single { it.gameName == "Donkey Kong Toluca" }
                .unavailableReason
                ?.contains("AutoSNIClient") == true
        )
        assertTrue(
            entries
                .single { it.gameName == "Crash Bandicoot 2: Cortex Strikes Back" }
                .unavailableReason
                ?.contains("worlds.tunic") == true
        )
    }
}
