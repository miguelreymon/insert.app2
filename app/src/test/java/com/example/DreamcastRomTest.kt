package com.example

import com.example.data.RomManager
import com.example.model.RomVariantResolver
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DreamcastRomTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun gdiDescriptor_validWithAllTracksInSubfolder() {
        val gameDir = tempFolder.newFolder("dreamcast-sonic")
        val tracksDir = File(gameDir, "tracks").apply { mkdirs() }
        File(gameDir, "track01.bin").writeBytes(ByteArray(2048))
        File(tracksDir, "track02.raw").writeBytes(ByteArray(2048))
        val gdiFile = File(gameDir, "disc.gdi").apply {
            writeText(
                """
                2
                1 0 4 2352 track01.bin 0
                2 450 0 2352 "tracks/track02.raw" 0
                """.trimIndent()
            )
        }

        assertTrue(RomManager.isValidGdiDescriptor(gdiFile))
        assertTrue(RomManager.isPlayableRomFileValid(gdiFile, isArcade = false))
    }

    @Test
    fun gdiDescriptor_invalidWhenTrackMissing() {
        val gameDir = tempFolder.newFolder("dreamcast-broken")
        File(gameDir, "track01.bin").writeBytes(ByteArray(2048))
        val gdiFile = File(gameDir, "disc.gdi").apply {
            writeText(
                """
                2
                1 0 4 2352 track01.bin 0
                2 450 0 2352 track02.raw 0
                """.trimIndent()
            )
        }

        assertFalse(RomManager.isValidGdiDescriptor(gdiFile))
        assertFalse(RomManager.isPlayableRomFileValid(gdiFile, isArcade = false))
    }

    @Test
    fun chdValidation_requiresMComprHdHeaderAndMinimumSize() {
        val validChd = tempFolder.newFile("game.chd").apply {
            val bytes = ByteArray(256)
            "MComprHD".toByteArray(Charsets.US_ASCII).copyInto(bytes, 0)
            writeBytes(bytes)
        }
        val fakeChd = tempFolder.newFile("fake.chd").apply {
            writeText("<html>404 Not Found</html>")
        }

        assertTrue(RomManager.isChdFile(validChd))
        assertTrue(RomManager.isPlayableRomFileValid(validChd, isArcade = false))
        assertFalse(RomManager.isChdFile(fakeChd))
        assertFalse(RomManager.isPlayableRomFileValid(fakeChd, isArcade = false))
    }

    @Test
    fun cdiValidation_acceptsDiscJugglerTrailerAndRejectsHtmlOrZip() {
        val validCdi = tempFolder.newFile("game.cdi").apply {
            val bytes = ByteArray(4096)
            ByteBuffer.wrap(bytes, bytes.size - 8, 8)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x80000006.toInt())
                .putInt(2048)
            writeBytes(bytes)
        }
        val htmlCdi = tempFolder.newFile("broken.cdi").apply {
            writeText("<!DOCTYPE html><html>error</html>")
        }

        assertTrue(RomManager.isCdiFile(validCdi))
        assertTrue(RomManager.isPlayableRomFileValid(validCdi, isArcade = false))
        assertFalse(RomManager.isCdiFile(htmlCdi))
        assertFalse(RomManager.isPlayableRomFileValid(htmlCdi, isArcade = false))
    }

    @Test
    fun extractZip_preservesDreamcastFolderAndSelectsGdi() {
        val romDir = tempFolder.newFolder("roms")
        val savesDir = tempFolder.newFolder("saves")
        val zipFile = tempFolder.newFile("dc_game.zip")
        java.util.zip.ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry("GameFolder/disc.gdi"))
            zos.write("2\n1 0 4 2352 track01.bin 0\n2 450 0 2352 \"tracks/track02.raw\" 0\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(java.util.zip.ZipEntry("GameFolder/track01.bin"))
            zos.write(ByteArray(2048) { 0x11 })
            zos.closeEntry()

            zos.putNextEntry(java.util.zip.ZipEntry("GameFolder/tracks/track02.raw"))
            zos.write(ByteArray(2048) { 0x22 })
            zos.closeEntry()
        }

        val result = RomManager.extractZip(zipFile, romDir, savesDir, "dreamcast-test-game")
        assertNotNull(result.primaryFile)
        assertEquals("disc.gdi", result.primaryFile!!.name)
        assertTrue(result.primaryFile!!.absolutePath.contains("dreamcast-test-game"))
        assertTrue(RomManager.isPlayableRomFileValid(result.primaryFile!!, isArcade = false))
    }

    @Test
    fun postResolver_generatesFreshRomsgamesDownloadUrl() {
        val resolver = RomVariantResolver(
            url = "https://www.romsgames.net/dreamcast-rom-18-wheeler-american-pro-trucker/?download",
            mediaId = "7036",
            code = "save_game_resolver"
        )
        val freshUrl = RomManager.resolveFreshDownloadUrl(resolver)
        assertNotNull("Expected fresh download URL from POST ?download", freshUrl)
        assertTrue("Expected static.romsgames.net URL, got $freshUrl", freshUrl!!.contains("static.romsgames.net"))
    }
}
