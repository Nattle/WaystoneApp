package dev.nattle.waystone

import dev.nattle.packsanity.feature.universaltracker.domain.UniversalTrackerJsonRuntime
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Logger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal class DesktopUniversalTrackerAssets
private constructor(
    private val root: File,
    private val interpreterPath: String,
    private val runtimeId: String,
    private val cacheKey: String,
) {
    fun createRuntime(dataDirectory: File): UniversalTrackerJsonRuntime {
        val interpreter = installPython(dataDirectory)
        return DesktopUniversalTrackerRuntime(interpreter, root.resolve("worker.py"), runtimeId)
    }

    fun bundledWorld(name: String): File? =
        root.resolve("bundled-apworlds").resolve(name).takeIf { it.isFile && it.name == name }

    fun notice(name: String): String = root.resolve("modules/notices").resolve(name).readText()

    /**
     * App images may store resources without executable permissions. Install once per runtime pin.
     */
    fun installPython(dataDirectory: File): File =
        synchronized(installLock) {
            val cache = dataDirectory.resolve("ut-python")
            Files.createDirectories(cache.toPath())
            FileChannel.open(
                    cache.resolve(".install.lock").toPath(),
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                )
                .use { channel ->
                    channel.lock().use {
                        val installed = cache.resolve(cacheKey)
                        val interpreter = installed.resolve(interpreterPath)
                        val partial = cache.resolve(".$cacheKey.partial")
                        deleteTree(partial)
                        if (interpreter.canExecute() && installed.resolve(".complete").isFile) {
                            return@synchronized interpreter
                        }
                        deleteTree(installed)
                        try {
                            check(root.resolve("python").copyRecursively(partial)) {
                                "Could not install bundled CPython"
                            }
                            val candidate = partial.resolve(interpreterPath)
                            check(
                                candidate.isFile &&
                                    (candidate.canExecute() || candidate.setExecutable(true, true))
                            ) {
                                "The installed CPython executable could not be started"
                            }
                            Files.createFile(partial.resolve(".complete").toPath())
                            Files.move(
                                partial.toPath(),
                                installed.toPath(),
                                StandardCopyOption.ATOMIC_MOVE,
                            )
                            interpreter
                        } finally {
                            deleteTree(partial)
                        }
                    }
                }
        }

    companion object {
        private val installLock = Any()
        private val identifier = Regex("[A-Za-z0-9._-]+")
        private val pythonVersion = Regex("[0-9]+[.][0-9]+[.][0-9]+")
        private val sha256 = Regex("[a-f0-9]{64}")

        fun installed(): DesktopUniversalTrackerAssets? {
            val root =
                System.getenv("WAYSTONE_DESKTOP_UT_DIR")?.let(::File)
                    ?: System.getProperty("compose.application.resources.dir")?.let {
                        File(it, "UTRuntime")
                    }
                    ?: return null
            return fromDirectory(root)
        }

        fun fromDirectory(root: File): DesktopUniversalTrackerAssets? {
            val metadata = root.resolve("runtime.json")
            val data =
                runCatching { Json.parseToJsonElement(metadata.readText()).jsonObject }.getOrNull()
                    ?: return null
            fun field(name: String) =
                (data[name] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            if (field("protocol") != "1") return null
            val version = field("cpythonVersion")?.takeIf(pythonVersion::matches) ?: return null
            val id = field("runtimeId")?.takeIf(identifier::matches) ?: return null
            val target = field("target")?.takeIf(identifier::matches) ?: return null
            val digest = field("pythonSha256")?.takeIf(sha256::matches) ?: return null
            val interpreter =
                if (System.getProperty("os.name").startsWith("Windows")) {
                    "python.exe"
                } else {
                    "bin/python${version.substringBeforeLast('.')}"
                }
            if (
                !root.resolve("worker.py").isFile ||
                    !root.resolve("python").resolve(interpreter).isFile ||
                    !root.resolve("modules/packsanity_ut_adapter.py").isFile
            )
                return null
            return DesktopUniversalTrackerAssets(
                root,
                interpreter,
                id,
                "$id-$target-${digest.take(12)}",
            )
        }
    }
}

private fun deleteTree(directory: File) {
    if (!Files.exists(directory.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) return
    Files.walk(directory.toPath()).use { paths ->
        paths.sorted(Comparator.reverseOrder()).forEach(Files::delete)
    }
}

/** Owns one packaged CPython process. The PackSanity adapter remains the sole tracker backend. */
private class DesktopUniversalTrackerRuntime(
    python: File,
    worker: File,
    runtimeId: String,
) : UniversalTrackerJsonRuntime {
    private val workDirectory = Files.createTempDirectory("waystone-ut-").toFile()
    private val process = start(python, worker)
    private val input = DataInputStream(process.inputStream.buffered())
    private val output = DataOutputStream(process.outputStream.buffered())
    private var closed = false

    init {
        try {
            check(withDeadline("startup") { readResponse("ready") } == runtimeId) {
                "The Universal Tracker worker reported a different runtime ID"
            }
        } catch (error: Throwable) {
            close()
            throw error
        }
    }

    override fun loadTrackerPackage(requestJson: String): String =
        call("loadTrackerPackage", requestJson)

    override fun loadWorld(requestJson: String): String = call("loadWorld", requestJson)

    override fun initializeTracker(requestJson: String): String =
        call("initializeTracker", requestJson)

    override fun updateState(stateJson: String): String = call("updateState", stateJson)

    private fun start(python: File, worker: File): Process =
        try {
            ProcessBuilder(python.absolutePath, "-I", "-B", "-S", "-X", "utf8", worker.absolutePath)
                .directory(workDirectory)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        } catch (error: Exception) {
            workDirectory.delete()
            throw error
        }

    @Synchronized
    private fun call(operation: String, json: String): String {
        check(!closed && process.isAlive) { "The Universal Tracker worker is closed" }
        val request = buildJsonObject {
            put("operation", operation)
            put("json", json)
        }
            .toString()
            .encodeToByteArray()
        require(request.size <= MAX_FRAME_BYTES) {
            "Universal Tracker request exceeded the frame limit"
        }
        return withDeadline(operation) {
            output.writeInt(request.size)
            output.write(request)
            output.flush()
            readResponse("json")
        }
    }

    private fun readResponse(field: String): String {
        val length = input.readInt()
        check(length in 1..MAX_FRAME_BYTES) { "Invalid Universal Tracker response size" }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        val response = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
        response["error"]?.jsonPrimitive?.contentOrNull?.let { error(it) }
        return checkNotNull(response[field]?.jsonPrimitive?.contentOrNull) {
            "Incomplete Universal Tracker response"
        }
    }

    private fun <T> withDeadline(operation: String, block: () -> T): T {
        val deadline =
            watchdog.schedule(
                {
                    logger.warning("Universal Tracker timed out during $operation")
                    process.destroyForcibly()
                },
                60,
                TimeUnit.SECONDS,
            )
        try {
            return block()
        } finally {
            deadline.cancel(false)
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        try {
            cleanup("close worker stdin") { output.close() }
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                process.waitFor(3, TimeUnit.SECONDS)
            }
        } catch (_: InterruptedException) {
            process.destroyForcibly()
            Thread.currentThread().interrupt()
        } finally {
            cleanup("close worker stdout") { input.close() }
            cleanup("delete worker directory") { deleteTree(workDirectory) }
        }
    }

    private inline fun cleanup(operation: String, action: () -> Unit) {
        try {
            action()
        } catch (failure: Exception) {
            logger.warning("Could not $operation (${failure.javaClass.simpleName})")
        }
    }

    companion object {
        private const val MAX_FRAME_BYTES = 64 * 1024 * 1024
        private val logger = Logger.getLogger(DesktopUniversalTrackerRuntime::class.java.name)
        private val watchdog =
            java.util.concurrent
                .ScheduledThreadPoolExecutor(1) { task ->
                    Executors.defaultThreadFactory().newThread(task).apply {
                        name = "Waystone Universal Tracker timeout"
                        isDaemon = true
                    }
                }
                .apply { removeOnCancelPolicy = true }
    }
}
