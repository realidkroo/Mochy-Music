package com.mochyy.mochymusic.playback.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

// leaves an exact stretch of music out of a playing stream: a seek or a restart lands tens of ms off each time, dropping samples lands where it's told, so a quality swap's muted copy catches up with the song this way
@UnstableApi
class StreamSkip {
    private val wantedUs = AtomicLong()

    // the rest is only touched on the playback thread
    private var sampleRate = 0
    private var frameBytes = 0

    /** how much was left out since the last flush: the sink counts what it's given, so its position is this far behind the song */
    var skippedUs = 0L
        private set

    fun ask(us: Long) {
        wantedUs.addAndGet(us)
    }

    fun configure(format: Format) {
        val pcm = format.sampleMimeType == MimeTypes.AUDIO_RAW && format.pcmEncoding != C.ENCODING_INVALID && format.pcmEncoding != Format.NO_VALUE
        sampleRate = if (pcm) format.sampleRate else 0
        frameBytes = if (pcm) Util.getPcmFrameSize(format.pcmEncoding, format.channelCount) else 0
    }

    /** moves a new buffer past what's to be left out, and gives the time to hand the sink with it, which runs on without a gap */
    fun take(buffer: ByteBuffer, presentationTimeUs: Long): Long {
        val sinkTimeUs = presentationTimeUs - skippedUs
        val wanted = wantedUs.get()
        if (wanted <= 0L || sampleRate <= 0 || frameBytes <= 0) return sinkTimeUs
        val asked = wanted * sampleRate / C.MICROS_PER_SECOND
        if (asked == 0L) {
            wantedUs.addAndGet(-wanted)
            return sinkTimeUs
        }
        val frames = minOf(asked, (buffer.remaining() / frameBytes).toLong())
        buffer.position(buffer.position() + frames.toInt() * frameBytes)
        val us = frames * C.MICROS_PER_SECOND / sampleRate
        skippedUs += us
        wantedUs.addAndGet(-us)
        return sinkTimeUs
    }

    fun flush() {
        wantedUs.set(0L)
        skippedUs = 0L
    }
}
