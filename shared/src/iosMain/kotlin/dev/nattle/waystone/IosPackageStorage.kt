package dev.nattle.waystone

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.IosDirectoryPackageArchive
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.TrackerPackageCatalog
import dev.nattle.waystone.feature.packagecatalog.domain.UniversalTrackerWorldCatalog
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import io.ktor.client.request.get
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSLog
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToFile

internal class IosPackageStorage {
    fun copyIntoAppStorage(sourceUrl: NSURL, displayName: String): String {
        val hasSecurityAccess = sourceUrl.startAccessingSecurityScopedResource()
        try {
            val sourcePath = requireNotNull(sourceUrl.path) { "Could not locate selected package" }
            val sourceSize = FileSystem.SYSTEM.metadata(sourcePath.toPath()).size
            PackageArchiveSafety.requireCompressedArchiveSize(
                requireNotNull(sourceSize) { "Could not determine selected package size" }
            )
            val data =
                NSData.dataWithContentsOfURL(sourceUrl) ?: error("Could not read selected package")
            val documentsDirectory =
                NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
                    .first() as String
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetPath =
                "$documentsDirectory/imported-packages/${kotlin.time.Clock.System.now().toEpochMilliseconds()}-$safeName"
            FileSystem.SYSTEM.createDirectories("$documentsDirectory/imported-packages".toPath())
            check(data.writeToFile(targetPath, atomically = true)) {
                "Could not copy selected package into app storage"
            }
            return targetPath
        } finally {
            if (hasSecurityAccess) sourceUrl.stopAccessingSecurityScopedResource()
        }
    }

    fun userOverrideArchive(packageUid: String): IosDirectoryPackageArchive? {
        val overridePath = "${documentsDirectory()}/user-override/$packageUid".toPath()
        return if (
            FileSystem.SYSTEM.exists(overridePath) &&
                FileSystem.SYSTEM.metadata(overridePath).isDirectory
        ) {
            IosDirectoryPackageArchive(overridePath.toString())
        } else {
            null
        }
    }

    private fun documentsDirectory(): String =
        NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first()
            as String

    fun cachedGithubRepositories(): Set<String> =
        catalogEntries
            .mapNotNull { source -> cachedGithubPackage(source)?.let { source.packageId } }
            .toSet()

    fun sourceForPackage(ref: AppFileRef?): GameTrackerSource? =
        ref?.platformPath?.let { path ->
            catalogEntries.firstOrNull { source ->
                cachedGithubPackage(source)?.platformPath == path
            }
        }

    fun sourceForPackageId(id: String?): GameTrackerSource? = id?.let { sourceId ->
        catalogEntries.firstOrNull { it.packageId == sourceId }
    }

    fun sourceForGameName(gameName: String?, mode: TrackerMode): GameTrackerSource? {
        val catalog =
            if (mode == TrackerMode.UniversalTracker) UniversalTrackerWorldCatalog.entries
            else TrackerPackageCatalog.entries
        return gameName?.let { name ->
            catalog.firstOrNull { source -> source.gameName.equals(name, ignoreCase = true) }
        }
    }

    fun downloadedPackages(): List<DownloadedTrackerPackage> {
        val repositoriesByPath =
            catalogEntries
                .mapNotNull { source ->
                    cachedGithubPackage(source)?.platformPath?.let { path ->
                        path to source.packageId
                    }
                }
                .toMap()
        val directory = downloadedPackagesDirectory()
        if (!FileSystem.SYSTEM.exists(directory)) return emptyList()
        return FileSystem.SYSTEM.list(directory)
            .asSequence()
            .filter { path ->
                path.name.isTrackerArchiveName() && FileSystem.SYSTEM.metadata(path).isRegularFile
            }
            // Downloaded names start with a timestamp, so this remains stable without relying on
            // filesystem-specific modification-date support.
            .sortedByDescending { it.name }
            .map { path ->
                DownloadedTrackerPackage(
                    id = path.toString(),
                    displayName = path.name.substringAfter('-', path.name),
                    sizeBytes = FileSystem.SYSTEM.metadata(path).size ?: 0L,
                    repository = repositoriesByPath[path.toString()],
                )
            }
            .toList()
    }

    fun deleteDownloadedPackage(downloadedPackage: DownloadedTrackerPackage) {
        val directory = downloadedPackagesDirectory()
        val target = downloadedPackage.id.toPath()
        require(
            target.parent == directory &&
                target.name.isTrackerArchiveName() &&
                FileSystem.SYSTEM.exists(target)
        ) {
            "Downloaded package is no longer available"
        }
        FileSystem.SYSTEM.delete(target)
        catalogEntries
            .filter { source -> cachedGithubPackage(source)?.platformPath == target.toString() }
            .forEach(::clearCachedGithubPackage)
        NSLog("Waystone: deleted downloaded pack ${downloadedPackage.displayName}")
    }

    fun cachedGithubPackage(source: GameTrackerSource): AppFileRef? {
        val path =
            platform.Foundation.NSUserDefaults.standardUserDefaults.stringForKey(
                cachePathKey(source)
            ) ?: return null
        if (!FileSystem.SYSTEM.exists(path.toPath())) {
            clearCachedGithubPackage(source)
            return null
        }
        return AppFileRef(
            id = path.substringAfterLast('/'),
            displayName =
                platform.Foundation.NSUserDefaults.standardUserDefaults.stringForKey(
                    cacheDisplayNameKey(source)
                ) ?: path.substringAfterLast('/'),
            platformPath = path,
        )
    }

    fun cacheGithubPackage(source: GameTrackerSource, path: String, displayName: String) {
        platform.Foundation.NSUserDefaults.standardUserDefaults.apply {
            setObject(path, forKey = cachePathKey(source))
            setObject(displayName, forKey = cacheDisplayNameKey(source))
        }
    }

    fun clearCachedGithubPackage(source: GameTrackerSource) {
        platform.Foundation.NSUserDefaults.standardUserDefaults.apply {
            removeObjectForKey(cachePathKey(source))
            removeObjectForKey(cacheDisplayNameKey(source))
        }
    }

    fun saveDownloadedPackage(displayName: String, data: ByteArray): String {
        val documentsDirectory =
            NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first()
                as String
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val directory = downloadedPackagesDirectory()
        FileSystem.SYSTEM.createDirectories(directory)
        val target = directory / "${kotlin.time.Clock.System.now().toEpochMilliseconds()}-$safeName"
        FileSystem.SYSTEM.write(target) { write(data) }
        return target.toString()
    }

    private fun cachePathKey(source: GameTrackerSource) = "github-download:${source.packageId}:path"

    private fun cacheDisplayNameKey(source: GameTrackerSource) =
        "github-download:${source.packageId}:display-name"

    private fun downloadedPackagesDirectory() =
        "${documentsDirectory()}/downloaded-packages".toPath()

    private fun String.isTrackerArchiveName(): Boolean =
        endsWith(".zip", ignoreCase = true) || endsWith(".apworld", ignoreCase = true)

    private val catalogEntries: List<GameTrackerSource>
        get() = TrackerPackageCatalog.entries + UniversalTrackerWorldCatalog.entries
}
