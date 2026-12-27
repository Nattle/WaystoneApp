package dev.nattle.waystone

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.net.URI
import java.util.logging.Level
import java.util.logging.Logger
import javax.imageio.ImageIO
import org.jetbrains.compose.resources.getString
import waystone.shared.generated.resources.Res
import waystone.shared.generated.resources.desktop_import_zip_title
import waystone.shared.generated.resources.setup_import_tracker_file

fun main() = application {
    val appIcon = remember {
        val iconStream =
            checkNotNull(
                Thread.currentThread().contextClassLoader.getResourceAsStream("icons/waystone.png")
            ) {
                "Missing Waystone desktop icon"
            }
        iconStream.use { BitmapPainter(ImageIO.read(it).toComposeImageBitmap()) }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Waystone",
        icon = appIcon,
        state = rememberWindowState(width = 1120.dp, height = 760.dp),
    ) {
        val scope = rememberCoroutineScope()
        val coordinator = remember(scope) { DesktopAppCoordinator(scope, desktopDataDirectory()) }
        DisposableEffect(coordinator) { onDispose(coordinator::close) }
        coordinator.Content { chooseArchive(window, coordinator.supportsUniversalTracker) }
    }
}

private suspend fun chooseArchive(owner: Frame, supportsUniversalTracker: Boolean): File? {
    val title =
        if (supportsUniversalTracker) Res.string.setup_import_tracker_file
        else Res.string.desktop_import_zip_title
    val dialog = FileDialog(owner, getString(title), FileDialog.LOAD)
    return try {
        dialog.filenameFilter =
            java.io.FilenameFilter { _, name ->
                name.endsWith(".zip", ignoreCase = true) ||
                    (supportsUniversalTracker && name.endsWith(".apworld", ignoreCase = true))
            }
        dialog.isVisible = true
        dialog.files.singleOrNull()
    } finally {
        dialog.dispose()
    }
}

internal fun openDesktopLink(value: String) {
    try {
        if (
            Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)
        ) {
            Desktop.getDesktop().browse(URI(value))
        }
    } catch (error: Exception) {
        Logger.getLogger("Waystone").log(Level.WARNING, "Could not open Waystone link", error)
    }
}
