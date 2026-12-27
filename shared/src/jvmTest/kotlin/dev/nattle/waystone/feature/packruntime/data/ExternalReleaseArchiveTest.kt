package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.TestTimeSource
import kotlin.time.TimeSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assume.assumeNotNull

/** Explicit, single-archive behavioral probe. This never discovers the local pack corpus. */
class ExternalReleaseArchiveTest {
    @Test
    @OptIn(ExperimentalTime::class)
    fun originalReleaseExecutesItsBehavioralAssertions() = runBlocking {
        val archivePath = System.getenv("WAYSTONE_VERIFICATION_ARCHIVE")
        assumeNotNull(archivePath)
        val probe = File(checkNotNull(System.getenv("WAYSTONE_VERIFICATION_PROBE")))
        check(probe.isFile) { "An explicit behavioral assertion script is required" }
        val runtimes = mutableListOf<LuaPackRuntime>()
        val archive = JvmZipPackageArchive(File(checkNotNull(archivePath)))
        val variant = System.getenv("WAYSTONE_VERIFICATION_VARIANT") ?: "standard"
        val clock = if (probe.extension == "json") TestTimeSource() else null
        try {
            val loaded =
                LuaTrackerPackageLoader(
                        createWaystonePackParser(),
                        LuaPackRuntimeLoader(frameTimeSource = clock ?: TimeSource.Monotonic) {
                            NativeBridgeLuaPackRuntime().also { runtimes += it }
                        },
                    )
                    .load(archive, variant)
                    .getOrThrow()
            assertTrue(
                loaded.loadedPackage.pack.variants.any { it.uid == variant },
                "Verification must select a variant declared by the original archive: $variant",
            )
            System.getenv("WAYSTONE_VERIFICATION_PLATFORM")?.let { expected ->
                assertEquals(expected, loaded.loadedPackage.pack.platform)
            }
            val scenario =
                if (probe.extension == "json") {
                    PopJson.parseToJsonElement(probe.readText()).jsonObject
                } else null
            val expectedStartupErrors =
                (scenario?.get("expected_startup_errors") as? JsonArray)
                    ?.map { it.jsonPrimitive.content }
                    .orEmpty()
            if (expectedStartupErrors.isNotEmpty()) {
                check(
                    scenario?.get("validation_scope")?.jsonPrimitive?.content ==
                        "characterization_only_not_compatibility"
                ) {
                    "Expected startup errors are permitted only for explicit characterization"
                }
            }
            val startupErrors = loaded.luaSession.drainCallbackErrors()
            startupErrors.forEach { println("Observed startup callback diagnostic: $it") }
            assertEquals(expectedStartupErrors, startupErrors, "Startup callback diagnostics")
            if (probe.extension == "json") {
                runReleaseArchiveScenario(loaded, runtimes.last(), archive, variant, probe, clock)
            } else {
                runtimes
                    .last()
                    .execute(
                        probe.readText().withPackSanityProbeCalls(),
                        "@verification/${probe.name}",
                    )
            }
            assertEquals(emptyList(), loaded.luaSession.drainCallbackErrors())
            println(
                "Verified archive=$archivePath variant=$variant probe=${probe.absolutePath} native=true"
            )
        } finally {
            runtimes.forEach { it.close() }
        }
    }
}

// Keep the archived probe text and its evidence hash intact.
internal fun String.withPackSanityProbeCalls(): String =
    replace(
        Regex(
            "\\bWaystone(Dispatch\\w+|DrainCallbackErrors|DrainUiHints|ResetTrackerObjects|RunFrame)\\b"
        )
    ) {
        "PackSanity${it.groupValues[1]}"
    }
