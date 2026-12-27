import groovy.json.JsonSlurper
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.compose.components.resources)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.compose.uiTest)

    implementation(libs.compose.uiToolingPreview)
}

tasks.withType<Test>().configureEach {
    val liveGitHubDownload =
        providers
            .environmentVariable("WAYSTONE_DESKTOP_LIVE_DOWNLOAD")
            .map { it == "1" }
            .orElse(false)
    inputs.property("liveGitHubDownload", liveGitHubDownload)
    outputs.upToDateWhen { !liveGitHubDownload.get() }
    outputs.doNotCacheIf("GitHub releases can change between runs") { liveGitHubDownload.get() }
}

val packSanityLock =
    JsonSlurper().parse(rootProject.file("gradle/packsanity.lock.json")) as Map<*, *>
val hostOs = System.getProperty("os.name").lowercase().substringBefore(' ').replace("mac", "darwin")
val hostArch =
    when (val arch = System.getProperty("os.arch").lowercase()) {
        "arm64" -> "aarch64"
        "amd64" -> "x86_64"
        else -> arch
    }
val hasDesktopLua = "lua-$hostOs-$hostArch" in (packSanityLock["sha256"] as Map<*, *>)
val desktopResources = layout.buildDirectory.dir("desktop-resources")
// Package only current task outputs. Older builds placed JNI libraries directly
// in common/, where Compose would pick them up alongside the current host.
val packagedResources = layout.buildDirectory.dir("packaged-resources")
val stageDistributionResources =
    tasks.register<Sync>("stageDistributionResources") {
        into(packagedResources)
    }

tasks
    .matching { it.name == "prepareAppResources" }
    .configureEach {
        dependsOn(stageDistributionResources)
    }

// Compose can otherwise reuse an old app image when only resource files change.
tasks
    .matching { it.name == "createDistributable" || it.name == "createReleaseDistributable" }
    .configureEach {
        inputs.files(stageDistributionResources).withPathSensitivity(PathSensitivity.RELATIVE)
    }

val pythonPlatform =
    when (hostOs) {
        "darwin" -> "apple-darwin"
        "linux" -> "unknown-linux-gnu"
        "windows" -> "pc-windows-msvc"
        else -> null
    }
val pythonCommand = if (hostOs == "windows") "python" else "python3"
val pythonTarget = pythonPlatform?.let { "$hostArch-$it" }
val desktopPythonLock = layout.projectDirectory.file("ut-python.lock.json")
val pythonAssets = JsonSlurper().parse(desktopPythonLock.asFile) as Map<*, *>
val hasDesktopUt = pythonTarget != null && pythonTarget in (pythonAssets["sha256"] as Map<*, *>)

if (hasDesktopUt) {
    val packSanityVersion = packSanityLock["version"]
    val aar =
        rootProject.layout.projectDirectory.file(
            "build/packsanity/$packSanityVersion/maven/dev/nattle/packsanity/runtime-android/$packSanityVersion/runtime-android-$packSanityVersion.aar"
        )
    val worlds =
        rootProject.layout.projectDirectory.dir(
            "universalTrackerRuntime/build/staged-python/bundled-apworlds"
        )
    val launcher = layout.projectDirectory.file("src/main/python/worker.py")
    val stagingScript = rootProject.layout.projectDirectory.file("scripts/stage-desktop-ut.py")
    val packSanityPin = rootProject.layout.projectDirectory.file("gradle/packsanity.lock.json")
    val stagedRuntime = desktopResources.map { it.dir("common/UTRuntime") }
    val stageDesktopUt =
        tasks.register<Exec>("stageDesktopUt") {
            dependsOn(":universalTrackerRuntime:stageUniversalTrackerPython")
            inputs.files(aar, desktopPythonLock, packSanityPin, stagingScript, launcher)
            inputs.dir(worlds)
            inputs.property("pythonTarget", pythonTarget)
            outputs.dir(stagedRuntime)
            commandLine(
                pythonCommand,
                stagingScript.asFile,
                "--target",
                requireNotNull(pythonTarget),
                "--output",
                stagedRuntime.get().asFile,
                "--python-lock",
                desktopPythonLock.asFile,
                "--packsanity-lock",
                packSanityPin.asFile,
                "--aar",
                aar.asFile,
                "--worlds",
                worlds.asFile,
                "--worker",
                launcher.asFile,
                "--cache",
                rootProject.layout.projectDirectory.dir("build/desktop-python-archives").asFile,
            )
        }
    stageDistributionResources.configure {
        from(stageDesktopUt) { into("common/UTRuntime") }
        from(zipTree(aar)) {
            include(
                "assets/packsanity/notices/LICENSE",
                "assets/packsanity/notices/THIRD_PARTY_NOTICES.md",
            )
            eachFile { path = "common/notices/$name" }
            includeEmptyDirs = false
        }
    }
    tasks.withType<JavaExec>().configureEach {
        dependsOn(stageDesktopUt)
        environment("WAYSTONE_DESKTOP_UT_DIR", stagedRuntime.get().asFile.absolutePath)
    }
    tasks.withType<Test>().configureEach {
        dependsOn(stageDesktopUt)
        val verificationRuntime =
            providers
                .environmentVariable("WAYSTONE_DESKTOP_VERIFICATION_RUNTIME")
                .orElse(stagedRuntime.map { it.asFile.absolutePath })
        inputs.dir(verificationRuntime)
        environment("WAYSTONE_DESKTOP_UT_DIR", verificationRuntime.get())
    }
}

if (hasDesktopLua) {
    val stagePackSanityHost =
        tasks.register<Exec>("stagePackSanityHost") {
            commandLine("python3", rootProject.file("scripts/stage-packsanity.py"), "host")
        }
    val stageDesktopLua =
        tasks.register<Sync>("stageDesktopLua") {
            dependsOn(stagePackSanityHost)
            from(
                rootProject.layout.projectDirectory.dir(
                    "build/packsanity/${packSanityLock["version"]}/host/lib"
                )
            ) {
                include(System.mapLibraryName("packsanity_lua_jni"))
            }
            into(desktopResources.map { it.dir("common/lua") })
        }
    stageDistributionResources.configure {
        from(stageDesktopLua) { into("common/lua") }
    }
    tasks.withType<JavaExec>().configureEach {
        dependsOn(stageDesktopLua)
        environment(
            "PACKSANITY_NATIVE_DIR",
            desktopResources.get().dir("common/lua").asFile.absolutePath,
        )
    }
    tasks.withType<Test>().configureEach {
        dependsOn(stageDesktopLua)
        inputs.dir(desktopResources.map { it.dir("common/lua") })
        environment(
            "PACKSANITY_NATIVE_DIR",
            desktopResources.get().dir("common/lua").asFile.absolutePath,
        )
    }
}

compose.desktop {
    application {
        mainClass = "dev.nattle.waystone.MainKt"

        if (hasDesktopLua) jvmArgs += "-Djava.library.path=\$APPDIR/resources/lua"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            if (hasDesktopLua || hasDesktopUt) {
                appResourcesRootDir.set(packagedResources)
            }
            packageName = "dev.nattle.waystone"
            packageVersion = "1.0.0"

            macOS { iconFile.set(project.file("src/main/resources/icons/waystone.icns")) }
            windows { iconFile.set(project.file("src/main/resources/icons/waystone.ico")) }
            linux { iconFile.set(project.file("src/main/resources/icons/waystone.png")) }
        }
    }
}
