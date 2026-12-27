package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaPackRegistrations
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.packsanity.feature.packruntime.data.LuaRegisteredPackageResolver
import dev.nattle.packsanity.feature.packruntime.domain.model.LoadedTrackerPackage
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerWorldPackage
import dev.nattle.waystone.core.files.AppFileRef

data class ImportedTrackerPackage(
    val file: AppFileRef,
    val loadedPackage: LoadedTrackerPackage,
    val selectedVariantUid: String = "standard",
    val mapImageAssets: Map<String, ByteArray> = emptyMap(),
    val mapOverlayImageAssets: Map<String, ByteArray> = emptyMap(),
    val itemImageAssets: Map<String, ByteArray> = emptyMap(),
    val luaSession: LuaPackSession? = null,
    val luaRegistrations: LuaPackRegistrations? = null,
    val luaPackageResolver: LuaRegisteredPackageResolver? = null,
    /**
     * Present when this import is an APWorld rendered by the embedded Universal Tracker backend.
     */
    val universalTrackerWorld: UniversalTrackerWorldPackage? = null,
    val previewEntrances: TrackerEntrancesViewState = TrackerEntrancesViewState(),
)
