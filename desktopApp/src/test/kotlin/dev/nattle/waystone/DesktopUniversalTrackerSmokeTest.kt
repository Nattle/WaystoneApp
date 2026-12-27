package dev.nattle.waystone

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.universaltracker.data.EmbeddedUniversalTrackerRuntime
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInitialization
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerReceivedItem
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerResult
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerServerState
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerSlot
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerState
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerYamlSource
import dev.nattle.waystone.feature.packagecatalog.domain.UniversalTrackerWorldCatalog
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assume.assumeTrue

@OptIn(ExperimentalTestApi::class)
class DesktopUniversalTrackerSmokeTest {
    @Test
    fun bundledWorldOpensFromDesktopCatalog() {
        val profile = Files.createTempDirectory("waystone-ut-catalog-").toFile()
        try {
            DesktopWorkspace(profile).setPreference("onboardingDismissed", "true")
            assertNotNull(DesktopUniversalTrackerAssets.installed())
            runComposeUiTest {
                setContent {
                    Box(Modifier.size(1120.dp, 760.dp)) {
                        val scope = rememberCoroutineScope()
                        val coordinator = remember { DesktopAppCoordinator(scope, profile) }
                        DisposableEffect(coordinator) { onDispose(coordinator::close) }
                        coordinator.Content {
                            error("Bundled worlds must open without a file picker")
                        }
                    }
                }
                onNode(hasText("New slot") and hasClickAction()).performClick()
                onNodeWithText("Search games").performTextInput("Celeste 64")
                onNode(hasText("Celeste 64") and hasText("Universal Tracker") and hasClickAction())
                    .performClick()
                onNodeWithText("Open included APWorld").performClick()
                val confirm = hasText("Open included tracker") and hasClickAction() and isEnabled()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(confirm).fetchSemanticsNodes().isNotEmpty()
                }
                onNode(confirm).performSemanticsAction(SemanticsActions.OnClick)
                waitUntil(timeoutMillis = 15_000) {
                    onAllNodes(hasText("Connect to Archipelago")).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithText("Connect to Archipelago").assertIsDisplayed()
                onNodeWithText("Start offline").assertDoesNotExist()
            }
        } finally {
            profile.deleteRecursively()
        }
    }

    @Test
    fun packagedTrackerExposesItsVersionDuringWorldGeneration() = runBlocking {
        val assets = assertNotNull(DesktopUniversalTrackerAssets.installed())
        val profile = Files.createTempDirectory("waystone-ut-version-").toFile()
        try {
            val archive = profile.resolve("version_probe.apworld")
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("version_probe/__init__.py"))
                zip.write(
                    """
                    from BaseClasses import Region
                    from worlds.AutoWorld import World

                    class VersionProbe(World):
                        game = "Version Probe"
                        ut_can_gen_without_yaml = True
                        item_name_to_id = {}
                        location_name_to_id = {"Station": 3001}

                        def generate_early(self):
                            from worlds.tracker import UT_VERSION, UT_VERSION_TUPLE
                            required = self.multiworld.re_gen_passthrough[self.game]["minimum"]
                            if UT_VERSION_TUPLE < tuple(required) or UT_VERSION != "v" + UT_VERSION_TUPLE.as_simple_string():
                                raise RuntimeError("Incompatible tracker version")

                        def create_regions(self):
                            start = Region("Menu", self.player, self.multiworld)
                            start.add_locations(self.location_name_to_id)
                            self.multiworld.regions.append(start)
                    """
                        .trimIndent()
                        .encodeToByteArray()
                )
            }
            val world =
                assertNotNull(DesktopPackageLoader().load(archive).imported.universalTrackerWorld)
            val slot =
                UniversalTrackerSlot("Version Probe", 1, "Fixture", 0, """{"minimum":[0,3,10]}""")
            EmbeddedUniversalTrackerRuntime(NoOpPopLogger, assets.createRuntime(profile)).use {
                runtime ->
                val state =
                    runtime
                        .initialize(UniversalTrackerInitialization(world = world, slot = slot))
                        .ready()
                assertEquals(listOf(3001L), state.locations.map { it.id })
            }
        } finally {
            profile.deleteRecursively()
        }
    }

    @Test
    fun realWorldsReplayServerProgressInIndependentPythonSessions() = runBlocking {
        val assets = assertNotNull(DesktopUniversalTrackerAssets.installed())
        val profile = Files.createTempDirectory("waystone-ut-runtime-").toFile()
        try {
            val celesteYaml =
                profile.resolve("celeste.yaml").apply {
                    writeText(
                        """
                        game: Celeste 64
                        name: Fixture
                        Celeste 64:
                          friendsanity: false
                          signsanity: true
                          carsanity: false
                          checkpointsanity: false
                        """
                            .trimIndent()
                    )
                }
            val dlcQuestYaml =
                profile.resolve("dlcquest.yaml").apply {
                    writeText("game: DLCQuest\nname: Fixture\nDLCQuest: {}\n")
                }
            val celesteIds =
                ((0L..29L) + (0x200L..0x204L) + (0x400L..0x409L)).map { 0xCA0000L + it }.toSet()
            DesktopPackages(profile.resolve("downloads"), universalTracker = assets).use { packages
                ->
                val celesteSource =
                    UniversalTrackerWorldCatalog.entries.single {
                        it.gameName == "Celeste 64" && it.isBundled
                    }
                val celeste =
                    assertNotNull(packages.open(celesteSource).imported.universalTrackerWorld)
                val dlcQuest =
                    assertNotNull(
                        packages
                            .load(assertNotNull(assets.bundledWorld("dlcquest.apworld")))
                            .imported
                            .universalTrackerWorld
                    )
                // A missing or stale absolute installation path must resolve to the packaged
                // source.
                assertEquals(
                    celeste,
                    packages
                        .restore(
                            profile.resolve("old-app/celeste64.apworld"),
                            null,
                            celesteSource.packageId,
                            downloadMissing = false,
                        )
                        .imported
                        .universalTrackerWorld,
                )

                assets.createRuntime(profile).use { bridge ->
                    assertFailsWith<IllegalStateException> { bridge.loadWorld("{}") }
                }
                val celesteItem =
                    EmbeddedUniversalTrackerRuntime(NoOpPopLogger, assets.createRuntime(profile))
                        .use { first ->
                            val initial =
                                first
                                    .initialize(request(celeste, "Celeste 64", celesteYaml))
                                    .ready()
                            assertEquals(celesteIds, initial.locations.map { it.id }.toSet())
                            val item = initial.inventory.first().id
                            val checked = celesteIds.first()
                            val serverIds = celesteIds.toList().dropLast(1).toSet()
                            val update =
                                UniversalTrackerServerState(
                                    receivedItems =
                                        listOf(UniversalTrackerReceivedItem(0, item, -1, 1, 1)),
                                    checkedLocationIds = setOf(checked),
                                    missingLocationIds = serverIds - checked,
                                    slotDataJson = """{"validation_metadata":1}""",
                                )
                            assertIs<UniversalTrackerResult.Failed>(
                                first.update(update.copy(slotDataJson = "[]"))
                            )
                            EmbeddedUniversalTrackerRuntime(
                                    NoOpPopLogger,
                                    assets.createRuntime(profile),
                                )
                                .use { second ->
                                    val dlcState =
                                        second
                                            .initialize(request(dlcQuest, "DLCQuest", dlcQuestYaml))
                                            .ready()
                                    assertTrue(dlcState.locations.isNotEmpty())
                                    val updated =
                                        withContext(Dispatchers.IO) { first.update(update).ready() }
                                    assertEquals(serverIds, updated.locations.map { it.id }.toSet())
                                    assertEquals(
                                        setOf(checked),
                                        updated.locations
                                            .filter { it.checked }
                                            .map { it.id }
                                            .toSet(),
                                    )
                                    assertEquals(
                                        1,
                                        updated.inventory.single { it.id == item }.count,
                                    )
                                    val untouched =
                                        second
                                            .update(
                                                UniversalTrackerServerState(
                                                    emptyList(),
                                                    emptySet(),
                                                    dlcState.locations.map { it.id }.toSet(),
                                                )
                                            )
                                            .ready()
                                    assertEquals(dlcState.locations, untouched.locations)
                                    assertTrue(untouched.inventory.none { it.count > 0 })
                                }
                            item
                        }
                EmbeddedUniversalTrackerRuntime(NoOpPopLogger, assets.createRuntime(profile)).use {
                    reconnected ->
                    val state =
                        reconnected.initialize(request(celeste, "Celeste 64", celesteYaml)).ready()
                    assertEquals(celesteIds, state.locations.map { it.id }.toSet())
                    assertTrue(state.locations.none { it.checked })
                    assertEquals(0, state.inventory.single { it.id == celesteItem }.count)
                }
            }
        } finally {
            profile.deleteRecursively()
        }
    }

    @Test
    fun installsPinnedPythonAndRecoversFromAnInterruptedInstall() {
        val assets = assertNotNull(DesktopUniversalTrackerAssets.installed())
        val profile = Files.createTempDirectory("waystone-ut-install-").toFile()
        try {
            val cache = profile.resolve("ut-python")
            val old = cache.resolve("obsolete-runtime").apply { mkdirs() }
            old.resolve(".complete").writeText("previous runtime")
            val installed = assets.installPython(profile)
            val current =
                assertNotNull(cache.listFiles()?.singleOrNull { it.isDirectory && it != old })
            assertTrue(installed.canExecute())
            assertTrue(installed.toPath().startsWith(current.toPath()))
            val marker = current.resolve(".complete")
            val sentinel = current.resolve("sentinel")
            sentinel.writeText("reused")
            val partial = cache.resolve(".${current.name}.partial").apply { mkdirs() }
            partial.resolve("incomplete").writeText("interrupted")
            assertEquals(installed, assets.installPython(profile))
            assertTrue(sentinel.isFile)
            assertFalse(partial.exists())
            Files.delete(marker.toPath())
            assertEquals(installed, assets.installPython(profile))
            assertTrue(marker.isFile)
            assertFalse(sentinel.exists())
            assertEquals("previous runtime", old.resolve(".complete").readText())
        } finally {
            profile.deleteRecursively()
        }
    }

    @Test
    fun downloadsAndRestoresACommunityApWorld() = runBlocking {
        assumeTrue(System.getenv("WAYSTONE_DESKTOP_LIVE_DOWNLOAD") == "1")
        val profile = Files.createTempDirectory("waystone-ut-download-").toFile()
        try {
            val source =
                UniversalTrackerWorldCatalog.entries.single { it.gameName == "Pseudoregalia" }
            DesktopPackages(profile.resolve("downloads")).use { packages ->
                val loaded = packages.open(source)
                assertNotNull(loaded.imported.universalTrackerWorld)
                val download = packages.inventory().single()
                val savedPath = File(assertNotNull(loaded.imported.file.platformPath))
                assertEquals(source.packageId, download.repository)
                assertEquals(savedPath.path, packages.open(source).imported.file.platformPath)
                packages.remove(download)
                assertTrue(packages.inventory().isEmpty())
                val restored =
                    packages.restore(savedPath, null, source.packageId, downloadMissing = true)
                assertNotNull(restored.imported.universalTrackerWorld)
                assertEquals(source.packageId, packages.inventory().single().repository)
            }
        } finally {
            profile.deleteRecursively()
        }
    }

    private fun request(world: UniversalTrackerWorldPackage, game: String, yaml: File) =
        UniversalTrackerInitialization(
            world = world,
            slot = UniversalTrackerSlot(game, 1, "Fixture", team = 0, slotDataJson = "{}"),
            playerYaml = UniversalTrackerYamlSource(yaml.absolutePath, yaml.name),
        )

    private fun UniversalTrackerResult.ready(): UniversalTrackerState =
        assertIs<UniversalTrackerResult.Ready>(this, toString()).state
}
