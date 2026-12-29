package com.mochyy.mochymusic.playback.audio

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder

// media3's silence skipping, but a quality swap's fade goes through it whole: it took the quiet around the fade for a silent part of the song and cut it, so the new copy jumped half a second ahead and the switch was called off
@UnstableApi
@Suppress("DEPRECATION")
class SwapAwareSilenceSkipping(private val fade: StreamFade) : AudioProcessor {
    val skipping = SilenceSkippingAudioProcessor(2_000_000, 20_000, 256)

    private var letThrough = false
    // skipped before the last time it was emptied, which sets its own count back to zero
    private var earlierFrames = 0L
    private var scratch: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var output: ByteBuffer = AudioProcessor.EMPTY_BUFFER

    val skippedFrames: Long get() = earlierFrames + skipping.skippedFrames

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat = skipping.configure(inputAudioFormat)

    override fun isActive(): Boolean = skipping.isActive

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (fade.shaping != letThrough) {
            letThrough = fade.shaping
            if (letThrough) {
                // it can be holding back the start of a silence, which goes out first
                skipping.queueEndOfStream()
                output = skipping.output
                earlierFrames += skipping.skippedFrames
                skipping.flush()
                if (output.hasRemaining()) return
            }
        }
        if (!letThrough) return skipping.queueInput(inputBuffer)
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        if (scratch.capacity() < bytes) scratch = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()) else scratch.clear()
        scratch.put(inputBuffer)
        scratch.flip()
        output = scratch
    }

    override fun getOutput(): ByteBuffer {
        if (!output.hasRemaining()) return skipping.output
        return output.also { output = AudioProcessor.EMPTY_BUFFER }
    }

    override fun queueEndOfStream() = skipping.queueEndOfStream()

    override fun isEnded(): Boolean = !output.hasRemaining() && skipping.isEnded

    @Deprecated("Deprecated in AudioProcessor")
    override fun flush() {
        skipping.flush()
        letThrough = false
        earlierFrames = 0L
        output = AudioProcessor.EMPTY_BUFFER
    }

    @Deprecated("Deprecated in AudioProcessor")
    override fun reset() {
        flush()
        skipping.reset()
        scratch = AudioProcessor.EMPTY_BUFFER
    }
}
