package dev.nattle.waystone

import dev.nattle.packsanity.feature.packageimport.data.OverlayPackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.domain.PackCompatibility
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.packruntime.domain.model.defaultVariantUid
import dev.nattle.packsanity.feature.universaltracker.data.InspectionResult
import dev.nattle.packsanity.feature.universaltracker.data.UniversalTrackerApWorldInspector
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.packsanity.runtime.IosLuaPackRuntime
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.IosZipPackageArchive
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import kotlin.time.TimeSource
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.newFixedThreadPoolContext
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSLog
import platform.Foundation.NSURL
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.platform_error_package_not_loaded

@OptIn(DelicateCoroutinesApi::class)
internal class IosPackageLoader {
    // Keep large ZIP reads off the queue shared by the tracker and WebSocket client.
    private val mapImageDispatcher = newFixedThreadPoolContext(1, "WaystoneMapImage")
    private val parser = createWaystonePackParser()
    var onPackageLoadProgress: (PackageLoadProgress) -> Unit = {}
    private val storage = IosPackageStorage()
    private val githubDownloads = IosGithubPackageDownloader(storage)
    private var currentArchive: PackageArchive? = null
    private var currentFile: AppFileRef? = null
    private var currentVariantUid = "standard"
    var currentLoadedPackage: LoadedTrackerPackage? = null
        private set

    var currentCatalogSource: GameTrackerSource? = null
        private set

    suspend fun review(source: GameTrackerSource) = githubDownloads.review(source)

    suspend fun downloadLatestGithubPackage(
        source: GameTrackerSource
    ): Result<ImportedTrackerPackage> =
        githubDownloads.downloadLatestGithubPackage(source) { url, catalogSource, copy, displayName
            ->
            importPackage(
                url,
                catalogSource,
                copyToAppStorage = copy,
                displayNameHint = displayName,
            )
        }

    suspend fun importPackage(sourceUrl: NSURL): Result<ImportedTrackerPackage> =
        importPackage(sourceUrl, catalogSource = null)

    suspend fun restorePackage(
        file: AppFileRef,
        selectedVariantUid: String?,
        source: GameTrackerSource? = null,
    ): Result<ImportedTrackerPackage> =
        importPackage(
            sourceUrl = NSURL.fileURLWithPath(requireNotNull(file.platformPath)),
            catalogSource = source,
            copyToAppStorage = false,
            preferredVariantUid = selectedVariantUid,
            displayNameHint = file.displayName,
        )

    suspend fun selectVariant(uid: String): Result<ImportedTrackerPackage> {
        val file =
            currentFile
                ?: return Result.failure(
                    IllegalStateException(getString(Res.string.platform_error_package_not_loaded))
                )
        return restorePackage(file, uid, source = currentCatalogSource)
    }

    private suspend fun importPackage(
        sourceUrl: NSURL,
        catalogSource: GameTrackerSource?,
        copyToAppStorage: Boolean = true,
        preferredVariantUid: String? = null,
        displayNameHint: String? = null,
    ): Result<ImportedTrackerPackage> =
        withContext(Dispatchers.Default) {
            onPackageLoadProgress(PackageLoadProgress("Preparing tracker package"))
            val startedAt = TimeSource.Monotonic.markNow()
            runCatching {
                // The original APWorld filename defines its Python package root.
                val displayName = displayNameHint ?: sourceUrl.lastPathComponent ?: "tracker.zip"
                NSLog("Waystone: importing tracker package $displayName")
                val localPath =
                    if (copyToAppStorage) storage.copyIntoAppStorage(sourceUrl, displayName)
                    else
                        requireNotNull(sourceUrl.path) {
                            "Could not locate saved tracker package"
                        }
                if (displayName.endsWith(".apworld", ignoreCase = true)) {
                    onPackageLoadProgress(PackageLoadProgress("Inspecting Universal Tracker world"))
                    val fileRef = AppFileRef(localPath, displayName, localPath)
                    val archive =
                        IosZipPackageArchive(
                            localPath,
                            displayName,
                            stripCommonRoot = false,
                        )
                    val inspected =
                        UniversalTrackerApWorldInspector(
                                dev.nattle.waystone.core.logging.createPlatformLogger(),
                                UniversalTrackerPackage.RUNTIME_ARCHIPELAGO_VERSION,
                                UniversalTrackerPackage.SUPPORTED_APWORLD_CONTAINER_VERSION,
                            )
                            .inspect(archive, fileRef.id, localPath)
                    val world =
                        when (inspected) {
                            is InspectionResult.Ready -> inspected.world
                            is InspectionResult.Incompatible -> error(inspected.diagnostic.message)
                        }
                    currentCoroutineContext().ensureActive()
                    currentArchive = archive
                    currentVariantUid = "standard"
                    val companionPath =
                        storage
                            .sourceForGameName(world.manifest?.game, TrackerMode.PopTracker)
                            ?.let(storage::cachedGithubPackage)
                            ?.platformPath
                    val importedPackage =
                        universalTrackerImportedPackage(
                            fileRef,
                            world.copy(externalMapPackPath = companionPath),
                        )
                    currentLoadedPackage = importedPackage.loadedPackage
                    currentCatalogSource = catalogSource
                    return@runCatching importedPackage
                }
                val baseArchive = IosZipPackageArchive(localPath)
                // Selecting an archive variant must not parse every data file in a Lua pack.
                onPackageLoadProgress(PackageLoadProgress("Reading package manifest"))
                val manifest = parser.loadPack(baseArchive).getOrThrow()
                val overrideArchive = storage.userOverrideArchive(manifest.uid)
                val archive = OverlayPackageArchive(baseArchive, overrideArchive)
                if (overrideArchive != null) {
                    NSLog("Waystone: applying user override for ${manifest.uid}")
                }
                val variantUid =
                    preferredVariantUid?.takeIf {
                        it in manifest.variants.map { variant -> variant.uid }
                    } ?: manifest.defaultVariantUid()
                NSLog("Waystone: selected tracker variant $variantUid for ${manifest.uid}")
                val parsedAndRuntime =
                    if (archive.exists("scripts/init.lua", variantUid)) {
                        LuaTrackerPackageLoader(
                                parser = parser,
                                runtimeLoader =
                                    LuaPackRuntimeLoader(runtimeFactory = { IosLuaPackRuntime() }),
                            )
                            .load(archive, variantUid, onPackageLoadProgress)
                            .getOrThrow()
                    } else {
                        onPackageLoadProgress(PackageLoadProgress("Parsing tracker data"))
                        null
                    }
                val loadedPackage =
                    parsedAndRuntime?.loadedPackage
                        ?: parser.load(archive, variantUid = variantUid).getOrThrow()
                require(PackCompatibility.unsupportedReason(loadedPackage.pack) == null) {
                    PackCompatibility.unsupportedReason(loadedPackage.pack)
                        ?: "Unsupported tracker package compatibility level"
                }
                val luaSession = parsedAndRuntime?.luaSession
                val context = currentCoroutineContext()
                if (!context.isActive) luaSession?.close()
                context.ensureActive()
                currentArchive = archive
                currentVariantUid = variantUid
                currentLoadedPackage = loadedPackage
                currentCatalogSource = catalogSource
                ImportedTrackerPackage(
                    file = AppFileRef(localPath, displayName, localPath),
                    loadedPackage = loadedPackage,
                    selectedVariantUid = variantUid,
                    mapImageAssets = emptyMap(),
                    luaSession = luaSession,
                    luaRegistrations = parsedAndRuntime?.registrations,
                    luaPackageResolver = parsedAndRuntime?.resolver,
                )
            }
                .onSuccess { imported ->
                    currentFile = imported.file
                    NSLog(
                        "Waystone: tracker package ready in " +
                            "${startedAt.elapsedNow().inWholeMilliseconds}ms: " +
                            "${imported.file.displayName} " +
                            "(${imported.loadedPackage.maps.size} maps, " +
                            "${imported.loadedPackage.locations.size} locations, " +
                            "${imported.loadedPackage.items.size} items)"
                    )
                }
                .onFailure { error ->
                    NSLog("Waystone: tracker package import failed: ${error.message}")
                }
        }

    suspend fun loadMapImage(path: String): Result<ByteArray> {
        val startedAt = TimeSource.Monotonic.markNow()
        return withContext(mapImageDispatcher) {
            runCatching {
                if (path.startsWith("external-pack/")) {
                    val source =
                        storage.sourceForGameName(
                            currentLoadedPackage?.pack?.gameName,
                            TrackerMode.PopTracker,
                        ) ?: error("No companion map pack is available")
                    val file =
                        storage.cachedGithubPackage(source)
                            ?: error("The companion map pack is not installed")
                    IosZipPackageArchive(requireNotNull(file.platformPath))
                        .readBytes(path.removePrefix("external-pack/"))
                        ?: error("Missing companion map image: $path")
                } else {
                    currentArchive?.readBytes(path, variantUid = currentVariantUid)
                        ?: error("No tracker package is loaded")
                }
            }
                .onFailure { error ->
                    NSLog("Waystone: map image load failed for $path: ${error.message}")
                }
                .onSuccess { bytes ->
                    NSLog(
                        "Waystone: map image loaded in " +
                            "${startedAt.elapsedNow().inWholeMilliseconds}ms: $path (${bytes.size} bytes)"
                    )
                }
        }
    }

    fun clearLoadedPackage() {
        currentArchive = null
        currentFile = null
        currentVariantUid = "standard"
        currentLoadedPackage = null
        currentCatalogSource = null
    }

    fun cachedGithubRepositories(): Set<String> = storage.cachedGithubRepositories()

    fun sourceForPackage(ref: AppFileRef?): GameTrackerSource? = storage.sourceForPackage(ref)

    fun sourceForPackageId(id: String?): GameTrackerSource? = storage.sourceForPackageId(id)

    fun sourceForGameName(gameName: String?, mode: TrackerMode): GameTrackerSource? =
        storage.sourceForGameName(gameName, mode)

    fun downloadedPackages(): List<DownloadedTrackerPackage> = storage.downloadedPackages()

    fun deleteDownloadedPackage(downloadedPackage: DownloadedTrackerPackage) =
        storage.deleteDownloadedPackage(downloadedPackage)
}
