package com.mochyy.mochymusic.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import com.mochyy.mochymusic.playback.audio.AudioSpectrum
import com.mochyy.mochymusic.playback.audio.StreamSkip
import com.mochyy.mochymusic.playback.audio.Waveform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class QualityLineUpTest {

    private fun pcm(rate: Int) = Format.Builder()
        .setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(C.ENCODING_PCM_16BIT).setChannelCount(2).setSampleRate(rate).build()

    // the same tune at any rate: notes of random pitch and length
    private fun tune(seed: Int): (Double) -> Double {
        val random = Random(seed)
        val notes = List(200) { Triple(it * 0.05 + random.nextDouble() * 0.04, 80 + random.nextDouble() * 2_000, 0.1 + random.nextDouble() * 0.2) }
        return { t ->
            notes.sumOf { (at, hz, gain) ->
                val into = t - at
                if (into in 0.0..0.4) gain * sin(2 * PI * hz * into) * (1 - into / 0.4) else 0.0
            }
        }
    }

    // plays a tune through the spectrum in decoder-sized buffers, its music lateBySec into the file
    private fun hear(tune: (Double) -> Double, rate: Int, fromSec: Double, lengthSec: Double, lateBySec: Double): Waveform {
        val spectrum = AudioSpectrum()
        spectrum.configure(pcm(rate))
        val first = (fromSec * rate).toLong()
        val total = (lengthSec * rate).toInt()
        var done = 0
        while (done < total) {
            spectrum.listen()
            val frames = minOf(960, total - done)
            val buffer = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
            repeat(frames) {
                val sample = (tune((first + done + it).toDouble() / rate - lateBySec) * 8_000).toInt().coerceIn(-32768, 32767).toShort()
                buffer.putShort(sample).putShort(sample)
            }
            buffer.flip()
            spectrum.onBuffer(buffer, (first + done) * 1_000_000L / rate)
            done += frames
        }
        return spectrum.waveform()!!
    }

    @Test
    fun findsTheLagToAFractionOfAMillisecond() {
        val tune = tune(1)
        val main = hear(tune, 48_000, 3.0, 3.0, 0.0)
        for (lateMs in listOf(0.0, 7.3, -21.6, 180.0)) {
            val copy = hear(tune, 44_100, 3.4, 2.4, lateMs / 1_000)
            assertEquals(lateMs, -QualityAutoUpgrade.waveLagMs(main, copy)!!, 0.1)
        }
    }

    @Test
    fun findsHowMuchLouderTheCopyIs() {
        val tune = tune(1)
        val main = hear(tune, 48_000, 3.0, 3.0, 0.0)
        for (db in listOf(0.0, 4.0, -3.0)) {
            val gain = Math.pow(10.0, db / 20)
            val copy = hear({ tune(it) * gain }, 44_100, 3.4, 2.4, 0.02)
            assertEquals(db.toFloat(), QualityAutoUpgrade.waveLevelDb(main, copy, QualityAutoUpgrade.waveLagMs(main, copy)!!)!!, 0.2f)
        }
    }

    @Test
    fun anotherSongHasNoLag() {
        assertNull(QualityAutoUpgrade.waveLagMs(hear(tune(1), 48_000, 3.0, 3.0, 0.0), hear(tune(2), 44_100, 3.4, 2.4, 0.0)))
    }

    @Test
    fun skipLeavesOutExactlyWhatWasAskedAndKeepsTheSinkGapless() {
        val skip = StreamSkip()
        skip.configure(pcm(48_000))
        skip.ask(50_000)
        val left = List(4) { i ->
            val buffer = ByteBuffer.allocateDirect(960 * 4)
            assertEquals(if (i < 3) maxOf(0L, i * 20_000L - skip.skippedUs) else 10_000L, skip.take(buffer, i * 20_000L))
            buffer.remaining() / 4
        }
        // 50 ms is two whole buffers and half the third
        assertEquals(listOf(0, 0, 480, 960), left)
        assertEquals(50_000L, skip.skippedUs)
        skip.flush()
        assertEquals(0L, skip.skippedUs)
    }

    // the track still plays what it already holds, close to 3 s over bluetooth, before the music that's left out goes by
    @Test
    fun movesThePositionOnlyOnceTheSkipIsHeard() {
        val skip = StreamSkip()
        skip.configure(pcm(48_000))
        fun buffer() = ByteBuffer.allocateDirect(960 * 4)
        skip.take(buffer(), 0L)
        skip.ask(30_000L)
        skip.take(buffer(), 20_000L)
        skip.take(buffer(), 40_000L)
        assertEquals(true, skip.pending)
        assertEquals(19_000L, skip.positionOf(19_000L))
        assertEquals(true, skip.pending)
        assertEquals(51_000L, skip.positionOf(21_000L))
        assertEquals(false, skip.pending)
    }
}
