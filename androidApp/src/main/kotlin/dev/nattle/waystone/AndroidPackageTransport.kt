package dev.nattle.waystone

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.discard
import java.net.URI

/** Owns the HTTP client, HTTPS validation and persisted redirect-host trust. */
internal class AndroidPackageTransport(private val trustedHostPreferences: SharedPreferences) {
    private val client =
        HttpClient(OkHttp) {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
                socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS
                requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
            }
        }

    fun isHostTrusted(host: String): Boolean =
        host.lowercase() in DEFAULT_TRUSTED_UPDATE_HOSTS ||
            trustedHostPreferences.getBoolean(host.lowercase(), false)

    fun trustHost(host: String) {
        trustedHostPreferences.edit { putBoolean(host.lowercase(), true) }
        Log.i(TAG, "Trusted tracker update host: ${host.lowercase()}")
    }

    fun close() {
        client.close()
    }

    fun requireHttpsUrl(value: String, label: String): String {
        val uri = URI(value.trim())
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "$label must use a valid HTTPS URL"
        }
        return uri.toASCIIString()
    }

    suspend fun <T> withHttpsResponse(
        value: String,
        accept: String? = null,
        trustedRedirectsOnly: Boolean = false,
        block: suspend (HttpResponse) -> T,
    ): T {
        var currentUrl = requireHttpsUrl(value, "Network request")
        val initiallyAllowedHost = requireNotNull(URI(currentUrl).host).lowercase()
        val redirectHosts = mutableListOf(initiallyAllowedHost)
        repeat(MAX_HTTPS_REDIRECTS + 1) { redirectCount ->
            val result: HttpsResponseResult<T> =
                client
                    .prepareGet(currentUrl) {
                        header(HttpHeaders.UserAgent, "Waystone")
                        accept?.let { header(HttpHeaders.Accept, it) }
                    }
                    .execute { response ->
                        if (response.status.value !in 300..399) {
                            HttpsResponseResult.Completed(block(response))
                        } else {
                            val location =
                                response.headers[HttpHeaders.Location]
                                    ?: error("Redirect response did not include a location")
                            response.bodyAsChannel().discard()
                            HttpsResponseResult.Redirect(location)
                        }
                    }
            when (result) {
                is HttpsResponseResult.Completed -> return result.value
                is HttpsResponseResult.Redirect -> {
                    check(redirectCount < MAX_HTTPS_REDIRECTS) { "Too many network redirects" }
                    currentUrl =
                        requireHttpsUrl(
                            URI(currentUrl).resolve(result.location).toString(),
                            "Redirect target",
                        )
                    val redirectHost = requireNotNull(URI(currentUrl).host).lowercase()
                    redirectHosts += redirectHost
                    check(
                        !trustedRedirectsOnly ||
                            redirectHost == initiallyAllowedHost ||
                            isHostTrusted(redirectHost)
                    ) {
                        "Redirect target is not a trusted tracker update host"
                    }
                    Log.i(
                        TAG,
                        "Following tracker redirect ${redirectCount + 1}: " +
                            "${redirectHosts[redirectHosts.lastIndex - 1]} -> $redirectHost",
                    )
                }
            }
        }
        error("Too many network redirects: ${redirectHosts.joinToString(" -> ")}")
    }

    private sealed interface HttpsResponseResult<out T> {
        data class Completed<T>(val value: T) : HttpsResponseResult<T>

        data class Redirect(val location: String) : HttpsResponseResult<Nothing>
    }

    private companion object {
        const val TAG = "Waystone"
        const val MAX_HTTPS_REDIRECTS = 10
        const val CONNECT_TIMEOUT_MILLIS = 15_000L
        const val SOCKET_TIMEOUT_MILLIS = 30_000L
        const val REQUEST_TIMEOUT_MILLIS = 5 * 60_000L
        val DEFAULT_TRUSTED_UPDATE_HOSTS =
            setOf(
                "github.com",
                "www.github.com",
                "raw.githubusercontent.com",
                "objects.githubusercontent.com",
                "release-assets.githubusercontent.com",
                "codeload.github.com",
            )
    }
}
