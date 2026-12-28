package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.core.logging.RedactingPopLogger
import dev.nattle.waystone.core.logging.createPlatformLogger
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoEvent
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoRepository
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import io.ktor.websocket.send
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

class KtorArchipelagoClient(
    private val client: HttpClient = HttpClient { install(WebSockets) },
    private val protocolAdapter: ArchipelagoProtocolAdapter = ArchipelagoProtocolAdapter(),
    private val logger: PopLogger = RedactingPopLogger(createPlatformLogger()),
) : ArchipelagoRepository, AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val eventFlow = MutableSharedFlow<ArchipelagoEvent>(extraBufferCapacity = 64)
    private var session: DefaultClientWebSocketSession? = null
    private var connectionJob: Job? = null
    private var readerJob: Job? = null
    private var connected = false
    private var connectedGame: String? = null
    private var itemNamesById: Map<Long, String> = emptyMap()
    private var locationNamesById: Map<Long, String> = emptyMap()
    private var itemNamesByGame: Map<String, Map<Long, String>> = emptyMap()
    private var locationNamesByGame: Map<String, Map<Long, String>> = emptyMap()
    private var playerNamesById: Map<Int, String> = emptyMap()
    private var playerGamesById: Map<Int, String> = emptyMap()
    private var loadedDataPackageGames: Set<String> = emptySet()
    private var requestedDataPackageGames: Set<String> = emptySet()
    private var pendingReceivedItems: List<ArchipelagoEvent.ItemReceived> = emptyList()
    private var pendingLocationChecks: List<ArchipelagoEvent.LocationChecked> = emptyList()
    private var pendingMessages: List<ArchipelagoEvent.Message> = emptyList()
    private val submittedProgressMutex = Mutex()
    private var submittedProgressIdentity: String? = null
    private var submittedProgressSeed: String? = null
    private val submittedLocationChecks = mutableSetOf<Long>()
    private val submittedLocationScouts = mutableMapOf<Int, MutableSet<Long>>()
    private var submittedStatus: Int? = null

    override fun close() {
        scope.cancel()
        session?.cancel()
        client.close()
    }

    override fun events(): Flow<ArchipelagoEvent> = eventFlow.asSharedFlow()

    override suspend fun connect(request: ArchipelagoConnectRequest) {
        disconnect(emitEvent = false)
        submittedProgressMutex.withLock {
            val identity = request.progressIdentity()
            if (submittedProgressIdentity != identity) {
                submittedProgressIdentity = identity
                submittedLocationChecks.clear()
                submittedLocationScouts.clear()
                submittedStatus = null
                submittedProgressSeed = null
            }
        }
        connectedGame = null
        itemNamesById = emptyMap()
        locationNamesById = emptyMap()
        itemNamesByGame = emptyMap()
        locationNamesByGame = emptyMap()
        playerNamesById = emptyMap()
        playerGamesById = emptyMap()
        loadedDataPackageGames = emptySet()
        requestedDataPackageGames = emptySet()
        pendingReceivedItems = emptyList()
        pendingLocationChecks = emptyList()
        pendingMessages = emptyList()
        eventFlow.emit(ArchipelagoEvent.Connecting)
        if (!request.hasRequiredGame()) {
            eventFlow.emit(
                ArchipelagoEvent.Error(
                    "Missing manual client game",
                    retryable = false,
                    gameMismatch = true,
                )
            )
            return
        }
        connectionJob = scope.launch { openConnection(request) }
    }

    private suspend fun openConnection(request: ArchipelagoConnectRequest) {
        val webSocketUrl = request.serverUri.toWebSocketUrl()
        logger.info("Opening Archipelago WebSocket")
        eventFlow.emit(ArchipelagoEvent.DebugLog("Opening WebSocket"))
        val nextSession =
            try {
                client.webSocketSession(urlString = webSocketUrl)
            } catch (error: Throwable) {
                if (error is CancellationException && error !is TimeoutCancellationException)
                    throw error
                emitConnectionFailure("WebSocket open failed", error)
                return
            }
        logger.info("Archipelago WebSocket opened; waiting for RoomInfo")
        eventFlow.emit(ArchipelagoEvent.DebugLog("WebSocket opened; waiting for RoomInfo"))
        session = nextSession
        connected = true
        val roomRequest: ArchipelagoConnectRequest
        val roomInfo: ArchipelagoRoomInfo?
        try {
            roomInfo = withTimeout(10_000) { nextSession.awaitInitialServerPacket() }
            roomRequest = request.resolveRoomGame(roomInfo)
            eventFlow.emit(ArchipelagoEvent.DebugLog("Sending Connect"))
            nextSession.send(
                protocolAdapter.encodeConnectText(
                    roomRequest,
                    uuid = roomRequest.stableUuid(),
                )
            )
            logger.info("Archipelago Connect packet sent")
            eventFlow.emit(ArchipelagoEvent.DebugLog("Connect packet sent"))
        } catch (error: Throwable) {
            connected = false
            session = null
            nextSession.close()
            if (error is CancellationException && error !is TimeoutCancellationException)
                throw error
            emitConnectionFailure("Connect setup failed", error)
            return
        }
        connectedGame = roomRequest.game
        readerJob = scope.launch { readEvents(nextSession, roomRequest, roomInfo) }
    }

    override suspend fun disconnect() {
        disconnect(emitEvent = true)
    }

    private suspend fun disconnect(emitEvent: Boolean) {
        connected = false
        val currentSession = session
        session = null
        currentSession?.close()
        connectionJob?.cancelAndJoin()
        connectionJob = null
        readerJob?.cancelAndJoin()
        readerJob = null
        if (emitEvent) eventFlow.emit(ArchipelagoEvent.Disconnected)
    }

    override suspend fun send(command: ArchipelagoCommand): Result<Unit> = runCatching {
        check(connected) { "Archipelago client is not connected" }
        session?.send(protocolAdapter.encodeCommandText(command))
            ?: error("Archipelago WebSocket is not open")
        rememberSubmittedProgress(command)
    }

    private suspend fun rememberSubmittedProgress(command: ArchipelagoCommand) {
        submittedProgressMutex.withLock {
            when (command) {
                is ArchipelagoCommand.LocationChecks ->
                    submittedLocationChecks += command.locationIds
                is ArchipelagoCommand.LocationScouts ->
                    submittedLocationScouts
                        .getOrPut(command.createAsHint) { mutableSetOf() }
                        .addAll(command.locationIds)
                is ArchipelagoCommand.StatusUpdate -> submittedStatus = command.status
                else -> Unit
            }
        }
    }

    private suspend fun replaySubmittedProgress(
        activeSession: DefaultClientWebSocketSession,
        connected: ArchipelagoEvent.Connected,
    ) {
        val commands = submittedProgressMutex.withLock {
            val seed = connected.seed
            if (submittedProgressSeed != null && seed != null && submittedProgressSeed != seed) {
                logger.info("Discarding submitted progress for a different Archipelago seed")
                submittedLocationChecks.clear()
                submittedLocationScouts.clear()
                submittedStatus = null
            }
            if (seed != null) submittedProgressSeed = seed
            buildList {
                submittedLocationChecks
                    .takeIf { it.isNotEmpty() }
                    ?.let { add(ArchipelagoCommand.LocationChecks(it)) }
                submittedLocationScouts.forEach { (createAsHint, locationIds) ->
                    locationIds
                        .takeIf { it.isNotEmpty() }
                        ?.let { add(ArchipelagoCommand.LocationScouts(it, createAsHint)) }
                }
                submittedStatus?.let { add(ArchipelagoCommand.StatusUpdate(it)) }
            }
        }
        if (commands.isEmpty()) return
        logger.info("Replaying ${commands.size} submitted Archipelago progress commands")
        eventFlow.emit(ArchipelagoEvent.DebugLog("Replaying submitted Archipelago progress"))
        commands.forEach { command ->
            activeSession.send(protocolAdapter.encodeCommandText(command))
        }
    }

    private suspend fun readEvents(
        activeSession: DefaultClientWebSocketSession,
        request: ArchipelagoConnectRequest,
        roomInfo: ArchipelagoRoomInfo?,
    ) {
        var localGame = request.game
        var syncRequested = false
        val receivedItemsSynchronizer = ReceivedItemsSynchronizer()
        suspend fun requestSync(force: Boolean = false) {
            if (force || !syncRequested) {
                syncRequested = true
                eventFlow.emit(ArchipelagoEvent.DebugLog("Requesting item sync"))
                activeSession.send(protocolAdapter.encodeCommandText(ArchipelagoCommand.Sync))
            }
        }
        suspend fun requestDataPackages(games: Set<String>) {
            val missingGames =
                games
                    .filterNot { requested ->
                        loadedDataPackageGames.any { it.equals(requested, ignoreCase = true) }
                    }
                    .filterNot { requested ->
                        requestedDataPackageGames.any { it.equals(requested, ignoreCase = true) }
                    }
                    .toSet()
            if (missingGames.isEmpty()) return
            requestedDataPackageGames += missingGames
            eventFlow.emit(
                ArchipelagoEvent.DebugLog(
                    "Requesting data package for ${missingGames.joinToString()}"
                )
            )
            activeSession.send(
                protocolAdapter.encodeCommandText(ArchipelagoCommand.GetDataPackage(missingGames))
            )
        }
        runCatching {
            for (frame in activeSession.incoming) {
                if (frame is Frame.Text) {
                    val text = frame.readText()
                    eventFlow.emit(ArchipelagoEvent.DebugLog("Received ${text.packetSummary()}"))
                    val syncResult =
                        receivedItemsSynchronizer.filter(protocolAdapter.decodeEvents(text))
                    val rawEvents =
                        syncResult.events.map { it.withSeedFallback(roomInfo?.seedName) }
                    val refusal =
                        rawEvents
                            .filterIsInstance<ArchipelagoEvent.ConnectionRefused>()
                            .firstOrNull()
                    if (refusal != null) {
                        eventFlow.emit(refusal.forRoom(request, roomInfo))
                        activeSession.close()
                        break
                    }
                    // Reject the whole frame before replaying progress or forwarding slot data.
                    if (
                        rawEvents.filterIsInstance<ArchipelagoEvent.Connected>().any {
                            !it.matchesExpectedGame(request.game)
                        }
                    ) {
                        eventFlow.emit(
                            ArchipelagoEvent.Error(
                                "Slot game mismatch",
                                retryable = false,
                                gameMismatch = true,
                            )
                        )
                        activeSession.close()
                        break
                    }
                    if (syncResult.requiresSync) requestSync(force = true)
                    val connectedEvent =
                        rawEvents.filterIsInstance<ArchipelagoEvent.Connected>().firstOrNull()
                    val hasConnected = connectedEvent != null
                    connectedEvent?.let { replaySubmittedProgress(activeSession, it) }
                    rawEvents
                        .filterIsInstance<ArchipelagoEvent.Connected>()
                        .firstNotNullOfOrNull(ArchipelagoEvent.Connected::localGameName)
                        ?.let { connectedLocalGame ->
                            localGame = connectedLocalGame
                            connectedGame = connectedLocalGame
                        }
                    val eventsToEmit =
                        if (localGame != null && hasConnected) {
                            pendingLocationChecks +=
                                rawEvents.filterIsInstance<ArchipelagoEvent.LocationChecked>()
                            rawEvents.filterNot { it is ArchipelagoEvent.LocationChecked }
                        } else {
                            rawEvents
                        }
                    val dataPackagesToRequest = mutableSetOf<String>()
                    val enrichedEvents = buildList {
                        for (rawEvent in eventsToEmit) {
                            if (
                                rawEvent is ArchipelagoEvent.ItemReceived &&
                                    localGame != null &&
                                    loadedDataPackageGames.none {
                                        it.equals(localGame, ignoreCase = true)
                                    }
                            ) {
                                pendingReceivedItems += rawEvent
                                dataPackagesToRequest += localGame
                                continue
                            }
                            val enrichedEvent = enrichEvent(rawEvent)
                            when (enrichedEvent) {
                                is ArchipelagoEvent.Message -> {
                                    val missingGames =
                                        enrichedEvent
                                            .requiredDataPackageGames(
                                                playerGamesById = playerGamesById,
                                                fallbackGame = localGame,
                                            )
                                            .filterNot { required ->
                                                loadedDataPackageGames.any {
                                                    it.equals(required, ignoreCase = true)
                                                }
                                            }
                                    if (missingGames.isNotEmpty()) {
                                        pendingMessages += enrichedEvent
                                        dataPackagesToRequest += missingGames
                                    } else {
                                        add(enrichedEvent)
                                    }
                                }
                                is ArchipelagoEvent.DataPackage -> {
                                    if (
                                        localGame == null ||
                                            enrichedEvent.games.any {
                                                it.equals(localGame, ignoreCase = true)
                                            }
                                    ) {
                                        add(enrichedEvent)
                                    }
                                }
                                else -> add(enrichedEvent)
                            }
                            if (
                                enrichedEvent is ArchipelagoEvent.DataPackage &&
                                    pendingMessages.isNotEmpty()
                            ) {
                                val (readyMessages, waitingMessages) =
                                    pendingMessages.partition { message ->
                                        message
                                            .requiredDataPackageGames(
                                                playerGamesById = playerGamesById,
                                                fallbackGame = localGame,
                                            )
                                            .all { required ->
                                                loadedDataPackageGames.any {
                                                    it.equals(required, ignoreCase = true)
                                                }
                                            }
                                    }
                                addAll(readyMessages.map(::enrichEvent))
                                pendingMessages = waitingMessages
                            }
                        }
                    }
                    enrichedEvents.forEach { eventFlow.emit(it) }
                    requestDataPackages(dataPackagesToRequest)
                    val hasDataPackage = enrichedEvents.any {
                        it is ArchipelagoEvent.DataPackage
                    }
                    if (hasDataPackage) {
                        val replayedItems = pendingReceivedItems.map(::enrichEvent)
                        pendingReceivedItems = emptyList()
                        val replayedChecks = pendingLocationChecks.map(::enrichEvent)
                        pendingLocationChecks = emptyList()
                        replayedItems.forEach { eventFlow.emit(it) }
                        replayedChecks.forEach { eventFlow.emit(it) }
                    }
                    if (hasDataPackage) {
                        requestSync()
                    } else if (hasConnected) {
                        if (localGame == null) {
                            requestSync()
                        } else {
                            requestDataPackages(setOf(localGame))
                        }
                    }
                }
            }
        }
            .onFailure { error ->
                if (error !is CancellationException) {
                    eventFlow.emit(
                        ArchipelagoEvent.DebugLog(
                            "WebSocket read failed: ${error.connectionFailureMessage()}"
                        )
                    )
                    eventFlow.emit(
                        ArchipelagoEvent.Error(
                            error.message ?: "Archipelago connection failed.",
                            retryable = true,
                        )
                    )
                }
            }
        if (session == activeSession) {
            connected = false
            session = null
            eventFlow.emit(ArchipelagoEvent.Disconnected)
        }
    }

    private suspend fun emitConnectionFailure(prefix: String, error: Throwable) {
        val message = error.connectionFailureMessage()
        connected = false
        session = null
        logger.error("Archipelago $prefix: $message", error)
        eventFlow.emit(ArchipelagoEvent.DebugLog("$prefix: $message"))
        eventFlow.emit(
            ArchipelagoEvent.Error(
                message.ifBlank { "Archipelago connection failed." },
                retryable = true,
            )
        )
        eventFlow.emit(ArchipelagoEvent.Disconnected)
    }

    private fun enrichEvent(event: ArchipelagoEvent): ArchipelagoEvent =
        when (event) {
            is ArchipelagoEvent.DataPackage -> {
                itemNamesByGame += event.itemNamesByGame
                locationNamesByGame += event.locationNamesByGame
                loadedDataPackageGames += event.games
                requestedDataPackageGames =
                    requestedDataPackageGames
                        .filterNot { requested ->
                            event.games.any { it.equals(requested, ignoreCase = true) }
                        }
                        .toSet()
                connectedGame?.let { localGame ->
                    event.itemNamesByGame.caseInsensitiveValue(localGame)?.let {
                        itemNamesById += it
                    }
                    event.locationNamesByGame.caseInsensitiveValue(localGame)?.let {
                        locationNamesById += it
                    }
                }
                    ?: run {
                        itemNamesById += event.itemNamesById
                        locationNamesById += event.locationNamesById
                    }
                event
            }
            is ArchipelagoEvent.Connected -> {
                playerNamesById = event.playerNamesById
                playerGamesById = event.playerGamesById
                event
            }
            is ArchipelagoEvent.RoomUpdated -> {
                playerNamesById += event.playerNamesById
                playerGamesById += event.playerGamesById
                event.copy(
                    playerNamesById = playerNamesById,
                    playerGamesById = playerGamesById,
                )
            }
            is ArchipelagoEvent.Message ->
                event.resolveNames(
                    itemNamesById = itemNamesById,
                    locationNamesById = locationNamesById,
                    itemNamesByGame = itemNamesByGame,
                    locationNamesByGame = locationNamesByGame,
                    playerNamesById = playerNamesById,
                    playerGamesById = playerGamesById,
                )
            is ArchipelagoEvent.ItemReceived ->
                itemNamesById[event.itemId]?.let { event.copy(itemName = it) } ?: event
            is ArchipelagoEvent.LocationChecked ->
                locationNamesById[event.locationId]?.let { event.copy(locationName = it) } ?: event
            is ArchipelagoEvent.LocationScouted ->
                event.copy(
                    locationName = locationNamesById[event.locationId] ?: event.locationName,
                    itemName = itemNamesById[event.itemId] ?: event.itemName,
                )
            else -> event
        }

    private suspend fun DefaultClientWebSocketSession.awaitInitialServerPacket():
        ArchipelagoRoomInfo? {
        for (frame in incoming) {
            if (frame is Frame.Text) {
                val text = frame.readText()
                eventFlow.emit(
                    ArchipelagoEvent.DebugLog("Received initial ${text.packetSummary()}")
                )
                protocolAdapter.decodeEvents(text).forEach { eventFlow.emit(it) }
                return protocolAdapter.decodeRoomInfo(text)
            }
        }
        eventFlow.emit(ArchipelagoEvent.DebugLog("Server closed before sending RoomInfo"))
        return null
    }
}
