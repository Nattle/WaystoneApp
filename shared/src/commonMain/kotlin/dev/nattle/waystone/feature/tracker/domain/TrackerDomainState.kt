package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.data.LuaHostedItem
import dev.nattle.packsanity.feature.packruntime.data.LuaItemState
import dev.nattle.packsanity.feature.packruntime.data.LuaLocationState
import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerDiagnostic
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerState
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

data class TrackerDomainState(
    val started: Boolean = false,
    /** Advances when switching saved slots, even when both slots use the same archive. */
    val workspaceGeneration: Int = 0,
    val visibleError: String? = null,
    val connectionRefusal: ArchipelagoEvent.ConnectionRefused? = null,
    /** Terminal pack failure; consumers must not persist this state as a successful refresh. */
    val packProtection: PackProtectionFailure? = null,
    val importedPackageName: String? = null,
    val importedPackagePath: String? = null,
    val packageLoad: TrackerPackageLoad? = null,
    /**
     * Counts successful setup imports across workspaces, including reimports of the same archive.
     */
    val setupPackageLoadCount: Int = 0,
    val loadedPackage: ImportedTrackerPackage? = null,
    val trackerMode: TrackerMode = TrackerMode.PopTracker,
    val universalTrackerState: UniversalTrackerState? = null,
    val universalTrackerDiagnostic: UniversalTrackerDiagnostic? = null,
    val universalTrackerStoredDataKeys: Set<String> = emptySet(),
    val revealEntranceDestinations: Boolean = false,
    val packageUpdatePrompt: PackageUpdatePrompt? = null,
    val insecureConnectionPrompt: InsecureConnectionPrompt? = null,
    val backgroundReconnectPrompt: Boolean = false,
    val backgroundDisconnectScheduled: Boolean = false,
    val selectedMapName: String? = null,
    val mapBackStack: List<String> = emptyList(),
    val selectedMarkerId: String? = null,
    val connectionStatus: TrackerConnectionStatus = TrackerConnectionStatus.Disconnected,
    val connectionDetail: String? = null,
    val connectionGame: String? = null,
    val playerNumber: Int? = null,
    val teamNumber: Int? = null,
    val playerAlias: String? = null,
    val subscribedMovementStorageKeys: Set<String> = emptySet(),
    /** Complete slot data received for this connection, including partial RoomUpdate changes. */
    val serverSlotData: JsonElement = JsonObject(emptyMap()),
    val slotDataCodes: Set<String> = emptySet(),
    val slotDataValues: Map<String, String> = emptyMap(),
    val seedLocationIds: Set<Long>? = null,
    val receivedItemCodes: Set<String> = emptySet(),
    val receivedItemCounts: Map<String, Int> = emptyMap(),
    val receivedItemIndexes: Set<Int> = emptySet(),
    val luaProviderCounts: Map<String, Int> = emptyMap(),
    val luaItemCounts: Map<String, Int> = emptyMap(),
    val luaItemStates: Map<String, LuaItemState> = emptyMap(),
    val luaHostedItems: Map<String, LuaHostedItem> = emptyMap(),
    val luaLocationStates: Map<String, LuaLocationState> = emptyMap(),
    val luaLocationHighlights: Map<String, Int> = emptyMap(),
    val luaMapMarkers: Map<String, LuaMapMarker> = emptyMap(),
    /** Marker managed by the optional PopTracker-pack live-position contract. */
    val locationTrackingMarkerKey: String? = null,
    val luaAccessibleRuleCodes: Set<String> = emptySet(),
    val luaRuleValues: Map<String, Int> = emptyMap(),
    val packSettingStages: Map<String, Int> = emptyMap(),
    val serverItemNamesById: Map<Long, String> = emptyMap(),
    val serverLocationNamesById: Map<Long, String> = emptyMap(),
    /** The server-authoritative unchecked locations for this player's generated slot. */
    val serverMissingLocationIds: Set<Long>? = null,
    /** The server-authoritative completed locations for this player's generated slot. */
    val serverCheckedLocationIds: Set<Long>? = null,
    val checkedLocationKeys: Set<String> = emptySet(),
    val pendingLocationKeys: Set<String> = emptySet(),
    /**
     * Server events observed while this app session is running. Initial server sync has no order.
     */
    val observedLocationChecks: List<ObservedLocationCheck> = emptyList(),
    /** The Connected packet reports membership, but not chronological completion order. */
    val initialServerCheckedLocationIds: Set<Long> = emptySet(),
    val checksFilter: TrackerChecksFilter = TrackerChecksFilter(),
    val serverProtocol: String = DEFAULT_ARCHIPELAGO_PROTOCOL,
    val server: String = "",
    val port: String = "",
    val slot: String = "",
    val password: String = "",
    val isGoogleApprovalTestSession: Boolean = false,
    val connectionLog: List<String> = emptyList(),
    val textMessages: List<TrackerTextMessage> = emptyList(),
    val lastActionLabel: String? = null,
) {
    val isPackageLoading: Boolean
        get() = packageLoad?.isRecovery == false

    val isRecoveringSavedPackage: Boolean
        get() = packageLoad?.isRecovery == true

    val pendingVariantUid: String?
        get() = packageLoad?.pendingVariantUid
}

data class TrackerPackageLoad(
    val displayName: String? = null,
    val progress: PackageLoadProgress = PackageLoadProgress("Preparing tracker package"),
    val pendingVariantUid: String? = null,
    val isRecovery: Boolean = false,
)

data class PackProtectionFailure(
    val packUid: String,
    val packName: String,
    val packageVersion: String?,
    val reason: String,
)

sealed interface PackageUpdatePrompt {
    data class TrustSource(val pack: TrackerPack, val host: String) : PackageUpdatePrompt

    data class UpdateAvailable(val update: PackUpdate) : PackageUpdatePrompt

    data class Failed(val message: String, val retryRequest: PackageUpdateInteractor.Request) :
        PackageUpdatePrompt
}

data class InsecureConnectionPrompt(
    val serverUri: String,
    val slotName: String,
    val password: String,
    val game: String?,
)

data class TrackerTextMessage(val text: String, val isOutgoing: Boolean)

data class ObservedLocationCheck(val locationId: Long, val locationName: String)

/** A transient map marker emitted by a PopTracker pack through Tracker:UiHint. */
data class LuaMapMarker(
    val mapName: String,
    val markerId: String,
    val xPx: Double,
    val yPx: Double,
    val appearance: LuaMapMarkerAppearance = LuaMapMarkerAppearance.Diamond(),
    /** Optional host-defined display size; pack-provided markers use the PopTracker default. */
    val sizePx: Int? = null,
    val label: String = "",
) {
    val key: String
        get() = "$mapName\u001f$markerId"
}

sealed interface LuaMapMarkerAppearance {
    data class Diamond(val colorArgb: Long = 0xFFFF_FFFFL) : LuaMapMarkerAppearance

    data class Icon(val path: String, val sizePx: Int = 16) : LuaMapMarkerAppearance
}

enum class TrackerConnectionStatus {
    Disconnected,
    Connecting,
    Connected,
}

enum class TrackerMode {
    PopTracker,
    UniversalTracker,
    TextClientOnly,
}

const val DEFAULT_ARCHIPELAGO_PROTOCOL = "wss://"
const val DEFAULT_ARCHIPELAGO_SERVER = "archipelago.gg"
val ARCHIPELAGO_SERVER_PROTOCOLS = listOf("wss://", "ws://")
