package dev.nattle.waystone.feature.packagecatalog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class GithubReleaseArchiveTest {
    private val source = GameTrackerSource(gameName = "Example", repository = "owner/tracker")

    @Test
    fun reviewPinsTheStableVersionWithoutDownloadingAnArchive() = runTest {
        val review =
            source.reviewPackage({ Result.success("License text") }) { url ->
                assertEquals(source.githubReleasesUrl(), url)
                Json.parseToJsonElement(
                    """[{"draft":true,"tag_name":"draft"},{"prerelease":true,"tag_name":"beta"},{"tag_name":"v2"}]"""
                )
            }
        assertEquals("License text", review.license.getOrThrow())
        assertEquals(source.copy(releaseTag = "v2"), review.source)
        assertEquals(source.packageId, review.source.packageId)
        assertEquals(
            "https://api.github.com/repos/owner/tracker/releases/tags/v2",
            review.source.githubReleasesUrl(),
        )
    }

    @Test
    fun reviewRetainsPinsAndDistinguishesMissingLicenseFromFailure() = runTest {
        for (pinned in
            listOf(
                source.copy(sourceCommit = "a".repeat(40)),
                source.copy(releaseTag = "beta"),
                source.copy(bundledAssetName = "game.apworld"),
            )) {
            var requested = false
            val review =
                pinned.reviewPackage({ Result.success(null) }) {
                    requested = true
                    error("Unexpected release lookup")
                }
            assertEquals(false, requested)
            assertEquals(pinned, review.source)
            assertEquals(null, review.license.getOrThrow())
        }
        val failed = source.reviewPackage({ Result.failure(Exception()) }) { error("Offline") }
        assertTrue(failed.license.isFailure)
        assertEquals(source, failed.source)
    }

    @Test
    fun commitPinsSelectSourceZipOrRootWorldWithoutARelease() = runTest {
        val commit = "a".repeat(40)
        val pinned = source.copy(sourceCommit = commit)
        val zip = pinned.resolveGithubArchive { error("Unexpected release lookup") }
        assertEquals("https://api.github.com/repos/owner/tracker/zipball/$commit", zip.downloadUrl)
        assertEquals("aaaaaaaaaaaa-source.zip", zip.displayName)
        val world = pinned.copy(assetName = "game.apworld", archiveExtension = ".apworld")
        val archive = world.resolveGithubArchive { error("Unexpected release lookup") }
        assertEquals(
            "https://raw.githubusercontent.com/owner/tracker/$commit/game.apworld",
            archive.downloadUrl,
        )
        assertEquals("game.apworld", archive.displayName)
        for (invalid in
            listOf(
                pinned.copy(sourceCommit = "main"),
                pinned.copy(releaseTag = "v1"),
                world.copy(assetName = "../game.apworld"),
            )) {
            assertFailsWith<IllegalArgumentException> {
                invalid.resolveGithubArchive { error("Unexpected release lookup") }
            }
        }
    }

    @Test
    fun catalogCommitPinsAlwaysResolveToValidArchiveNames() = runTest {
        TrackerPackageCatalog.entries
            .filter { it.sourceCommit != null }
            .forEach { entry ->
                val archive = entry.resolveGithubArchive { error("Unexpected release lookup") }
                assertTrue(archive.displayName.endsWith(entry.archiveExtension))
            }
    }

    @Test
    fun releaseUrlPreservesPinnedTagsAndRejectsPathCharacters() {
        assertEquals(
            "https://api.github.com/repos/owner/tracker/releases",
            source.githubReleasesUrl(),
        )
        assertEquals(
            "https://api.github.com/repos/owner/tracker/releases/tags/v1.2-rc_1",
            source.copy(releaseTag = "v1.2-rc_1").githubReleasesUrl(),
        )
        assertEquals(
            "Invalid pinned release tag for Example",
            assertFailsWith<IllegalArgumentException> {
                    source.copy(releaseTag = "v1/other").githubReleasesUrl()
                }
                .message,
        )
    }

    @Test
    fun latestSelectionSkipsDraftsAndPrereleasesInServerOrder() {
        val releases =
            Json.parseToJsonElement(
                """[
                {"draft":true,"zipball_url":"draft"},
                {"prerelease":true,"zipball_url":"preview"},
                {"tag_name":"v2","zipball_url":"stable"},
                {"tag_name":"v3","zipball_url":"later"}
            ]"""
            )
        assertEquals(
            GithubReleaseArchive("v2-source.zip", "stable", false),
            source.selectGithubReleaseArchive(releases),
        )
    }

    @Test
    fun pinnedReleaseUsesItsObjectEvenWhenMarkedPrerelease() {
        val release =
            Json.parseToJsonElement(
                """{"prerelease":true,"tag_name":"beta","zipball_url":"source"}"""
            )
        assertEquals(
            GithubReleaseArchive("beta-source.zip", "source", false),
            source.copy(releaseTag = "beta").selectGithubReleaseArchive(release),
        )
    }

    @Test
    fun poptrackerAssetWinsAndPriorityTiesKeepFirstAsset() {
        val releases =
            Json.parseToJsonElement(
                """[{"assets":[
                {"name":"other.zip","browser_download_url":"other"},
                {"name":"tracker.zip","browser_download_url":"tracker"},
                {"name":"first-POPTRACKER.ZIP","browser_download_url":"first"},
                {"name":"second-poptracker.zip","browser_download_url":"second"}
            ]}]"""
            )
        assertEquals(
            GithubReleaseArchive("first-POPTRACKER.ZIP", "first", true),
            source.selectGithubReleaseArchive(releases),
        )
    }

    @Test
    fun exactAssetIgnoresExtensionAndPriorityButMatchesCaseInsensitively() {
        val releases =
            Json.parseToJsonElement(
                """[{"assets":[
                {"name":"poptracker.zip","browser_download_url":"wrong"},
                {"name":"WORLD.APWORLD","browser_download_url":"right"}
            ]}]"""
            )
        val selected = source.copy(assetName = "world.apworld").selectGithubReleaseArchive(releases)
        assertEquals("WORLD.APWORLD", selected.displayName)
        assertEquals("right", selected.downloadUrl)
        assertTrue(selected.hasReleaseAsset)
    }

    @Test
    fun sourceArchiveFallbackIsOnlyAvailableForZipWithoutExactAsset() {
        val releases = Json.parseToJsonElement("""[{"zipball_url":"fallback"}]""")
        assertEquals(
            GithubReleaseArchive("latest-source.ZIP", "fallback", false),
            source.copy(archiveExtension = ".ZIP").selectGithubReleaseArchive(releases),
        )
        for (restricted in
            listOf(
                source.copy(assetName = "missing.zip"),
                source.copy(archiveExtension = ".apworld"),
            )) {
            assertEquals(
                "Example release does not provide ${restricted.assetName ?: restricted.archiveExtension}",
                assertFailsWith<IllegalStateException> {
                        restricted.selectGithubReleaseArchive(releases)
                    }
                    .message,
            )
        }
    }

    @Test
    fun missingAssetUrlRetainsAssetIdentityWhenFallingBackToSource() {
        val releases =
            Json.parseToJsonElement(
                """[{"assets":[{"name":"tracker.zip"}],"zipball_url":"fallback"}]"""
            )
        assertEquals(
            GithubReleaseArchive("tracker.zip", "fallback", true),
            source.selectGithubReleaseArchive(releases),
        )
    }

    @Test
    fun nonZipSourceSelectsMatchingArchiveAndDoesNotSelectUnrelatedZip() {
        val releases =
            Json.parseToJsonElement(
                """[{"assets":[
                {"name":"poptracker.zip","browser_download_url":"wrong"},
                {"name":"world.APWORLD","browser_download_url":"world"}
            ]}]"""
            )
        assertEquals(
            GithubReleaseArchive("world.APWORLD", "world", true),
            source.copy(archiveExtension = ".apworld").selectGithubReleaseArchive(releases),
        )
    }

    @Test
    fun noStableReleaseKeepsOriginalDiagnostic() {
        assertEquals(
            "No stable GitHub release is available for Example",
            assertFailsWith<IllegalStateException> {
                    source.selectGithubReleaseArchive(
                        Json.parseToJsonElement("""[{"draft":true}]""")
                    )
                }
                .message,
        )
    }
}
