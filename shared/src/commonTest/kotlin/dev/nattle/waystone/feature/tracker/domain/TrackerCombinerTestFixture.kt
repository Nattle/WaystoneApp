package dev.nattle.waystone.feature.tracker.domain

import dev.nattle.packsanity.core.logging.NoOpPopLogger
import dev.nattle.packsanity.feature.packruntime.domain.LuaPackRuntime
import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntime
import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerPackage
import dev.nattle.waystone.feature.archipelago.data.FakeArchipelagoRepository
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoCommand
import dev.nattle.waystone.feature.archipelago.domain.ArchipelagoInteractor
import kotlin.test.assertEquals
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.approval_test_destination
import waystone.shared.generated.resources.approval_test_overworld_entrance
import waystone.shared.generated.resources.approval_test_small_key_cache

internal suspend fun googleApprovalTestPackage() =
    buildGoogleApprovalTestPackage(byteArrayOf(1), byteArrayOf(2)) { resource ->
        when (resource) {
            Res.string.approval_test_overworld_entrance -> "North trail gate"
            Res.string.approval_test_destination -> "Leads to Dungeon antechamber"
            Res.string.approval_test_small_key_cache -> "Small Key Cache"
            else -> "Demo label"
        }
    }

abstract class TrackerCombinerTestFixture {
    protected val archipelagoRepository = FakeArchipelagoRepository()

    protected val combiner =
        TrackerCombiner(
            NoOpPopLogger,
            ArchipelagoInteractor(archipelagoRepository),
            googleApprovalTestPackageProvider = { googleApprovalTestPackage() },
        )

    protected fun combinerWithPackageUpdates(repository: PackageUpdateRepository) =
        TrackerCombiner(
            NoOpPopLogger,
            ArchipelagoInteractor(FakeArchipelagoRepository()),
            PackageUpdateInteractor(repository),
            googleApprovalTestPackageProvider = { googleApprovalTestPackage() },
        )

    protected fun updateablePackage(version: String = "1.0.0"): ImportedTrackerPackage {
        val imported = fakeImportedPackage()
        return imported.copy(
            loadedPackage =
                imported.loadedPackage.copy(
                    pack =
                        imported.loadedPackage.pack.copy(
                            packageVersion = version,
                            versionsUrl = "https://updates.example.com/versions.json",
                        )
                )
        )
    }

    protected fun assertMovementStorageCommandsWereSent() {
        val notify =
            archipelagoRepository.sentCommands
                .filterIsInstance<ArchipelagoCommand.SetNotify>()
                .last()
        val get =
            archipelagoRepository.sentCommands.filterIsInstance<ArchipelagoCommand.Get>().last()
        assertEquals(notify.keys, get.keys)
        assertEquals(setOf("Slot:1:Current Map"), notify.keys)
    }
}

internal class RecordingPackageUpdateRepository(
    private val availableUpdate: PackUpdate? = null,
    private val updatedPackage: ImportedTrackerPackage? = null,
) : PackageUpdateRepository {
    override val isAvailable = true
    val trustedHosts = mutableSetOf<String>()
    val checkedPacks = mutableListOf<TrackerPack>()
    val downloadedUpdates = mutableListOf<PackUpdate>()

    override fun isHostTrusted(host: String): Boolean = host in trustedHosts

    override fun trustHost(host: String) {
        trustedHosts += host
    }

    override suspend fun checkForUpdate(pack: TrackerPack): Result<PackUpdate?> {
        checkedPacks += pack
        return Result.success(availableUpdate?.takeIf { it.currentVersion == pack.packageVersion })
    }

    override suspend fun downloadUpdate(update: PackUpdate): Result<ImportedTrackerPackage> {
        downloadedUpdates += update
        return updatedPackage?.let(Result.Companion::success)
            ?: Result.failure(IllegalStateException("No updated package configured"))
    }
}

internal class RecordingTrackerRuntimeDiagnostics : TrackerRuntimeDiagnostics {
    val started = mutableListOf<String>()
    val finished = mutableListOf<FinishedCallback>()

    override fun luaCallbackStarted(packName: String, eventName: String) {
        started += "$packName|$eventName"
    }

    override fun luaCallbackFinished(
        packName: String,
        eventName: String,
        durationMillis: Long,
        outcome: LuaCallbackOutcome,
    ) {
        finished += FinishedCallback(packName, eventName, durationMillis, outcome)
    }

    data class FinishedCallback(
        val packName: String,
        val eventName: String,
        val durationMillis: Long,
        val outcome: LuaCallbackOutcome,
    )
}

internal class RecordingUniversalTrackerBridge(private val requiresYaml: Boolean = false) :
    UniversalTrackerJsonRuntime {
    var lastState: String? = null
    var closed = false

    override fun loadTrackerPackage(requestJson: String): String =
        """{"version":"${UniversalTrackerPackage.VERSION}"}"""

    override fun loadWorld(requestJson: String): String =
        """{"games":["Death's Door"],"requires_yaml_by_game":{"Death's Door":$requiresYaml}}"""

    override fun initializeTracker(requestJson: String): String = RESULT

    override fun updateState(stateJson: String): String {
        lastState = stateJson
        return RESULT
    }

    override fun close() {
        closed = true
    }

    private companion object {
        const val RESULT =
            """{"game":"Death's Door","slot":1,"slot_name":"Crow","locations":[],"inventory":[],"regions":[],"required_stored_data_keys":["Slot:1:Entrances"]}"""
    }
}

internal class RecordingPackRuntime : LuaPackRuntime {
    val providerCounts = mutableMapOf<String, Int>()
    val providerCountUpdates = mutableListOf<Pair<String, Int>>()
    val providerBackedCodes = mutableSetOf<String>()
    val stringResults = mutableMapOf<String, String>()
    val integerResults = mutableMapOf<Pair<String, String>, Int>()
    val integerCalls = mutableListOf<Pair<String, String>>()
    val executedChunks = mutableListOf<String>()
    var closeCount = 0
    var registeredPathsAfterClear: String? = null

    private var refreshActive = false

    override fun beginRefresh(instructionLimit: Long) {
        check(closeCount == 0) { "Lua runtime is closed" }
        require(instructionLimit > 0)
        check(!refreshActive) { "Lua refresh already active" }
        refreshActive = true
    }

    override fun endRefresh() {
        check(closeCount == 0) { "Lua runtime is closed" }
        check(refreshActive) { "Lua refresh is not active" }
        refreshActive = false
    }

    override fun registerModule(name: String, source: String, chunkName: String) = Unit

    override fun registerPackFile(path: String, contents: ByteArray) = Unit

    override fun execute(source: String, chunkName: String) {
        executedChunks += source
        if (source.startsWith("PackSanityDispatchClear(")) {
            registeredPathsAfterClear?.let { paths ->
                stringResults["PackSanityRegisteredLoadEvents"] = paths
            }
        }
    }

    override fun setProviderCount(code: String, count: Int) {
        providerCounts[code] = count
        providerCountUpdates += code to count
    }

    override fun callBoolean(functionName: String, argument: String): Boolean =
        functionName != "PackSanityHasArchipelagoItemHandlers"

    override fun callInteger(functionName: String, argument: String): Int {
        val call = functionName to argument
        integerCalls += call
        if (argument in providerBackedCodes) return providerCounts[argument] ?: 0
        return integerResults[call] ?: 1
    }

    override fun callString(functionName: String, argument: String): String {
        if (functionName == "PackSanityRuleValues") {
            return argument
                .split('\u001D')
                .filter(String::isNotEmpty)
                .mapNotNull { record ->
                    val parts = record.split('\u001C', limit = 3)
                    val kind = parts.getOrNull(0) ?: return@mapNotNull null
                    val key = parts.getOrNull(1) ?: return@mapNotNull null
                    val value = parts.getOrNull(2) ?: return@mapNotNull null
                    val function =
                        when (kind) {
                            "lua" -> "PackSanityEvaluateRule"
                            "provider" -> "PackSanityProviderCountForRule"
                            else -> return@mapNotNull null
                        }
                    "$key\u001C${callInteger(function, value)}"
                }
                .joinToString("\u001D")
        }
        return stringResults[functionName].orEmpty()
    }

    override fun close() {
        closeCount += 1
    }
}
