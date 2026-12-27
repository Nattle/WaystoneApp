package dev.nattle.waystone.feature.tracker.domain

internal fun TrackerDomainState.withConnectionLog(message: String): TrackerDomainState =
    copy(connectionLog = (connectionLog + message).takeLast(8))

internal fun connectionRefusedMessage(reasons: List<String>): String {
    val normalizedReasons = reasons.map(String::lowercase)
    return when {
        normalizedReasons.any { it.contains("invalidpassword") } ->
            "Archipelago rejected the password. Check it and try again."
        normalizedReasons.any { it.contains("invalidslot") } ->
            "Archipelago rejected the slot name. Check its spelling and capitalization, then try again."
        normalizedReasons.any { it.contains("invalidgame") } ->
            "This tracker package is not compatible with the game on that Archipelago server."
        normalizedReasons.any { it.contains("incompatibleversion") } ->
            "Archipelago rejected Waystone’s client version. Check the server’s version requirements and update Waystone if needed."
        else -> CONNECTION_REFUSED_MESSAGE
    }
}

internal fun connectionErrorMessage(rawMessage: String): String {
    val message = rawMessage.lowercase()
    return when {
        message.containsAny(
            "unknown host",
            "unresolved address",
            "no such host",
            "host is unreachable",
            "network is unreachable",
        ) -> "Couldn’t reach that server. Check the host name and your network connection."
        message.containsAny("connection refused", "econnrefused") ->
            "The server rejected the network connection. Check that the port is open and correct."
        message.containsAny("timed out", "timeout") ->
            "The server did not respond in time. Check the host, port, and your network connection."
        else -> CONNECTION_FAILED_MESSAGE
    }
}

internal fun String.containsAny(vararg values: String): Boolean = values.any(::contains)

internal const val CONNECTION_FAILED_MESSAGE =
    "Couldn’t connect to Archipelago. Check the server and port, then try again."

private const val CONNECTION_REFUSED_MESSAGE =
    "Archipelago refused the connection. Check your slot name and password, then try again."
