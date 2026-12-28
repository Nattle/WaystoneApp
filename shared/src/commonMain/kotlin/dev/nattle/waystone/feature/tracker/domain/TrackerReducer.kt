package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.rules.RuleEvaluator
import dev.nattle.waystone.core.mvi.Reducer
import dev.nattle.waystone.core.ui.asUiText
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.connection_action_connect
import waystone.shared.generated.resources.connection_action_connecting
import waystone.shared.generated.resources.connection_action_disconnect
import waystone.shared.generated.resources.connection_title
import waystone.shared.generated.resources.dialog_confirm_allow
import waystone.shared.generated.resources.dialog_confirm_retry
import waystone.shared.generated.resources.error_state_update_failed
import waystone.shared.generated.resources.pack_protection_acknowledge
import waystone.shared.generated.resources.pack_protection_body
import waystone.shared.generated.resources.pack_protection_title
import waystone.shared.generated.resources.package_import_action_loading
import waystone.shared.generated.resources.package_import_action_zip
import waystone.shared.generated.resources.package_import_download
import waystone.shared.generated.resources.package_import_imported
import waystone.shared.generated.resources.package_import_importing
import waystone.shared.generated.resources.package_import_none
import waystone.shared.generated.resources.package_import_restoring
import waystone.shared.generated.resources.package_import_title
import waystone.shared.generated.resources.package_update_apply
import waystone.shared.generated.resources.update_prompt_available_body_downloaded
import waystone.shared.generated.resources.update_prompt_available_body_pending
import waystone.shared.generated.resources.update_prompt_available_title
import waystone.shared.generated.resources.update_prompt_failed_title
import waystone.shared.generated.resources.update_prompt_trust_body
import waystone.shared.generated.resources.update_prompt_trust_title

internal data class TrackerReduction(
    val domain: TrackerDomainState? = null,
    val view: TrackerViewState = TrackerViewState(),
)

class TrackerReducer(private val ruleEvaluator: RuleEvaluator = RuleEvaluator()) :
    Reducer<TrackerDomainState, TrackerViewState> {

    internal fun reduceNext(
        previous: TrackerReduction,
        state: TrackerDomainState,
    ): TrackerReduction =
        TrackerReduction(
            domain = state,
            view = reduceItemImageAssets(previous.domain, state, previous.view) ?: reduce(state),
        )

    internal fun failedReduction(state: TrackerDomainState, message: String): TrackerReduction =
        TrackerReduction(
            view =
                TrackerViewState(
                    workspaceGeneration = state.workspaceGeneration,
                    isReady = state.started,
                    importState =
                        TrackerImportViewState(setupPackageLoadCount = state.setupPackageLoadCount),
                    visibleError = Res.string.error_state_update_failed.asUiText(message),
                )
        )

    override fun reduce(domainState: TrackerDomainState): TrackerViewState {
        val importedPackageLabel =
            domainState.loadedPackage?.displayLabel() ?: domainState.importedPackageName
        val universalTrackerDiagnostic = domainState.universalTrackerDiagnostic
        val load = domainState.packageLoad
        val loadingStage = load?.progress?.stage?.toPackageLoadingStage()
        val loadingDetail = load?.progress?.detail?.toPackageLoadingDetail()

        return TrackerViewState(
            workspaceGeneration = domainState.workspaceGeneration,
            isReady = domainState.started,
            visibleError =
                domainState.visibleError?.let { error ->
                    if (error.startsWith("Tracker action failed: ")) {
                        Res.string.error_state_update_failed.asUiText(
                            error.removePrefix("Tracker action failed: ")
                        )
                    } else if (universalTrackerDiagnostic?.message == error) {
                        universalTrackerDiagnostic.toUiText()
                    } else {
                        val refusal = domainState.connectionRefusal
                        if (refusal != null && error == connectionRefusedMessage(refusal.reasons)) {
                            refusal.toRefusalUiText()
                        } else error.toTrackerErrorUiText()
                    }
                },
            universalTrackerDiagnostic = universalTrackerDiagnostic?.toUiText(),
            packProtectionPrompt =
                domainState.packProtection?.let {
                    TrackerPackageUpdatePromptViewState(
                        Res.string.pack_protection_title.asUiText(),
                        Res.string.pack_protection_body.asUiText(),
                        Res.string.pack_protection_acknowledge,
                    )
                },
            packageUpdatePrompt = domainState.packageUpdatePrompt?.toViewState(),
            insecureConnectionPrompt =
                domainState.insecureConnectionPrompt?.let {
                    TrackerInsecureConnectionPromptViewState(it.serverUri)
                },
            backgroundReconnectPrompt = domainState.backgroundReconnectPrompt,
            importState =
                TrackerImportViewState(
                    title = Res.string.package_import_title.asUiText(),
                    body =
                        when {
                            domainState.isPackageLoading && load?.displayName != null ->
                                Res.string.package_import_restoring.asUiText(load.displayName)
                            domainState.isPackageLoading ->
                                Res.string.package_import_importing.asUiText()
                            importedPackageLabel != null ->
                                Res.string.package_import_imported.asUiText(importedPackageLabel)
                            else -> Res.string.package_import_none.asUiText()
                        },
                    actionLabel =
                        if (domainState.isPackageLoading) {
                            Res.string.package_import_action_loading.asUiText()
                        } else {
                            Res.string.package_import_action_zip.asUiText()
                        },
                    importedPackageName = importedPackageLabel,
                    setupPackageLoadCount = domainState.setupPackageLoadCount,
                    trackerMode = domainState.trackerMode,
                    variants =
                        domainState.loadedPackage?.loadedPackage?.pack?.variants.orEmpty().map {
                            TrackerVariantViewState(uid = it.uid, displayName = it.displayName)
                        },
                    selectedVariantUid = domainState.loadedPackage?.selectedVariantUid,
                    pendingVariantUid = domainState.pendingVariantUid,
                    isLoading = domainState.isPackageLoading,
                    loadingStage = loadingStage,
                    loadingDetail = loadingDetail,
                    isActionEnabled = !domainState.isPackageLoading,
                ),
            connectionState =
                TrackerConnectionViewState(
                    title = Res.string.connection_title.asUiText(),
                    body = domainState.connectionBody(),
                    actionLabel =
                        when (domainState.connectionStatus) {
                            TrackerConnectionStatus.Disconnected ->
                                Res.string.connection_action_connect.asUiText()
                            TrackerConnectionStatus.Connecting ->
                                Res.string.connection_action_connecting.asUiText()
                            TrackerConnectionStatus.Connected ->
                                Res.string.connection_action_disconnect.asUiText()
                        },
                    isConnected = domainState.connectionStatus == TrackerConnectionStatus.Connected,
                    isConnecting =
                        domainState.connectionStatus == TrackerConnectionStatus.Connecting,
                    isRecoveringSavedPackage = domainState.isRecoveringSavedPackage,
                    loadingStage = loadingStage,
                    loadingDetail = loadingDetail,
                    isActionEnabled =
                        when (domainState.connectionStatus) {
                            TrackerConnectionStatus.Disconnected ->
                                domainState.loadedPackage != null ||
                                    (domainState.trackerMode == TrackerMode.TextClientOnly &&
                                        domainState.slot.isNotBlank()) ||
                                    domainState.hasGoogleApprovalTestCredentials()
                            TrackerConnectionStatus.Connecting -> false
                            TrackerConnectionStatus.Connected -> true
                        },
                    areFieldsEnabled =
                        domainState.connectionStatus == TrackerConnectionStatus.Disconnected,
                    serverProtocol = domainState.serverProtocol,
                    server = domainState.server,
                    port = domainState.port,
                    slot = domainState.slot,
                    password = domainState.password,
                    logLines = domainState.connectionLog.takeLast(5),
                ),
            contentState =
                if (domainState.loadedPackage?.universalTrackerWorld != null) {
                    reduceUniversalTrackerContent(domainState)
                } else {
                    reducePopTrackerContent(domainState, ruleEvaluator)
                },
            textClientState =
                TrackerTextClientViewState(
                    messages =
                        domainState.textMessages.map { message ->
                            TrackerTextMessageViewState(
                                text = message.text,
                                isOutgoing = message.isOutgoing,
                            )
                        },
                    canSend = domainState.connectionStatus == TrackerConnectionStatus.Connected,
                ),
        )
    }

    private fun PackageUpdatePrompt.toViewState(): TrackerPackageUpdatePromptViewState =
        when (this) {
            is PackageUpdatePrompt.TrustSource ->
                TrackerPackageUpdatePromptViewState(
                    title = Res.string.update_prompt_trust_title.asUiText(),
                    body = Res.string.update_prompt_trust_body.asUiText(pack.name, host),
                    confirmLabel = Res.string.dialog_confirm_allow,
                )
            is PackageUpdatePrompt.UpdateAvailable ->
                TrackerPackageUpdatePromptViewState(
                    title = Res.string.update_prompt_available_title.asUiText(),
                    body =
                        if (update.isDownloaded) {
                            Res.string.update_prompt_available_body_downloaded.asUiText(
                                update.packName,
                                update.currentVersion,
                                update.availableVersion,
                            )
                        } else {
                            Res.string.update_prompt_available_body_pending.asUiText(
                                update.packName,
                                update.currentVersion,
                                update.availableVersion,
                                update.downloadUrl,
                            )
                        },
                    confirmLabel =
                        if (update.isDownloaded) Res.string.package_update_apply
                        else Res.string.package_import_download,
                )
            is PackageUpdatePrompt.Failed ->
                TrackerPackageUpdatePromptViewState(
                    title = Res.string.update_prompt_failed_title.asUiText(),
                    body = message.toTrackerErrorUiText(),
                    confirmLabel = Res.string.dialog_confirm_retry,
                )
        }
}
