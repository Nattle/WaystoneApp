package dev.nattle.waystone.core.files

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class JvmZipPackageArchiveTest {
    @Test
    fun readsPopTrackerArchiveRootPath() = runTest {
        val archiveFile = File.createTempFile("tracker-archive-root-path", ".zip")
        val imageBytes = byteArrayOf(1, 2, 3, 4)
        try {
            ZipOutputStream(archiveFile.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write("{}".encodeToByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("images/maps/world.jpg"))
                zip.write(imageBytes)
                zip.closeEntry()
            }

            val archive = JvmZipPackageArchive(archiveFile)

            assertTrue(archive.exists("/images/maps/world.jpg", variantUid = "standard"))
            assertContentEquals(
                imageBytes,
                archive.readBytes("/images/maps/world.jpg", variantUid = "standard"),
            )
        } finally {
            archiveFile.delete()
        }
    }

    @Test
    fun directoryPackUsesTheSameVariantFirstResolution() = runTest {
        val root = Files.createTempDirectory("tracker-directory-pack").toFile()
        try {
            File(root, "manifest.json").writeText("{}")
            File(root, "data.txt").writeText("base")
            File(root, "standard").apply { mkdirs() }
            File(root, "standard/data.txt").writeText("variant")

            val archive = JvmDirectoryPackageArchive(root)

            assertContentEquals(
                "variant".encodeToByteArray(),
                archive.readBytes("data.txt", variantUid = "standard"),
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun readsZipEntriesWrittenWithWindowsSeparators() = runTest {
        val archiveFile = File.createTempFile("tracker-archive-backslash-path", ".zip")
        try {
            ZipOutputStream(archiveFile.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write("{}".encodeToByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("scripts\\init.lua"))
                zip.write("return true".encodeToByteArray())
                zip.closeEntry()
            }

            val archive = JvmZipPackageArchive(archiveFile)

            assertTrue(archive.exists("scripts/init.lua"))
            assertContentEquals(
                "return true".encodeToByteArray(),
                archive.readBytes("scripts/init.lua"),
            )
        } finally {
            archiveFile.delete()
        }
    }
}
