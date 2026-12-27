package dev.nattle.waystone

import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import dev.nattle.packsanity.feature.packruntime.domain.model.PackUpdate
import dev.nattle.packsanity.feature.packruntime.domain.model.TrackerPack
import dev.nattle.packsanity.feature.packruntime.domain.model.findAvailablePackUpdate
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.resolveGithubArchive
import dev.nattle.waystone.feature.packagecatalog.domain.reviewPackage
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal data class DownloadedArchive(val file: File, val displayName: String)

/** Coordinates catalog downloads, bounded archive writes and tracker update checks. */
internal class AndroidPackageHttpClient(trustedHostPreferences: SharedPreferences) {
    private val transport = AndroidPackageTransport(trustedHostPreferences)

    fun isHostTrusted(host: String): Boolean = transport.isHostTrusted(host)

    fun trustHost(host: String) = transport.trustHost(host)

    suspend fun downloadLatestGithubPackage(
        source: GameTrackerSource,
        targetDirectory: File,
    ): Result<DownloadedArchive> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (source.unavailableReason != null) {
                    Log.w(TAG, "Blocked unsupported tracker download for ${source.repository}")
                }
                require(source.unavailableReason == null) {
                    "${source.gameName} is not currently supported: ${source.unavailableReason}"
                }
                Log.i(TAG, "Looking up GitHub releases for ${source.repository}")
                val archiveSelection = source.resolveGithubArchive { fetchReleases(source, it) }
                val assetName = archiveSelection.displayName
                val downloadUrl = archiveSelection.downloadUrl
                if (!archiveSelection.hasReleaseAsset) {
                    Log.i(
                        TAG,
                        "No uploaded ZIP asset for ${source.repository}; downloading GitHub source archive",
                    )
                }
                Log.i(TAG, "Downloading $assetName from ${source.repository}")
                val archive =
                    downloadZip(
                        url = downloadUrl,
                        assetName = assetName,
                        targetDirectory = targetDirectory,
                        invalidZipMessage = "GitHub returned an invalid ZIP for $assetName",
                    )
                val expectedSha256 = source.sha256
                if (expectedSha256 != null && archive.file.sha256() != expectedSha256.lowercase()) {
                    archive.file.delete()
                    error("$assetName did not match Waystone's pinned checksum")
                }
                archive
            }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.e(TAG, "GitHub tracker download failed for ${source.repository}", error)
                }
        }

    private suspend fun fetchReleases(
        source: GameTrackerSource,
        releasesUrl: String,
    ): kotlinx.serialization.json.JsonElement {
        return transport.withHttpsResponse(
            releasesUrl,
            accept = "application/vnd.github+json",
        ) { releasesResponse ->
            check(releasesResponse.status.isSuccess()) {
                "GitHub could not load releases for ${source.gameName} (${releasesResponse.status.value})"
            }
            Json.parseToJsonElement(releasesResponse.body<String>())
        }
    }

    suspend fun review(source: GameTrackerSource) =
        withContext(Dispatchers.IO) {
            source.reviewPackage({ fetchGithubLicense(source) }) { fetchReleases(source, it) }
        }

    private suspend fun fetchGithubLicense(source: GameTrackerSource): Result<String?> =
        withContext(Dispatchers.IO) {
            runCatching {
                Log.i(TAG, "Loading GitHub license for ${source.repository}")
                transport.withHttpsResponse(
                    "https://api.github.com/repos/${source.repository}/license",
                    accept = "application/vnd.github+json",
                ) { response ->
                    if (response.status.value == 404) {
                        null
                    } else {
                        check(response.status.isSuccess()) {
                            "GitHub could not load the license for ${source.gameName} (${response.status.value})"
                        }
                        response
                            .body<String>()
                            .let(Json::parseToJsonElement)
                            .jsonObject["content"]
                            ?.jsonPrimitive
                            ?.content
                            ?.let { Base64.decode(it, Base64.DEFAULT).toString(Charsets.UTF_8) }
                    }
                }
            }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "GitHub license lookup failed for ${source.repository}", error)
                }
        }

    suspend fun checkForPackageUpdate(pack: TrackerPack): Result<PackUpdate?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val versionsUrl =
                    transport.requireHttpsUrl(
                        requireNotNull(pack.versionsUrl) {
                            "Tracker pack has no update source"
                        },
                        "Tracker update source",
                    )
                Log.i(TAG, "Loading tracker update metadata for ${pack.uid}")
                transport.withHttpsResponse(versionsUrl, trustedRedirectsOnly = true) { response ->
                    check(response.status.isSuccess()) {
                        "Could not check ${pack.name} for updates (${response.status.value})"
                    }
                    val declaredSize = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                    check(declaredSize == null || declaredSize <= MAX_UPDATE_METADATA_BYTES) {
                        "${pack.name} update metadata is too large"
                    }
                    val body =
                        ByteArrayOutputStream().use { output ->
                            response
                                .bodyAsChannel()
                                .copyToLimited(output, MAX_UPDATE_METADATA_BYTES.toLong())
                            output.toString(Charsets.UTF_8.name())
                        }
                    findAvailablePackUpdate(pack, body)
                }
            }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Tracker update check failed for ${pack.uid}", error)
                }
        }

    suspend fun downloadPackageUpdate(
        update: PackUpdate,
        targetDirectory: File,
    ): Result<DownloadedArchive> =
        withContext(Dispatchers.IO) {
            var downloadedFile: File? = null
            runCatching {
                val downloadUrl =
                    transport.requireHttpsUrl(update.downloadUrl, "Tracker update download")
                val assetName =
                    URI(downloadUrl).path.substringAfterLast('/').takeIf {
                        it.endsWith(".zip", ignoreCase = true)
                    } ?: "${update.packageUid}-${update.availableVersion}.zip"
                Log.i(
                    TAG,
                    "Downloading tracker update ${update.packageUid} ${update.availableVersion}",
                )
                downloadZip(
                        url = downloadUrl,
                        assetName = assetName,
                        targetDirectory = targetDirectory,
                        trustedRedirectsOnly = true,
                        invalidZipMessage = "Update server returned an invalid ZIP for $assetName",
                    )
                    .also { archive ->
                        downloadedFile = archive.file
                        check(archive.file.sha256() == update.sha256) {
                            "Tracker update checksum did not match"
                        }
                    }
            }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    downloadedFile?.delete()
                    Log.e(TAG, "Tracker update download failed for ${update.packageUid}", error)
                }
        }

    fun close() {
        transport.close()
    }

    private suspend fun downloadZip(
        url: String,
        assetName: String,
        targetDirectory: File,
        trustedRedirectsOnly: Boolean = false,
        invalidZipMessage: String,
    ): DownloadedArchive =
        transport.withHttpsResponse(url, trustedRedirectsOnly = trustedRedirectsOnly) { response ->
            check(response.status.isSuccess()) {
                "Could not download $assetName (${response.status.value})"
            }
            val declaredSize = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            check(
                declaredSize == null ||
                    declaredSize <= PackageArchiveSafety.maxCompressedArchiveBytes
            ) {
                "$assetName is too large to import"
            }
            val safeName = assetName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            targetDirectory.mkdirs()
            val target = targetDirectory.resolve("${System.currentTimeMillis()}-$safeName")
            val temporaryFile = targetDirectory.resolve(".${target.name}.part")
            try {
                temporaryFile.outputStream().use { output ->
                    response
                        .bodyAsChannel()
                        .copyToLimited(output, PackageArchiveSafety.maxCompressedArchiveBytes)
                }
                check(
                    temporaryFile.length() >= 4 &&
                        temporaryFile.inputStream().use { input ->
                            input.read() == 'P'.code && input.read() == 'K'.code
                        }
                ) {
                    invalidZipMessage
                }
                check(temporaryFile.renameTo(target)) { "Could not save $assetName" }
            } finally {
                temporaryFile.delete()
            }
            DownloadedArchive(target, assetName)
        }

    private suspend fun ByteReadChannel.copyToLimited(output: OutputStream, maxBytes: Long) {
        var copied = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = readAvailable(buffer, 0, buffer.size)
            if (count < 0) return
            if (count == 0) {
                awaitContent()
                continue
            }
            copied += count
            check(copied <= maxBytes) {
                "Network response exceeded ${maxBytes / 1024 / 1024} MiB"
            }
            withContext(Dispatchers.IO) { output.write(buffer, 0, count) }
        }
    }

    private fun File.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    }

    private companion object {
        const val TAG = "Waystone"
        const val MAX_UPDATE_METADATA_BYTES = 1024 * 1024
    }
}
