package dev.nattle.waystone.core.files

import dev.nattle.packsanity.feature.packageimport.data.PackagePathSanitizer
import dev.nattle.packsanity.feature.packageimport.data.VariantFileResolver
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** Read-only directory-pack adapter for PopTracker-style user overrides on iOS. */
class IosDirectoryPackageArchive(rootPath: String) : PackageArchive {
    private val root: Path = rootPath.toPath()
    private val entryIndex: EntryIndex by lazy { buildEntryIndex() }

    init {
        require(FileSystem.SYSTEM.metadata(root).isDirectory) {
            "Tracker package directory does not exist: $rootPath"
        }
    }

    override val displayName: String = root.name

    override suspend fun listEntries(): List<PackageArchiveEntry> = entryIndex.entries

    override suspend fun readText(path: String, variantUid: String?): String? =
        readBytes(path, variantUid)?.decodeToString()

    override suspend fun readBytes(path: String, variantUid: String?): ByteArray? {
        val resolved = entryIndex.resolver.resolve(path, variantUid) ?: return null
        val file = entryIndex.pathsByNormalizedPath[resolved] ?: return null
        val size = FileSystem.SYSTEM.metadata(file).size ?: return null
        PackageArchiveSafety.requireSafeEntrySize(size)
        return FileSystem.SYSTEM.read(file) { readByteArray() }
    }

    override suspend fun exists(path: String, variantUid: String?): Boolean =
        entryIndex.resolver.resolve(path, variantUid) != null

    private fun buildEntryIndex(): EntryIndex {
        val rootPrefix = root.toString().trimEnd('/') + "/"
        val indexedPaths =
            FileSystem.SYSTEM.listRecursively(root)
                .mapNotNull { path ->
                    val metadata = FileSystem.SYSTEM.metadata(path)
                    if (metadata.isDirectory) {
                        null
                    } else {
                        path.toString().removePrefix(rootPrefix).let { rawPath -> rawPath to path }
                    }
                }
                .toList()
        val stripped = PackagePathSanitizer().stripCommonRoot(indexedPaths.map { it.first })
        val pathsByNormalizedPath =
            indexedPaths
                .mapNotNull { (rawPath, path) ->
                    stripped[rawPath]?.let { normalized -> normalized to path }
                }
                .toMap()
        val entries = pathsByNormalizedPath.map { (normalizedPath, path) ->
            PackageArchiveEntry(
                normalizedPath = normalizedPath,
                isDirectory = false,
                sizeBytes = FileSystem.SYSTEM.metadata(path).size,
            )
        }
        PackageArchiveSafety.requireSafeEntries(entries, entries.sumOf { it.sizeBytes ?: 0L })
        return EntryIndex(
            entries = entries.sortedBy { it.normalizedPath },
            pathsByNormalizedPath = pathsByNormalizedPath,
            resolver = VariantFileResolver(pathsByNormalizedPath.keys),
        )
    }

    private data class EntryIndex(
        val entries: List<PackageArchiveEntry>,
        val pathsByNormalizedPath: Map<String, Path>,
        val resolver: VariantFileResolver,
    )
}
