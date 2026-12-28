import org.gradle.api.tasks.testing.Test

buildscript {
    dependencies {
        constraints {
            // AGP 9.5.1 uses Tink 1.7.0 to encrypt SDK dependency metadata. Its old
            // protobuf gencode triggers GHSA-h4h5-3hr4-j3g2 during release builds.
            add("classpath", "com.google.crypto.tink:tink:1.18.0") {
                because("Use regenerated protobuf classes for SDK dependency encryption")
            }
        }
    }
}

plugins {
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidLibrary) apply false
    alias(libs.plugins.androidMultiplatformLibrary) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
    alias(libs.plugins.oss.licenses) apply false
    alias(libs.plugins.screenshot) apply false
    alias(libs.plugins.spotless)
}

// Use ktfmt's bundled compiler and coroutines so the parser has a consistent classpath.
val ktfmtArtifact = "${libs.versions.ktfmt.get()}:with-dependencies@jar"

subprojects {
    apply(plugin = "com.diffplug.spotless")
    configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        kotlin {
            target("**/*.kt")
            targetExclude("**/build/**/*.kt")
            ktfmt(ktfmtArtifact).kotlinlangStyle()
        }
        kotlinGradle {
            target("*.gradle.kts")
            ktfmt(ktfmtArtifact).kotlinlangStyle()
        }
    }
    tasks.withType<Test>().configureEach {
        // Explicit archive probes are opt-in, but their external inputs must still
        // invalidate previous test results when an archive, probe or variant changes.
        listOf(
                "WAYSTONE_VERIFICATION_ARCHIVE",
                "WAYSTONE_VERIFICATION_PROBE",
                "WAYSTONE_VERIFICATION_VARIANT",
                "WAYSTONE_VERIFICATION_PLATFORM",
                "WAYSTONE_CELESTE_ARCHIVE",
                "WAYSTONE_CELESTE_VARIANT",
                "WAYSTONE_TUNIC_ARCHIVE",
                "WAYSTONE_DARK_SOULS_ARCHIVE",
                "WAYSTONE_DOOM_ARCHIVE",
                "WAYSTONE_POPTRACKER_ARCHIVE",
            )
            .forEach { name ->
                val value = providers.environmentVariable(name).orElse("")
                inputs.property(name, value)
                if (name.endsWith("ARCHIVE") || name.endsWith("PROBE")) {
                    value.orNull
                        ?.takeIf { it.isNotBlank() }
                        ?.let { path ->
                            val input = rootProject.file(path)
                            if (input.isFile)
                                inputs.file(input).withPropertyName("${name}_contents")
                        }
                }
            }
        if (providers.gradleProperty("excludeLocalPacksCorpus").orNull == "true") {
            filter.excludeTestsMatching(
                "dev.nattle.waystone.feature.packruntime.data.LocalPacksCorpusTest"
            )
        }
        if (providers.gradleProperty("showPackCorpusProgress").orNull == "true") {
            testLogging { showStandardStreams = true }
        }
    }
}

spotless {
    kotlin {
        target(
            "kotlin-build/build-support/src/**/*.kt",
            "kotlin-build/android-support/src/**/*.kt",
            "kotlin-build/desktop-package/src/**/*.kt",
        )
        ktfmt(ktfmtArtifact).kotlinlangStyle()
    }
    kotlinGradle {
        target("*.gradle.kts")
        ktfmt(ktfmtArtifact).kotlinlangStyle()
    }
}

tasks.register("spotless") {
    group = "formatting"
    description = "Apply Spotless formatting to the root project and all subprojects."
    dependsOn(allprojects.map { it.tasks.named("spotlessApply") })
}
