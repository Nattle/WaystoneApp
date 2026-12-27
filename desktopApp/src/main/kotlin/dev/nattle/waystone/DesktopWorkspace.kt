package dev.nattle.waystone

import dev.nattle.waystone.feature.tracker.domain.DEFAULT_ARCHIPELAGO_PROTOCOL
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerConnection
import dev.nattle.waystone.feature.tracker.domain.SavedTrackerSession
import dev.nattle.waystone.feature.tracker.domain.TrackerMode
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger

internal fun desktopDataDirectory(): File {
    val home = File(System.getProperty("user.home"))
    val appData =
        when {
            System.getProperty("os.name").startsWith("Mac") ->
                home.resolve("Library/Application Support")
            System.getProperty("os.name").startsWith("Windows") ->
                System.getenv("LOCALAPPDATA")?.let(::File) ?: home.resolve("AppData/Local")
            else ->
                System.getenv("XDG_DATA_HOME")?.takeIf { File(it).isAbsolute }?.let(::File)
                    ?: home.resolve(".local/share")
        }
    return System.getenv("WAYSTONE_DATA_DIR")?.let(::File) ?: appData.resolve("Waystone")
}

internal data class DesktopSlot(
    val summary: SavedTrackerSession,
    val protocol: String,
    val packageFile: File?,
    val variantUid: String?,
    val sourceId: String?,
)

internal class DesktopWorkspace(private val directory: File) {
    private val slotsDirectory = directory.resolve("slots")
    private val appearanceFile = directory.resolve("appearance.properties")
    private val logger = Logger.getLogger(DesktopWorkspace::class.java.name)
    private val appearance = read(appearanceFile)
    private val slots =
        slotsDirectory
            .listFiles()
            .orEmpty()
            .filter { it.extension == "properties" }
            .mapNotNull(::readSlot)
            .associateBy { it.summary.id }
            .toMutableMap()

    fun summaries(): List<SavedTrackerSession> =
        slots.values.map(DesktopSlot::summary).sortedByDescending { it.lastUsedEpochMillis }

    fun slot(id: String): DesktopSlot? = slots[id]

    fun saveSlot(
        id: String?,
        connection: SavedTrackerConnection,
        mode: TrackerMode,
        loaded: DesktopLoadedPackage?,
    ): String {
        val existing = id?.let(slots::get)?.summary
        val slotId = existing?.id ?: UUID.randomUUID().toString()
        val pack = loaded?.imported
        val game = pack?.loadedPackage?.pack?.gameName
        save(
            DesktopSlot(
                summary =
                    SavedTrackerSession(
                        id = slotId,
                        displayName =
                            existing?.displayName
                                ?: connection.username.trim().ifEmpty {
                                    game ?: pack?.file?.displayName.orEmpty()
                                },
                        server = connection.server,
                        port = connection.port,
                        username = connection.username,
                        trackerMode = mode,
                        gameName = game,
                        packageName = pack?.file?.displayName,
                        lastUsedEpochMillis = System.currentTimeMillis(),
                        groupName =
                            connection.groupName?.trim()?.takeIf(String::isNotEmpty)
                                ?: existing?.groupName?.takeIf { connection.groupName == null },
                    ),
                protocol = connection.serverProtocol,
                packageFile = pack?.file?.platformPath?.let(::File),
                variantUid = pack?.selectedVariantUid,
                sourceId = loaded?.sourceId,
            )
        )
        return slotId
    }

    fun rename(id: String, name: String) {
        val slot = slots[id] ?: return
        save(slot.copy(summary = slot.summary.copy(displayName = name)))
    }

    fun delete(id: String) {
        if (id in slots) {
            Files.deleteIfExists(slotsDirectory.resolve("$id.properties").toPath())
            slots.remove(id)
        }
    }

    fun preference(key: String): String? = appearance.getProperty(key)

    fun setPreference(key: String, value: String) {
        appearance.setProperty(key, value)
        write(appearanceFile, appearance)
    }

    private fun save(slot: DesktopSlot) {
        val summary = slot.summary
        write(
            slotsDirectory.resolve("${summary.id}.properties"),
            Properties().apply {
                setProperty("name", summary.displayName)
                setProperty("server", summary.server)
                setProperty("port", summary.port)
                setProperty("username", summary.username)
                setProperty("mode", summary.trackerMode.name)
                setProperty("lastUsed", summary.lastUsedEpochMillis.toString())
                setProperty("protocol", slot.protocol)
                summary.gameName?.let { setProperty("game", it) }
                summary.groupName?.let { setProperty("group", it) }
                slot.packageFile?.let { setProperty("package", it.absolutePath) }
                slot.variantUid?.let { setProperty("variant", it) }
                slot.sourceId?.let { setProperty("source", it) }
            },
        )
        slots[summary.id] = slot
    }

    private fun readSlot(file: File): DesktopSlot? {
        val props = read(file)
        val mode =
            TrackerMode.entries.firstOrNull { it.name == props.getProperty("mode") } ?: return null
        val archive = props.getProperty("package")?.let(::File)
        return DesktopSlot(
            summary =
                SavedTrackerSession(
                    id = file.nameWithoutExtension,
                    displayName = props.getProperty("name", ""),
                    server = props.getProperty("server", ""),
                    port = props.getProperty("port", ""),
                    username = props.getProperty("username", ""),
                    trackerMode = mode,
                    gameName = props.getProperty("game"),
                    packageName = archive?.name,
                    lastUsedEpochMillis = props.getProperty("lastUsed", "0").toLongOrNull() ?: 0,
                    groupName = props.getProperty("group"),
                ),
            protocol = props.getProperty("protocol", DEFAULT_ARCHIPELAGO_PROTOCOL),
            packageFile = archive,
            variantUid = props.getProperty("variant"),
            sourceId = props.getProperty("source"),
        )
    }

    private fun read(file: File): Properties =
        Properties().apply {
            if (file.isFile) {
                try {
                    file.inputStream().use(::load)
                } catch (error: Exception) {
                    clear()
                    logger.log(Level.WARNING, "Could not read Waystone workspace settings", error)
                }
            }
        }

    private fun write(file: File, properties: Properties) {
        Files.createDirectories(file.parentFile.toPath())
        val temporary = Files.createTempFile(file.parentFile.toPath(), ".workspace-", ".tmp")
        try {
            Files.newOutputStream(temporary).use { properties.store(it, null) }
            Files.move(
                temporary,
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
