import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

abstract class ValidateReleaseConfigurationTask : DefaultTask() {
    @get:Input abstract val versionName: Property<String>

    @get:Input abstract val versionCode: Property<String>

    @get:Input abstract val signingConfigured: Property<Boolean>

    @get:Input abstract val keystorePath: Property<String>

    @get:Input abstract val googlePlayServices: Property<Boolean>

    @get:Internal abstract val googleServicesFile: RegularFileProperty

    @TaskAction
    fun validate() {
        logger.info("Validating Android release configuration")

        require(versionName.get().matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+"))) {
            "RELEASE_VERSION_NAME must be an x.y.z semantic version."
        }
        require(versionCode.get().toIntOrNull()?.let { it in 1..2_100_000_000 } == true) {
            "RELEASE_VERSION_CODE must be an integer from 1 through 2100000000."
        }
        require(signingConfigured.get()) {
            "Release signing requires ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, " +
                "ANDROID_KEY_ALIAS, and ANDROID_KEY_PASSWORD."
        }
        require(File(keystorePath.get()).isFile) {
            "ANDROID_KEYSTORE_PATH does not point to a file."
        }
        require(!googlePlayServices.get() || googleServicesFile.get().asFile.isFile) {
            "Release builds require androidApp/google-services.json."
        }
    }
}

// Separate output trees prevent mixing artifacts from the two distribution builds.
val googlePlayServices =
    providers
        .gradleProperty("googlePlayServices")
        .orElse("true")
        .map {
            require(it == "true" || it == "false") { "googlePlayServices must be true or false" }
            it.toBoolean()
        }
        .get()

if (!googlePlayServices) layout.buildDirectory.set(layout.projectDirectory.dir("build/noGoogle"))

val releaseVersionName = providers.environmentVariable("RELEASE_VERSION_NAME")
val releaseVersionCode = providers.environmentVariable("RELEASE_VERSION_CODE")
val releaseKeystorePath = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
val releaseKeystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull
val hasReleaseSigning =
    listOf(releaseKeystorePath, releaseKeystorePassword, releaseKeyAlias, releaseKeyPassword).all {
        !it.isNullOrBlank()
    }
val releaseBundleValidator = configurations.create("releaseBundleValidator")

val validateReleaseConfiguration =
    tasks.register<ValidateReleaseConfigurationTask>("validateReleaseConfiguration") {
        group = "verification"
        description = "Fails when release version or signing metadata is missing or invalid."

        versionName.set(releaseVersionName.orElse(""))
        versionCode.set(releaseVersionCode.orElse(""))
        signingConfigured.set(hasReleaseSigning)
        keystorePath.set(releaseKeystorePath.orEmpty())
        this.googlePlayServices.set(
            project.providers
                .gradleProperty("googlePlayServices")
                .orElse("true")
                .map(String::toBoolean)
        )
        googleServicesFile.set(layout.projectDirectory.file("google-services.json"))
    }

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.oss.licenses)
    alias(libs.plugins.screenshot)
}

// Keep unconfigured local builds working; Firebase is activated as soon as the
// app-specific configuration downloaded from the Firebase console is present.
if (googlePlayServices && file("google-services.json").isFile) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_11 } }

dependencies {
    add(releaseBundleValidator.name, libs.bundletool)

    androidTestImplementation(libs.androidx.testExt.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)

    implementation(project(":shared"))
    implementation(packsanity.android.runtime)
    debugRuntimeOnly(project(path = ":shared", configuration = "androidRuntimeJarElements"))
    implementation(libs.compose.components.resources)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.runtimeKtx)
    implementation(libs.androidx.security.crypto)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.orhanobut.logger)
    if (googlePlayServices) implementation(libs.play.billing)

    implementation(libs.compose.uiToolingPreview)
    implementation(libs.compose.material3)
    if (googlePlayServices) {
        implementation(platform(libs.firebase.bom))
        implementation(libs.firebase.analytics)
        implementation(libs.firebase.crashlytics)
        implementation(libs.firebase.crashlytics.ndk)
        implementation(libs.firebase.firestore)
    }
    debugImplementation(libs.compose.uiTooling)
    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.compose.uiTooling)
}

val stageBundledApWorldAssets =
    tasks.register<Sync>("stageBundledApWorldAssets") {
        dependsOn(":universalTrackerRuntime:stageUniversalTrackerPython")
        from(
            rootProject
                .project(":universalTrackerRuntime")
                .layout
                .buildDirectory
                .dir("staged-python")
        ) {
            include("bundled-apworlds/**")
            include("notices/**")
            eachFile { if (relativePath.segments.first() == "notices") path = "modules/$path" }
        }
        into(layout.buildDirectory.dir("generated/bundledApWorldAssets"))
    }

android {
    sourceSets.named("main") {
        assets.srcDir(layout.buildDirectory.dir("generated/bundledApWorldAssets").get().asFile)
    }
    sourceSets.getByName("main") {
        kotlin.directories.add(
            if (googlePlayServices) "src/googlePlay/kotlin" else "src/noGoogle/kotlin"
        )
        manifest.srcFile(
            if (googlePlayServices) "src/googlePlay/AndroidManifest.xml"
            else "src/main/AndroidManifest.xml"
        )
    }
    if (googlePlayServices) {
        sourceSets
            .getByName("androidTest")
            .kotlin
            .directories
            .add("src/googlePlayAndroidTest/kotlin")
    }
    namespace = "dev.nattle.waystone"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        buildConfigField("boolean", "GOOGLE_PLAY_SERVICES", googlePlayServices.toString())
        applicationId = "dev.nattle.waystone"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = releaseVersionCode.map(String::toInt).orElse(1).get()
        versionName = releaseVersionName.orElse("0.0.0-dev").get()
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
    // Preserve CPython standard-library packages whose directory names begin with `_`.
    // Android's default asset ignore pattern drops `<dir>_*` otherwise.
    androidResources {
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~"
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    buildTypes {
        getByName("debug") {
            // Keep debug installed alongside the production app on a device.
            applicationIdSuffix = ".dev"
        }
        create("billingTest") {
            // License testers can sideload debug-signed builds only when the package matches
            // the Play Console app, so this test-only variant uses the production app ID.
            initWith(getByName("debug"))
            applicationIdSuffix = ""
            versionNameSuffix = "-billing-test"
            matchingFallbacks += listOf("debug")
        }
        getByName("release") {
            // R8 minification/obfuscation is required for every release artifact,
            // including the directly distributed APK produced by assembleRelease.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            if (googlePlayServices && file("google-services.json").isFile) {
                configure<CrashlyticsExtension> {
                    nativeSymbolUploadEnabled = true
                }
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(releaseVersionCode.map(String::toInt).orElse(0))
            output.versionName.set(releaseVersionName.orElse("missing-release-version"))
        }
    }
}

tasks
    .matching { it.name == "preReleaseBuild" }
    .configureEach { dependsOn(validateReleaseConfiguration) }

tasks.register<JavaExec>("validateReleaseBundle") {
    group = "verification"
    description = "Builds and validates the signed release Android App Bundle."
    dependsOn("bundleRelease")
    classpath = releaseBundleValidator
    mainClass.set("com.android.tools.build.bundletool.BundleToolMain")
    args(
        "validate",
        "--bundle=${layout.buildDirectory.file("outputs/bundle/release/androidApp-release.aab").get().asFile}",
    )
}

if (!googlePlayServices) {
    configurations.configureEach {
        if (name.endsWith("RuntimeClasspath") || name.endsWith("CompileClasspath")) {
            resolutionStrategy.eachDependency {
                check(
                    !requested.group.startsWith("com.google.firebase") &&
                        !requested.group.startsWith("com.google.android.gms") &&
                        !requested.group.startsWith("com.android.billingclient") &&
                        !requested.group.startsWith("com.google.android.play")
                ) {
                    "Google dependency is forbidden in the no-Google distribution: $requested"
                }
            }
        }
    }
}

tasks.named("preBuild") { dependsOn(stageBundledApWorldAssets) }

// AGP can report a replacement AAR asset as added while its old compressed entry is still present.
val packSanityLock =
    providers
        .fileContents(rootProject.layout.projectDirectory.file("gradle/packsanity.lock.json"))
        .asText

tasks
    .matching { it.name.startsWith("compress") && it.name.endsWith("Assets") }
    .configureEach {
        inputs.property("packSanityReleaseLock", packSanityLock)
    }
