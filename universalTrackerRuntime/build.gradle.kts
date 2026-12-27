plugins { base }

// Only the adapter checks need the exact CPython version shipped by PackSanity.
val windows = System.getProperty("os.name").startsWith("Windows")
val bootstrapPython = if (windows) "python" else "python3"
val stagedPython = layout.buildDirectory.dir("staged-python")
val lock = rootProject.file("gradle/packsanity.lock.json")
val version = packsanity.versions.release.get()
val runtimeAar =
    rootProject.file(
        "build/packsanity/$version/maven/dev/nattle/packsanity/runtime-android/$version/runtime-android-$version.aar"
    )
val imports = rootProject.file("imports.json")
val archipelago = providers.gradleProperty("utArchipelagoSource")

val pythonLock = rootProject.file("desktopApp/ut-python.lock.json")
val hostRuntime = layout.buildDirectory.dir("verification-runtime")
val pythonCommand =
    hostRuntime.get().file(if (windows) "python/python.exe" else "python/bin/python3").asFile
val stageVerificationPython =
    tasks.register<Exec>("stageVerificationPython") {
        group = "verification"
        description = "Prepare checksum-pinned CPython for Universal Tracker tests."
        val script = rootProject.file("scripts/stage-desktop-ut.py")
        inputs.files(script, lock, pythonLock)
        inputs.property("os", System.getProperty("os.name"))
        inputs.property("arch", System.getProperty("os.arch"))
        outputs.dir(hostRuntime)
        commandLine(
            bootstrapPython,
            script,
            "--python-only",
            "--python-lock",
            pythonLock,
            "--packsanity-lock",
            lock,
            "--cache",
            rootProject.file("build/desktop-python-archives"),
            "--output",
            hostRuntime.get().asFile,
        )
    }

val stageCatalog =
    tasks.register<Exec>("stageUniversalTrackerPython") {
        group = "universal tracker"
        description = "Package bundled APWorlds and extract notices from the pinned PackSanity AAR."
        inputs.files(lock, runtimeAar, imports, file("tools/stage_catalog.py"))
        inputs.property("archipelagoSource", archipelago.orElse(""))
        outputs.dir(stagedPython)
        commandLine(
            bootstrapPython,
            "-B",
            file("tools/stage_catalog.py"),
            "--lock",
            lock,
            "--aar",
            runtimeAar,
            "--imports",
            imports,
            "--output",
            stagedPython.get().asFile,
        )
        archipelago.orNull?.let { args("--archipelago-source", file(it)) }
    }

val testUniversalTrackerPython =
    tasks.register<Exec>("testUniversalTrackerPython") {
        group = "verification"
        description = "Check Waystone catalog packaging against the actual PackSanity runtime."
        dependsOn(stageVerificationPython)
        inputs.files(lock, runtimeAar, imports)
        inputs.dir("tools")
        environment("PACKSANITY_AAR", runtimeAar.absolutePath)
        commandLine(pythonCommand, "-I", "-B", "-m", "unittest", "discover", "-s", "tools")
    }

val verifyBundledApWorlds =
    tasks.register<Exec>("verifyBundledApWorlds") {
        group = "verification"
        description = "Import each bundled world with the released PackSanity adapter."
        dependsOn(stageCatalog, stageVerificationPython)
        inputs.dir(stagedPython)
        inputs.files(runtimeAar, file("tools/verify_bundled_worlds.py"))
        commandLine(
            pythonCommand,
            "-B",
            "-S",
            file("tools/verify_bundled_worlds.py"),
            "--modules",
            stagedPython.get().asFile,
        )
        environment("PYTHONPATH", stagedPython.get().asFile.absolutePath)
    }

tasks.named("check") { dependsOn(testUniversalTrackerPython, verifyBundledApWorlds) }
