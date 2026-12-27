package dev.nattle.waystone.core.logging

import dev.nattle.packsanity.core.logging.PopLogger
import dev.nattle.packsanity.core.logging.RedactingPopLogger
import platform.Foundation.NSLog

actual fun createPlatformLogger(): PopLogger = RedactingPopLogger(IosConsolePopLogger())

private class IosConsolePopLogger : PopLogger {
    override fun debug(message: String) = log("DEBUG", message)

    override fun info(message: String) = log("INFO", message)

    override fun warn(message: String, throwable: Throwable?) = log("WARN", message, throwable)

    override fun error(message: String, throwable: Throwable?) = log("ERROR", message, throwable)

    private fun log(level: String, message: String, throwable: Throwable? = null) {
        val errorType = throwable?.let { " (${it::class.simpleName ?: "Throwable"})" }.orEmpty()
        NSLog("Waystone [$level] $message$errorType")
    }
}
