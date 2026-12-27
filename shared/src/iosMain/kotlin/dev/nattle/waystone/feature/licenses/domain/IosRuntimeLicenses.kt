package dev.nattle.waystone.feature.licenses.domain

import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSBundle

internal fun iosUniversalTrackerLicenseGroups(): List<OssLicenseGroup> {
    val resources =
        checkNotNull(NSBundle.mainBundle.resourcePath) {
            "Application bundle resources are unavailable"
        }
    fun readNotice(name: String): String {
        val path = "$resources/UTRuntime/modules/notices/$name".toPath()
        check(FileSystem.SYSTEM.exists(path)) { "Missing Universal Tracker license notice: $name" }
        return FileSystem.SYSTEM.read(path) { readUtf8() }
    }
    return universalTrackerLicenseGroups(::readNotice) + packSanityLicenseGroup(::readNotice)
}

/** Exact MIT notice copied from the pinned Archipelago source during runtime staging. */
internal fun bundledArchipelagoLicense(): String {
    val resources = checkNotNull(NSBundle.mainBundle.resourcePath)
    val path = "$resources/UTRuntime/modules/notices/Archipelago-MIT.txt".toPath()
    check(FileSystem.SYSTEM.exists(path)) { "Missing bundled Archipelago license notice" }
    return FileSystem.SYSTEM.read(path) { readUtf8() }
}
