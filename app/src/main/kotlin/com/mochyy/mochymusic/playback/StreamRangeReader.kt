package com.mochyy.mochymusic.playback

import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException

/** Keeps the logical stream position independent of the lifetime of each HTTP request. */
internal class StreamRangeReader(
    private val chunkBytes: Long,
    private val openRange: (Long, Long) -> Unit,
    private val readRange: (ByteArray, Int, Int) -> Int,
    private val closeRange: () -> Unit,
) {
    private companion object { const val MaxReadAttempts = 3 }

    private var position = 0L
    private var remaining = 0L
    private var rangeRemaining = 0L
    private var opened = false

    fun open(start: Long, length: Long, total: Long): Long {
        position = start
        remaining = if (length < 0) total - start else minOf(length, total - start)
        if (remaining > 0) openNext()
        return remaining
    }

    private fun openNext() {
        close()
        rangeRemaining = minOf(chunkBytes, remaining)
        // DataSource.close is required even if the corresponding open throws.
        opened = true
        openRange(position, rangeRemaining)
    }

    fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return -1
        repeat(MaxReadAttempts) { attempt ->
            if (rangeRemaining == 0L) openNext()
            val count = try {
                readRange(buffer, offset, minOf(length.toLong(), rangeRemaining).toInt())
            } catch (error: IOException) {
                // OkHttp can throw for a truncated body instead of returning EOF.
                if (attempt == MaxReadAttempts - 1 || !error.canResumeRead()) throw error
                -1
            }
            if (count >= 0) {
                position += count
                rangeRemaining -= count
                remaining -= count
                return count
            }
            rangeRemaining = 0
        }
        // A normal EOF here would make the cache save a short song as complete.
        throw EOFException("Stream stopped at byte $position with $remaining bytes still to come")
    }

    private fun IOException.canResumeRead(): Boolean {
        if (Thread.currentThread().isInterrupted) return false
        for (cause in generateSequence<Throwable>(this) { it.cause }) {
            when (cause) {
                is SocketTimeoutException, is EOFException, is ProtocolException, is SocketException -> return true
                is InterruptedIOException -> return false
            }
        }
        return false
    }

    fun close() {
        if (opened) {
            opened = false
            closeRange()
        }
    }
}
