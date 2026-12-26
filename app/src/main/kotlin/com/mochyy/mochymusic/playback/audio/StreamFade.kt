package com.mochyy.mochymusic.playback.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

// fades a stream in or out at an exact moment of its song, in the samples: two players' volumes reach their tracks at different times, so for a moment both copies of a quality swap were heard loud at once
@UnstableApi
class StreamFade {
    private class Plan(val atUs: Long, val lengthUs: Long, val fadeIn: Boolean)

    @Volatile private var plan: Plan? = null

    // the rest is written on the playback thread
    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var sampleRate = 0
    private var scratch: ByteBuffer? = null

    /** the song's time up to which the track has its sound already, null when there's none it could fade */
    @Volatile var loadedUs: Long? = null
        private set

    /** the song's time from which the planned fade is in the sound */
    @Volatile var fromUs: Long? = null
        private set

    /** false again once a seek or the next song dropped it */
    val planned: Boolean get() = plan != null

    /** true once some of the fade itself is loaded, which calling it off can't take back */
    val begun: Boolean get() = plan?.let { p -> (loadedUs ?: Long.MIN_VALUE) > p.atUs } == true

    /** true while what's being loaded is the planned fade or the quiet before or after it, which silence skipping has to leave alone */
    @Volatile var shaping = false
        private set

    fun plan(atUs: Long, lengthUs: Long, fadeIn: Boolean) {
        fromUs = null
        plan = Plan(atUs, lengthUs, fadeIn)
    }

    fun clear() {
        plan = null
        fromUs = null
        shaping = false
    }

    fun configure(format: Format) {
        val works = format.sampleMimeType == MimeTypes.AUDIO_RAW && format.channelCount > 0 && format.sampleRate > 0 &&
            (format.pcmEncoding == C.ENCODING_PCM_16BIT || format.pcmEncoding == C.ENCODING_PCM_FLOAT)
        encoding = if (works) format.pcmEncoding else C.ENCODING_INVALID
        channels = format.channelCount
        sampleRate = format.sampleRate
        if (!works) {
            loadedUs = null
            shaping = false
        }
    }

    fun flush() {
        clear()
        loadedUs = null
    }

    /** the buffer to play for this one, which starts at [songUs] in the song: itself, or a faded copy that stays the same until the next call */
    fun apply(buffer: ByteBuffer, songUs: Long): ByteBuffer {
        if (encoding == C.ENCODING_INVALID || !buffer.hasRemaining()) return buffer
        val frames = buffer.remaining() / Util.getPcmFrameSize(encoding, channels)
        val endUs = songUs + frames * C.MICROS_PER_SECOND / sampleRate
        loadedUs = endUs
        val p = plan
        shaping = p != null && (!p.fadeIn || songUs < p.atUs + p.lengthUs)
        if (p == null) return buffer
        if (fromUs == null) fromUs = songUs
        if (if (p.fadeIn) songUs >= p.atUs + p.lengthUs else endUs <= p.atUs) return buffer
        val input = buffer.duplicate().order(ByteOrder.nativeOrder())
        val out = scratch?.takeIf { it.capacity() >= input.remaining() }
            ?: ByteBuffer.allocateDirect(input.remaining()).order(ByteOrder.nativeOrder()).also { scratch = it }
        out.clear()
        for (frame in 0 until frames) {
            val progress = ((songUs + frame * C.MICROS_PER_SECOND / sampleRate - p.atUs).toDouble() / p.lengthUs).coerceIn(0.0, 1.0)
            // the two are the same music lined up, so their shares always add to one; an equal-power curve would swell in the middle
            val rise = ((1.0 - cos(PI * progress)) / 2.0).toFloat()
            val share = if (p.fadeIn) rise else 1f - rise
            repeat(channels) {
                if (encoding == C.ENCODING_PCM_FLOAT) out.putFloat(input.getFloat() * share)
                else out.putShort((input.getShort() * share).roundToInt().toShort())
            }
        }
        out.flip()
        return out
    }
}
