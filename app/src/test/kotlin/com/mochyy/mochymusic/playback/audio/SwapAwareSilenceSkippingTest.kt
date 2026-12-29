package com.mochyy.mochymusic.playback.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SwapAwareSilenceSkippingTest {
    private val fade = StreamFade().apply {
        configure(Format.Builder().setSampleMimeType("audio/raw").setPcmEncoding(C.ENCODING_PCM_16BIT).setChannelCount(2).setSampleRate(48_000).build())
    }
    private val silence = SwapAwareSilenceSkipping(fade).apply {
        skipping.setEnabled(true)
        configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        flush()
    }

    // plays 20 ms buffers from [fromMs] to [toMs] through the fade and the silence skipping, and returns the ms that come out
    private fun play(fromMs: Int, toMs: Int, loud: (Int) -> Boolean = { true }): Int {
        var bytes = 0
        for (ms in fromMs until toMs step 20) {
            val buffer = ByteBuffer.allocateDirect(960 * 4).order(ByteOrder.nativeOrder())
            repeat(960 * 2) { buffer.putShort(if (loud(ms)) 8_000 else 0) }
            buffer.flip()
            val shaped = fade.apply(buffer, ms * 1_000L)
            while (true) {
                silence.queueInput(shaped)
                val out = silence.output
                if (!out.hasRemaining() && !shaped.hasRemaining()) break
                bytes += out.remaining()
            }
        }
        return bytes / (960 * 4) * 20
    }

    @Test
    fun aSilentPartOfTheSongIsStillCut() {
        val out = play(0, 5_000) { it !in 1_000 until 3_000 }
        assertTrue("nothing was cut", silence.skippedFrames > 48_000)
        assertEquals(5_000.0, out + silence.skippedFrames / 48.0, 20.0)
    }

    @Test
    fun theQuietBeforeTheNewCopyIsKept() {
        play(0, 1_000)
        fade.plan(2_000_000, 200_000, fadeIn = true)
        assertEquals(3_000, play(1_000, 4_000))
        assertEquals(0L, silence.skippedFrames)
    }

    @Test
    fun theQuietAfterTheOldCopyIsKept() {
        fade.plan(1_000_000, 200_000, fadeIn = false)
        assertEquals(5_000, play(0, 5_000))
        assertEquals(0L, silence.skippedFrames)
    }

    @Test
    fun silencesAreCutAgainAfterTheFade() {
        fade.plan(1_000_000, 200_000, fadeIn = true)
        play(0, 2_000)
        assertEquals(0L, silence.skippedFrames)
        play(2_000, 6_000) { it !in 3_000 until 5_000 }
        assertTrue("nothing was cut", silence.skippedFrames > 48_000)
    }

    @Test
    fun whatWasHeldBackOrCutBeforeAFadeStaysCounted() {
        val before = play(0, 3_000) { it < 1_000 }
        val cut = silence.skippedFrames
        assertTrue("nothing was cut", cut > 0)
        fade.plan(4_000_000, 200_000, fadeIn = true)
        val after = play(3_000, 5_000)
        assertTrue(silence.skippedFrames >= cut)
        assertEquals(5_000.0, before + after + silence.skippedFrames / 48.0, 20.0)
    }
}
