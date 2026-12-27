package dev.nattle.waystone.feature.tracker.ui

import androidx.compose.runtime.Composable
import dev.nattle.waystone.feature.tracker.domain.TrackerViewEvent
import dev.nattle.waystone.feature.tracker.domain.TrackerViewState
import org.jetbrains.compose.resources.stringResource
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_action_cancel
import waystone.shared.generated.resources.connection_loading_title
import waystone.shared.generated.resources.package_import_restoring

@Composable
internal fun TrackerSetupLoadingDialog(
    state: TrackerViewState,
    connectingSavedSessionId: String?,
    openingSavedSessionPackageName: String? = null,
    onEvent: (TrackerViewEvent) -> Unit,
    onCancelPackageImportRequested: () -> Unit,
) {
    if (
        (openingSavedSessionPackageName != null ||
            state.importState.isLoading ||
            state.connectionState.isConnecting) && connectingSavedSessionId == null
    ) {
        val isConnectionLoading = state.connectionState.isConnecting
        TrackerLoadingDialog(
            title =
                if (isConnectionLoading) stringResource(Res.string.connection_loading_title)
                else state.importState.title.asString(),
            message =
                if (isConnectionLoading) {
                    state.connectionState.loadingStage?.asString()
                        ?: state.connectionState.body.asString()
                } else {
                    state.importState.loadingStage?.asString()
                        ?: openingSavedSessionPackageName?.let {
                            stringResource(Res.string.package_import_restoring, it)
                        }
                        ?: state.importState.body.asString()
                },
            detail =
                if (isConnectionLoading) {
                    state.connectionState.loadingDetail?.asString()
                } else {
                    state.importState.loadingDetail?.asString()
                },
            cancelLabel =
                if (isConnectionLoading) {
                    stringResource(Res.string.connection_action_cancel)
                } else null,
            onCancel =
                if (isConnectionLoading) {
                    {
                        if (state.connectionState.isRecoveringSavedPackage) {
                            onCancelPackageImportRequested()
                        } else {
                            onEvent(TrackerViewEvent.DisconnectClicked)
                        }
                    }
                } else {
                    onCancelPackageImportRequested
                },
        )
    }
}
