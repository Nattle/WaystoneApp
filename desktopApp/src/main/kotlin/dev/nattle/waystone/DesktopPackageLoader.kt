package dev.nattle.waystone

import dev.nattle.packsanity.core.json.JsoncNormalizer
import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.packsanity.feature.packruntime.data.LuaPackRuntimeLoader
import dev.nattle.packsanity.feature.packruntime.data.LuaTrackerPackageLoader
import dev.nattle.packsanity.feature.packruntime.data.schema.RawManifest
import dev.nattle.packsanity.feature.packruntime.domain.PackCompatibility
import dev.nattle.packsanity.feature.universaltracker.data.InspectionResult
import dev.nattle.packsanity.feature.universaltracker.data.UniversalTrackerApWorldInspector
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.packsanity.runtime.NativeLuaPackRuntime
import dev.nattle.waystone.core.files.AppFileRef
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.packruntime.data.createWaystonePackParser
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import dev.nattle.waystone.feature.universaltracker.domain.universalTrackerImportedPackage
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.jetbrains.compose.resources.getString
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.desktop_error_lua_unavailable
import waystone.shared.generated.resources.platform_error_package_compatibility
import waystone.shared.generated.resources.platform_error_selected_package_path

internal class DesktopPackageLoader {
    private val parser = createWaystonePackParser()
    private val normalizer = JsoncNormalizer()

    suspend fun load(file: File, variant: String? = null): DesktopLoadedPackage {
        require(file.isFile && file.extension.lowercase() in setOf("zip", "apworld")) {
            getString(Res.string.platform_error_selected_package_path)
        }
        val ref = AppFileRef(file.absolutePath, file.name, file.absolutePath)
        if (file.extension.equals("apworld", ignoreCase = true)) return loadWorld(file, ref)
        val archive = JvmZipPackageArchive(file)
        val manifest =
            PopJson.decodeFromString<RawManifest>(
                normalizer.normalize(checkNotNull(archive.readText("manifest.json"))).getOrThrow()
            )
        val selectedVariant =
            variant?.takeIf { it in manifest.variants }
                ?: "standard".takeIf { it in manifest.variants }
                ?: manifest.variants.keys.firstOrNull()
                ?: "standard"
        val scripted = archive.exists("scripts/init.lua", selectedVariant)
        val runtime =
            if (scripted) {
                try {
                    LuaTrackerPackageLoader(parser, LuaPackRuntimeLoader { NativeLuaPackRuntime() })
                        .load(archive, selectedVariant)
                        .getOrThrow()
                } catch (error: LinkageError) {
                    throw IllegalStateException(
                        getString(Res.string.desktop_error_lua_unavailable),
                        error,
                    )
                }
            } else {
                null
            }
        try {
            val pack = runtime?.loadedPackage ?: parser.load(archive, selectedVariant).getOrThrow()
            check(PackCompatibility.unsupportedReason(pack.pack) == null) {
                getString(Res.string.platform_error_package_compatibility)
            }
            currentCoroutineContext().ensureActive()
            return DesktopLoadedPackage(
                archive,
                ImportedTrackerPackage(
                    file = ref,
                    loadedPackage = pack,
                    selectedVariantUid = selectedVariant,
                    luaSession = runtime?.luaSession,
                    luaRegistrations = runtime?.registrations,
                    luaPackageResolver = runtime?.resolver,
                ),
            )
        } catch (error: Throwable) {
            runtime?.luaSession?.close()
            throw error
        }
    }

    private suspend fun loadWorld(file: File, ref: AppFileRef): DesktopLoadedPackage {
        val archive = JvmZipPackageArchive(file, stripCommonRoot = false)
        val result =
            UniversalTrackerApWorldInspector(
                    createPlatformLogger(),
                    UniversalTrackerPackage.RUNTIME_ARCHIPELAGO_VERSION,
                    UniversalTrackerPackage.SUPPORTED_APWORLD_CONTAINER_VERSION,
                )
                .inspect(archive, ref.id, file.absolutePath)
        val world =
            when (result) {
                is InspectionResult.Ready -> result.world
                is InspectionResult.Incompatible -> error(result.diagnostic.message)
            }
        return DesktopLoadedPackage(archive, universalTrackerImportedPackage(ref, world))
    }
}

internal data class DesktopLoadedPackage(
    val archive: JvmZipPackageArchive,
    val imported: ImportedTrackerPackage,
    val companionArchive: JvmZipPackageArchive? = null,
    val sourceId: String? = null,
) {
    suspend fun readImage(path: String): ByteArray =
        checkNotNull(
            if (path.startsWith("external-pack/")) {
                companionArchive?.readBytes(path.removePrefix("external-pack/"))
            } else {
                archive.readBytes(
                    path,
                    imported.selectedVariantUid.takeIf { imported.universalTrackerWorld == null },
                )
            }
        )
}
