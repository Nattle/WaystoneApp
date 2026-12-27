package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.packagecatalog.domain.UniversalTrackerWorldCatalog
import java.io.File

internal fun localArchives(): List<File> =
    discoverLocalCorpusArchives(localPacksDirectory(), ".zip", System.getenv("PACK_CORPUS_FILTER"))

internal fun localApWorldArchives(): List<File> =
    discoverLocalCorpusArchives(
        localPacksDirectory(),
        ".apworld",
        System.getenv("PACK_CORPUS_FILTER"),
    )

internal fun localPacksDirectory(): File =
    System.getenv("PACK_CORPUS_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        ?: findLocalCorpusDirectory(File(".").absoluteFile)

internal fun reportCurrentPack(file: File) {
    System.err.println("Testing pack: ${file.absolutePath}")
    System.err.flush()
}

internal fun LoadedTrackerPackage.activeVariantUid(): String =
    pack.variants.firstOrNull { it.uid == "standard" }?.uid
        ?: pack.variants.firstOrNull()?.uid
        ?: "standard"

internal fun discoverLocalCorpusArchives(
    directory: File,
    extension: String,
    filter: String?,
): List<File> =
    directory
        .listFiles { file -> file.isFile && file.name.endsWith(extension, ignoreCase = true) }
        ?.sortedBy(File::getName)
        ?.filter { file ->
            filter?.takeIf(String::isNotBlank)?.let { file.name.contains(it, ignoreCase = true) }
                ?: true
        }
        .orEmpty()

internal fun findLocalCorpusDirectory(start: File): File =
    generateSequence(start) { it.parentFile }
        .map { File(it, "packs") }
        .firstOrNull(File::isDirectory) ?: File("packs")

/** Emit one completed check per line so the catalog runner can detect interrupted runs. */
internal fun reportCorpusResult(file: File, stage: String, error: Throwable?) {
    val path = System.getenv("PACK_CORPUS_RESULTS") ?: return
    val message =
        error
            ?.let { it.message?.ifBlank { null } ?: it.javaClass.name }
            .orEmpty()
            .replace(Regex("[\\t\\r\\n]+"), " ")
    File(path).appendText("${file.name}\t$stage\t$message\n")
}

// The APWorld inspector checks the release filename against the Python package root.
// Strip only the storage prefix produced by tools/catalog_packs.py for known repositories.
private val worldPrefixes by lazy {
    UniversalTrackerWorldCatalog.entries
        .map { it.repository.replace('/', '-') + "-" }
        .distinct()
        .sortedByDescending { it.length }
}

internal fun worldAssetName(name: String, prefixes: List<String> = worldPrefixes): String {
    val prefix = prefixes.firstOrNull { name.startsWith(it) } ?: return name
    return name.removePrefix(prefix).replaceFirst(Regex("^~[0-9a-f]{12}~"), "")
}

internal fun corpusWorldArchive(file: File): PackageArchive =
    object : PackageArchive by JvmZipPackageArchive(file, stripCommonRoot = false) {
        override val displayName = worldAssetName(file.name)
    }
