package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.feature.packruntime.domain.model.mapNamesDepthFirst
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal suspend fun TrackerDomainState.connect(
    operationContext: TrackerDependencies,
    onConnecting: suspend (TrackerDomainState) -> Unit,
): TrackerDomainState {
    if (connectionStatus != TrackerConnectionStatus.Disconnected) return this
    val normalized =
        copy(
            serverProtocol =
                serverProtocol.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS }
                    ?: DEFAULT_ARCHIPELAGO_PROTOCOL,
            server = server.trim(),
            port = port.trim(),
            slot = slot.trim(),
            password = password.trim(),
        )
    if (normalized != this) return normalized.connect(operationContext, onConnecting)
    if (hasGoogleApprovalTestCredentials()) {
        return connectGoogleApprovalTestSession(operationContext)
    }
    val imported = loadedPackage
    val game = imported?.loadedPackage?.pack?.gameName?.takeIf(String::isNotBlank)
    if (imported == null && trackerMode != TrackerMode.TextClientOnly) {
        return copy(
                visibleError = "Choose no tracker or import a tracker package before connecting."
            )
            .withConnectionLog("Connect blocked: selected tracker mode requires a package")
    }
    if (slot.isBlank()) {
        return copy(visibleError = "Enter your slot name before connecting.")
            .withConnectionLog("Connect blocked: slot is required")
    }
    val serverUri = connectionServerUri()
    if (serverUri.startsWith("ws://", ignoreCase = true) && password.isNotBlank()) {
        return copy(
            insecureConnectionPrompt =
                InsecureConnectionPrompt(
                    serverUri = serverUri,
                    slotName = slot,
                    password = password,
                    game = game,
                )
        )
    }
    return connect(operationContext, serverUri, slot, password, game, onConnecting)
}

internal suspend fun TrackerDomainState.connect(
    operationContext: TrackerDependencies,
    serverUri: String,
    slotName: String,
    password: String,
    game: String?,
    onConnecting: suspend (TrackerDomainState) -> Unit,
): TrackerDomainState {
    val connectingState =
        copy(
                connectionStatus = TrackerConnectionStatus.Connecting,
                connectionDetail = serverUri,
                connectionGame = game,
                connectionRefusal = null,
                backgroundDisconnectScheduled = false,
                visibleError = null,
            )
            .withConnectionLog("Connect request started")
    onConnecting(connectingState)
    return runCatching {
            operationContext.archipelagoInteractor.connect(
                ArchipelagoConnectRequest(
                    serverUri = serverUri,
                    slotName = slotName,
                    password = password.ifBlank { null },
                    game = game,
                    tags = setOf("Tracker"),
                    manualClient =
                        loadedPackage?.let { imported ->
                            imported.loadedPackage.pack.variants.any {
                                it.uid == imported.selectedVariantUid && "apmanual" in it.flags
                            }
                        } == true,
                )
            )
        }
        .fold(
            onSuccess = { connectingState },
            onFailure = {
                connectingState
                    .copy(
                        connectionStatus = TrackerConnectionStatus.Disconnected,
                        connectionDetail = null,
                        connectionGame = null,
                        visibleError = CONNECTION_FAILED_MESSAGE,
                    )
                    .withConnectionLog("Connect failed")
            },
        )
}

internal suspend fun TrackerDomainState.connectGoogleApprovalTestSession(
    operationContext: TrackerDependencies
): TrackerDomainState {
    val savedPackage = loadedPackage
    operationContext.logger.info(
        if (savedPackage == null) {
            "Starting Google approval test session with the approval fixture"
        } else {
            "Starting Google approval test session with saved pack ${savedPackage.file.displayName}"
        }
    )
    return runCatching { savedPackage ?: operationContext.googleApprovalTestPackageProvider() }
        .fold(
            onSuccess = { testPackage ->
                val availableMapNames =
                    testPackage.loadedPackage.mapViews.mapNamesDepthFirst().ifEmpty {
                        testPackage.loadedPackage.maps.map { it.name }
                    }
                clearTrackerProgress()
                    .copy(
                        importedPackageName = testPackage.file.displayName,
                        importedPackagePath = testPackage.file.platformPath,
                        packageLoad = null,
                        loadedPackage = testPackage,
                        trackerMode =
                            if (savedPackage == null) TrackerMode.PopTracker else trackerMode,
                        selectedMapName =
                            selectedMapName?.takeIf { it in availableMapNames }
                                ?: availableMapNames.firstOrNull(),
                        mapBackStack = emptyList(),
                        connectionStatus = TrackerConnectionStatus.Connected,
                        connectionDetail = null,
                        connectionGame = testPackage.loadedPackage.pack.gameName,
                        backgroundDisconnectScheduled = false,
                        isGoogleApprovalTestSession = true,
                        textMessages = emptyList(),
                        visibleError = null,
                    )
                    .withConnectionLog("Connected to approval test session")
            },
            onFailure = { error ->
                if (error is CancellationException) throw error
                operationContext.logger.error("Google approval test package failed to load", error)
                copy(visibleError = "Could not load approval test tracker.")
                    .withConnectionLog("Approval test package failed to load")
            },
        )
}

internal suspend fun TrackerDomainState.disconnect(
    operationContext: TrackerDependencies
): TrackerDomainState {
    if (!isGoogleApprovalTestSession) operationContext.archipelagoInteractor.disconnect()
    return copy(
            connectionStatus = TrackerConnectionStatus.Disconnected,
            connectionDetail = null,
            connectionGame = null,
            backgroundDisconnectScheduled = false,
            isGoogleApprovalTestSession = false,
        )
        .withConnectionLog("Disconnected")
}

internal fun TrackerDomainState.connectionServerUri(): String {
    val rawServer = server.ifBlank { DEFAULT_ARCHIPELAGO_SERVER }.trim().trimEnd('/')
    val protocol =
        serverProtocol.takeIf { it in ARCHIPELAGO_SERVER_PROTOCOLS } ?: DEFAULT_ARCHIPELAGO_PROTOCOL
    val serverWithoutProtocol = rawServer.removePrefix("wss://").removePrefix("ws://")
    val withScheme = "$protocol$serverWithoutProtocol"
    val trimmedPort = port.trim()
    if (trimmedPort.isBlank()) return withScheme

    val match = Regex("""^(wss?://)([^/:]+)(?::\d+)?$""").matchEntire(withScheme)
    return if (match != null) {
        "${match.groupValues[1]}${match.groupValues[2]}:$trimmedPort"
    } else {
        "$withScheme:$trimmedPort"
    }
}

internal fun TrackerDomainState.updateServer(value: String): TrackerDomainState {
    val trimmedValue = value.trim()
    val matchingProtocol = ARCHIPELAGO_SERVER_PROTOCOLS.firstOrNull { protocol ->
        trimmedValue.startsWith(protocol, ignoreCase = true)
    }
    return if (matchingProtocol == null) {
        copy(server = value)
    } else {
        copy(
            serverProtocol = matchingProtocol,
            server = trimmedValue.substring(matchingProtocol.length),
        )
    }
}

internal suspend fun TrackerDomainState.requestDataPackageForLoadedGame(
    operationContext: TrackerDependencies,
    reason: String,
    whenConnectionStartedWithoutGame: Boolean = false,
): TrackerDomainState {
    return requestDataPackageForGame(
        operationContext,
        game = loadedPackage?.loadedPackage?.pack?.gameName,
        reason = reason,
        whenConnectionStartedWithoutGame = whenConnectionStartedWithoutGame,
    )
}

internal suspend fun TrackerDomainState.requestDataPackageForGame(
    operationContext: TrackerDependencies,
    game: String?,
    reason: String,
    whenConnectionStartedWithoutGame: Boolean = false,
): TrackerDomainState {
    if (connectionStatus != TrackerConnectionStatus.Connected) return this
    if (game.isNullOrBlank()) return this
    if (connectionGame == game) return this
    if (whenConnectionStartedWithoutGame && connectionGame != null) return this
    operationContext.archipelagoInteractor.send(ArchipelagoCommand.GetDataPackage(setOf(game)))
    return copy(connectionGame = game).withConnectionLog("Requesting data package reason$reason")
}

internal suspend fun TrackerDomainState.subscribeMovementStorageForLoadedGame(
    operationContext: TrackerDependencies,
    reason: String,
): TrackerDomainState {
    if (connectionStatus != TrackerConnectionStatus.Connected) return this
    val keys = movementStorageKeys(operationContext)
    val newKeys = keys - subscribedMovementStorageKeys
    if (newKeys.isEmpty()) return this

    val notifyResult =
        operationContext.archipelagoInteractor.send(ArchipelagoCommand.SetNotify(newKeys))
    val getResult = operationContext.archipelagoInteractor.send(ArchipelagoCommand.Get(newKeys))
    notifyResult.onFailure { error ->
        operationContext.logger.error("Movement storage notify failed: $error")
    }
    getResult.onFailure { error ->
        operationContext.logger.error("Movement storage read failed: $error")
    }
    val nextState = copy(subscribedMovementStorageKeys = subscribedMovementStorageKeys + newKeys)
    return if (notifyResult.isSuccess || getResult.isSuccess) {
        nextState.withConnectionLog(
            "Subscribed to movement storage ${reason}: ${newKeys.size} keys"
        )
    } else {
        nextState.withConnectionLog("Movement storage subscription failed")
    }
}

internal suspend fun TrackerDomainState.movementStorageKeys(
    operationContext: TrackerDependencies
): Set<String> {
    withContext(operationContext.luaDispatcher) {
            loadedPackage?.luaSession?.locationTrackingKey(teamNumber, playerNumber)
        }
        ?.let { key ->
            return setOf(key)
        }
    if (loadedPackage?.loadedPackage?.pack?.gameName.equals("Celeste", ignoreCase = true)) {
        playerAlias?.let { alias ->
            return setOf(
                "Celeste_Open_Room_$alias",
                "Celeste_Open_Room_${teamNumber ?: 0}_$alias",
            )
        }
    }
    val playerScopedKeys = playerNumber?.let { player -> setOf("Slot:$player:Current Map") }
    if (playerScopedKeys != null) return playerScopedKeys

    val pack = loadedPackage?.loadedPackage?.pack ?: return emptySet()
    val prefixes =
        listOf(pack.uid, pack.name, pack.gameName)
            .flatMap { value ->
                val normalized = value.storageKeyPrefix()
                listOf(
                    normalized,
                    normalized.substringBefore('_'),
                    normalized.substringBefore('-'),
                )
            }
            .filter { it.isNotBlank() }
            .distinct()
    val scopedKeys = prefixes.flatMap { prefix ->
        MOVEMENT_STORAGE_SUFFIXES.flatMap { suffix ->
            listOf("$prefix:$suffix", "${prefix}_$suffix")
        }
    }
    return (MOVEMENT_STORAGE_SUFFIXES + scopedKeys).toSet()
}

private val MOVEMENT_STORAGE_SUFFIXES =
    setOf(
        "current_area",
        "current_location",
        "current_map",
        "current_room",
        "current_scene",
        "current_screen",
        "current_stage",
        "current_zone",
    )
