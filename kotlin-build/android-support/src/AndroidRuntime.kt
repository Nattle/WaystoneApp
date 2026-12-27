package dev.nattle.waystone.build

import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlin.io.path.*
import org.jetbrains.amper.plugins.*

/** Extract the same checksum-verified Android payload used by Gradle. */
@TaskAction(executionAvoidance = ExecutionAvoidance.Disabled)
@OptIn(ExperimentalPathApi::class)
fun prepareAndroidRuntime(
    repository: String,
    @Input appResources: Path,
    @Input releaseLock: Path,
    @Output sources: Path,
    @Output assets: Path,
    @Output jniLibs: Path,
) {
    val root = Path.of(repository).toRealPath()
    val process =
        ProcessBuilder("python3", root.resolve("scripts/stage-packsanity.py").toString(), "maven")
            .directory(root.toFile())
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start()
    val maven = process.inputStream.bufferedReader().use { it.readText().trim() }
    check(process.waitFor() == 0) { "PackSanity staging failed" }
    val runtime =
        Path.of(maven)
            .resolve("dev/nattle/packsanity/runtime-android")
            .walk()
            .filter { it.extension == "aar" }
            .single()
    listOf(sources, assets, jniLibs).forEach {
        it.deleteRecursively()
        it.createDirectories()
    }
    val fingerprint = MessageDigest.getInstance("SHA-256")
    appResources
        .walk()
        .filter { it.isRegularFile() }
        .sorted()
        .forEach { file ->
            fingerprint.update(appResources.relativize(file).toString().toByteArray())
            fingerprint.update(file.readBytes())
        }
    fingerprint.update(releaseLock.readBytes())
    ZipFile(runtime.toFile()).use { archive ->
        for (entry in archive.entries().asSequence().filter { !it.isDirectory }) {
            val destination =
                when {
                    entry.name.startsWith("jni/") ->
                        jniLibs.resolve(entry.name.removePrefix("jni/"))
                    entry.name.startsWith("assets/") ->
                        assets.resolve(entry.name.removePrefix("assets/"))
                    else -> continue
                }
            check(
                destination
                    .normalize()
                    .startsWith(if (entry.name.startsWith("jni/")) jniLibs else assets)
            )
            destination.createParentDirectories()
            archive.getInputStream(entry).use { input ->
                destination.outputStream().use(input::copyTo)
            }
        }
    }
    // Toolchain 0.13 tracks APK inputs through the runtime classpath. Make native/resource-only
    // changes visible there, so its APK cache cannot retain an older runtime payload.
    val digest = fingerprint.digest().joinToString("") { "%02x".format(it) }
    sources
        .resolve("WaystoneRuntimePayload.java")
        .writeText(
            "package dev.nattle.waystone;\n" +
                "final class WaystoneRuntimePayload { static final String SHA256 = \"$digest\"; }\n"
        )
}
