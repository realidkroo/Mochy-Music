package com.mochyy.mochymusic.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// where you sit in a listen 2gather room; the stage writes it, every player's chain reads it
object SeatSound {
    // on while you're in a room-based room and not using 3d sims instead
    @Volatile var enabled = false

    // your spot from far left (-1) to far right (1), with the room's speakers ahead
    @Volatile var seat = 0f

    // how close to the speakers you sit from back (-1) to front (+1)
    @Volatile var depth = 0f
}

// places the room's speaker by your seat: the near ear stays full, the far ear drops and loses its highs like the head shading it, gliding when you move seats
@UnstableApi
class SeatPanAudioProcessor : BaseAudioProcessor() {
    private var sampleRate = 0
    private var pan = 0f
    private var depth = 0f
    private var mix = 0f
    private var lowLeft = 0f
    private var lowRight = 0f
    private var pcm = ShortArray(0)

    fun canBypass(): Boolean = sampleRate <= 0 || (!SeatSound.enabled && mix == 0f)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            sampleRate = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val byteCount = input.remaining()
        if (byteCount == 0) return
        val targetMix = if (SeatSound.enabled && sampleRate > 0) 1f else 0f
        if (sampleRate <= 0 || (targetMix == 0f && mix == 0f)) {
            replaceOutputBuffer(byteCount).put(input).flip()
            return
        }
        // sitting on the left puts the sound stage to your right, and moving back softens presence slightly
        val targetPan = (-SeatSound.seat).coerceIn(-1f, 1f) * MaxPan
        val targetDepth = SeatSound.depth.coerceIn(-1f, 1f)
        val step = 1f / (sampleRate * GlideSeconds)
        val output = replaceOutputBuffer(byteCount).order(ByteOrder.nativeOrder())
        val frames = byteCount / StereoFrameBytes
        val samples = frames * 2
        if (pcm.size < samples) pcm = ShortArray(samples)
        input.asShortBuffer().get(pcm, 0, samples)
        input.position(input.position() + samples * 2)

        var idx = 0
        var frame = 0
        while (frame < frames) {
            val block = min(BlockFrames, frames - frame)
            // gains and the shadow filter are worked out once a block, which is plenty for a glide this slow
            val theta = (pan + 1f) * PI / 4.0
            val distGain = 0.90f + 0.10f * depth
            val gainLeft = (min(1.0, cos(theta) / Center) * distGain).toFloat()
            val gainRight = (min(1.0, sin(theta) / Center) * distGain).toFloat()
            val shade = max(abs(pan) / MaxPan, max(0f, -depth) * 0.45f)
            val cutoff = 18_000f - shade * (18_000f - 3_000f)
            val keep = exp(-2.0 * PI * cutoff / sampleRate).toFloat()
            for (b in 0 until block) {
                pan = approach(pan, targetPan, step)
                depth = approach(depth, targetDepth, step)
                mix = approach(mix, targetMix, step)
                val left = pcm[idx].toFloat()
                val right = pcm[idx + 1].toFloat()
                lowLeft = left + (lowLeft - left) * keep
                lowRight = right + (lowRight - right) * keep
                // the far ear hears the shaded copy, the near one the song as it is
                val farLeft = if (pan > 0f) lowLeft else left
                val farRight = if (pan < 0f) lowRight else right
                val outLeft = left + (farLeft * gainLeft - left) * mix
                val outRight = right + (farRight * gainRight - right) * mix
                pcm[idx] = outLeft.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                pcm[idx + 1] = outRight.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                idx += 2
            }
            frame += block
        }
        output.asShortBuffer().put(pcm, 0, samples)
        output.position(samples * 2)
        output.put(input)
        output.flip()
    }

    override fun onFlush() {
        lowLeft = 0f
        lowRight = 0f
    }

    override fun onReset() {
        sampleRate = 0
        pan = 0f
        depth = 0f
        mix = 0f
        lowLeft = 0f
        lowRight = 0f
    }

    private fun approach(current: Float, target: Float, step: Float): Float = when {
        current < target -> min(target, current + step)
        current > target -> max(target, current - step)
        else -> current
    }

    private companion object {
        const val StereoFrameBytes = 4
        const val BlockFrames = 32
        // the far ear never goes silent; a room still sounds like a room
        const val MaxPan = 0.7f
        const val GlideSeconds = 0.3f
        val Center = cos(PI / 4.0)
    }
}
