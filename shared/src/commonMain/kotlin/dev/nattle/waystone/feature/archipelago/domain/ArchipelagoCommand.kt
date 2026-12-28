package dev.nattle.waystone.feature.archipelago.domain

import kotlin.collections.Set as KotlinSet
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

sealed interface ArchipelagoCommand {
    data object Sync : ArchipelagoCommand

    data class Say(val text: String) : ArchipelagoCommand

    data class GetDataPackage(val games: KotlinSet<String>) : ArchipelagoCommand

    data class LocationScouts(val locationIds: KotlinSet<Long>, val createAsHint: Int) :
        ArchipelagoCommand

    data class LocationChecks(val locationIds: KotlinSet<Long>) : ArchipelagoCommand

    data class StatusUpdate(val status: Int) : ArchipelagoCommand

    data class ConnectUpdate(
        val itemsHandling: Int? = null,
        val tags: KotlinSet<String>? = null,
    ) : ArchipelagoCommand

    data class CreateHints(
        val locationIds: KotlinSet<Long>,
        val player: Int? = null,
        val status: Int? = null,
    ) : ArchipelagoCommand

    data class UpdateHint(
        val player: Int,
        val locationId: Long,
        val status: Int? = null,
    ) : ArchipelagoCommand

    data class Bounce(
        val teams: KotlinSet<Int>? = null,
        val games: KotlinSet<String>? = null,
        val slots: KotlinSet<Int>? = null,
        val tags: KotlinSet<String>? = null,
        val operator: String? = null,
        val data: JsonObject = JsonObject(emptyMap()),
    ) : ArchipelagoCommand

    data class Set(
        val key: String,
        val default: JsonElement,
        val wantReply: Boolean,
        val operations: List<JsonObject>,
    ) : ArchipelagoCommand

    data class Get(val keys: KotlinSet<String>) : ArchipelagoCommand

    data class SetNotify(val keys: KotlinSet<String>) : ArchipelagoCommand
}

data class ArchipelagoConnectRequest(
    val serverUri: String,
    val slotName: String,
    val password: String?,
    val game: String?,
    val tags: KotlinSet<String>,
    val manualClient: Boolean = false,
)

internal object ArchipelagoClientVersion {
    const val MAJOR = 0
    const val MINOR = 6
    const val BUILD = 8
    const val VERSION = "$MAJOR.$MINOR.$BUILD"
}
