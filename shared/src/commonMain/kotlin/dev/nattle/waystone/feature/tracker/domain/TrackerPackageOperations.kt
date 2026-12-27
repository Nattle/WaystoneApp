package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.feature.packruntime.data.LuaPackSession
import dev.nattle.waystone.feature.universaltracker.domain.UniversalTrackerSessionCombiner
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal fun closeLuaSession(
    logger: PopLogger,
    session: LuaPackSession?,
    reason: String,
) {
    session ?: return
    logger.info("Closing Lua pack session: $reason")
    runCatching(session::close).onFailure { error ->
        logger.error("Could not close Lua pack session: $reason", error)
    }
}

internal suspend fun closeUniversalTrackerSession(
    operationContext: TrackerDependencies,
    session: UniversalTrackerSessionCombiner?,
) {
    session ?: return
    withContext(operationContext.universalTrackerDispatcher) { session.close() }
}

internal fun TrackerDomainState.withPackageLoadFailure(message: String): TrackerDomainState =
    copy(
        packageLoad = null,
        connectionStatus =
            if (isRecoveringSavedPackage) TrackerConnectionStatus.Disconnected
            else connectionStatus,
        connectionDetail = if (isRecoveringSavedPackage) null else connectionDetail,
        visibleError = message,
    )

internal fun TrackerDomainState.requestVariant(
    operationContext: TrackerDependencies,
    uid: String,
): TrackerDomainState {
    val imported = loadedPackage ?: return this
    if (
        packageLoad != null ||
            trackerMode != TrackerMode.PopTracker ||
            imported.universalTrackerWorld != null ||
            uid == imported.selectedVariantUid ||
            imported.loadedPackage.pack.variants.none { it.uid == uid }
    )
        return this

    operationContext.logger.info("Loading selected tracker variant")
    return copy(
        packageLoad =
            TrackerPackageLoad(
                displayName = imported.file.displayName,
                pendingVariantUid = uid,
            ),
        visibleError = null,
    )
}

internal suspend fun TrackerDomainState.withImportedPackage(
    operationContext: TrackerDependencies,
    importedPackage: ImportedTrackerPackage,
): TrackerDomainState =
    copy(
            importedPackageName = importedPackage.file.displayName,
            importedPackagePath = importedPackage.file.platformPath,
            packageLoad = null,
            loadedPackage = importedPackage,
            packageUpdatePrompt = null,
            isGoogleApprovalTestSession = false,
            subscribedMovementStorageKeys = emptySet(),
            locationTrackingMarkerKey = null,
            selectedMapName =
                importedPackage.loadedPackage.defaultMapName(
                    importedPackage.loadedPackage.mapNamesForSeed(seedLocationIds = null)
                ),
            mapBackStack = emptyList(),
            visibleError = null,
        )
        .requestDataPackageForLoadedGame(operationContext, "after package import")
        .subscribeMovementStorageForLoadedGame(operationContext, "after package import")

internal suspend fun TrackerDomainState.preparePackageUpdateCheck(
    operationContext: TrackerDependencies
): TrackerDomainState {
    if (!operationContext.packageUpdateInteractor.isAvailable)
        return copy(packageUpdatePrompt = null)
    val pack = loadedPackage?.loadedPackage?.pack ?: return copy(packageUpdatePrompt = null)
    val versionsUrl = pack.versionsUrl
    if (pack.packageVersion.isNullOrBlank() || versionsUrl.isNullOrBlank()) {
        return copy(packageUpdatePrompt = null)
    }
    val host = runCatching {
        val url = Url(versionsUrl)
        require(url.protocol == URLProtocol.HTTPS && url.host.isNotBlank())
        url.host
    }
        .getOrElse {
            return copy(
                packageUpdatePrompt =
                    PackageUpdatePrompt.Failed(
                        message = "${pack.name} has an invalid update source.",
                        retryRequest = PackageUpdateInteractor.Request.Check(pack),
                    )
            )
        }
    return if (operationContext.packageUpdateInteractor.isHostTrusted(host)) {
        withTimeoutOrNull(PACKAGE_UPDATE_CHECK_TIMEOUT_MS) {
            performPackageUpdateRequest(
                operationContext,
                PackageUpdateInteractor.Request.Check(pack),
            )
        }
            ?: run {
                operationContext.logger.warn("Tracker update check timed out for ${pack.uid}")
                copy(
                    packageUpdatePrompt =
                        PackageUpdatePrompt.Failed(
                            message = "Update check timed out. You can retry it later.",
                            retryRequest = PackageUpdateInteractor.Request.Check(pack),
                        )
                )
            }
    } else {
        copy(packageUpdatePrompt = PackageUpdatePrompt.TrustSource(pack, host))
    }
}

internal suspend fun TrackerDomainState.performPackageUpdateRequest(
    operationContext: TrackerDependencies,
    request: PackageUpdateInteractor.Request,
): TrackerDomainState =
    when (val result = operationContext.packageUpdateInteractor.execute(request)) {
        is PackageUpdateInteractor.Result.Checked ->
            copy(packageUpdatePrompt = result.update?.let(PackageUpdatePrompt::UpdateAvailable))
        is PackageUpdateInteractor.Result.Downloaded ->
            withImportedPackage(operationContext, result.importedPackage)
                .preparePackageUpdateCheck(operationContext)
        is PackageUpdateInteractor.Result.Failed ->
            copy(
                packageLoad = null,
                packageUpdatePrompt = PackageUpdatePrompt.Failed(result.message, result.request),
            )
    }

private val PACKAGE_UPDATE_CHECK_TIMEOUT_MS = 2_000.milliseconds
