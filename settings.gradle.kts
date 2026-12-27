rootProject.name = "Waystone"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.google.android.gms.oss-licenses-plugin") {
                useModule("com.google.android.gms:oss-licenses-plugin:0.13.0")
            }
        }
    }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

val packSanityLock =
    groovy.json.JsonSlurper().parse(file("gradle/packsanity.lock.json")) as Map<*, *>
val packSanityVersion = packSanityLock["version"] as String
val pythonCommand = if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
val packSanityMaven =
    providers
        .exec {
            commandLine(pythonCommand, file("scripts/stage-packsanity.py"), "maven")
        }
        .standardOutput
        .asText
        .get()
        .trim()

dependencyResolutionManagement {
    versionCatalogs.create("packsanity") {
        version("release", packSanityVersion)
        library("loader", "dev.nattle.packsanity", "loader").versionRef("release")
        library("android-runtime", "dev.nattle.packsanity", "runtime-android").versionRef("release")
    }
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri(packSanityMaven) } }
            filter { includeGroup("dev.nattle.packsanity") }
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

include(":androidApp")

include(":desktopApp")

include(":universalTrackerRuntime")

include(":shared")

include(":smokeDriver")
