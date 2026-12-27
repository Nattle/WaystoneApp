package dev.nattle.waystone

import android.content.Context
import java.io.File

/** App catalog assets need a filesystem path before the Python runtime can open them. */
@Synchronized
internal fun bundledApWorld(context: Context, assetName: String): File {
    require(assetName == File(assetName).name && assetName.endsWith(".apworld"))
    val directory = File(context.noBackupFilesDir, "bundled-apworlds/${BuildConfig.VERSION_CODE}")
    val target = File(directory, assetName)
    if (target.isFile) return target
    check(directory.isDirectory || directory.mkdirs())
    val temporary = File.createTempFile("apworld-", ".tmp", directory)
    try {
        context.assets.open("bundled-apworlds/$assetName").use { input ->
            temporary.outputStream().use { output -> input.copyTo(output) }
        }
        check(temporary.renameTo(target)) { "Could not install bundled APWorld $assetName" }
        return target
    } finally {
        temporary.delete()
    }
}
