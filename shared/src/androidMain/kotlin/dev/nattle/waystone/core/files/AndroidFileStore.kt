package dev.nattle.waystone.core.files

import android.content.Context
import android.provider.OpenableColumns
import androidx.core.net.toUri
import dev.nattle.packsanity.feature.packageimport.data.PackagePathSanitizer
import dev.nattle.packsanity.feature.packageimport.data.VariantFileResolver
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidFileStore(private val context: Context) : PlatformFileStore {
    val userOverrideRoot: File
        get() = File(context.filesDir, "user-override").apply { mkdirs() }

    override suspend fun copyImportedPackage(source: AppFileRef): Result<AppFileRef> =
        copyImportedPackage(source) { _, _ -> }

    suspend fun copyImportedPackage(
        source: AppFileRef,
        onBytesCopied: (copiedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<AppFileRef> = runCatching {
        val uri = (source.platformPath ?: error("Missing Android package URI")).toUri()
        withContext(Dispatchers.IO) {
            val totalBytes = runCatching {
                context.contentResolver
                    .query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeColumn >= 0 && cursor.moveToFirst()) {
                            cursor.getLong(sizeColumn).takeIf { it >= 0L }
                        } else {
                            null
                        }
                    }
            }
                .getOrNull()
            val importDir = File(context.filesDir, "imported-packages").apply { mkdirs() }
            val displayName =
                source.displayName.ifBlank { "tracker-${System.currentTimeMillis()}.zip" }
            val target =
                File(
                    importDir,
                    "${System.currentTimeMillis()}-${displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")}",
                )
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open imported package" }
                try {
                    target.outputStream().use { output ->
                        input.copyToLimited(
                            output = output,
                            maxBytes = PackageArchiveSafety.maxCompressedArchiveBytes,
                            totalBytes = totalBytes,
                            onBytesCopied = onBytesCopied,
                        )
                    }
                } catch (error: Throwable) {
                    target.delete()
                    throw error
                }
            }
            AppFileRef(
                id = target.name,
                displayName = displayName,
                platformPath = target.absolutePath,
            )
        }
    }
}

class AndroidZipPackageArchive(
    private val file: File,
    override val displayName: String = file.name,
    private val stripCommonRoot: Boolean = true,
) : PackageArchive {
    private val sanitizer = PackagePathSanitizer()
    private val entryIndex: EntryIndex by lazy { buildEntryIndex() }

    override suspend fun listEntries(): List<PackageArchiveEntry> =
        withContext(Dispatchers.IO) { entryIndex.entries }

    override suspend fun readText(path: String, variantUid: String?): String? =
        readBytes(path, variantUid)?.decodeToString()

    override suspend fun readBytes(path: String, variantUid: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            ZipFile(file).use { zip ->
                val resolved =
                    entryIndex.resolver.resolve(path, variantUid) ?: return@withContext null
                val entry =
                    zip.getEntry(
                        entryIndex.rawPathByNormalizedPath[resolved] ?: return@withContext null
                    ) ?: return@withContext null
                PackageArchiveSafety.requireSafeEntrySize(entry.size)
                zip.getInputStream(entry).use {
                    it.readBytesLimited(PackageArchiveSafety.maxEntryBytes)
                }
            }
        }

    override suspend fun exists(path: String, variantUid: String?): Boolean =
        withContext(Dispatchers.IO) { entryIndex.resolver.resolve(path, variantUid) != null }

    private fun buildEntryIndex(): EntryIndex =
        ZipFile(file).use { zip ->
            val rawEntries =
                zip.entries()
                    .asSequence()
                    .map { entry ->
                        PackageArchiveEntry(
                            normalizedPath = entry.name,
                            isDirectory = entry.isDirectory,
                            sizeBytes = entry.size.takeIf { it >= 0 },
                            compressedSizeBytes = entry.compressedSize.takeIf { it >= 0 },
                        )
                    }
                    .toList()
            PackageArchiveSafety.requireSafeEntries(rawEntries, file.length())
            val rawNames = rawEntries.map(PackageArchiveEntry::normalizedPath)
            val stripped =
                if (stripCommonRoot) sanitizer.stripCommonRoot(rawNames)
                else
                    rawNames
                        .mapNotNull { raw ->
                            sanitizer.sanitize(raw.removeSuffix("/")).getOrNull()?.let { raw to it }
                        }
                        .toMap()
            EntryIndex(
                entries =
                    zip.entries()
                        .asSequence()
                        .mapNotNull { entry ->
                            val normalized = stripped[entry.name] ?: return@mapNotNull null
                            PackageArchiveEntry(
                                normalizedPath = normalized,
                                isDirectory = entry.isDirectory,
                                sizeBytes = entry.size.takeIf { it >= 0 },
                                compressedSizeBytes = entry.compressedSize.takeIf { it >= 0 },
                            )
                        }
                        .toList(),
                rawPathByNormalizedPath =
                    stripped.entries.associate { (raw, normalized) -> normalized to raw },
                resolver = VariantFileResolver(stripped.values.toSet()),
            )
        }

    private data class EntryIndex(
        val entries: List<PackageArchiveEntry>,
        val rawPathByNormalizedPath: Map<String, String>,
        val resolver: VariantFileResolver,
    )
}

private fun InputStream.copyToLimited(
    output: java.io.OutputStream,
    maxBytes: Long,
    totalBytes: Long? = null,
    onBytesCopied: (copiedBytes: Long, totalBytes: Long?) -> Unit = { _, _ -> },
) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        val previousCopied = copied
        copied += count
        require(copied <= maxBytes) { "Tracker archive is too large" }
        output.write(buffer, 0, count)
        if (copied / PROGRESS_INTERVAL_BYTES != previousCopied / PROGRESS_INTERVAL_BYTES) {
            onBytesCopied(copied, totalBytes)
        }
    }
    onBytesCopied(copied, totalBytes)
}

private const val PROGRESS_INTERVAL_BYTES = 1024L * 1024L

private fun InputStream.readBytesLimited(maxBytes: Long): ByteArray {
    val output = ByteArrayOutputStream()
    copyToLimited(output, maxBytes)
    return output.toByteArray()
}
