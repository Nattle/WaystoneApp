package dev.nattle.waystone.core.files

import dev.nattle.packsanity.feature.packageimport.data.PackagePathSanitizer
import dev.nattle.packsanity.feature.packageimport.data.VariantFileResolver
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Read-only directory-pack adapter, primarily for local pack development and user overrides. */
class AndroidDirectoryPackageArchive(private val root: File) : PackageArchive {
    private val entryIndex: EntryIndex by lazy { buildEntryIndex() }

    init {
        require(root.isDirectory) { "Tracker package directory does not exist: $root" }
    }

    override val displayName: String = root.name

    override suspend fun listEntries(): List<PackageArchiveEntry> =
        withContext(Dispatchers.IO) { entryIndex.entries }

    override suspend fun readText(path: String, variantUid: String?): String? =
        readBytes(path, variantUid)?.decodeToString()

    override suspend fun readBytes(path: String, variantUid: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            val resolved = entryIndex.resolver.resolve(path, variantUid) ?: return@withContext null
            val file = entryIndex.filesByNormalizedPath[resolved] ?: return@withContext null
            PackageArchiveSafety.requireSafeEntrySize(file.length())
            file.readBytes()
        }

    override suspend fun exists(path: String, variantUid: String?): Boolean =
        withContext(Dispatchers.IO) { entryIndex.resolver.resolve(path, variantUid) != null }

    private fun buildEntryIndex(): EntryIndex {
        val sanitizer = PackagePathSanitizer()
        val files = root.walkTopDown().filter(File::isFile).toList()
        val rawPaths = files.map { it.relativeTo(root).invariantSeparatorsPath }
        val stripped = sanitizer.stripCommonRoot(rawPaths)
        val indexed =
            files
                .mapNotNull { file ->
                    val raw = file.relativeTo(root).invariantSeparatorsPath
                    stripped[raw]?.let { normalized -> normalized to file }
                }
                .toMap()
        val entries = indexed.map { (path, file) ->
            PackageArchiveEntry(path, isDirectory = false, sizeBytes = file.length())
        }
        PackageArchiveSafety.requireSafeEntries(entries, entries.sumOf { it.sizeBytes ?: 0L })
        return EntryIndex(
            entries.sortedBy { it.normalizedPath },
            indexed,
            VariantFileResolver(indexed.keys),
        )
    }

    private data class EntryIndex(
        val entries: List<PackageArchiveEntry>,
        val filesByNormalizedPath: Map<String, File>,
        val resolver: VariantFileResolver,
    )
}
