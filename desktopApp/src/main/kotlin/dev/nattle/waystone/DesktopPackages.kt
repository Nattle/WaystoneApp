package dev.nattle.waystone

import dev.nattle.packsanity.feature.packageimport.domain.PackageArchiveSafety
import dev.nattle.waystone.core.files.JvmZipPackageArchive
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerCatalog
import dev.nattle.waystone.feature.packagecatalog.domain.GameTrackerSource
import dev.nattle.waystone.feature.packagecatalog.domain.TrackerPackageCatalog
import dev.nattle.waystone.feature.packagecatalog.domain.resolveGithubArchive
import dev.nattle.waystone.feature.packagecatalog.domain.reviewPackage
import dev.nattle.waystone.feature.tracker.domain.DownloadedTrackerPackage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.getString
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.package_network_error_github_license
import waystone.shared.generated.resources.platform_error_bundled_package_missing
import waystone.shared.generated.resources.platform_error_github_download_failed
import waystone.shared.generated.resources.platform_error_github_invalid_zip
import waystone.shared.generated.resources.platform_error_github_releases_failed
import waystone.shared.generated.resources.platform_error_package_checksum
import waystone.shared.generated.resources.platform_error_package_too_large
import waystone.shared.generated.resources.platform_error_saved_package_reload
import waystone.shared.generated.resources.tracker_error_ut_unavailable

internal class DesktopPackages(
    private val directory: File,
    private val client: HttpClient = HttpClient {
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000
            requestTimeoutMillis = 180_000
            socketTimeoutMillis = 30_000
        }
    },
    private val loader: DesktopPackageLoader = DesktopPackageLoader(),
    val universalTracker: DesktopUniversalTrackerAssets? =
        DesktopUniversalTrackerAssets.installed(),
) : AutoCloseable {
    private val cacheLock = Mutex()

    fun inventory(): List<DownloadedTrackerPackage> =
        TrackerPackageCatalog.entries
            .distinctBy { it.packageId }
            .mapNotNull { source ->
                cachedFile(source)?.let { file ->
                    DownloadedTrackerPackage(
                        file.absolutePath,
                        file.name,
                        file.length(),
                        source.packageId,
                    )
                }
            }

    suspend fun remove(download: DownloadedTrackerPackage) =
        withContext(Dispatchers.IO) {
            cacheLock.withLock {
                val source =
                    TrackerPackageCatalog.entries.firstOrNull {
                        it.packageId == download.repository
                    }
                val file =
                    source?.let(::cachedFile)?.takeIf { it.absolutePath == download.id }
                        ?: return@withLock
                Files.deleteIfExists(file.toPath())
                file.parentFile.deleteRecursively()
            }
        }

    suspend fun load(file: File, variant: String? = null, sourceId: String? = null) = loadOnIo {
        loadArchive(file, variant).copy(sourceId = sourceId)
    }

    suspend fun restore(
        file: File,
        variant: String?,
        sourceId: String?,
        downloadMissing: Boolean,
    ): DesktopLoadedPackage {
        val source = TrackerPackageCatalog.entries.firstOrNull { it.packageId == sourceId }
        val available =
            when {
                source?.isBundled == true -> bundledWorld(source)
                file.isFile -> file
                else -> source?.let(::cachedFile)
            }
        if (available != null) return load(available, variant, sourceId)
        if (source != null && downloadMissing) return open(source, variant)
        error(getString(Res.string.platform_error_saved_package_reload, file.name))
    }

    suspend fun open(source: GameTrackerSource, variant: String? = null): DesktopLoadedPackage =
        loadOnIo {
            val bundled = source.takeIf { it.isBundled }?.let { bundledWorld(it) }
            if (bundled != null)
                return@loadOnIo loadArchive(bundled).copy(sourceId = source.packageId)
            require(source.unavailableReason == null)
            cacheLock.withLock {
                cachedFile(source)?.let {
                    return@withLock loadArchive(it, variant).copy(sourceId = source.packageId)
                }
                val asset = source.resolveGithubArchive { fetchReleases(source, it) }
                val url = URI(asset.downloadUrl)
                check(
                    url.scheme == "https" && url.host in githubArchiveHosts && url.userInfo == null
                )
                check(
                    asset.displayName == File(asset.displayName).name &&
                        !asset.displayName.contains('\\') &&
                        asset.displayName.endsWith(source.archiveExtension, ignoreCase = true)
                ) {
                    getString(Res.string.platform_error_github_invalid_zip, asset.displayName)
                }
                val targetFolder = sourceFolder(source)
                Files.createDirectories(targetFolder.toPath())
                val entryFolder =
                    Files.createTempDirectory(targetFolder.toPath(), "archive-").toFile()
                val temporary = entryFolder.resolve("download.part")
                val target = entryFolder.resolve(asset.displayName)
                val digest = MessageDigest.getInstance("SHA-256")
                var loaded: DesktopLoadedPackage? = null
                try {
                    client
                        .prepareGet(url.toString()) { header(HttpHeaders.UserAgent, "Waystone") }
                        .execute { response ->
                            check(response.status.isSuccess()) {
                                getString(
                                    Res.string.platform_error_github_download_failed,
                                    asset.displayName,
                                    response.status.value,
                                )
                            }
                            val limit = PackageArchiveSafety.maxCompressedArchiveBytes
                            val declared =
                                response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                            check(declared == null || declared <= limit) {
                                getString(
                                    Res.string.platform_error_package_too_large,
                                    asset.displayName,
                                )
                            }
                            val body = response.bodyAsChannel()
                            temporary.outputStream().buffered().use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                var bytes = 0L
                                while (true) {
                                    val count = body.readAvailable(buffer)
                                    if (count < 0) break
                                    bytes += count
                                    check(bytes <= limit) {
                                        getString(
                                            Res.string.platform_error_package_too_large,
                                            asset.displayName,
                                        )
                                    }
                                    digest.update(buffer, 0, count)
                                    output.write(buffer, 0, count)
                                }
                            }
                        }
                    check(
                        source.sha256 == null ||
                            digest.digest().hex().equals(source.sha256, ignoreCase = true)
                    ) {
                        getString(Res.string.platform_error_package_checksum, asset.displayName)
                    }
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    loaded = loadArchive(target, variant).copy(sourceId = source.packageId)
                    Files.createFile(entryFolder.resolve(".ready").toPath())
                    loaded
                } catch (error: Throwable) {
                    loaded?.imported?.luaSession?.close()
                    entryFolder.deleteRecursively()
                    throw error
                }
            }
        }

    private suspend fun bundledWorld(source: GameTrackerSource): File {
        val name = requireNotNull(source.bundledAssetName)
        return checkNotNull(universalTracker?.bundledWorld(name)) {
            getString(Res.string.platform_error_bundled_package_missing, name)
        }
    }

    private suspend fun loadArchive(file: File, variant: String? = null): DesktopLoadedPackage {
        if (file.extension.equals("apworld", ignoreCase = true)) {
            check(universalTracker != null) { getString(Res.string.tracker_error_ut_unavailable) }
        }
        val loaded = loader.load(file, variant)
        val world = loaded.imported.universalTrackerWorld ?: return loaded
        val companion =
            GameTrackerCatalog.entries
                .filter { it.gameName.equals(world.manifest?.game, ignoreCase = true) }
                .sortedByDescending { it.isPrimary }
                .firstNotNullOfOrNull(::cachedFile) ?: return loaded
        return loaded.copy(
            imported =
                loaded.imported.copy(
                    universalTrackerWorld = world.copy(externalMapPackPath = companion.absolutePath)
                ),
            companionArchive = JvmZipPackageArchive(companion),
        )
    }

    private suspend fun fetchReleases(
        source: GameTrackerSource,
        releasesUrl: String,
    ): kotlinx.serialization.json.JsonElement {
        val release =
            client.get(releasesUrl) {
                header(HttpHeaders.UserAgent, "Waystone")
                accept(ContentType.parse("application/vnd.github+json"))
            }
        check(release.status.isSuccess()) {
            getString(
                Res.string.platform_error_github_releases_failed,
                source.gameName,
                release.status.value,
            )
        }
        return Json.parseToJsonElement(release.body<String>())
    }

    suspend fun review(source: GameTrackerSource) =
        withContext(Dispatchers.IO) {
            source.reviewPackage({
                runCatching { license(source) }
                    .onFailure { if (it is CancellationException) throw it }
            }) {
                fetchReleases(source, it)
            }
        }

    private suspend fun license(source: GameTrackerSource): String? {
        if (source.isBundled) return universalTracker?.notice("Archipelago-MIT.txt")
        val response =
            client.get("https://api.github.com/repos/${source.repository}/license") {
                header(HttpHeaders.UserAgent, "Waystone")
                accept(ContentType.parse("application/vnd.github+json"))
            }
        if (response.status.value == 404) return null
        check(response.status.isSuccess()) {
            getString(
                Res.string.package_network_error_github_license,
                source.gameName,
                response.status.value,
            )
        }
        val content = Json.parseToJsonElement(response.body<String>()).jsonObject["content"]
        return content?.jsonPrimitive?.content?.let {
            Base64.getMimeDecoder().decode(it).decodeToString()
        }
    }

    private suspend fun loadOnIo(block: suspend () -> DesktopLoadedPackage): DesktopLoadedPackage {
        var loaded: DesktopLoadedPackage? = null
        try {
            return withContext(Dispatchers.IO) { block().also { loaded = it } }
        } catch (error: CancellationException) {
            // A successful load may be canceled while its result is being dispatched to the UI.
            loaded?.imported?.luaSession?.close()
            throw error
        }
    }

    override fun close() = client.close()

    private fun cachedFile(source: GameTrackerSource): File? =
        sourceFolder(source)
            .listFiles()
            .orEmpty()
            .filter { it.resolve(".ready").isFile }
            .sortedByDescending { it.resolve(".ready").lastModified() }
            .firstNotNullOfOrNull { entry ->
                entry.listFiles()?.firstOrNull {
                    it.isFile && it.name.endsWith(source.archiveExtension, ignoreCase = true)
                }
            }

    private fun sourceFolder(source: GameTrackerSource): File =
        directory.resolve(
            MessageDigest.getInstance("SHA-256").digest(source.packageId.toByteArray()).hex()
        )

    private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

    private companion object {
        val githubArchiveHosts =
            setOf(
                "github.com",
                "api.github.com",
                "codeload.github.com",
                "raw.githubusercontent.com",
            )
    }
}
