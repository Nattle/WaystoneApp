package dev.nattle.waystone

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.resolveGithubArchive
import dev.nattle.waystone.feature.packagecatalog.domain.reviewPackage
import dev.nattle.waystone.feature.tracker.domain.ImportedTrackerPackage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.Path.Companion.toPath
import platform.Foundation.NSBundle
import platform.Foundation.NSLog
import platform.Foundation.NSURL

internal class IosGithubPackageDownloader(private val storage: IosPackageStorage) {
    private val githubClient =
        HttpClient(Darwin) {
            expectSuccess = false
            followRedirects = true
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }

    private suspend fun fetchReleases(
        source: GameTrackerSource,
        releasesUrl: String,
    ): kotlinx.serialization.json.JsonElement {
        val releasesResponse =
            githubClient.get(releasesUrl) {
                header(HttpHeaders.UserAgent, "Waystone")
                header(HttpHeaders.Accept, "application/vnd.github+json")
            }
        check(releasesResponse.status.isSuccess()) {
            "GitHub could not load releases for ${source.gameName} (${releasesResponse.status.value})"
        }
        return Json.parseToJsonElement(releasesResponse.body<String>())
    }

    suspend fun review(source: GameTrackerSource) =
        withContext(Dispatchers.Default) {
            source.reviewPackage({
                runCatching {
                    val response =
                        githubClient.get(
                            "https://api.github.com/repos/${source.repository}/license"
                        ) {
                            header(HttpHeaders.UserAgent, "Waystone")
                            header(HttpHeaders.Accept, "application/vnd.github.raw+json")
                        }
                    if (response.status.value == 404) null
                    else {
                        check(response.status.isSuccess())
                        response.body<String>()
                    }
                }
                    .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            }) {
                fetchReleases(source, it)
            }
        }

    suspend fun downloadLatestGithubPackage(
        source: GameTrackerSource,
        importPackage:
            suspend (NSURL, GameTrackerSource?, Boolean, String?) -> Result<ImportedTrackerPackage>,
    ): Result<ImportedTrackerPackage> =
        withContext(Dispatchers.Default) {
            source.bundledAssetName?.let { assetName ->
                val resourceRoot = checkNotNull(NSBundle.mainBundle.resourcePath)
                val path = "$resourceRoot/UTRuntime/modules/bundled-apworlds/$assetName"
                check(FileSystem.SYSTEM.exists(path.toPath())) {
                    "Bundled package $assetName is missing from this Waystone build"
                }
                NSLog("Waystone: opening bundled tracker package $assetName")
                return@withContext importPackage(
                    NSURL.fileURLWithPath(path),
                    source,
                    false,
                    assetName,
                )
            }
            storage.cachedGithubPackage(source)?.let { cachedFile ->
                NSLog("Waystone: loading cached GitHub tracker for ${source.repository}")
                return@withContext importPackage(
                    NSURL.fileURLWithPath(requireNotNull(cachedFile.platformPath)),
                    source,
                    false,
                    cachedFile.displayName,
                )
            }
            runCatching {
                NSLog("Waystone: looking up GitHub releases for ${source.repository}")
                val archiveSelection = source.resolveGithubArchive { fetchReleases(source, it) }
                val assetName = archiveSelection.displayName
                val downloadUrl = archiveSelection.downloadUrl
                if (!archiveSelection.hasReleaseAsset) {
                    NSLog(
                        "Waystone: no uploaded ZIP asset for ${source.repository}; downloading GitHub source archive"
                    )
                }
                NSLog("Waystone: downloading $assetName from ${source.repository}")
                val response =
                    githubClient.get(downloadUrl) { header(HttpHeaders.UserAgent, "Waystone") }
                check(response.status.isSuccess()) {
                    "GitHub could not download $assetName (${response.status.value})"
                }
                val declaredSize = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                check(
                    declaredSize == null ||
                        declaredSize <= PackageArchiveSafety.maxCompressedArchiveBytes
                ) {
                    "$assetName is too large to import"
                }
                val data = response.body<ByteArray>()
                check(data.size.toLong() in 4..PackageArchiveSafety.maxCompressedArchiveBytes) {
                    "$assetName is too large to import"
                }
                check(data[0] == 'P'.code.toByte() && data[1] == 'K'.code.toByte()) {
                    "GitHub returned an invalid ZIP for $assetName"
                }
                check(
                    source.sha256 == null ||
                        data.toByteString().sha256().hex() == source.sha256.lowercase()
                ) {
                    "$assetName did not match Waystone's pinned checksum"
                }
                val path = storage.saveDownloadedPackage(assetName, data)
                storage.cacheGithubPackage(source, path, assetName)
                importPackage(
                        NSURL.fileURLWithPath(path),
                        source,
                        false,
                        assetName,
                    )
                    .getOrThrow()
            }
                .onFailure { error ->
                    NSLog(
                        "Waystone: GitHub tracker download failed for ${source.repository}: ${error.message}"
                    )
                }
        }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 15_000L
        const val SOCKET_TIMEOUT_MILLIS = 30_000L
        const val REQUEST_TIMEOUT_MILLIS = 5 * 60_000L
    }
}
