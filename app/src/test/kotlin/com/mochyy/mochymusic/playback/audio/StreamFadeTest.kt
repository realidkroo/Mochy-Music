package com.mochyy.mochymusic.playback.audio

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class StreamFadeTest {
    private val streamOffsetUs = 1_000_000_000_000L

    // keeps the samples it's given, and takes each buffer only the second time it's offered, as a full track does
    private class Side(val rate: Int, val fade: StreamFade = StreamFade(), val skip: StreamSkip = StreamSkip()) {
        val heard = ArrayList<Short>()
        private var offered: ByteBuffer? = null
        private val track = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            if (method.name != "handleBuffer") return@newProxyInstance null
            val buffer = args[0] as ByteBuffer
            if (offered == null) {
                offered = buffer
                false
            } else {
                assertTrue("a retry has to bring the same buffer", offered === buffer)
                offered = null
                while (buffer.hasRemaining()) heard += buffer.getShort()
                true
            }
        } as AudioSink
        val sink = CrossmixClockSink(track, CrossmixTransitionAudioProcessor(), skip = skip, fade = fade)

        init {
            sink.configure(
                Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(C.ENCODING_PCM_16BIT)
                    .setSampleRate(rate).setChannelCount(1).build(), 0, null,
            )
        }

        fun play(fromMs: Long, toMs: Long, offsetUs: Long) {
            for (ms in fromMs until toMs step 20) {
                val buffer = ByteBuffer.allocateDirect(rate / 50 * 2).order(ByteOrder.nativeOrder())
                repeat(rate / 50) { buffer.putShort(10_000) }
                buffer.flip()
                assertFalse(sink.handleBuffer(buffer, offsetUs + ms * 1_000, 1))
                assertTrue(sink.handleBuffer(buffer, offsetUs + ms * 1_000, 1))
                assertFalse(buffer.hasRemaining())
            }
        }
    }

    @Test
    fun theTwoCopiesAlwaysAddUpToTheSong() {
        val old = Side(48_000)
        val new = Side(48_000)
        for (side in listOf(old, new)) side.sink.setOutputStreamOffsetUs(streamOffsetUs)
        old.play(0, 400, streamOffsetUs)
        assertEquals(400_000L, old.fade.loadedUs)
        old.fade.plan(500_000, 200_000, fadeIn = false)
        new.fade.plan(500_000, 200_000, fadeIn = true)
        old.play(400, 1_000, streamOffsetUs)
        new.play(0, 1_000, streamOffsetUs)
        assertTrue(old.fade.begun)
        for (i in old.heard.indices) assertTrue(abs(old.heard[i] + new.heard[i] - 10_000) <= 1)
        assertEquals(10_000, old.heard[499 * 48].toInt())
        assertEquals(0, new.heard[499 * 48].toInt())
        assertEquals(0, old.heard[701 * 48].toInt())
        assertEquals(10_000, new.heard[701 * 48].toInt())
    }

    @Test
    fun theFadeKeepsToTheSongWhenMusicWasLeftOut() {
        val side = Side(48_000)
        side.skip.ask(10_000)
        side.fade.plan(100_000, 20_000, fadeIn = true)
        side.play(0, 200, 0)
        assertEquals(190 * 48, side.heard.size)
        assertEquals(100 - 10, side.heard.indexOfFirst { it > 0 } / 48)
        assertEquals(10_000, side.heard[(121 - 10) * 48].toInt())
    }

    @Test
    fun aSeekOrTheNextSongDropsTheFade() {
        val side = Side(48_000)
        side.fade.plan(0, 20_000, fadeIn = false)
        side.play(0, 40, 0)
        side.sink.flush()
        assertFalse(side.fade.planned)
        assertNull(side.fade.loadedUs)
        side.fade.plan(0, 20_000, fadeIn = false)
        side.sink.setOutputStreamOffsetUs(streamOffsetUs)
        side.heard.clear()
        side.play(0, 40, streamOffsetUs)
        assertTrue(side.heard.all { it.toInt() == 10_000 })
    }
}
