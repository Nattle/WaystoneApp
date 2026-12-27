import groovy.json.JsonSlurper
import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.jvm.tasks.Jar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val packSanityRoot =
    rootProject.layout.projectDirectory.dir("build/packsanity/${packsanity.versions.release.get()}")
val stagePackSanityIos =
    tasks.register<Exec>("stagePackSanityIos") {
        commandLine("python3", rootProject.file("scripts/stage-packsanity.py"), "ios")
    }
val stageIosTrackerPayload =
    tasks.register<Sync>("stageIosTrackerPayload") {
        dependsOn(stagePackSanityIos, ":universalTrackerRuntime:stageUniversalTrackerPython")
        from(packSanityRoot.dir("ios"))
        listOf("iphoneos", "iphonesimulator").forEach { sdk ->
            from(packSanityRoot.dir("ios/notices")) { into("$sdk/modules/notices") }
            from(
                rootProject
                    .project(":universalTrackerRuntime")
                    .layout
                    .buildDirectory
                    .dir("staged-python/bundled-apworlds")
            ) {
                into("$sdk/modules/bundled-apworlds")
            }
        }
        into(rootProject.layout.projectDirectory.dir("build/packsanity/xcode"))
    }

@CacheableTask
abstract class GenerateTrackerCatalogSources : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val packsFile: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val worldsFile: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val importsFile: RegularFileProperty

    @get:OutputDirectory abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        @Suppress("UNCHECKED_CAST")
        fun records(file: File): List<Map<String, Any?>> =
            JsonSlurper().parse(file) as List<Map<String, Any?>>

        fun kotlinString(value: String) =
            value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")

        fun repository(url: String): String {
            val prefix = "https://github.com/"
            require(url.startsWith(prefix)) { "Catalog URL must be a GitHub repository: $url" }
            return url.removePrefix(prefix)
        }

        val imports =
            records(importsFile.get().asFile).associateBy {
                "${it.getValue("githubUrl")}\u0000${it["assetName"] ?: ""}"
            }
        fun unavailableReason(record: Map<String, Any?>): String? {
            val githubUrl = record.getValue("githubUrl") as String
            val assetName = record["assetName"] as String?
            return (imports["$githubUrl\u0000${assetName ?: ""}"] ?: imports["$githubUrl\u0000"])
                ?.get("unavailableReason") as String?
        }

        fun bundledAssetName(record: Map<String, Any?>): String? {
            val githubUrl = record.getValue("githubUrl") as String
            val assetName = record["assetName"] as String?
            return (imports["$githubUrl\u0000${assetName ?: ""}"] ?: imports["$githubUrl\u0000"])
                ?.get("bundledWorldDirectory")
                ?.let { assetName }
        }

        fun source(record: Map<String, Any?>, extension: String): String {
            val gameName = record.getValue("gameName") as String
            val githubUrl = record.getValue("githubUrl") as String
            val fields =
                mutableListOf(
                    "gameName = \"${kotlinString(gameName)}\"",
                    "repository = \"${kotlinString(repository(githubUrl))}\"",
                )
            unavailableReason(record)?.let {
                fields += "unavailableReason = \"${kotlinString(it)}\""
            }
            (record["releaseTag"] as String?)?.let {
                fields += "releaseTag = \"${kotlinString(it)}\""
            }
            (record["sourceCommit"] as String?)?.let {
                fields += "sourceCommit = \"${kotlinString(it)}\""
            }
            (record["assetName"] as String?)?.let {
                fields += "assetName = \"${kotlinString(it)}\""
            }
            (record["displayName"] as String?)?.let {
                fields += "displayName = \"${kotlinString(it)}\""
            }
            (record["isPrimary"] as Boolean?)?.let {
                fields += "isPrimary = $it"
            }
            bundledAssetName(record)?.let {
                fields += "bundledAssetName = \"${kotlinString(it)}\""
            }
            if (extension != ".zip") fields += "archiveExtension = \"$extension\""
            return "GameTrackerSource(${fields.joinToString()})"
        }

        val target =
            outputDirectory
                .get()
                .file(
                    "dev/nattle/waystone/feature/packagecatalog/domain/GeneratedTrackerCatalog.kt"
                )
                .asFile
        target.parentFile.mkdirs()
        target.writeText(
            buildString {
                appendLine("package dev.nattle.waystone.feature.packagecatalog.domain")
                appendLine()
                appendLine(
                    "/** Generated from packs.json, worlds.json, and imports.json. Do not edit. */"
                )
                appendLine("internal object GeneratedTrackerCatalog {")
                appendLine("    val packs = listOf(")
                records(packsFile.get().asFile).forEach {
                    appendLine("        ${source(it, ".zip")},")
                }
                appendLine("    ).sortedBy { it.gameName.lowercase() }")
                appendLine()
                appendLine("    val worlds = listOf(")
                records(worldsFile.get().asFile).forEach {
                    appendLine("        ${source(it, ".apworld")},")
                }
                appendLine("    ).sortedBy { it.gameName.lowercase() }")
                appendLine("}")
            }
        )
    }
}

compose.resources { publicResClass = true }

val generateTrackerCatalogSources =
    tasks.register<GenerateTrackerCatalogSources>("generateTrackerCatalogSources") {
        packsFile.set(rootProject.layout.projectDirectory.file("packs.json"))
        worldsFile.set(rootProject.layout.projectDirectory.file("worlds.json"))
        importsFile.set(rootProject.layout.projectDirectory.file("imports.json"))
        outputDirectory.set(
            layout.buildDirectory.dir("generated/source/trackerCatalog/commonMain/kotlin")
        )
    }

kotlin {
    sourceSets
        .getByName("commonMain")
        .kotlin
        .srcDir(generateTrackerCatalogSources.map { it.outputDirectory })

    listOf(
            iosArm64() to "iphoneos",
            iosSimulatorArm64() to "iphonesimulator",
        )
        .forEach { (iosTarget, sdk) ->
            val targetName = iosTarget.name.replaceFirstChar(Char::uppercase)
            val slice = packSanityRoot.dir("ios/$sdk")
            iosTarget.binaries.all {
                linkerOpts(slice.file("libpacksanity_lua.a").asFile.absolutePath, "-lc++")
                linkerOpts(slice.file("libpacksanity_python.a").asFile.absolutePath)
                linkerOpts(
                    "-F${slice.asFile}",
                    "-framework",
                    "Python",
                    "-Wl,-rpath,@executable_path/Frameworks",
                )
            }
            tasks
                .matching {
                    it.name.startsWith("link") && it.name.endsWith(targetName)
                }
                .configureEach { dependsOn(stagePackSanityIos) }
            tasks
                .matching { it.name == "embedAndSignAppleFrameworkForXcode" }
                .configureEach { dependsOn(stageIosTrackerPayload) }
            iosTarget.binaries.framework {
                baseName = "Shared"
                isStatic = true
            }
            if (sdk == "iphonesimulator") {
                // Native test executables use @executable_path/Frameworks rather than an app
                // bundle. Stage the same pinned runtime there so simulator tests can launch.
                val stageTestPythonFramework =
                    tasks.register<Sync>("stageIosSimulatorArm64TestPythonFramework") {
                        dependsOn(stageIosTrackerPayload)
                        from(
                            rootProject.layout.projectDirectory.dir(
                                "build/packsanity/xcode/$sdk/Python.framework"
                            )
                        )
                        into(
                            layout.buildDirectory.dir(
                                "bin/iosSimulatorArm64/debugTest/Frameworks/Python.framework"
                            )
                        )
                    }
                val stageTestPythonResources =
                    tasks.register<Sync>("stageIosSimulatorArm64TestPythonResources") {
                        dependsOn(stageIosTrackerPayload)
                        from(
                            rootProject.layout.projectDirectory.dir("build/packsanity/xcode/$sdk")
                        ) {
                            include("lib/**", "modules/**")
                        }
                        into(layout.buildDirectory.dir("bin/iosSimulatorArm64/debugTest/UTRuntime"))
                    }
                tasks
                    .matching { it.name == "iosSimulatorArm64Test" }
                    .configureEach {
                        dependsOn(stageTestPythonFramework, stageTestPythonResources)
                    }
            }
        }

    jvm()

    android {
        namespace = "dev.nattle.waystone.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions { jvmTarget = JvmTarget.JVM_11 }
        androidResources { enable = true }
        withHostTest { isIncludeAndroidResources = true }
    }

    sourceSets {
        androidMain.dependencies {
            implementation(libs.orhanobut.logger)
            implementation(packsanity.android.runtime)
            implementation(libs.androidx.activity.compose)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.ktor.client.okhttp)
        }
        commonMain.dependencies {
            api(packsanity.loader)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.markdown)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.serialization.kotlinxJson)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.okio)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.koin.core)
        }
        jvmMain.dependencies { implementation(libs.ktor.client.okhttp) }
        // Pack image transparency regressions and offscreen UI reviews use the native decoder.
        jvmTest.dependencies { runtimeOnly(compose.desktop.currentOs) }
        // Locally licensed regression inputs are absent from the public source distribution.
        jvmTest {
            kotlin.srcDir(rootProject.file("private-validation/jvmTest/kotlin"))
            resources.srcDir(rootProject.file("private-validation/jvmTest/resources"))
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
    }
}

tasks
    .matching { it.name.startsWith("compile") && it.name.contains("Kotlin") }
    .configureEach {
        dependsOn(generateTrackerCatalogSources)
    }

dependencies { androidRuntimeClasspath(libs.compose.uiTooling) }

// AGP 9.3 publishes the Android-KMP runtime classes as a directory. Gradle's
// dex artifact transform can snapshot that directory before its producing task
// fills it, yielding an APK with none of the shared classes. Publish a jar
// variant as a stable runtime input for the Android application instead.
val androidRuntimeJar =
    tasks.register<Jar>("androidRuntimeJar") {
        dependsOn("bundleLibRuntimeToDirAndroidMain")
        from(
            layout.buildDirectory.dir(
                "intermediates/runtime_library_classes_dir/androidMain/" +
                    "bundleLibRuntimeToDirAndroidMain"
            )
        )
        archiveClassifier.set("android-runtime")
    }

val androidRuntimeJarElements =
    configurations.create("androidRuntimeJarElements") {
        isCanBeConsumed = true
        isCanBeResolved = false
    }

artifacts { add(androidRuntimeJarElements.name, androidRuntimeJar) }

val stagePackSanityHost =
    tasks.register<Exec>("stagePackSanityHost") {
        commandLine("python3", rootProject.file("scripts/stage-packsanity.py"), "host")
    }

tasks.named<Test>("jvmTest") {
    dependsOn(stagePackSanityHost)
    val host = packSanityRoot.dir("host")
    inputs.dir(host)
    environment("PACKSANITY_NATIVE_DIR", host.dir("lib").asFile.absolutePath)
}
