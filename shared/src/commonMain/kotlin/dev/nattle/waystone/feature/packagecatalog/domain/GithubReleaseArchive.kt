package dev.nattle.waystone.feature.packagecatalog.domain

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A release decision; platforms retain transport, storage and import ownership. */
data class GithubReleaseArchive(
    val displayName: String,
    val downloadUrl: String,
    val hasReleaseAsset: Boolean,
)

/** Commit pins bypass release lookup. Never substitute an unreviewed branch tip. */
suspend fun GameTrackerSource.resolveGithubArchive(
    fetchReleases: suspend (String) -> JsonElement
): GithubReleaseArchive {
    val commit =
        sourceCommit ?: return selectGithubReleaseArchive(fetchReleases(githubReleasesUrl()))
    require(releaseTag == null && commit.matches(Regex("[0-9a-f]{40}")))
    require(repository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
    if (archiveExtension == ".zip" && assetName == null) {
        return GithubReleaseArchive(
            "${commit.take(12)}-source.zip",
            "https://api.github.com/repos/$repository/zipball/$commit",
            hasReleaseAsset = false,
        )
    }
    require(
        archiveExtension == ".apworld" &&
            assetName != null &&
            assetName.matches(Regex("[A-Za-z0-9_.-]+[.]apworld"))
    )
    return GithubReleaseArchive(
        assetName,
        "https://raw.githubusercontent.com/$repository/$commit/$assetName",
        hasReleaseAsset = true,
    )
}

fun GameTrackerSource.githubReleasesUrl(): String {
    val source = this
    source.releaseTag?.let { tag ->
        require(tag.matches(Regex("[A-Za-z0-9._-]+"))) {
            "Invalid pinned release tag for ${source.gameName}"
        }
    }
    return source.releaseTag?.let { tag ->
        "https://api.github.com/repos/${source.repository}/releases/tags/$tag"
    } ?: "https://api.github.com/repos/${source.repository}/releases"
}

/** Preserves exact asset matching, stable-release order and ZIP source fallback. */
fun GameTrackerSource.selectGithubReleaseArchive(releasesJson: JsonElement): GithubReleaseArchive {
    val source = this
    val latestRelease = selectedRelease(releasesJson)
    val asset =
        latestRelease["assets"]
            ?.jsonArray
            ?.map { it.jsonObject }
            ?.asSequence()
            ?.filter { candidate ->
                val name = candidate["name"]?.jsonPrimitive?.content.orEmpty()
                source.assetName?.equals(name, ignoreCase = true)
                    ?: name.endsWith(
                        source.archiveExtension,
                        ignoreCase = true,
                    )
            }
            ?.minByOrNull { candidate -> candidate.trackerArchivePriority() }
    val releaseTag = latestRelease["tag_name"]?.jsonPrimitive?.content ?: "latest"
    val assetName =
        asset?.get("name")?.jsonPrimitive?.content ?: "$releaseTag-source${source.archiveExtension}"
    val downloadUrl =
        asset?.get("browser_download_url")?.jsonPrimitive?.content
            ?: latestRelease["zipball_url"]?.jsonPrimitive?.content?.takeIf {
                source.assetName == null &&
                    source.archiveExtension.equals(
                        ".zip",
                        ignoreCase = true,
                    )
            }
            ?: error(
                "${source.gameName} ${source.releaseTag ?: "release"} does not provide ${source.assetName ?: source.archiveExtension}"
            )
    return GithubReleaseArchive(assetName, downloadUrl, hasReleaseAsset = asset != null)
}

private fun JsonObject.trackerArchivePriority(): Int {
    val name = this["name"]?.jsonPrimitive?.content.orEmpty()
    return when {
        name.contains("poptracker", ignoreCase = true) -> 0
        name.contains("tracker", ignoreCase = true) -> 1
        else -> 2
    }
}

private fun GameTrackerSource.selectedRelease(json: JsonElement): JsonObject =
    if (releaseTag != null) json.jsonObject
    else
        json.jsonArray
            .firstOrNull { release ->
                val value = release.jsonObject
                value["draft"]?.jsonPrimitive?.content != "true" &&
                    value["prerelease"]?.jsonPrimitive?.content != "true"
            }
            ?.jsonObject ?: error("No stable GitHub release is available for $gameName")

data class PackageReview(val source: GameTrackerSource, val license: Result<String?>)

/** Resolve only metadata before confirmation. Pin the reviewed tag for the subsequent download. */
suspend fun GameTrackerSource.reviewPackage(
    license: suspend () -> Result<String?>,
    fetchReleases: suspend (String) -> JsonElement,
): PackageReview = coroutineScope {
    val licenseResult = async { license() }
    val reviewed =
        if (isBundled || releaseTag != null || sourceCommit != null) this@reviewPackage
        else
            try {
                val tag =
                    selectedRelease(fetchReleases(githubReleasesUrl()))
                        .getValue("tag_name")
                        .jsonPrimitive
                        .content
                copy(releaseTag = tag).also { it.githubReleasesUrl() }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                // Keep the catalog's latest-stable policy if GitHub metadata is unavailable or
                // unpinnable.
                this@reviewPackage
            }
    PackageReview(reviewed, licenseResult.await())
}
