package dev.nattle.waystone.feature.packruntime.data

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveEntry

internal inline fun <T : dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime, R> T.use(
    block: (T) -> R
): R =
    try {
        block(this)
    } finally {
        close()
    }

internal class IosLuaTestArchive(private val files: Map<String, String>) : PackageArchive {
    override val displayName: String = "in-memory.zip"

    override suspend fun listEntries(): List<PackageArchiveEntry> = files.map { (path, source) ->
        PackageArchiveEntry(path, isDirectory = false, sizeBytes = source.length.toLong())
    }

    override suspend fun readText(path: String, variantUid: String?): String? = files[path]

    override suspend fun readBytes(path: String, variantUid: String?): ByteArray? =
        files[path]?.encodeToByteArray()

    override suspend fun exists(path: String, variantUid: String?): Boolean = path in files
}
