package dev.nattle.waystone

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.core.files.AndroidZipPackageArchive
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Manual device sweep. Pass `packCorpusDir` to test every downloaded catalog ZIP on a real Lua VM.
 */
class CatalogPackRuntimeInstrumentedTest {
    @Test
    fun everyCatalogPackBootsOnAndroid() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        val directoryPath = arguments.getString("packCorpusDir") ?: return@runBlocking
        val instructionLimit =
            arguments.getString("instructionLimit")?.toLongOrNull() ?: TEST_INSTRUCTION_LIMIT
        val startAfter = arguments.getString("startAfter")
        val excludedArchives =
            arguments
                .getString("excludedArchives")
                ?.split(',')
                ?.map(String::trim)
                ?.filter(String::isNotEmpty)
                ?.toSet()
                .orEmpty()
        val archives =
            File(directoryPath)
                .listFiles { file ->
                    file.name.endsWith(".zip", ignoreCase = true) && file.name !in excludedArchives
                }
                ?.sortedBy { it.name }
                ?.dropWhile { startAfter != null && it.name <= startAfter }
                .orEmpty()
        assertTrue("No catalog archives found in $directoryPath", archives.isNotEmpty())

        val failures = buildList {
            archives.forEach { file ->
                Log.i(TAG, "Booting catalog pack ${file.name}")
                runCatching {
                    val archive = AndroidZipPackageArchive(file)
                    val manifest = createWaystonePackParser().load(archive).getOrThrow()
                    val activeVariantUid =
                        manifest.pack.variants.firstOrNull { it.uid == "standard" }?.uid
                            ?: manifest.pack.variants.firstOrNull()?.uid
                            ?: "standard"
                    val parsed =
                        createWaystonePackParser()
                            .load(archive, variantUid = activeVariantUid)
                            .getOrThrow()
                    if (archive.exists("scripts/init.lua", activeVariantUid)) {
                        LuaPackRuntimeLoader(
                                runtimeFactory = {
                                    NativeLuaPackRuntime(instructionLimit = instructionLimit)
                                }
                            )
                            .load(archive, activeVariantUid, parsed)
                            .getOrThrow()
                            .close()
                    }
                }
                    .onFailure { error ->
                        add("${file.name}: ${error.message ?: error::class.simpleName}")
                    }
            }
        }
        assertTrue(failures.joinToString(separator = "\n"), failures.isEmpty())
    }

    private companion object {
        const val TAG = "CatalogPackRuntimeTest"
        const val TEST_INSTRUCTION_LIMIT = 2_000_000L
    }
}
