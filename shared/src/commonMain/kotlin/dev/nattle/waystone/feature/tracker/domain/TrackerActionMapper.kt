package dev.nattle.waystone.feature.tracker.domain

class TrackerActionMapper {
    fun map(event: TrackerViewEvent): TrackerAction =
        when (event) {
            TrackerViewEvent.AppStarted -> TrackerAction.AppStarted
            TrackerViewEvent.DismissError -> TrackerAction.DismissError
            TrackerViewEvent.ConnectClicked,
            is TrackerViewEvent.SetupConnectClicked -> TrackerAction.Connect
            TrackerViewEvent.PackProtectionAcknowledged -> TrackerAction.AcknowledgePackProtection
            TrackerViewEvent.DisconnectClicked -> TrackerAction.Disconnect
            TrackerViewEvent.AppBackgrounded -> TrackerAction.AppBackgrounded
            TrackerViewEvent.AppForegrounded -> TrackerAction.AppForegrounded
            TrackerViewEvent.BackgroundConnectionTimeout ->
                TrackerAction.BackgroundConnectionTimeout
            TrackerViewEvent.BackgroundReconnectConfirmed ->
                TrackerAction.ConfirmBackgroundReconnect
            TrackerViewEvent.BackgroundReconnectEditRequested ->
                TrackerAction.EditBackgroundReconnect
            TrackerViewEvent.ResetTrackerStateClicked -> TrackerAction.ResetTrackerState
            TrackerViewEvent.SavedSessionWorkspaceReset -> TrackerAction.ResetSavedSessionWorkspace
            is TrackerViewEvent.TrackerModeSelected -> TrackerAction.SelectTrackerMode(event.mode)
            is TrackerViewEvent.TrackerModeRestored -> TrackerAction.SelectTrackerMode(event.mode)
            is TrackerViewEvent.SessionRestored -> TrackerAction.RestoreSession(event.snapshot)
            is TrackerViewEvent.StartupErrorObserved ->
                TrackerAction.SurfaceStartupError(event.message)
            is TrackerViewEvent.PackageImportStarted ->
                TrackerAction.StartPackageImport(event.displayName)
            is TrackerViewEvent.PackageLoadProgressChanged ->
                TrackerAction.UpdatePackageLoadProgress(event.progress)
            is TrackerViewEvent.SavedSessionPackageDownloadStarted ->
                TrackerAction.StartSavedSessionPackageDownload(event.displayName)
            TrackerViewEvent.PackageImportCancelled -> TrackerAction.CancelPackageImport
            is TrackerViewEvent.PackageImportCompleted ->
                TrackerAction.PackageImported(event.importedPackage, fromSetup = event.fromSetup)
            is TrackerViewEvent.VariantSelected -> TrackerAction.SelectVariant(event.uid)
            is TrackerViewEvent.PackageImportFailed ->
                TrackerAction.SurfacePackageImportError(event.message)
            TrackerViewEvent.PackageUpdatePromptConfirmed ->
                TrackerAction.ConfirmPackageUpdatePrompt
            TrackerViewEvent.PackageUpdatePromptDismissed ->
                TrackerAction.DismissPackageUpdatePrompt
            TrackerViewEvent.InsecureConnectionConfirmed -> TrackerAction.ConfirmInsecureConnection
            TrackerViewEvent.InsecureConnectionDismissed ->
                TrackerAction.DismissInsecureConnectionPrompt
            is TrackerViewEvent.ArchipelagoEventObserved ->
                TrackerAction.ArchipelagoEventReceived(event.event)
            is TrackerViewEvent.ArchipelagoEventsObserved ->
                TrackerAction.ArchipelagoEventsReceived(event.events)
            is TrackerViewEvent.ServerChanged -> TrackerAction.UpdateServer(event.value)
            is TrackerViewEvent.ServerProtocolChanged ->
                TrackerAction.UpdateServerProtocol(event.value)
            is TrackerViewEvent.PortChanged -> TrackerAction.UpdatePort(event.value)
            is TrackerViewEvent.SlotChanged -> TrackerAction.UpdateSlot(event.value)
            is TrackerViewEvent.PasswordChanged -> TrackerAction.UpdatePassword(event.value)
            is TrackerViewEvent.MapSelected -> TrackerAction.SelectMap(event.mapName)
            is TrackerViewEvent.EntrancePairingsRevealChanged ->
                TrackerAction.SetEntrancePairingsRevealed(event.reveal)
            TrackerViewEvent.BackRequested -> TrackerAction.NavigateBack
            TrackerViewEvent.PreviousMapRequested -> TrackerAction.SelectPreviousMap
            TrackerViewEvent.NextMapRequested -> TrackerAction.SelectNextMap
            is TrackerViewEvent.MapImageLoaded ->
                TrackerAction.MapImageLoaded(event.path, event.bytes)
            is TrackerViewEvent.MapImageLoadFailed ->
                TrackerAction.MapImageLoadFailed(event.path, event.message)
            is TrackerViewEvent.MapOverlayImageLoaded ->
                TrackerAction.MapOverlayImageLoaded(event.path, event.bytes)
            is TrackerViewEvent.MapOverlayImageLoadFailed ->
                TrackerAction.MapOverlayImageLoadFailed(event.path, event.message)
            is TrackerViewEvent.ItemImageLoaded ->
                TrackerAction.ItemImageLoaded(event.path, event.bytes)
            is TrackerViewEvent.ItemImagesLoaded -> TrackerAction.ItemImagesLoaded(event.assets)
            is TrackerViewEvent.ItemImageLoadFailed ->
                TrackerAction.ItemImageLoadFailed(event.path, event.message)
            is TrackerViewEvent.PackSettingClicked ->
                TrackerAction.ChangeItemState(event.itemId, TrackerInteractionAction.Primary)
            is TrackerViewEvent.ItemStateChangeRequested ->
                TrackerAction.ChangeItemState(event.itemId, event.action)
            is TrackerViewEvent.LocationSectionStateChangeRequested ->
                TrackerAction.ChangeLocationSectionState(event.sectionId, event.action)
            is TrackerViewEvent.MarkerSelected -> TrackerAction.SelectMarker(event.markerId)
            is TrackerViewEvent.ChecksFilterSelected ->
                TrackerAction.SelectChecksFilter(event.filter)
            is TrackerViewEvent.TextCommandSubmitted -> TrackerAction.SendTextCommand(event.text)
        }
}
