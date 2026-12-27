package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerInitialization
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent

sealed interface TrackerAction {
    data object AppStarted : TrackerAction

    data object DismissError : TrackerAction

    data object AcknowledgePackProtection : TrackerAction

    data object Connect : TrackerAction

    data object Disconnect : TrackerAction

    data object AppBackgrounded : TrackerAction

    data object AppForegrounded : TrackerAction

    data object BackgroundConnectionTimeout : TrackerAction

    data object ConfirmBackgroundReconnect : TrackerAction

    data object EditBackgroundReconnect : TrackerAction

    data object ResetTrackerState : TrackerAction

    data object ResetSavedSessionWorkspace : TrackerAction

    data class SelectTrackerMode(val mode: TrackerMode) : TrackerAction

    data class RestoreSession(val snapshot: TrackerSessionSnapshot) : TrackerAction

    data class SurfaceStartupError(val message: String) : TrackerAction

    data class StartPackageImport(val displayName: String? = null) : TrackerAction

    data class UpdatePackageLoadProgress(val progress: PackageLoadProgress) : TrackerAction

    data class StartSavedSessionPackageDownload(val displayName: String) : TrackerAction

    data object CancelPackageImport : TrackerAction

    data class PackageImported(
        val importedPackage: ImportedTrackerPackage,
        val fromSetup: Boolean = false,
    ) : TrackerAction

    data class SelectVariant(val uid: String) : TrackerAction

    data class SurfacePackageImportError(val message: String) : TrackerAction

    data object ConfirmPackageUpdatePrompt : TrackerAction

    data object DismissPackageUpdatePrompt : TrackerAction

    data object ConfirmInsecureConnection : TrackerAction

    data object DismissInsecureConnectionPrompt : TrackerAction

    data class ArchipelagoEventReceived(val event: ArchipelagoEvent) : TrackerAction

    data class ArchipelagoEventsReceived(val events: List<ArchipelagoEvent>) : TrackerAction

    data class InitializeUniversalTracker(val initialization: UniversalTrackerInitialization) :
        TrackerAction

    data class UpdateServer(val value: String) : TrackerAction

    data class UpdateServerProtocol(val value: String) : TrackerAction

    data class UpdatePort(val value: String) : TrackerAction

    data class UpdateSlot(val value: String) : TrackerAction

    data class UpdatePassword(val value: String) : TrackerAction

    data class SelectMap(val mapName: String) : TrackerAction

    data object NavigateBack : TrackerAction

    data object SelectPreviousMap : TrackerAction

    data object SelectNextMap : TrackerAction

    data class MapImageLoaded(val path: String, val bytes: ByteArray) : TrackerAction

    data class MapImageLoadFailed(val path: String, val message: String) : TrackerAction

    data class MapOverlayImageLoaded(val path: String, val bytes: ByteArray) : TrackerAction

    data class MapOverlayImageLoadFailed(val path: String, val message: String) : TrackerAction

    data class ItemImageLoaded(val path: String, val bytes: ByteArray) : TrackerAction

    data class ItemImagesLoaded(val assets: Map<String, ByteArray>) : TrackerAction

    data class ItemImageLoadFailed(val path: String, val message: String) : TrackerAction

    /** PopTracker's primary/secondary item interaction, including items in settings_popup. */
    data class ChangeItemState(val itemId: String, val action: TrackerInteractionAction) :
        TrackerAction

    /** PopTracker's primary/secondary location-section interaction. */
    data class ChangeLocationSectionState(
        val sectionId: String,
        val action: TrackerInteractionAction,
    ) : TrackerAction

    /** Kept for restored UI events; Lua-backed packs route this through [ChangeItemState]. */
    data class AdvancePackSetting(val itemId: String) : TrackerAction

    data class SelectMarker(val markerId: String) : TrackerAction

    data class SelectChecksFilter(val filter: TrackerChecksFilter) : TrackerAction

    data class SetEntrancePairingsRevealed(val reveal: Boolean) : TrackerAction

    data class SendTextCommand(val text: String) : TrackerAction
}

enum class TrackerInteractionAction {
    Primary,
    Secondary,
}
