package dev.nattle.waystone.feature.licenses.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OssLicenseCatalogTest {
    @Test
    fun groupsComponentsAndDeduplicatesEquivalentNotices() {
        val (metadata, licenseData) =
            catalogInput(
                "Compose UI" to "http://www.apache.org/licenses/LICENSE-2.0.txt",
                "Compose UI" to "https://www.apache.org/licenses/LICENSE-2.0.txt",
                "Ktor" to "https://opensource.org/licenses/Apache-2.0",
                "Lua" to
                    "The MIT License\nPermission is hereby granted to use substantial portions.",
                "Checker Qual" to "http://opensource.org/licenses/MIT",
            )

        val groups = OssLicenseCatalog.parse(metadata, licenseData)

        assertEquals(listOf("Apache License 2.0", "MIT License"), groups.map { it.title })
        assertEquals(listOf("Compose UI", "Ktor"), groups.first().components)
        assertEquals(listOf("Checker Qual", "Lua"), groups[1].components)
        assertEquals(
            listOf("https://www.apache.org/licenses/LICENSE-2.0.txt"),
            groups.first().notices,
        )
    }

    @Test
    fun removesTheDebugPlaceholder() {
        val notice =
            "Licenses are only provided in build variants (e.g. release) where the Android Gradle Plugin generates an app dependency list."
        val (metadata, licenseData) = catalogInput("Debug License Info" to notice)

        assertTrue(OssLicenseCatalog.parse(metadata, licenseData).isEmpty())
    }

    @Test
    fun includesVendoredLuaInTheMatchingLicenseGroup() {
        val (metadata, licenseData) =
            catalogInput("Ktor" to "https://opensource.org/licenses/Apache-2.0")

        val groups =
            OssLicenseCatalog.withVendoredComponent(
                dependencyLicenses = OssLicenseCatalog.parse(metadata, licenseData),
                component = "Lua 5.4.8",
                notice =
                    "The MIT License\nPermission is hereby granted to use substantial portions.",
            )

        assertEquals(listOf("Apache License 2.0", "MIT License"), groups.map { it.title })
        assertEquals(listOf("Lua 5.4.8"), groups[1].components)
    }

    @Test
    fun includesThePackSanityLicenseAndUpstreamNotices() {
        val group = packSanityLicenseGroup { it }
        assertEquals(listOf("LICENSE", "THIRD_PARTY_NOTICES.md"), group.notices)
        assertTrue("PackSanity" in group.components)
    }

    @Test
    fun includesNoticesForTheEmbeddedUniversalTrackerRuntime() {
        val requestedNotices = mutableListOf<String>()

        val groups = universalTrackerLicenseGroups { name ->
            requestedNotices += name
            "notice for $name"
        }

        assertEquals(
            listOf(
                "MIT License",
                "Python Software Foundation License Version 2",
                "BSD 2-Clause License",
                "Mozilla Public License 2.0",
            ),
            groups.map { it.title },
        )
        assertTrue(groups.flatMap { it.components }.contains("Archipelago 0.6.8"))
        assertTrue(groups.flatMap { it.components }.contains("CPython 3.13.15"))
        assertEquals(
            listOf(
                "Archipelago-MIT.txt",
                "UniversalTracker-MIT.txt",
                "PyYAML-MIT.txt",
                "schema-MIT.txt",
                "CPython-PSF-2.txt",
                "typing-extensions-PSF-2.txt",
                "packaging/LICENSE.BSD",
                "pathspec-MPL-2.txt",
            ),
            requestedNotices,
        )
    }

    private fun catalogInput(vararg entries: Pair<String, String>): Pair<String, ByteArray> {
        val bytes = mutableListOf<Byte>()
        val metadata =
            entries.joinToString(separator = "\n") { (name, notice) ->
                val noticeBytes = notice.encodeToByteArray()
                val offset = bytes.size
                bytes += noticeBytes.toList()
                bytes += '\n'.code.toByte()
                "$offset:${noticeBytes.size} $name"
            }
        return metadata to bytes.toByteArray()
    }
}
