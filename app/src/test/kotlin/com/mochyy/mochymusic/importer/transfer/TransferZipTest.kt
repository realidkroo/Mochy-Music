package com.mochyy.mochymusic.importer.transfer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipOutputStream

class TransferZipTest {
    private val photo = ByteArray(195_289) { it.toByte() }
    private val photoName = "files/profile_pic_1.jpg"
    private val entries = linkedMapOf(
        "manifest.json" to "{}".toByteArray(),
        "database/library.db" to ByteArray(200),
        "files/download/1.uid" to byteArrayOf(),
        photoName to photo,
        "files/liked_cover/test.webp" to byteArrayOf(1, 2, 3),
    )

    @Test
    fun healthyArchiveIsReadOnce() {
        checkContents(archive(), 1)
    }

    @Test
    fun recoversLegacyPhotoAndKeepsLaterEntries() {
        checkContents(archive(legacy = true), 2)
    }

    @Test
    fun rejectsCorruptRecoveredPayload() {
        val bytes = archive(legacy = true, badChecksum = true)
        assertThrows(ZipException::class.java) { checkContents(bytes, 2) }
    }

    @Test
    fun refusesDamageToLibrary() {
        val bytes = archive()
        val start = bytes.toString(Charsets.ISO_8859_1).indexOf("database/library.db") + "database/library.db".length
        bytes.fill(0, start, start + 5)
        assertThrows(ZipException::class.java) { checkContents(bytes, 1) }
    }

    private fun checkContents(bytes: ByteArray, expectedOpens: Int) {
        var opens = 0
        val recovered = linkedMapOf<String, ByteArray>()
        readTransferEntries({ opens++; bytes.inputStream() }) { entry, input ->
            recovered[entry.name] = input.readBytes()
        }
        assertEquals(expectedOpens, opens)
        assertEquals(entries.keys, recovered.keys)
        entries.forEach { (name, content) -> assertArrayEquals(content, recovered[name]) }
    }

    // Recreate the 8.5.2 deflater output without including any user data.
    private fun archive(legacy: Boolean = false, badChecksum: Boolean = false): ByteArray {
        val output = ByteArrayOutputStream()
        var start = 0
        var end = 0
        ZipOutputStream(output).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                if (name == photoName) start = output.size()
                if (legacy && name == photoName) zip.write(byteArrayOf(4, 3, 2, 1))
                zip.write(content)
                zip.closeEntry()
                if (name == photoName) end = output.size()
            }
        }
        val bytes = output.toByteArray()
        if (!legacy) return bytes
        val stale = ByteArray(65024).apply { this[0] = 1 }
        val descriptor = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val crc = CRC32().apply { update(photo) }.value.toInt()
        descriptor.putInt(end - 12, if (badChecksum) crc.inv() else crc)
        descriptor.putInt(end - 8, end - 16 - start + stale.size)
        descriptor.putInt(end - 4, photo.size)
        return bytes.copyOfRange(0, start) + stale + bytes.copyOfRange(start, bytes.size)
    }
}
