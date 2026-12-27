package dev.nattle.waystone.feature.packruntime.data

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class LocalPackCorpusSupportTest {
    @Test
    fun worldInspectionUsesReleaseNameWithoutCatalogStoragePrefix() {
        val prefixes = listOf("owner-repo-")
        assertEquals("my-game.apworld", worldAssetName("owner-repo-my-game.apworld", prefixes))
        assertEquals("other-my-game.apworld", worldAssetName("other-my-game.apworld", prefixes))
        assertEquals(
            "my-game.apworld",
            worldAssetName("owner-repo-~012345abcdef~my-game.apworld", prefixes),
        )
    }

    @Test
    fun discoverySeparatesArchiveKindsAndIgnoresDirectories() = withDirectory { directory ->
        listOf("z.zip", "A.ZIP", "world.APWORLD", "readme.txt").forEach {
            File(directory, it).writeText("fixture names only; no archive is loaded")
        }
        File(directory, "folder.zip").mkdir()
        assertEquals(
            listOf("A.ZIP", "z.zip"),
            discoverLocalCorpusArchives(directory, ".zip", null).map(File::getName),
        )
        assertEquals(
            listOf("world.APWORLD"),
            discoverLocalCorpusArchives(directory, ".apworld", null).map(File::getName),
        )
    }

    @Test
    fun filterIsCaseInsensitiveAndBlankMeansAllArchives() = withDirectory { directory ->
        listOf("Alpha.zip", "beta.zip", "prefixALPHA.ZIP").forEach {
            File(directory, it).writeText("")
        }
        assertEquals(
            listOf("Alpha.zip", "prefixALPHA.ZIP"),
            discoverLocalCorpusArchives(directory, ".zip", "alpha").map(File::getName),
        )
        assertEquals(3, discoverLocalCorpusArchives(directory, ".zip", " \t").size)
        assertEquals(emptyList(), discoverLocalCorpusArchives(directory, ".zip", "missing"))
    }

    @Test
    fun missingCorpusHasNothingToVerify() = withDirectory { directory ->
        assertEquals(
            emptyList(),
            discoverLocalCorpusArchives(File(directory, "missing"), ".zip", null),
        )
    }

    @Test
    fun directorySearchUsesNearestAncestorAndFallsBackToRelativePacks() =
        withDirectory { directory ->
            val ancestor = File(directory, "packs").apply { mkdir() }
            val nested = File(directory, "child/nested").apply { mkdirs() }
            assertEquals(ancestor, findLocalCorpusDirectory(nested))
            val nearest = File(nested, "packs").apply { mkdir() }
            assertEquals(nearest, findLocalCorpusDirectory(nested))
            assertEquals(File("packs"), findLocalCorpusDirectory(File("missing-relative-root")))
        }

    @Test
    fun corpusEntryPointsKeepTheirExclusionAndScriptIdentities() {
        val names =
            LocalPacksCorpusTest::class
                .java
                .declaredMethods
                .filter { it.getAnnotation(org.junit.Test::class.java) != null }
                .map { it.name }
                .toSet()
        assertEquals(
            setOf(
                "emeraldInventoryPrecedesPokedexAndKeepsOrdinaryRendering",
                "entranceHeavyPacksBootTheirPackOwnedVariants",
                "alttpBetaAcceptsAnArchipelagoConnectionSnapshot",
                "paperMarioMapTrackerRegistersAllDetailedMapLocations",
                "everyLocalPackLoadsUsingItsActiveVariant",
                "everyLocalPackBootsLuaAndSnapshotsRuntimeState",
                "everyLocalApWorldInspectsAndBuildsImportedPackage",
            ),
            names,
        )
    }

    private fun withDirectory(block: (File) -> Unit) {
        val directory = Files.createTempDirectory("waystone-corpus-support-").toFile()
        try {
            block(directory)
        } finally {
            directory.deleteRecursively()
        }
    }
}
