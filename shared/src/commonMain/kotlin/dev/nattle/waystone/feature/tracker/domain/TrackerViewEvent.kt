package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.PackageLoadProgress
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent

sealed interface TrackerViewEvent {
    data object AppStarted : TrackerViewEvent

    data object DismissError : TrackerViewEvent

    data object ConnectClicked : TrackerViewEvent

    data class SetupConnectClicked(val groupName: String) : TrackerViewEvent

    data object PackProtectionAcknowledged : TrackerViewEvent

    data object DisconnectClicked : TrackerViewEvent

    data object AppBackgrounded : TrackerViewEvent

    data object AppForegrounded : TrackerViewEvent

    data object BackgroundConnectionTimeout : TrackerViewEvent

    data object BackgroundReconnectConfirmed : TrackerViewEvent

    data object BackgroundReconnectEditRequested : TrackerViewEvent

    data object ResetTrackerStateClicked : TrackerViewEvent

    /** Clears the active workspace before a saved session or a new draft is restored. */
    data object SavedSessionWorkspaceReset : TrackerViewEvent

    data class TrackerModeSelected(val mode: TrackerMode) : TrackerViewEvent

    /** Applies a locally persisted mode without treating app startup as a user mode change. */
    data class TrackerModeRestored(val mode: TrackerMode) : TrackerViewEvent

    data class SessionRestored(val snapshot: TrackerSessionSnapshot) : TrackerViewEvent

    data class StartupErrorObserved(val message: String) : TrackerViewEvent

    data class PackageImportStarted(val displayName: String? = null) : TrackerViewEvent

    data class PackageLoadProgressChanged(val progress: PackageLoadProgress) : TrackerViewEvent

    /** Shows saved-slot recovery in the connection panel without reopening package import UI. */
    data class SavedSessionPackageDownloadStarted(val displayName: String) : TrackerViewEvent

    data object PackageImportCancelled : TrackerViewEvent

    data class PackageImportCompleted(
        val importedPackage: ImportedTrackerPackage,
        val fromSetup: Boolean = false,
    ) : TrackerViewEvent

    data class PackageImportFailed(val message: String) : TrackerViewEvent

    data class VariantSelected(val uid: String) : TrackerViewEvent

    data object PackageUpdatePromptConfirmed : TrackerViewEvent

    data object PackageUpdatePromptDismissed : TrackerViewEvent

    data object InsecureConnectionConfirmed : TrackerViewEvent

    data object InsecureConnectionDismissed : TrackerViewEvent

    data class ArchipelagoEventObserved(val event: ArchipelagoEvent) : TrackerViewEvent

    data class ArchipelagoEventsObserved(val events: List<ArchipelagoEvent>) : TrackerViewEvent

    data class ServerChanged(val value: String) : TrackerViewEvent

    data class ServerProtocolChanged(val value: String) : TrackerViewEvent

    data class PortChanged(val value: String) : TrackerViewEvent

    data class SlotChanged(val value: String) : TrackerViewEvent

    data class PasswordChanged(val value: String) : TrackerViewEvent

    data class MapSelected(val mapName: String) : TrackerViewEvent

    data class EntrancePairingsRevealChanged(val reveal: Boolean) : TrackerViewEvent

    data object BackRequested : TrackerViewEvent

    data object PreviousMapRequested : TrackerViewEvent

    data object NextMapRequested : TrackerViewEvent

    data class MapImageLoaded(val path: String, val bytes: ByteArray) : TrackerViewEvent

    data class MapImageLoadFailed(val path: String, val message: String) : TrackerViewEvent

    data class MapOverlayImageLoaded(val path: String, val bytes: ByteArray) : TrackerViewEvent

    data class MapOverlayImageLoadFailed(val path: String, val message: String) : TrackerViewEvent

    data class ItemImageLoaded(val path: String, val bytes: ByteArray) : TrackerViewEvent

    data class ItemImagesLoaded(val assets: Map<String, ByteArray>) : TrackerViewEvent

    data class ItemImageLoadFailed(val path: String, val message: String) : TrackerViewEvent

    data class PackSettingClicked(val itemId: String) : TrackerViewEvent

    data class ItemStateChangeRequested(
        val itemId: String,
        val action: TrackerInteractionAction,
    ) : TrackerViewEvent

    data class LocationSectionStateChangeRequested(
        val sectionId: String,
        val action: TrackerInteractionAction,
    ) : TrackerViewEvent

    data class MarkerSelected(val markerId: String) : TrackerViewEvent

    data class ChecksFilterSelected(val filter: TrackerChecksFilter) : TrackerViewEvent

    data class TextCommandSubmitted(val text: String) : TrackerViewEvent
}
