package dev.nattle.waystone

import android.util.Log
import dev.nattle.packsanity.core.json.JsoncNormalizer
import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.feature.packageimport.data.OverlayPackageArchive
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchive
import dev.nattle.packsanity.feature.packruntime.data.LoadedLuaTrackerPackage
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.data.schema.RawManifest
import dev.nattle.packsanity.feature.packruntime.domain.PackCompatibility
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.packruntime.domain.model.arePackVersionsEqual
import dev.nattle.packsanity.feature.universaltracker.data.InspectionResult
import dev.nattle.packsanity.feature.universaltracker.data.UniversalTrackerApWorldInspector
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.core.files.AndroidDirectoryPackageArchive
import dev.nattle.waystone.core.files.AndroidZipPackageArchive
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import java.io.File
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** Loads tracker archives and owns the active package runtime and image cache. */
internal class AndroidTrackerPackageLoader(private val userOverrideRoot: File? = null) {
    private val parser = createWaystonePackParser()
    private val jsoncNormalizer = JsoncNormalizer()
    private val logger = createPlatformLogger()
    private var currentArchive: PackageArchive? = null
    private val mapImageCache = LinkedHashMap<String, ByteArray>(0, 0.75f, true)
    private var mapImageCacheBytes = 0L

    var currentPackageRef: AppFileRef? = null
        private set

    var currentLoadedPackage: LoadedTrackerPackage? = null
        private set

    var currentVariantUid: String = "standard"
        private set

    suspend fun load(
        fileRef: AppFileRef,
        expectedPackageUid: String? = null,
        expectedPackageVersion: String? = null,
        selectedVariantUid: String? = null,
        onProgress: (PackageLoadProgress) -> Unit = {},
    ): ImportedTrackerPackage {
        onProgress(PackageLoadProgress("Preparing tracker package"))
        if (fileRef.displayName.endsWith(".apworld", ignoreCase = true)) {
            onProgress(PackageLoadProgress("Inspecting Universal Tracker world"))
            return loadUniversalTrackerWorld(fileRef)
        }
        var activeVariantUid = "standard"
        var parsedAndRuntime: LoadedLuaTrackerPackage? = null
        val (archive, loadedPackage, luaSession) =
            withContext(Dispatchers.Default) {
                val file = File(requireNotNull(fileRef.platformPath))
                require(file.exists()) { "saved package file no longer exists" }
                onProgress(PackageLoadProgress("Reading tracker archive"))
                val baseArchive = openPackageArchive(file)
                onProgress(PackageLoadProgress("Reading package manifest", "manifest.json"))
                val manifest =
                    PopJson.decodeFromString<RawManifest>(
                        jsoncNormalizer
                            .normalize(
                                checkNotNull(baseArchive.readText("manifest.json")) {
                                    "Pack does not contain manifest.json"
                                }
                            )
                            .getOrThrow()
                    )
                require(expectedPackageUid == null || manifest.packageUid == expectedPackageUid) {
                    "Tracker update package ID did not match"
                }
                require(
                    expectedPackageVersion == null ||
                        manifest.packageVersion?.let {
                            arePackVersionsEqual(it, expectedPackageVersion)
                        } == true
                ) {
                    "Tracker update version did not match"
                }
                val variantUids = manifest.variants.keys.ifEmpty { setOf("standard") }
                activeVariantUid =
                    selectedVariantUid?.also { requested ->
                        require(requested in variantUids) {
                            "Pack does not contain variant $requested"
                        }
                    } ?: variantUids.firstOrNull { it == "standard" } ?: variantUids.first()
                logger.debug(
                    "Selected tracker variant $activeVariantUid for ${manifest.packageUid}"
                )
                val overrideArchive =
                    userOverrideRoot
                        ?.resolve(manifest.packageUid)
                        ?.takeIf(File::isDirectory)
                        ?.let(::AndroidDirectoryPackageArchive)
                val openedArchive = OverlayPackageArchive(baseArchive, overrideArchive)
                if (overrideArchive != null) {
                    Log.i(TAG, "Applying user override for ${manifest.packageUid}")
                }
                parsedAndRuntime =
                    if (openedArchive.exists("scripts/init.lua", activeVariantUid)) {
                        LuaTrackerPackageLoader(
                                parser = parser,
                                runtimeLoader =
                                    LuaPackRuntimeLoader(
                                        runtimeFactory = { NativeLuaPackRuntime() }
                                    ),
                            )
                            .load(openedArchive, activeVariantUid, onProgress)
                            .getOrThrow()
                    } else {
                        null
                    }
                if (parsedAndRuntime == null) {
                    onProgress(PackageLoadProgress("Parsing tracker data"))
                }
                val parsed =
                    parsedAndRuntime?.loadedPackage
                        ?: parser.load(openedArchive, variantUid = activeVariantUid).getOrThrow()
                require(PackCompatibility.unsupportedReason(parsed.pack) == null) {
                    PackCompatibility.unsupportedReason(parsed.pack)
                        ?: "Unsupported tracker package compatibility level"
                }
                val luaSession = parsedAndRuntime?.luaSession
                val context = currentCoroutineContext()
                if (!context.isActive) luaSession?.close()
                context.ensureActive()
                Triple(openedArchive, parsed, luaSession)
            }
        currentPackageRef = fileRef
        currentArchive = archive
        currentLoadedPackage = loadedPackage
        currentVariantUid = activeVariantUid
        clearMapImageCache()
        return ImportedTrackerPackage(
            file = fileRef,
            loadedPackage = loadedPackage,
            selectedVariantUid = activeVariantUid,
            mapImageAssets = emptyMap(),
            luaSession = luaSession,
            luaRegistrations = parsedAndRuntime?.registrations,
            luaPackageResolver = parsedAndRuntime?.resolver,
        )
    }

    private suspend fun loadUniversalTrackerWorld(fileRef: AppFileRef): ImportedTrackerPackage =
        withContext(Dispatchers.Default) {
            val file = File(requireNotNull(fileRef.platformPath))
            require(file.isFile) { "saved APWorld file no longer exists" }
            val archive =
                AndroidZipPackageArchive(file, fileRef.displayName, stripCommonRoot = false)
            val inspector =
                UniversalTrackerApWorldInspector(
                    createPlatformLogger(),
                    UniversalTrackerPackage.RUNTIME_ARCHIPELAGO_VERSION,
                    UniversalTrackerPackage.SUPPORTED_APWORLD_CONTAINER_VERSION,
                )
            val inspected = inspector.inspect(archive, fileRef.id, file.absolutePath)
            val world =
                when (inspected) {
                    is InspectionResult.Ready -> inspected.world
                    is InspectionResult.Incompatible -> error(inspected.diagnostic.message)
                }
            currentCoroutineContext().ensureActive()
            currentPackageRef = fileRef
            currentArchive = archive
            currentVariantUid = "standard"
            clearMapImageCache()
            universalTrackerImportedPackage(fileRef, world).also {
                currentLoadedPackage = it.loadedPackage
            }
        }

    suspend fun loadMapImage(path: String, fallbackRef: AppFileRef?): ByteArray {
        val ref =
            currentPackageRef
                ?: fallbackRef
                ?: throw IllegalStateException("No tracker package is loaded")
        val file = File(requireNotNull(ref.platformPath))
        require(file.exists()) { "saved package file no longer exists" }
        val key = "${ref.platformPath}|$currentVariantUid|$path"
        val startedAt = TimeSource.Monotonic.markNow()
        mapImageCache[key]?.let {
            return it
        }
        val bytes =
            (currentArchive
                ?.takeIf { currentPackageRef?.platformPath == ref.platformPath }
                ?.readBytes(path, variantUid = currentVariantUid)
                ?: openPackageArchive(file).readBytes(path, variantUid = currentVariantUid))
                ?: error("Missing map image: $path")
        cacheMapImage(key, bytes)
        logger.debug(
            "Pack image read in ${startedAt.elapsedNow().inWholeMilliseconds}ms: " +
                "$path (${bytes.size} bytes)"
        )
        return bytes
    }

    private fun cacheMapImage(key: String, bytes: ByteArray) {
        mapImageCache.remove(key)?.let { mapImageCacheBytes -= it.size }
        mapImageCache[key] = bytes
        mapImageCacheBytes += bytes.size
        while (mapImageCacheBytes > MAP_IMAGE_CACHE_BYTES && mapImageCache.size > 1) {
            val oldestKey = mapImageCache.keys.first()
            mapImageCacheBytes -= mapImageCache.remove(oldestKey)?.size ?: 0
        }
    }

    private fun clearMapImageCache() {
        mapImageCache.clear()
        mapImageCacheBytes = 0L
    }

    fun clear() {
        currentPackageRef = null
        currentArchive = null
        currentLoadedPackage = null
        currentVariantUid = "standard"
        clearMapImageCache()
    }

    fun clearImageCache() {
        clearMapImageCache()
    }

    private companion object {
        const val TAG = "Waystone"
        const val MAP_IMAGE_CACHE_BYTES = 16L * 1024L * 1024L
    }

    private fun openPackageArchive(file: File): PackageArchive =
        if (file.isDirectory) AndroidDirectoryPackageArchive(file)
        else AndroidZipPackageArchive(file)
}
