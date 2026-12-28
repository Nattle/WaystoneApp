package dev.nattle.waystone.feature.archipelago.data

import dev.nattle.packsanity.core.json.PopJson
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoClientVersion
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoConnectRequest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Stateless outbound wire encoding; packet ordering and optional fields remain explicit. */
internal object ArchipelagoCommandEncoder {
    fun encodeCommand(command: ArchipelagoCommand): JsonObject =
        when (command) {
            ArchipelagoCommand.Sync -> packet("cmd" to JsonPrimitive("Sync"))
            is ArchipelagoCommand.Say ->
                packet("cmd" to JsonPrimitive("Say"), "text" to JsonPrimitive(command.text))
            is ArchipelagoCommand.GetDataPackage ->
                packet(
                    "cmd" to JsonPrimitive("GetDataPackage"),
                    "games" to JsonArray(command.games.map(::JsonPrimitive)),
                )
            is ArchipelagoCommand.LocationScouts ->
                packet(
                    "cmd" to JsonPrimitive("LocationScouts"),
                    "locations" to JsonArray(command.locationIds.map(::JsonPrimitive)),
                    "create_as_hint" to JsonPrimitive(command.createAsHint),
                )
            is ArchipelagoCommand.LocationChecks ->
                packet(
                    "cmd" to JsonPrimitive("LocationChecks"),
                    "locations" to JsonArray(command.locationIds.map(::JsonPrimitive)),
                )
            is ArchipelagoCommand.StatusUpdate ->
                packet(
                    "cmd" to JsonPrimitive("StatusUpdate"),
                    "status" to JsonPrimitive(command.status),
                )
            is ArchipelagoCommand.ConnectUpdate ->
                packet(
                    *buildList<Pair<String, JsonElement>> {
                            add("cmd" to JsonPrimitive("ConnectUpdate"))
                            command.itemsHandling?.let {
                                add("items_handling" to JsonPrimitive(it))
                            }
                            command.tags?.let { add("tags" to JsonArray(it.map(::JsonPrimitive))) }
                        }
                        .toTypedArray()
                )
            is ArchipelagoCommand.CreateHints ->
                packet(
                    *buildList<Pair<String, JsonElement>> {
                            add("cmd" to JsonPrimitive("CreateHints"))
                            add("locations" to JsonArray(command.locationIds.map(::JsonPrimitive)))
                            command.player?.let { add("player" to JsonPrimitive(it)) }
                            command.status?.let { add("status" to JsonPrimitive(it)) }
                        }
                        .toTypedArray()
                )
            is ArchipelagoCommand.UpdateHint ->
                packet(
                    *buildList<Pair<String, JsonElement>> {
                            add("cmd" to JsonPrimitive("UpdateHint"))
                            add("player" to JsonPrimitive(command.player))
                            add("location" to JsonPrimitive(command.locationId))
                            command.status?.let { add("status" to JsonPrimitive(it)) }
                        }
                        .toTypedArray()
                )
            is ArchipelagoCommand.Bounce ->
                packet(
                    *buildList<Pair<String, JsonElement>> {
                            add("cmd" to JsonPrimitive("Bounce"))
                            command.teams?.let {
                                add("teams" to JsonArray(it.map(::JsonPrimitive)))
                            }
                            command.games?.let {
                                add("games" to JsonArray(it.map(::JsonPrimitive)))
                            }
                            command.slots?.let {
                                add("slots" to JsonArray(it.map(::JsonPrimitive)))
                            }
                            command.tags?.let {
                                add("tags" to JsonArray(it.map(::JsonPrimitive)))
                            }
                            command.operator?.let { add("operator" to JsonPrimitive(it)) }
                            if (command.data.isNotEmpty()) add("data" to command.data)
                        }
                        .toTypedArray()
                )
            is ArchipelagoCommand.Set ->
                packet(
                    "cmd" to JsonPrimitive("Set"),
                    "key" to JsonPrimitive(command.key),
                    "default" to command.default,
                    "want_reply" to JsonPrimitive(command.wantReply),
                    "operations" to JsonArray(command.operations),
                )
            is ArchipelagoCommand.Get ->
                packet(
                    "cmd" to JsonPrimitive("Get"),
                    "keys" to JsonArray(command.keys.map(::JsonPrimitive)),
                )
            is ArchipelagoCommand.SetNotify ->
                packet(
                    "cmd" to JsonPrimitive("SetNotify"),
                    "keys" to JsonArray(command.keys.map(::JsonPrimitive)),
                )
        }

    fun encodeCommandText(command: ArchipelagoCommand): String =
        encodePacketsText(encodeCommand(command))

    fun encodeConnectText(request: ArchipelagoConnectRequest, uuid: String): String =
        encodePacketsText(
            packet(
                "cmd" to JsonPrimitive("Connect"),
                "password" to JsonPrimitive(request.password.orEmpty()),
                "name" to JsonPrimitive(request.slotName),
                "uuid" to JsonPrimitive(uuid),
                "version" to
                    packet(
                        "major" to JsonPrimitive(ArchipelagoClientVersion.MAJOR),
                        "minor" to JsonPrimitive(ArchipelagoClientVersion.MINOR),
                        "build" to JsonPrimitive(ArchipelagoClientVersion.BUILD),
                        "class" to JsonPrimitive("Version"),
                    ),
                "items_handling" to JsonPrimitive(7),
                "tags" to JsonArray(request.tags.map(::JsonPrimitive)),
                "slot_data" to JsonPrimitive(true),
                "game" to (request.handshakeGame?.let(::JsonPrimitive) ?: JsonNull),
            )
        )

    private fun encodePacketsText(vararg packets: JsonObject): String =
        PopJson.encodeToString(JsonArray.serializer(), JsonArray(packets.toList()))

    private fun packet(vararg values: Pair<String, JsonElement>): JsonObject =
        JsonObject(values.toMap())
}
