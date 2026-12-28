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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerCatalog
import dev.nattle.waystone.feature.tracker.domain.TrackerDomainState
import dev.nattle.waystone.feature.tracker.domain.TrackerReducer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assume.assumeTrue

@OptIn(ExperimentalTestApi::class)
class DesktopSmokeTest {
    @Test
    fun downloadStartOfflineAndReopenAfterRestart() {
        val root = Files.createTempDirectory("waystone-desktop-smoke").toFile()
        try {
            DesktopWorkspace(root).setPreference("onboardingDismissed", "true")
            val requests = AtomicInteger()
            val archive = fixtureZip(root)
            val client =
                HttpClient(OkHttp) {
                    engine {
                        addInterceptor { chain ->
                            val request = chain.request()
                            requests.incrementAndGet()
                            val body =
                                when (request.url.toString()) {
                                    "https://api.github.com/repos/highrow623/pseudoregalia_brooty/license" ->
                                        """{"content":"TUlUIExpY2Vuc2U="}"""
                                            .toResponseBody("application/json".toMediaType())
                                    "https://api.github.com/repos/highrow623/pseudoregalia_brooty/releases" ->
                                        """[{"tag_name":"v1"}]"""
                                            .toResponseBody("application/json".toMediaType())
                                    "https://api.github.com/repos/highrow623/pseudoregalia_brooty/releases/tags/v1" ->
                                        """{"tag_name":"v1","assets":[{"name":"smoke.zip","browser_download_url":"https://github.com/highrow623/pseudoregalia_brooty/releases/download/v1/smoke.zip"}]}"""
                                            .toResponseBody("application/json".toMediaType())
                                    "https://github.com/highrow623/pseudoregalia_brooty/releases/download/v1/smoke.zip" ->
                                        archive
                                            .readBytes()
                                            .toResponseBody("application/zip".toMediaType())
                                    else -> error("Unexpected smoke request: ${request.url}")
                                }
                            Response.Builder()
                                .request(request)
                                .protocol(Protocol.HTTP_1_1)
                                .code(200)
                                .message("OK")
                                .body(body)
                                .build()
                        }
                    }
                }
            runComposeUiTest {
                setContent {
                    Box(Modifier.size(1120.dp, 760.dp)) {
                        val scope = rememberCoroutineScope()
                        val coordinator = remember {
                            DesktopAppCoordinator(
                                scope,
                                root,
                                DesktopPackages(
                                    root.resolve("downloads"),
                                    client,
                                    universalTracker = null,
                                ),
                            )
                        }
                        DisposableEffect(coordinator) { onDispose(coordinator::close) }
                        coordinator.Content {
                            error("The download path must not open the local file picker")
                        }
                    }
                }
                onNode(hasText("New slot") and hasClickAction()).performClick()
                onNodeWithText("Search games").performTextInput("Pseudoregalia")
                onNode(hasText("Pseudoregalia") and hasText("PopTracker pack") and hasClickAction())
                    .performClick()
                onNodeWithText("Download APWorld").assertDoesNotExist()
                onNode(hasText("highrow623/pseudoregalia_brooty") and hasClickAction())
                    .assertExists()
                repeat(2) { attempt ->
                    onNodeWithText("Download PopTracker pack").performClick()
                    waitUntil(timeoutMillis = 10_000) {
                        onAllNodes(hasText("Download from GitHub") and isEnabled())
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                    onNodeWithText("Version: v1").assertExists()
                    onNodeWithText("MIT License").assertExists()
                    assertEquals(2 * (attempt + 1), requests.get())
                    if (attempt == 0) onNodeWithText("Dismiss").performClick()
                }
                onNodeWithText("Download from GitHub").performClick()
                waitUntil(timeoutMillis = 20_000) {
                    onAllNodes(hasText("Start offline") and isEnabled())
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }
                onNodeWithText("Variant: Standard").performClick()
                onNodeWithText("Alternate").performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasText("Variant: Alternate")).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithText("Start offline").performSemanticsAction(SemanticsActions.OnClick)
                waitUntil(timeoutMillis = 10_000) { DesktopWorkspace(root).summaries().size == 1 }
                assertEquals(6, requests.get())
            }
            val slot = DesktopWorkspace(root).summaries().single()
            assertEquals("smoke.zip", slot.packageName)
            assertEquals("alternate", DesktopWorkspace(root).slot(slot.id)?.variantUid)
            runComposeUiTest {
                setContent {
                    Box(Modifier.size(1120.dp, 760.dp)) {
                        val scope = rememberCoroutineScope()
                        val coordinator = remember { DesktopAppCoordinator(scope, root) }
                        DisposableEffect(coordinator) { onDispose(coordinator::close) }
                        coordinator.Content { null }
                    }
                }
                onNode(hasText(slot.displayName) and hasClickAction()).performClick()
                onNodeWithText("Open slot").performClick()
                try {
                    waitUntil(timeoutMillis = 10_000) {
                        onAllNodes(hasContentDescription("Alternate Item · not acquired"))
                            .fetchSemanticsNodes()
                            .isNotEmpty()
                    }
                } catch (error: androidx.compose.ui.test.ComposeTimeoutException) {
                    throw AssertionError(onRoot().printToString(), error)
                }
                onNode(hasContentDescription("Alternate Item · not acquired")).assertIsDisplayed()
            }
            assertTrue(archive.isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun firstDeclaredVariantHidesRegisteredMapsUntilAMapLayoutIsChosen() = runBlocking {
        assumeTrue(
            "This scripted pack requires the desktop PackSanity Lua runtime",
            !System.getenv("PACKSANITY_NATIVE_DIR").isNullOrBlank(),
        )
        val root = Files.createTempDirectory("waystone-layouts").toFile()
        try {
            val file =
                fixtureZip(
                    root,
                    mapOf(
                        "manifest.json" to
                            """{"name":"Layouts","game_name":"Test","package_uid":"layouts",
                            "variants":{"inventory":{"display_name":"Items"},"atlas":{"display_name":"Map"}}}""",
                        "scripts/init.lua" to
                            """
                            Tracker:AddItems("items/items.json")
                            Tracker:AddMaps("maps/maps.json")
                            Tracker:AddLayouts("layouts/tracker.json")
                            """
                                .trimIndent(),
                        "items/items.json" to """[{"name":"Key","type":"toggle","codes":"key"}]""",
                        "maps/maps.json" to """[{"name":"Town","img":"images/town.png"}]""",
                        "layouts/tracker.json" to
                            """{"tracker_horizontal":{"type":"itemgrid","rows":[["key"]]}}""",
                        "atlas/layouts/tracker.json" to
                            """{"tracker_horizontal":{"type":"map","maps":["Town"]}}""",
                    ),
                )
            val loader = DesktopPackageLoader()
            suspend fun loadLayout(variant: String? = null) =
                loader.load(file, variant).imported.let { imported ->
                    try {
                        assertEquals(listOf("Town"), imported.loadedPackage.maps.map { it.name })
                        TrackerReducer().reduce(TrackerDomainState(loadedPackage = imported))
                    } finally {
                        imported.luaSession?.close()
                    }
                }

            val initial = loadLayout()
            assertEquals("inventory", initial.importState.selectedVariantUid)
            assertTrue(initial.contentState.mapOptions.isEmpty())

            val selected = loadLayout("atlas")
            assertEquals("atlas", selected.importState.selectedVariantUid)
            assertEquals(listOf("Town"), selected.contentState.mapOptions.map { it.name })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun liveGitHubDownload() {
        assumeTrue(
            "Set WAYSTONE_DESKTOP_LIVE_DOWNLOAD=1 to run against GitHub",
            System.getenv("WAYSTONE_DESKTOP_LIVE_DOWNLOAD") == "1",
        )
        val root = Files.createTempDirectory("waystone-live-download").toFile()
        try {
            val source = GameTrackerCatalog.entries.single { it.gameName == "Pseudoregalia" }
            DesktopPackages(root).use { packages ->
                runBlocking {
                    val pack = packages.open(source)
                    try {
                        assertTrue(pack.imported.loadedPackage.items.isNotEmpty())
                        assertTrue(pack.imported.loadedPackage.maps.isNotEmpty())
                        assertTrue(pack.imported.luaSession != null)
                        assertEquals(source.packageId, packages.inventory().single().repository)
                    } finally {
                        pack.imported.luaSession?.close()
                    }
                    val cached = packages.inventory().single()
                    val reopened = packages.open(source)
                    reopened.imported.luaSession?.close()
                    assertEquals(cached.id, reopened.imported.file.platformPath)
                    packages.remove(cached)
                    assertTrue(packages.inventory().isEmpty())
                }
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun fixtureZip(root: File): File =
        fixtureZip(
            root,
            mapOf(
                "manifest.json" to
                    """{"name":"Smoke Pack","game_name":"Pseudoregalia","package_uid":"desktop-smoke","package_version":"1.0","variants":{"standard":{"display_name":"Standard"},"alternate":{"display_name":"Alternate"}}}""",
                "items/items.json" to
                    """[{"name":"Smoke Item","type":"toggle","codes":"smoke_item"}]""",
                "alternate/items/items.json" to
                    """[{"name":"Alternate Item","type":"toggle","codes":"smoke_item"}]""",
                "layouts/tracker.json" to
                    """{"tracker_default":{"type":"itemgrid","rows":[["smoke_item"]]}}""",
            ),
        )

    private fun fixtureZip(root: File, entries: Map<String, String>): File =
        root.resolve("fixture.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { out ->
                entries.forEach { (name, contents) ->
                    out.putNextEntry(ZipEntry(name))
                    out.write(contents.toByteArray())
                    out.closeEntry()
                }
            }
        }
}
