package com.mochyy.mochymusic.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketTimeoutException

class StreamRangeReaderTest {
    private val song = ByteArray(31) { (it + 1).toByte() }
    private val requests = mutableListOf<Pair<Long, Long>>()
    private var closes = 0

    private fun source(cut: (Int) -> Boolean = { false }): StreamRangeReader {
        var position = 0
        return StreamRangeReader(
            chunkBytes = 8,
            openRange = { start, length ->
                requests += start to length
                position = start.toInt()
            },
            readRange = { buffer, offset, length ->
                if (cut(position)) -1 else {
                    val count = minOf(length, 3)
                    song.copyInto(buffer, offset, position, position + count)
                    position += count
                    count
                }
            },
            closeRange = { closes++ },
        )
    }

    @Test
    fun reconnectsAtFirstMissingByteOnShortReadsAndOkHttpErrors() {
        val reader = source { position ->
            when (position) {
                3 -> if (requests.size == 1) throw IOException(ProtocolException("unexpected end of stream"))
                6 -> if (requests.size == 2) throw IOException(SocketTimeoutException())
                9 -> if (requests.size == 3) return@source true
            }
            false
        }
        assertEquals(song.size.toLong(), reader.open(0, -1, song.size.toLong()))
        assertArrayEquals(song, readAll(reader))
        assertEquals(listOf(0L, 3L, 6L, 9L, 17L, 25L), requests.map { it.first })
        assertEquals(requests.size, closes)
    }

    @Test
    fun honoursSeekAndBoundedCacheRequests() {
        val reader = source()
        assertEquals(10L, reader.open(4, 10, song.size.toLong()))
        assertArrayEquals(song.copyOfRange(4, 14), readAll(reader))
        assertEquals(listOf(4L to 8L, 12L to 2L), requests)
        assertEquals(3L, reader.open(28, 20, song.size.toLong()))
        assertArrayEquals(song.copyOfRange(28, 31), readAll(reader))
        assertEquals(0L, reader.open(31, -1, song.size.toLong()))
        assertArrayEquals(byteArrayOf(), readAll(reader))
        assertEquals(3, requests.size)
    }

    @Test
    fun stalledReadFailsInsteadOfCachingFalseEndOfSong() {
        val reader = source { true }
        reader.open(0, -1, song.size.toLong())
        assertThrows(EOFException::class.java) { readAll(reader) }
        assertEquals(3, requests.size)
        assertEquals(3, closes)
    }

    @Test
    fun cancellationDoesNotOpenAnotherConnection() {
        val reader = source { throw InterruptedIOException() }
        reader.open(0, -1, song.size.toLong())
        assertThrows(InterruptedIOException::class.java) { readAll(reader) }
        assertEquals(1, requests.size)
        assertEquals(1, closes)
    }

    private fun readAll(reader: StreamRangeReader): ByteArray {
        val buffer = ByteArray(64)
        var count = 0
        try {
            while (true) {
                val n = reader.read(buffer, count, buffer.size - count)
                if (n < 0) return buffer.copyOf(count)
                count += n
            }
        } finally {
            reader.close()
        }
    }
}
