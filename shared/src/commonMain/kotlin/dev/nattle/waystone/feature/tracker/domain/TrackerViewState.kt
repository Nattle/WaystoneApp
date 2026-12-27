package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerOrientation
import dev.nattle.packsanity.feature.packruntime.domain.model.MapMarkerShape
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemGridBackground
import dev.nattle.waystone.core.ui.UiText
import dev.nattle.waystone.core.ui.asUiText
import org.jetbrains.compose.resources.StringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.app_name
import waystone.shared.generated.resources.check_state_available
import waystone.shared.generated.resources.check_state_available_sequence_break
import waystone.shared.generated.resources.check_state_complete
import waystone.shared.generated.resources.check_state_inspectable
import waystone.shared.generated.resources.check_state_mixed
import waystone.shared.generated.resources.check_state_unavailable
import waystone.shared.generated.resources.check_state_unknown
import waystone.shared.generated.resources.connection_action_connect
import waystone.shared.generated.resources.connection_preparing
import waystone.shared.generated.resources.connection_title
import waystone.shared.generated.resources.content_preparing
import waystone.shared.generated.resources.content_title
import waystone.shared.generated.resources.marker_hint_avoid
import waystone.shared.generated.resources.marker_hint_no_priority
import waystone.shared.generated.resources.marker_hint_priority
import waystone.shared.generated.resources.marker_hint_unspecified
import waystone.shared.generated.resources.package_import_action_zip
import waystone.shared.generated.resources.package_import_preparing
import waystone.shared.generated.resources.package_import_title

data class TrackerViewState(
    val workspaceGeneration: Int = 0,
    val title: UiText = Res.string.app_name.asUiText(),
    val isReady: Boolean = false,
    val visibleError: UiText? = null,
    val universalTrackerDiagnostic: UiText? = null,
    val packProtectionPrompt: TrackerPackageUpdatePromptViewState? = null,
    val packageUpdatePrompt: TrackerPackageUpdatePromptViewState? = null,
    val insecureConnectionPrompt: TrackerInsecureConnectionPromptViewState? = null,
    val backgroundReconnectPrompt: Boolean = false,
    val importState: TrackerImportViewState = TrackerImportViewState(),
    val connectionState: TrackerConnectionViewState = TrackerConnectionViewState(),
    val contentState: TrackerContentViewState = TrackerContentViewState(),
    val textClientState: TrackerTextClientViewState = TrackerTextClientViewState(),
)

data class TrackerPackageUpdatePromptViewState(
    val title: UiText,
    val body: UiText,
    val confirmLabel: StringResource,
)

data class TrackerInsecureConnectionPromptViewState(val serverUri: String)

data class TrackerTextClientViewState(
    val messages: List<TrackerTextMessageViewState> = emptyList(),
    val canSend: Boolean = false,
)

data class TrackerTextMessageViewState(val text: String, val isOutgoing: Boolean)

data class TrackerImportViewState(
    val title: UiText = Res.string.package_import_title.asUiText(),
    val body: UiText = Res.string.package_import_preparing.asUiText(),
    val actionLabel: UiText = Res.string.package_import_action_zip.asUiText(),
    val importedPackageName: String? = null,
    val setupPackageLoadCount: Int = 0,
    val trackerMode: TrackerMode = TrackerMode.PopTracker,
    val variants: List<TrackerVariantViewState> = emptyList(),
    val selectedVariantUid: String? = null,
    val pendingVariantUid: String? = null,
    val isLoading: Boolean = false,
    val loadingStage: UiText? = null,
    val loadingDetail: UiText? = null,
    val isActionEnabled: Boolean = true,
)

data class TrackerVariantViewState(val uid: String, val displayName: String)

data class TrackerConnectionViewState(
    val title: UiText = Res.string.connection_title.asUiText(),
    val body: UiText = Res.string.connection_preparing.asUiText(),
    val actionLabel: UiText = Res.string.connection_action_connect.asUiText(),
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isRecoveringSavedPackage: Boolean = false,
    val loadingStage: UiText? = null,
    val loadingDetail: UiText? = null,
    val isActionEnabled: Boolean = true,
    val areFieldsEnabled: Boolean = true,
    val serverProtocol: String = DEFAULT_ARCHIPELAGO_PROTOCOL,
    val server: String = "",
    val port: String = "",
    val slot: String = "",
    val password: String = "",
    val logLines: List<String> = emptyList(),
)

data class TrackerContentViewState(
    val title: UiText = Res.string.content_title.asUiText(),
    val body: UiText = Res.string.content_preparing.asUiText(),
    val selectedMapName: String? = null,
    val canNavigateBack: Boolean = false,
    val selectedMarkerId: String? = null,
    val mapOptions: List<TrackerMapOptionViewState> = emptyList(),
    val mapImage: TrackerMapImageViewState? = null,
    val mapLegend: TrackerMapLegendViewState? = null,
    val markers: List<TrackerMarkerViewState> = emptyList(),
    val playerMarkers: List<TrackerPlayerMarkerViewState> = emptyList(),
    val itemRows: List<List<TrackerItemViewState>> = emptyList(),
    val itemGroups: List<TrackerItemGroupViewState> = emptyList(),
    val checks: TrackerChecksViewState = TrackerChecksViewState(),
    val entrances: TrackerEntrancesViewState = TrackerEntrancesViewState(),
    val diagnostics: List<UiText> = emptyList(),
    val externalMapPackMissing: Boolean = false,
)

data class TrackerEntrancesViewState(
    val links: List<TrackerEntranceViewState> = emptyList(),
    val revealSeedPairings: Boolean = false,
    val canRevealSeedPairings: Boolean = false,
)

data class TrackerEntranceViewState(
    val id: String,
    val label: String,
    val sourceRegion: String,
    /** Exact target identifier from the package's server pairing contract, when visible. */
    val destinationEntranceId: String? = null,
    /** Target label from the package catalog, or the server's raw target name. */
    val destinationLabel: String? = null,
    /** Kept for APWorlds whose existing pairing values name target regions. */
    val destinationRegion: String? = null,
    val pairing: TrackerEntrancePairing = TrackerEntrancePairing.Unknown,
    val discovery: TrackerEntranceDiscovery = TrackerEntranceDiscovery.Unknown,
    val access: TrackerEntranceAccess = TrackerEntranceAccess.Unknown,
    val eligibility: TrackerEntranceEligibility = TrackerEntranceEligibility.Unknown,
    val direction: TrackerEntranceDirection = TrackerEntranceDirection.Unknown,
)

enum class TrackerEntrancePairing {
    /** The server/package has not reported a link state for this exit. */
    Unknown,
    /** Reserved for contracts that explicitly report a still-unlinked exit. */
    Unlinked,
    /** A server pairing exists, but discovery policy hides its target. */
    Hidden,
    Known,
}

enum class TrackerEntranceEligibility {
    Unknown,
    Active,
    Inactive,
}

enum class TrackerEntranceDirection {
    Unknown,
    OneWay,
    Coupled,
}

enum class TrackerEntranceDiscovery {
    Unknown,
    Undiscovered,
    Discovered,
}

enum class TrackerEntranceAccess {
    Unknown,
    Reachable,
    Blocked,
}

/** Display-ready map checks. Completion ordering is only populated for checks observed live. */
data class TrackerChecksViewState(
    val filter: TrackerChecksFilter = TrackerChecksFilter(),
    val totalCheckCount: Int = 0,
    val mapGroups: List<TrackerCheckGroupViewState> = emptyList(),
    val completedChecks: List<TrackerCheckViewState> = emptyList(),
)

data class TrackerCheckGroupViewState(
    val mapId: String,
    val mapLabel: String,
    val checks: List<TrackerCheckViewState>,
    /** Checks directly listed by the connected Archipelago server, without map metadata. */
    val isServerSupplied: Boolean = false,
    /** Synthetic group containing checks shared by multiple non-summary maps. */
    val isSharedChecksGroup: Boolean = false,
)

data class TrackerCheckViewState(
    val id: String,
    val label: String,
    val mapLabel: String,
    val state: TrackerCheckStateViewState,
    /** Map labels for every occurrence included when duplicate logical checks are grouped. */
    val occurrenceMapLabels: List<String> = emptyList(),
    /** A pack section can represent several Archipelago locations with the same state. */
    val checkCount: Int = 1,
    /** Later values were observed later in this running app session; null means unknown. */
    val completionOrder: Int? = null,
    /** Localized fallback presentation; [label] remains the stable history sort key. */
    val labelText: UiText? = null,
)

data class TrackerItemGroupViewState(
    val title: UiText?,
    val rows: List<List<TrackerItemViewState>>,
    /** True when this group came from PopTracker's `settings_popup` layout. */
    val isPackSettings: Boolean = false,
    val itemSize: Int? = null,
    val grid: TrackerItemGridViewState? = null,
    val tabGroupId: String? = null,
    val tabGroupTitle: UiText? = null,
    val tabTitle: String? = null,
    val tabPath: List<dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemTab> =
        emptyList(),
)

data class TrackerItemGridViewState(
    val width: Int,
    val height: Int,
    val cells: List<TrackerItemGridCellViewState>,
    val frozenColumnsWidth: Int = 0,
    val frozenRowsHeight: Int = 0,
    val backgrounds: List<TrackerItemGridBackground> = emptyList(),
    val isCanvas: Boolean = false,
    val labels: List<dev.nattle.packsanity.feature.packruntime.domain.model.TrackerItemGridLabel> =
        emptyList(),
)

data class TrackerItemGridCellViewState(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val background: String?,
    val item: TrackerItemViewState?,
    val depth: Int = 0,
)

/** Explicit PopTracker primary/secondary controls, shared by item details and pack settings. */
enum class TrackerPackSettingControl {
    Toggle,
    ProgressiveToggle,
    ToggleBadged,
    /** A PopTracker composite toggle independently controls its left and right linked items. */
    Composite,
    Quantity,
    Stage,
    Advance,
}

data class TrackerItemViewState(
    val id: String,
    val label: String,
    val status: UiText,
    val imagePath: String?,
    val imageBytes: ByteArray?,
    val isActive: Boolean,
    val applyDisabledImageFilter: Boolean,
    val imageModifiers: String? = null,
    val overlayImageAssets: Map<String, ByteArray> = emptyMap(),
    val disabledImageFilter: String = "grey",
    val smoothScaling: Boolean = false,
    val overlayBackground: String? = null,
    val overlayFontSize: Int? = null,
    val overlayAlign: String? = null,
    val quantity: Int? = null,
    val canToggleActiveState: Boolean = false,
    val isPackSetting: Boolean = false,
    val packSettingControl: TrackerPackSettingControl? = null,
    /** Bounds derived from the pack item definition and its current runtime state. */
    val packSettingCanDecrease: Boolean = true,
    val packSettingCanIncrease: Boolean = true,
    /** State of the two linked halves of a PopTracker composite toggle. */
    val packSettingLeftEnabled: Boolean = false,
    val packSettingRightEnabled: Boolean = false,
    val overlayText: String? = null,
)

data class TrackerMapOptionViewState(
    val id: String,
    val label: String,
    val name: String? = null,
    val isSelected: Boolean = false,
    val children: List<TrackerMapOptionViewState> = emptyList(),
)

data class TrackerMapImageViewState(
    val mapName: String,
    val path: String,
    val bytes: ByteArray?,
    val smoothScaling: Boolean = true,
) {
    val renderKey: String
        get() = "$mapName|$path"
}

data class TrackerMapLegendViewState(
    val title: UiText,
    val image: TrackerMapImageViewState,
    val markers: List<TrackerMarkerViewState>,
)

data class TrackerPlayerMarkerViewState(
    val id: String,
    val xPx: Double,
    val yPx: Double,
    val sizePx: Double,
    val iconPath: String?,
    val iconBytes: ByteArray?,
    val coordinateOrigin: TrackerMapCoordinateOrigin = TrackerMapCoordinateOrigin.BottomLeft,
    val scalesWithMap: Boolean = true,
    val fallbackColorArgb: Long = 0xFFFF_FFFFL,
    val showDiamondFallback: Boolean = false,
    val label: String = "",
)

enum class TrackerMapCoordinateOrigin {
    TopLeft,
    BottomLeft,
}

data class TrackerMarkerViewState(
    val id: String,
    val label: String,
    val xPx: Int,
    val yPx: Int,
    val state: TrackerCheckStateViewState,
    val highlight: TrackerMarkerHighlight = TrackerMarkerHighlight.None,
    val sizePx: Int = 32,
    val borderThicknessPx: Int = 2,
    /** Non-null selects 0.36 outside-border geometry; null preserves legacy mobile sizing. */
    val resolvedBorderThicknessPx: Float? = null,
    val orientation: MapMarkerOrientation = MapMarkerOrientation.North,
    val shape: MapMarkerShape = MapMarkerShape.Rect,
    val segments: List<TrackerMarkerSegmentViewState> = emptyList(),
    /**
     * PopTracker `hosted_item` sections shown in a map location popup. They are inventory, not
     * location checks.
     */
    val hostedItemGroups: List<TrackerMarkerHostedItemGroupViewState> = emptyList(),
    val isSelected: Boolean = false,
    val isMapOnly: Boolean = false,
) {
    val stateLabelRes: StringResource
        get() = state.labelRes

    val checkCount: Int
        get() = if (isMapOnly) 0 else segments.sumOf { it.weight }.coerceAtLeast(1)

    val popupRowCount: Int
        get() = segments.size + hostedItemGroups.sumOf { group -> 1 + group.items.size }
}

data class TrackerMarkerSegmentViewState(
    val label: String,
    val id: String = label,
    val state: TrackerCheckStateViewState,
    val highlight: TrackerMarkerHighlight = TrackerMarkerHighlight.None,
    val weight: Int = 1,
    /** False when Archipelago's checked-location state is authoritative for this section. */
    val canManuallyChangeState: Boolean = false,
    /** Pack-supplied PopTracker check icon for the segment's current opened/closed state. */
    val iconPath: String? = null,
    val iconBytes: ByteArray? = null,
)

/** A named PopTracker `hosted_item` collection rendered below a map location's checks. */
data class TrackerMarkerHostedItemGroupViewState(
    val label: String,
    val items: List<TrackerItemViewState>,
)

enum class TrackerMarkerHighlight(val labelRes: StringResource?) {
    None(null),
    Unspecified(Res.string.marker_hint_unspecified),
    NoPriority(Res.string.marker_hint_no_priority),
    Avoid(Res.string.marker_hint_avoid),
    Priority(Res.string.marker_hint_priority),
}

enum class TrackerCheckStateViewState(val labelRes: StringResource) {
    Available(Res.string.check_state_available),
    AvailableWithSequenceBreak(Res.string.check_state_available_sequence_break),
    Inspectable(Res.string.check_state_inspectable),
    Mixed(Res.string.check_state_mixed),
    Complete(Res.string.check_state_complete),
    /** The server confirms this location exists, but does not supply reachability. */
    Unknown(Res.string.check_state_unknown),
    Unavailable(Res.string.check_state_unavailable),
}
