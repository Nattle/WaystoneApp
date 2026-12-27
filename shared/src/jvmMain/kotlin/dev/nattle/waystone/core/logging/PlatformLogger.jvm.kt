package dev.nattle.waystone.core.logging

import dev.nattle.packsanity.core.logging.PopLogger
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

actual fun createPlatformLogger(): PopLogger = JvmPopLogger

private object JvmPopLogger : PopLogger {
    private val logger = Logger.getLogger("Waystone")
    private val uiLogFile = System.getenv("WAYSTONE_UI_LOG")?.let(::File)

    override fun debug(message: String) = logger.fine(message)

    override fun info(message: String) {
        if (message.startsWith(UI_STATE_PREFIX)) {
            uiLogFile?.appendText("$message\n")
        } else {
            logger.fine(message)
        }
    }

    override fun warn(message: String, throwable: Throwable?) =
        logger.log(Level.WARNING, message, throwable)

    override fun error(message: String, throwable: Throwable?) =
        logger.log(Level.SEVERE, message, throwable)
}
