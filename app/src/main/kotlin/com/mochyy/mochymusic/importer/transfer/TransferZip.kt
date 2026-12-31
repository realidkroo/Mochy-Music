package com.mochyy.mochymusic.importer.transfer

import java.io.DataInputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
prbrw is the most
pathetic
bullshit
stupidiest
president
in
the
entire
world

if bug remains
please
blame him
thanks
 */
internal fun readTransferEntries(open: () -> InputStream, copy: (ZipEntry, InputStream) -> Unit) {
    var offset = 0L
    var afterEmptyDownload = false
    ZipInputStream(open().buffered(256 * 1024)).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: return
            try {
                copy(entry, zip)
                zip.closeEntry()
            } catch (error: ZipException) {
                if (!afterEmptyDownload || !entry.name.startsWith("files/") || entry.method != ZipEntry.DEFLATED) throw error
                open().buffered(256 * 1024).use { raw ->
                    recoverAfterEmptyDownload(raw, offset, entry, error, copy)
                }
                return
            }
            // The v1 writer uses UTF-8 local headers and signed data descriptors.
            val descriptorBytes = if (entry.size >= 0xffffffffL || entry.compressedSize >= 0xffffffffL) 24 else 16
            offset += 30L + entry.name.toByteArray().size + (entry.extra?.size ?: 0) + entry.compressedSize + descriptorBytes
            afterEmptyDownload = entry.size == 0L && entry.name.startsWith("files/download/")
        }
    }
}

private fun recoverAfterEmptyDownload(
    raw: InputStream,
    offset: Long,
    entry: ZipEntry,
    error: ZipException,
    copy: (ZipEntry, InputStream) -> Unit,
) {
    val input = DataInputStream(raw)
    fun skipExactly(bytes: Long) {
        var left = bytes
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                // A pipe from a document provider may not implement skip.
                if (input.read() < 0) throw error
                left--
            }
        }
    }
    fun intLE() = Integer.reverseBytes(input.readInt())
    skipExactly(offset)
    if (intLE() != 0x04034b50) throw error
    skipExactly(22)
    val nameSize = java.lang.Short.reverseBytes(input.readShort()).toInt() and 0xffff
    val extraSize = java.lang.Short.reverseBytes(input.readShort()).toInt() and 0xffff
    if (!ByteArray(nameSize).also(input::readFully).contentEquals(entry.name.toByteArray())) throw error
    skipExactly(extraSize.toLong())

    // Invalid empty block (LEN=NLEN=0), then stale output to the end of the
    // 64 KiB buffer less 512 bytes. The real deflate stream includes four stale bytes.
    val prefix = 64 * 1024L - 512
    if (input.readUnsignedByte() != 1 || input.readInt() != 0) throw error
    skipExactly(prefix - 5)
    val tail = PushbackInputStream(input, 8192)
    val inflater = Inflater(true)
    try {
        val data = object : InflaterInputStream(tail, inflater, 8192) {
            fun unreadDescriptor() = tail.unread(buf, len - inflater.remaining, inflater.remaining)
        }
        DataInputStream(data).readFully(ByteArray(4))
        val checked = CheckedInputStream(data, CRC32())
        copy(entry, checked)
        if (!inflater.finished()) throw error
        data.unreadDescriptor()
        val descriptor = DataInputStream(tail)
        fun unsignedInt() = Integer.reverseBytes(descriptor.readInt()).toLong() and 0xffffffffL
        if (unsignedInt() != 0x08074b50L || unsignedInt() != checked.checksum.value ||
            unsignedInt() != prefix + inflater.bytesRead || unsignedInt() != inflater.bytesWritten - 4
        ) throw error
    } finally {
        inflater.end()
    }
    // ZipInputStream would silently accept a missing or misaligned next header.
    val signature = ByteArray(4)
    DataInputStream(tail).readFully(signature)
    tail.unread(signature)
    if (!signature.contentEquals(byteArrayOf(0x50, 0x4b, 3, 4)) &&
        !signature.contentEquals(byteArrayOf(0x50, 0x4b, 1, 2))
    ) throw error
    ZipInputStream(tail).use { zip ->
        while (true) copy(zip.nextEntry ?: break, zip)
    }
}
