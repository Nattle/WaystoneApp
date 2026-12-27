package dev.nattle.waystone

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.waystone.core.files.AndroidFileStore
import dev.nattle.waystone.core.files.AndroidZipPackageArchive
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.PackageReview
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.PackageUpdateRepository
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Coordinates tracker package import, loading, download storage, and update activation. */
internal class AndroidTrackerPackageController(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val fileStore: AndroidFileStore,
    private val savedSession: SavedTrackerSessionStore,
    private val loader: AndroidTrackerPackageLoader,
    private val store: DownloadedTrackerPackageStore,
    private val httpClient: AndroidPackageHttpClient,
    private val onPackageUpdated: () -> Unit,
) {
    var onPackageLoadProgress: (PackageLoadProgress) -> Unit = {}

    var cachedPackageRepositories by mutableStateOf(emptySet<String>())
        private set

    var downloadedPackages by mutableStateOf(emptyList<DownloadedTrackerPackage>())
        private set

    val currentPackageRef: AppFileRef?
        get() = loader.currentPackageRef

    val currentLoadedPackage: LoadedTrackerPackage?
        get() = loader.currentLoadedPackage

    val updateRepository: PackageUpdateRepository =
        object : PackageUpdateRepository {
            override val isAvailable = true

            override fun isHostTrusted(host: String): Boolean = httpClient.isHostTrusted(host)

            override fun trustHost(host: String) = httpClient.trustHost(host)

            override suspend fun checkForUpdate(pack: TrackerPack): Result<PackUpdate?> =
                httpClient.checkForPackageUpdate(pack).map { update ->
                    update?.copy(isDownloaded = store.cachedPackageUpdate(update) != null)
                }

            override suspend fun downloadUpdate(
                update: PackUpdate
            ): Result<ImportedTrackerPackage> =
                downloadPackageUpdate(update).onSuccess { importedPackage ->
                    savedSession.savePackage(
                        importedPackage.file,
                        importedPackage.selectedVariantUid,
                    )
                    onPackageUpdated()
                    Log.i(
                        TAG,
                        "Tracker update activated: ${update.packageUid} ${update.availableVersion}",
                    )
                }
        }

    fun refreshInventory() {
        val refreshedRepositories = store.cachedRepositories()
        if (refreshedRepositories != cachedPackageRepositories) {
            cachedPackageRepositories = refreshedRepositories
            Log.i(
                TAG,
                "Tracker catalog cache order refreshed for ${refreshedRepositories.size} repositories",
            )
        }
        val refreshedPackages = store.downloadedPackages()
        if (refreshedPackages != downloadedPackages) {
            downloadedPackages = refreshedPackages
            Log.i(
                TAG,
                "Downloaded pack cache: ${refreshedPackages.size} files, ${refreshedPackages.sumOf { it.sizeBytes }} bytes",
            )
        }
    }

    suspend fun deduplicateDownloads() {
        withContext(Dispatchers.IO) { store.deduplicate() }
        refreshInventory()
    }

    suspend fun importPackage(uri: Uri): Result<ImportedTrackerPackage> = runCatching {
        contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        val source =
            AppFileRef(
                id = uri.toString(),
                displayName =
                    uri.documentDisplayName()
                        ?: uri.lastPathSegment?.substringAfterLast('/')
                        ?: "tracker.zip",
                platformPath = uri.toString(),
            )
        onPackageLoadProgress(PackageLoadProgress("Copying tracker package"))
        val copiedFile =
            fileStore
                .copyImportedPackage(source) { copiedBytes, totalBytes ->
                    val detail =
                        totalBytes
                            ?.takeIf { it > 0L }
                            ?.let { "${copiedBytes.toMegabytes()}/${it.toMegabytes()} MB" }
                    onPackageLoadProgress(PackageLoadProgress("Copying tracker package", detail))
                }
                .getOrThrow()
        attachCachedMapPack(loader.load(copiedFile, onProgress = onPackageLoadProgress))
    }

    private fun Long.toMegabytes(): Long = (this + BYTES_PER_MEGABYTE - 1) / BYTES_PER_MEGABYTE

    suspend fun restorePackage(
        ref: AppFileRef,
        selectedVariantUid: String?,
    ): Result<ImportedTrackerPackage> = runCatching {
        attachCachedMapPack(
            loader.load(
                ref,
                selectedVariantUid = selectedVariantUid,
                onProgress = onPackageLoadProgress,
            )
        )
    }

    suspend fun selectVariant(uid: String): Result<ImportedTrackerPackage> {
        val ref =
            loader.currentPackageRef
                ?: savedSession.restorePackageRef()
                ?: return Result.failure(IllegalStateException("No tracker package is loaded"))
        return runCatching {
            attachCachedMapPack(
                loader.load(ref, selectedVariantUid = uid, onProgress = onPackageLoadProgress)
            )
        }
    }

    suspend fun downloadLatestGithubPackage(
        source: GameTrackerSource
    ): Result<ImportedTrackerPackage> =
        withContext(Dispatchers.IO) {
            source.bundledAssetName?.let { assetName ->
                val path = bundledApWorld(context, assetName)
                Log.i(TAG, "Opening bundled tracker package $assetName")
                return@withContext runCatching {
                    attachCachedMapPack(
                        loader.load(
                            AppFileRef(assetName, assetName, path.absolutePath),
                            onProgress = onPackageLoadProgress,
                        )
                    )
                }
            }
            if (source.unavailableReason != null) {
                Log.w(TAG, "Blocked unsupported tracker download for ${source.repository}")
            }
            require(source.unavailableReason == null) {
                "${source.gameName} is not currently supported: ${source.unavailableReason}"
            }
            store.cachedGithubPackage(source)?.let { cachedFile ->
                Log.i(
                    TAG,
                    "Loading cached GitHub tracker for ${source.repository}: ${cachedFile.displayName}",
                )
                return@withContext runCatching {
                    attachCachedMapPack(loader.load(cachedFile, onProgress = onPackageLoadProgress))
                        .also { importedPackage ->
                            store.replace(
                                packageUid = importedPackage.loadedPackage.pack.uid,
                                replacement = File(requireNotNull(cachedFile.platformPath)),
                            )
                        }
                }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        Log.w(
                            TAG,
                            "Cached GitHub tracker import failed for ${source.repository}; retaining download",
                            error,
                        )
                    }
            }
            httpClient
                .downloadLatestGithubPackage(source, store.directory)
                .mapCatchingPreservingCancellation { download ->
                    store.trim(download.file, loader.currentPackageRef)
                    val fileRef =
                        AppFileRef(
                            download.file.name,
                            download.displayName,
                            download.file.absolutePath,
                        )
                    // Keep the archive available even when parsing or loading it fails.
                    store.cacheGithubPackage(source, fileRef)
                    val importedPackage =
                        attachCachedMapPack(
                            loader.load(fileRef, onProgress = onPackageLoadProgress)
                        )
                    store.replace(
                        packageUid = importedPackage.loadedPackage.pack.uid,
                        replacement = download.file,
                    )
                    importedPackage
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.e(TAG, "Tracker download failed for ${source.repository}", error)
                }
        }

    suspend fun review(source: GameTrackerSource): PackageReview =
        source.bundledAssetName?.let {
            withContext(Dispatchers.IO) {
                PackageReview(
                    source,
                    runCatching {
                        context.assets
                            .open("modules/notices/Archipelago-MIT.txt")
                            .bufferedReader()
                            .use { reader -> reader.readText() }
                    },
                )
            }
        } ?: httpClient.review(source)

    suspend fun loadMapImage(path: String): Result<ByteArray> = runCatching {
        if (path.startsWith("external-pack/")) {
            val game = currentLoadedPackage?.pack?.gameName
            val source =
                store.sourceForGameName(game, TrackerMode.PopTracker)
                    ?: error("No companion map pack is available for $game")
            val file =
                store.cachedGithubPackage(source)?.platformPath?.let(::File)
                    ?: error("The companion map pack is not installed")
            AndroidZipPackageArchive(file).readBytes(path.removePrefix("external-pack/"))
                ?: error("Missing companion map image: $path")
        } else {
            loader.loadMapImage(path, savedSession.restorePackageRef())
        }
    }

    private fun attachCachedMapPack(imported: ImportedTrackerPackage): ImportedTrackerPackage {
        val world = imported.universalTrackerWorld ?: return imported
        val source =
            store.sourceForGameName(world.manifest?.game, TrackerMode.PopTracker) ?: return imported
        val path = store.cachedGithubPackage(source)?.platformPath ?: return imported
        return imported.copy(universalTrackerWorld = world.copy(externalMapPackPath = path))
    }

    suspend fun deleteDownloadedPackage(downloadedPackage: DownloadedTrackerPackage) {
        withContext(Dispatchers.IO) { store.delete(downloadedPackage) }
        loader.clearImageCache()
        refreshInventory()
    }

    fun sourceForCurrentPackage(): GameTrackerSource? =
        store.sourceForPackage(loader.currentPackageRef)

    fun sourceForPackageId(id: String?): GameTrackerSource? = store.sourceForPackageId(id)

    fun sourceForPackage(ref: AppFileRef?): GameTrackerSource? = store.sourceForPackage(ref)

    fun sourceForGameName(gameName: String?, mode: TrackerMode): GameTrackerSource? =
        store.sourceForGameName(gameName, mode)

    fun clearLoadedPackage() {
        loader.clear()
    }

    fun close() {
        httpClient.close()
    }

    private suspend fun downloadPackageUpdate(update: PackUpdate): Result<ImportedTrackerPackage> =
        withContext(Dispatchers.IO) {
            store.cachedPackageUpdate(update)?.let { cachedFile ->
                Log.i(
                    TAG,
                    "Applying cached tracker update ${update.packageUid} ${update.availableVersion}",
                )
                return@withContext runCatching {
                    loader
                        .load(
                            fileRef =
                                AppFileRef(
                                    cachedFile.name,
                                    cachedFile.name,
                                    cachedFile.absolutePath,
                                ),
                            expectedPackageUid = update.packageUid,
                            expectedPackageVersion = update.availableVersion,
                            onProgress = onPackageLoadProgress,
                        )
                        .also {
                            store.replace(
                                packageUid = update.packageUid,
                                replacement = cachedFile,
                            )
                        }
                }
                    .rethrowCancellation()
                    .onFailure { error ->
                        Log.e(
                            TAG,
                            "Cached tracker update failed for ${update.packageUid}",
                            error,
                        )
                    }
            }
            httpClient
                .downloadPackageUpdate(update, store.directory)
                .mapCatchingPreservingCancellation { download ->
                    try {
                        store.trim(download.file, loader.currentPackageRef)
                        loader
                            .load(
                                fileRef =
                                    AppFileRef(
                                        download.file.name,
                                        download.displayName,
                                        download.file.absolutePath,
                                    ),
                                expectedPackageUid = update.packageUid,
                                expectedPackageVersion = update.availableVersion,
                                onProgress = onPackageLoadProgress,
                            )
                            .also {
                                store.replace(
                                    packageUid = update.packageUid,
                                    replacement = download.file,
                                )
                            }
                    } catch (error: Throwable) {
                        download.file.delete()
                        throw error
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.e(TAG, "Tracker update download failed for ${update.packageUid}", error)
                }
        }

    private fun Uri.documentDisplayName(): String? =
        contentResolver
            .query(this, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameColumn >= 0 && cursor.moveToFirst()) cursor.getString(nameColumn) else null
            }
            ?.takeIf(String::isNotBlank)

    private companion object {
        const val TAG = "Waystone"
        const val BYTES_PER_MEGABYTE = 1024L * 1024L
    }
}

private inline fun <T, R> Result<T>.mapCatchingPreservingCancellation(
    transform: (T) -> R
): Result<R> =
    fold(
        onSuccess = { value ->
            try {
                Result.success(transform(value))
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                Result.failure(error)
            }
        },
        onFailure = { error ->
            if (error is CancellationException) throw error
            Result.failure(error)
        },
    )

private fun <T> Result<T>.rethrowCancellation(): Result<T> = onFailure { error ->
    if (error is CancellationException) throw error
}
