package dev.nattle.waystone

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import dev.nattle.packsanity.core.json.JsoncNormalizer
import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.feature.packruntime.data.schema.RawManifest
import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.waystone.core.files.AndroidZipPackageArchive
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.TrackerPackageCatalog
import dev.nattle.waystone.feature.packagecatalog.domain.UniversalTrackerWorldCatalog
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import java.io.File
import java.security.MessageDigest

/** Owns downloaded tracker archives, catalog cache metadata, and the disk budget. */
internal class DownloadedTrackerPackageStore(
    filesDir: File,
    private val githubCachePreferences: SharedPreferences,
    private val savedSession: SavedTrackerSessionStore,
) {
    val directory: File = File(filesDir, "downloaded-packages")
    private val jsoncNormalizer = JsoncNormalizer()

    fun cachedGithubPackage(source: GameTrackerSource): AppFileRef? {
        val path = githubCachePreferences.getString(source.packageId, null) ?: return null
        val file = File(path)
        if (!file.isFile) {
            clearGithubPackage(source)
            return null
        }
        return AppFileRef(
            id = file.name,
            displayName =
                githubCachePreferences.getString("${source.packageId}:display-name", null)
                    ?: file.name,
            platformPath = file.absolutePath,
        )
    }

    fun cacheGithubPackage(source: GameTrackerSource, file: AppFileRef) {
        githubCachePreferences.edit {
            putString(source.packageId, file.platformPath)
                .putString("${source.packageId}:display-name", file.displayName)
        }
    }

    fun clearGithubPackage(source: GameTrackerSource) {
        githubCachePreferences.edit {
            remove(source.packageId).remove("${source.packageId}:display-name")
        }
    }

    fun cachedPackageUpdate(update: PackUpdate): File? =
        directory
            .listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.extension.equals("zip", ignoreCase = true) }
            ?.firstOrNull { file ->
                runCatching { file.sha256() == update.sha256 }.getOrDefault(false)
            }

    fun cachedRepositories(): Set<String> =
        catalogEntries
            .mapNotNull { source -> cachedGithubPackage(source)?.let { source.packageId } }
            .toSet()

    fun downloadedPackages(): List<DownloadedTrackerPackage> {
        val repositoriesByPath =
            catalogEntries
                .mapNotNull { source ->
                    cachedGithubPackage(source)?.platformPath?.let { path ->
                        path to source.packageId
                    }
                }
                .toMap()
        return directory
            .listFiles()
            ?.asSequence()
            ?.filter { it.isFile && it.isTrackerArchive() }
            ?.sortedByDescending(File::lastModified)
            ?.map { file ->
                DownloadedTrackerPackage(
                    id = file.absolutePath,
                    displayName = file.name.substringAfter('-', file.name),
                    sizeBytes = file.length(),
                    repository = repositoriesByPath[file.absolutePath],
                )
            }
            ?.toList()
            .orEmpty()
    }

    fun sourceForPackage(ref: AppFileRef?): GameTrackerSource? {
        val packagePath = ref?.platformPath ?: return null
        return catalogEntries.firstOrNull {
            githubCachePreferences.getString(it.packageId, null) == packagePath
        }
    }

    fun sourceForPackageId(id: String?): GameTrackerSource? = id?.let { sourceId ->
        catalogEntries.firstOrNull { it.packageId == sourceId }
    }

    fun sourceForGameName(gameName: String?, mode: TrackerMode): GameTrackerSource? {
        val catalog =
            if (mode == TrackerMode.UniversalTracker) {
                UniversalTrackerWorldCatalog.entries
            } else {
                TrackerPackageCatalog.entries
            }
        return gameName?.let { name ->
            catalog.firstOrNull { source -> source.gameName.equals(name, ignoreCase = true) }
        }
    }

    fun delete(downloadedPackage: DownloadedTrackerPackage) {
        val canonicalDirectory = directory.canonicalFile
        val target = File(downloadedPackage.id).canonicalFile
        require(target.parentFile == canonicalDirectory && target.isFile) {
            "Downloaded package is no longer available"
        }
        check(target.delete()) { "Could not delete ${downloadedPackage.displayName}" }
        removeGithubCacheMetadata(target.absolutePath)
        Log.i(TAG, "Deleted downloaded pack ${downloadedPackage.displayName}")
    }

    fun trim(protectedFile: File, activePackageRef: AppFileRef?) {
        val protectedPaths =
            setOfNotNull(
                protectedFile.canonicalPath,
                activePackageRef?.platformPath?.let(::File)?.takeIf(File::isFile)?.canonicalPath,
                savedSession
                    .restorePackageRef()
                    ?.platformPath
                    ?.let(::File)
                    ?.takeIf(File::isFile)
                    ?.canonicalPath,
            )
        val cachedFiles =
            directory
                .listFiles()
                ?.filter { it.isFile && it.isTrackerArchive() }
                ?.sortedBy(File::lastModified)
                .orEmpty()
        var totalBytes = cachedFiles.sumOf(File::length)
        cachedFiles.forEach { file ->
            if (totalBytes <= DOWNLOADED_PACK_CACHE_BYTES || file.canonicalPath in protectedPaths) {
                return@forEach
            }
            val fileBytes = file.length()
            if (file.delete()) {
                totalBytes -= fileBytes
                removeGithubCacheMetadata(file.absolutePath)
                Log.i(TAG, "Evicted downloaded pack ${file.name} to enforce cache budget")
            }
        }
        Log.i(TAG, "Downloaded pack cache measured at $totalBytes bytes")
    }

    suspend fun replace(packageUid: String, replacement: File) {
        val replacementPath = replacement.canonicalPath
        directory.listFiles()?.forEach { obsolete ->
            if (
                !obsolete.isFile ||
                    !obsolete.extension.equals("zip", ignoreCase = true) ||
                    obsolete.canonicalPath == replacementPath ||
                    downloadedPackageUid(obsolete) != packageUid
            ) {
                return@forEach
            }
            val obsoleteBytes = obsolete.length()
            if (obsolete.delete()) {
                removeGithubCacheMetadata(obsolete.absolutePath)
                Log.i(
                    TAG,
                    "Replaced downloaded pack ${obsolete.name} (${obsoleteBytes} bytes) for $packageUid",
                )
            }
        }
    }

    suspend fun deduplicate() {
        val savedPackagePath =
            savedSession
                .restorePackageRef()
                ?.platformPath
                ?.let(::File)
                ?.takeIf(File::isFile)
                ?.canonicalPath
        val filesByPackageUid = linkedMapOf<String, MutableList<File>>()
        directory
            .listFiles()
            ?.filter { it.isFile && it.extension.equals("zip", ignoreCase = true) }
            ?.sortedByDescending(File::lastModified)
            ?.forEach { file ->
                downloadedPackageUid(file)?.let { packageUid ->
                    filesByPackageUid.getOrPut(packageUid) { mutableListOf() }.add(file)
                }
            }
        filesByPackageUid.forEach { (packageUid, files) ->
            val retainedPaths = buildSet {
                files.firstOrNull()?.let { add(it.canonicalPath) }
                files
                    .firstOrNull { it.canonicalPath == savedPackagePath }
                    ?.let { add(it.canonicalPath) }
            }
            files
                .filterNot { it.canonicalPath in retainedPaths }
                .forEach { obsolete ->
                    if (obsolete.delete()) {
                        removeGithubCacheMetadata(obsolete.absolutePath)
                        Log.i(
                            TAG,
                            "Removed duplicate downloaded pack ${obsolete.name} for $packageUid",
                        )
                    }
                }
        }
    }

    private fun removeGithubCacheMetadata(path: String) {
        catalogEntries.forEach { source ->
            if (githubCachePreferences.getString(source.packageId, null) == path) {
                clearGithubPackage(source)
            }
        }
    }

    private suspend fun downloadedPackageUid(file: File): String? = runCatching {
        AndroidZipPackageArchive(file).readText("manifest.json", variantUid = null)?.let {
            PopJson.decodeFromString<RawManifest>(jsoncNormalizer.normalize(it).getOrThrow())
                .packageUid
        }
    }
        .onFailure { error ->
            Log.w(TAG, "Could not identify downloaded pack ${file.name} for replacement", error)
        }
        .getOrNull()

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private val catalogEntries: List<GameTrackerSource>
        get() = TrackerPackageCatalog.entries + UniversalTrackerWorldCatalog.entries

    private fun File.isTrackerArchive(): Boolean =
        extension.equals("zip", ignoreCase = true) || extension.equals("apworld", ignoreCase = true)

    private companion object {
        const val TAG = "Waystone"
        const val DOWNLOADED_PACK_CACHE_BYTES = 512L * 1024L * 1024L
    }
}
