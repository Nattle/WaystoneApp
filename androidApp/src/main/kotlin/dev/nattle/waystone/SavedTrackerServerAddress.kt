package dev.nattle.waystone

internal data class SavedServerParts(
    val protocol: String?,
    val server: String,
    val port: String?,
)

internal fun String.splitSavedServerAndPort(): SavedServerParts {
    val trimmed = trim().trimEnd('/')
    val match =
        Regex("""^(wss?://)?([^/:]+)(?::(\d+))?$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
            ?: return SavedServerParts(protocol = null, server = this, port = null)
    return SavedServerParts(
        protocol = match.groupValues[1].lowercase().takeIf(String::isNotBlank),
        server = match.groupValues[2],
        port = match.groupValues[3].takeIf(String::isNotBlank),
    )
}
