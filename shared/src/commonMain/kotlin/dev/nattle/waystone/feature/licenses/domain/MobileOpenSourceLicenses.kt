package dev.nattle.waystone.feature.licenses.domain

/**
 * Licenses for the direct libraries linked by the shared iOS framework and iOS application. Android
 * uses its build-generated, transitive dependency catalog instead.
 */
fun iosOpenSourceLicenseGroups(
    vendoredRuntimeLicenses: List<OssLicenseGroup> = emptyList()
): List<OssLicenseGroup> =
    listOf(
        OssLicenseGroup(
            title = "Apache License 2.0",
            components =
                listOf(
                    "Compose Multiplatform",
                    "Firebase Analytics",
                    "Firebase Firestore",
                    "Koin",
                    "Kotlin",
                    "Kotlinx Coroutines",
                    "Kotlinx Serialization",
                    "Ktor",
                    "Multiplatform Markdown Renderer",
                    "Okio",
                ),
            notices = listOf("https://www.apache.org/licenses/LICENSE-2.0.txt"),
        )
    ) + vendoredRuntimeLicenses

/** The two files come from the same PackSanity release as the native libraries. */
fun packSanityLicenseGroup(readNotice: (String) -> String): OssLicenseGroup =
    OssLicenseGroup(
        title = "GPL-3.0-only",
        components = listOf("Waystone", "PackSanity", "PopTracker 0.36.0"),
        notices = listOf(readNotice("LICENSE"), readNotice("THIRD_PARTY_NOTICES.md")),
    )

fun universalTrackerLicenseGroups(readNotice: (String) -> String): List<OssLicenseGroup> =
    listOf(
        OssLicenseGroup(
            title = "MIT License",
            components =
                listOf(
                    "Archipelago 0.6.8",
                    "Universal Tracker 0.3.10",
                    "PyYAML 6.0.3",
                    "schema 0.7.8",
                ),
            notices =
                listOf(
                    readNotice("Archipelago-MIT.txt"),
                    readNotice("UniversalTracker-MIT.txt"),
                    readNotice("PyYAML-MIT.txt"),
                    readNotice("schema-MIT.txt"),
                ),
        ),
        OssLicenseGroup(
            title = "Python Software Foundation License Version 2",
            components = listOf("CPython 3.13.15", "typing-extensions 4.15.0"),
            notices =
                listOf(
                    readNotice("CPython-PSF-2.txt"),
                    readNotice("typing-extensions-PSF-2.txt"),
                ),
        ),
        OssLicenseGroup(
            title = "BSD 2-Clause License",
            components = listOf("packaging 26.1"),
            notices = listOf(readNotice("packaging/LICENSE.BSD")),
        ),
        OssLicenseGroup(
            title = "Mozilla Public License 2.0",
            components = listOf("pathspec 1.0.4"),
            notices = listOf(readNotice("pathspec-MPL-2.txt")),
        ),
    )
