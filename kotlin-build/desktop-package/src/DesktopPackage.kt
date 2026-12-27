package dev.nattle.waystone.build

import java.nio.file.Path
import java.util.jar.Attributes
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.*
import org.jetbrains.amper.plugins.*

/** Avoid Toolchain 0.13's executable-JAR collision between AndroidX and JetBrains filenames. */
@TaskAction
@OptIn(ExperimentalPathApi::class)
fun packageDesktop(@Input classpath: Classpath, @Output output: Path) {
    output.deleteRecursively()
    val app = output.resolve("waystone")
    val libs = app.resolve("lib").createDirectories()
    val names =
        classpath.resolvedFiles.mapIndexed { index, dependency ->
            check(dependency.isRegularFile()) { "Expected a runtime JAR: $dependency" }
            val name = "%03d-%s".format(index, dependency.fileName)
            dependency.copyTo(libs.resolve(name))
            "lib/$name"
        }
    val manifest =
        Manifest().apply {
            mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
            mainAttributes[Attributes.Name.MAIN_CLASS] = "dev.nattle.waystone.MainKt"
            mainAttributes[Attributes.Name.CLASS_PATH] = names.joinToString(" ")
        }
    JarOutputStream(app.resolve("waystone.jar").outputStream(), manifest).use {}
    app.resolve("README.txt")
        .writeText(
            "Waystone desktop (development target, native libraries for this build host)\nRun with Java 21 or newer: java -jar waystone.jar\nKeep the lib directory beside waystone.jar.\n"
        )
    val archive = output.resolve("waystone-desktop.zip")
    ZipOutputStream(archive.outputStream()).use { zip ->
        app.walk()
            .filter { it.isRegularFile() }
            .sorted()
            .forEach { file ->
                zip.putNextEntry(
                    ZipEntry(output.relativize(file).invariantSeparatorsPathString).apply {
                        time = 0
                    }
                )
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
    }
    println("Desktop distribution: $archive")
    println("Launch: java -jar ${app.resolve("waystone.jar")}")
}
