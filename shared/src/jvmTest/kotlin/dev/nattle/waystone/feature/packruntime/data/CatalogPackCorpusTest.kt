package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.waystone.core.files.JvmZipPackageArchive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Manual corpus check for the archives selected by the catalog downloader.
 *
 * Run with `PACK_CORPUS_DIR=/path/to/downloads ./gradlew :shared:jvmTest --tests
 * '*CatalogPackCorpusTest'`.
 */
class CatalogPackCorpusTest {
    @Test
    fun everyDownloadedCatalogPackParsesUsingItsActiveVariant() = runTest {
        val directory = System.getenv("PACK_CORPUS_DIR")?.let(::File) ?: return@runTest
        val excludedArchives =
            System.getenv("PACK_CORPUS_EXCLUDED_ARCHIVES")
                ?.split(',')
                ?.map(String::trim)
                ?.filter(String::isNotEmpty)
                ?.toSet()
                .orEmpty()
        val archives =
            directory
                .listFiles { file ->
                    file.name.endsWith(".zip", ignoreCase = true) && file.name !in excludedArchives
                }
                ?.sortedBy { it.getName() }
                .orEmpty()
        assertTrue(
            archives.isNotEmpty(),
            "No catalog archives found in ${directory.getAbsolutePath()}",
        )

        val failures = buildList {
            archives.forEach { file ->
                val archive = JvmZipPackageArchive(file)
                runCatching {
                    val manifest = createWaystonePackParser().load(archive).getOrThrow()
                    val activeVariantUid =
                        manifest.pack.variants.firstOrNull { it.uid == "standard" }?.uid
                            ?: manifest.pack.variants.firstOrNull()?.uid
                            ?: "standard"
                    createWaystonePackParser()
                        .load(archive, variantUid = activeVariantUid)
                        .getOrThrow()
                }
                    .onFailure { error ->
                        add("${file.getName()}: ${error.message ?: error::class.simpleName}")
                    }
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString(separator = "\n"))
    }
}
