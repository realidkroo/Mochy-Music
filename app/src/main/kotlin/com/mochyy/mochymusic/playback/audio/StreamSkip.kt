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
    // left out of what's loaded but not heard yet: the time in the track where each sits, and how much
    private val ahead = ArrayDeque<LongArray>()
    private var heardUs = 0L

    /** true while something asked for is still to be left out or still to be heard */
    @Volatile
    var pending = false
        private set

    // how much was left out since the last flush: the sink counts what it's given, so its time runs this far behind the song's
    var skippedUs = 0L
        private set

    fun ask(us: Long) {
        if (us <= 0L) return
        wantedUs.addAndGet(us)
        pending = true
    }

    fun configure(format: Format) {
        val pcm = format.sampleMimeType == MimeTypes.AUDIO_RAW && format.pcmEncoding != C.ENCODING_INVALID && format.pcmEncoding != Format.NO_VALUE
        sampleRate = if (pcm) format.sampleRate else 0
        frameBytes = if (pcm) Util.getPcmFrameSize(format.pcmEncoding, format.channelCount) else 0
    }

    fun lengthUs(bytes: Int): Long = if (bytes <= 0 || sampleRate <= 0) 0L else bytes / frameBytes * C.MICROS_PER_SECOND / sampleRate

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
        ahead.addLast(longArrayOf(sinkTimeUs, us))
        wantedUs.addAndGet(-us)
        return sinkTimeUs
    }

    /** the song's position for the sink's own, which jumps where the music does: at what's heard, not what's loaded */
    fun positionOf(sinkPositionUs: Long): Long {
        while (ahead.isNotEmpty() && ahead.first()[0] <= sinkPositionUs) heardUs += ahead.removeFirst()[1]
        // too little to leave out counts as done
        if (ahead.isEmpty() && wantedUs.get() * sampleRate < C.MICROS_PER_SECOND) pending = false
        return sinkPositionUs + heardUs
    }

    fun flush() {
        wantedUs.set(0L)
        skippedUs = 0L
        heardUs = 0L
        ahead.clear()
        pending = false
    }
}
