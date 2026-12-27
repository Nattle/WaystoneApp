package dev.nattle.waystone.core.files

import dev.nattle.packsanity.feature.packageimport.data.PackagePathSanitizer
import dev.nattle.packsanity.feature.packageimport.data.VariantFileResolver
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.openZip

class IosZipPackageArchive(
    private val filePath: String,
    override val displayName: String = filePath.substringAfterLast('/'),
    private val stripCommonRoot: Boolean = true,
) : PackageArchive {
    private val zipFileSystem: FileSystem by lazy { FileSystem.SYSTEM.openZip(filePath.toPath()) }
    private val entryIndex: EntryIndex by lazy { buildEntryIndex() }

    override suspend fun listEntries(): List<PackageArchiveEntry> = entryIndex.entries

    override suspend fun readText(path: String, variantUid: String?): String? =
        readBytes(path, variantUid)?.decodeToString()

    override suspend fun readBytes(path: String, variantUid: String?): ByteArray? {
        val resolved = entryIndex.resolver.resolve(path, variantUid) ?: return null
        val rawPath = entryIndex.rawPathByNormalizedPath[resolved] ?: return null
        val size = zipFileSystem.metadata(rawPath).size ?: return null
        PackageArchiveSafety.requireSafeEntrySize(size)
        return zipFileSystem.read(rawPath) { readByteArray() }
    }

    override suspend fun exists(path: String, variantUid: String?): Boolean =
        entryIndex.resolver.resolve(path, variantUid) != null

    private fun buildEntryIndex(): EntryIndex {
        val indexedPaths =
            zipFileSystem
                .listRecursively(ROOT)
                .map { path ->
                    val metadata = zipFileSystem.metadata(path)
                    val normalizedPath = path.normalizedZipPath()
                    IndexedPath(
                        path = path,
                        rawName = if (metadata.isDirectory) "$normalizedPath/" else normalizedPath,
                        isDirectory = metadata.isDirectory,
                        sizeBytes = metadata.size,
                    )
                }
                .toList()
        val rawNames = indexedPaths.map(IndexedPath::rawName)
        PackageArchiveSafety.requireSafeEntries(
            indexedPaths.map {
                PackageArchiveEntry(
                    normalizedPath = it.rawName,
                    isDirectory = it.isDirectory,
                    sizeBytes = it.sizeBytes,
                )
            },
            requireNotNull(FileSystem.SYSTEM.metadata(filePath.toPath()).size) {
                "Tracker archive has an unknown size"
            },
        )
        val sanitizer = PackagePathSanitizer()
        val stripped =
            if (stripCommonRoot) sanitizer.stripCommonRoot(rawNames)
            else
                rawNames
                    .mapNotNull { raw ->
                        sanitizer.sanitize(raw.removeSuffix("/")).getOrNull()?.let { raw to it }
                    }
                    .toMap()
        val pathsByRawName = indexedPaths.associate { it.rawName to it.path }
        return EntryIndex(
            entries =
                indexedPaths.mapNotNull { indexedPath ->
                    val normalized = stripped[indexedPath.rawName] ?: return@mapNotNull null
                    PackageArchiveEntry(
                        normalizedPath = normalized,
                        isDirectory = indexedPath.isDirectory,
                        sizeBytes = indexedPath.sizeBytes,
                    )
                },
            rawPathByNormalizedPath =
                stripped.entries.associate { (raw, normalized) ->
                    normalized to pathsByRawName.getValue(raw)
                },
            resolver = VariantFileResolver(stripped.values.toSet()),
        )
    }

    private fun Path.normalizedZipPath(): String = toString().removePrefix("/")

    private data class IndexedPath(
        val path: Path,
        val rawName: String,
        val isDirectory: Boolean,
        val sizeBytes: Long?,
    )

    private data class EntryIndex(
        val entries: List<PackageArchiveEntry>,
        val rawPathByNormalizedPath: Map<String, Path>,
        val resolver: VariantFileResolver,
    )

    private companion object {
        val ROOT = "/".toPath()
    }
}
