package dev.nattle.waystone.core.files

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class JvmZipPackageArchiveSafetyTest {
    @Test
    fun acceptsHighlyCompressedEntriesWithinTheExpandedSizeLimit() = runTest {
        val archive = File.createTempFile("tracker-archive-safety", ".zip")
        try {
            ZipOutputStream(archive.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("bomb.json"))
                zip.write(ByteArray(1024 * 1024))
                zip.closeEntry()
            }

            assertEquals(1, JvmZipPackageArchive(archive).listEntries().size)
        } finally {
            archive.delete()
        }
    }
}
