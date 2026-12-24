package com.mochyy.mochymusic.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.TrackGroupArray
import com.mochyy.mochymusic.playback.audio.CrossmixTransitionAudioProcessor
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionLoopTest {
    @Test
    @Suppress("DEPRECATION")
    fun `loop fades are short and meet at silence without changing the audio length`() {
        val processor = CrossmixTransitionAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(1_000, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        processor.onStreamOffset(123_000L)
        processor.sectionLoopFade = SectionLoopFade(SectionLoopState.Range(1_000L, 3_000L), fadeIn = true)

        fun render(positionMs: Long, bypass: Boolean = false): List<Short> {
            val input = ByteBuffer.allocateDirect(100 * 4).order(ByteOrder.nativeOrder())
            repeat(200) { input.putShort(10_000) }
            input.flip()
            processor.onInputTimestamp(positionMs * 1_000 + 123_000L)
            assertEquals(bypass, processor.canBypass(input.remaining()))
            val output = if (bypass) {
                processor.advanceIdleClock(input.remaining())
                input
            } else {
                processor.queueInput(input)
                processor.getOutput()
            }
            assertEquals(100 * 4, output.remaining())
            return List(100) {
                val left = output.short
                assertEquals(left, output.short)
                left
            }
        }

        val entrance = render(1_000L)
        assertEquals(0.toShort(), entrance[0])
        assertEquals(5_000.toShort(), entrance[15])
        assertEquals(10_000.toShort(), entrance[30])
        assertTrue(render(2_000L, bypass = true).all { it == 10_000.toShort() })
        val exit = render(2_970L)
        assertEquals(10_000.toShort(), exit[0])
        assertEquals(5_000.toShort(), exit[15])
        assertEquals(0.toShort(), exit[30])
        assertEquals(0.toShort(), exit[99])
        assertTrue(render(3_120L, bypass = true).all { it == 10_000.toShort() })
        processor.sectionLoopFade = null
        assertTrue(render(1_000L, bypass = true).all { it == 10_000.toShort() })
    }

    @Test
    @Suppress("DEPRECATION")
    fun `PCM without a loop is copied unchanged including full scale samples`() {
        val processor = CrossmixTransitionAudioProcessor()
        processor.configure(AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT))
        processor.flush()
        val samples = shortArrayOf(Short.MIN_VALUE, Short.MAX_VALUE, -12_345, 12_345, -1, 1, 0, 0)
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { input.putShort(it) }
        input.flip()
        processor.onInputTimestamp(0L)
        assertTrue(processor.canBypass(input.remaining()))
        processor.queueInput(input)
        val output = processor.getOutput()
        assertEquals(samples.size * 2, output.remaining())
        samples.forEach { assertEquals(it, output.short) }
    }

    @Test
    fun `very short loops keep full volume between the fades`() {
        val fade = SectionLoopFade(SectionLoopState.Range(100L, 108L), fadeIn = true)
        assertEquals(0f, fade.gainAt(100.0), 0f)
        assertEquals(1f, fade.gainAt(104.0), 0f)
        assertEquals(0f, fade.gainAt(108.0), 0f)
        assertEquals(0f, fade.gainAt(112.0), 0f)
        assertEquals(1f, fade.gainAt(116.0), 0f)
    }

    @Test
    fun `only a loop restart can use the shorter startup buffer`() {
        var restarting = false
        val control = SectionLoopLoadControl { restarting }
        fun parameters(bufferedUs: Long, speed: Float = 1f, rebuffering: Boolean = false) =
            LoadControl.Parameters(
                PlayerId.UNSET, Timeline.EMPTY, MediaSource.MediaPeriodId("test-period"),
                0L, bufferedUs, speed, true, rebuffering, C.TIME_UNSET, C.TIME_UNSET,
            )

        // ExoPlayer calls these methods when constructing and preparing a player.
        // Test the actual Media3 implementation, including its default lifecycle.
        assertEquals(0L, control.getBackBufferDurationUs(PlayerId.UNSET))
        assertFalse(control.retainBackBufferFromKeyframe(PlayerId.UNSET))
        control.onPrepared(PlayerId.UNSET)
        control.onTracksSelected(parameters(0L), TrackGroupArray.EMPTY, emptyArray())
        assertTrue(control.shouldContinueLoading(parameters(0L)))
        assertFalse(control.shouldStartPlayback(parameters(50_000L)))
        assertTrue(control.shouldStartPlayback(parameters(1_500_000L)))
        restarting = true
        assertFalse(control.shouldStartPlayback(parameters(49_000L)))
        assertTrue(control.shouldStartPlayback(parameters(50_000L)))
        assertFalse(control.shouldStartPlayback(parameters(50_000L, speed = 2f)))
        assertTrue(control.shouldStartPlayback(parameters(100_000L, speed = 2f)))
        assertFalse(control.shouldStartPlayback(parameters(50_000L, rebuffering = true)))
        assertFalse(control.shouldStartPlayback(parameters(1_500_000L, rebuffering = true)))
        assertTrue(control.shouldStartPlayback(parameters(3_000_000L, rebuffering = true)))
        control.onStopped(PlayerId.UNSET)
        control.onPrepared(PlayerId.UNSET)
        control.onReleased(PlayerId.UNSET)
    }

    @Test
    fun `invalid B retains A and a valid B seeks back to A`() = runBlocking {
        val fake = TestPlayer()
        val loop = SectionLoop({ this }, { true }, {})
        assertTrue(loop.mark(fake.player))
        assertFalse(loop.mark(fake.player))
        fake.position = 10_001L
        assertFalse(loop.mark(fake.player))
        assertEquals(SectionLoopState.AwaitingEnd(1_000L), loop.state.value)

        fake.position = 3_000L
        val selfSeekingObserved = mutableListOf<Boolean>()
        fake.onSeek = { selfSeekingObserved += loop.isSelfSeeking }
        assertTrue(loop.mark(fake.player))
        assertEquals(SectionLoopState.Range(1_000L, 3_000L), loop.state.value)
        assertEquals(listOf(1_000L), fake.seeks)
        assertEquals(listOf(true), selfSeekingObserved)
        assertFalse(loop.isSelfSeeking)
        assertTrue(loop.isRestarting(fake.player))
        assertFalse(loop.isRestarting(null))
        assertFalse(loop.isRestarting(TestPlayer().player))
        loop.finishRestart(fake.player)
        assertFalse(loop.isRestarting(fake.player))
        assertTrue(fake.pauseAtEnd)
        assertTrue(loop.mark(fake.player))
        assertEquals(SectionLoopState.Off, loop.state.value)
        assertFalse(fake.pauseAtEnd)
    }

    @Test
    fun `fast restart stays armed across async seek until finishRestart runs`() = runBlocking {
        val fake = TestPlayer()
        fake.playbackState = Player.STATE_READY
        fake.pauseAtEnd = true
        val loop = SectionLoop({ this }, { true }, {})
        assertTrue(loop.setStart(fake.player))
        fake.position = 3_000L
        assertTrue(loop.setEnd(fake.player))
        assertTrue(loop.isRestarting(fake.player))
        loop.finishRestart(fake.player)
        assertFalse(loop.isRestarting(fake.player))
        loop.clear()
        assertTrue(fake.pauseAtEnd)
    }

    @Test
    fun `track end slightly before B wraps instead of clearing the loop`() = runBlocking {
        val fake = TestPlayer()
        val loop = SectionLoop({ this }, { true }, {})
        assertTrue(loop.setStart(fake.player))
        fake.position = 9_950L
        assertTrue(loop.setEnd(fake.player))

        fake.position = 9_850L
        assertTrue(loop.wrapAtTrackEnd(fake.player))
        assertTrue(loop.hasRange)
        assertTrue(fake.playing)
        assertEquals(listOf(1_000L, 1_000L), fake.seeks)
        loop.clear()
    }

    @Test
    fun `explicit setStart and setEnd can adjust markers independently`() = runBlocking {
        val fake = TestPlayer()
        val loop = SectionLoop({ this }, { true }, {})
        assertTrue(loop.setStart(fake.player))
        assertEquals(SectionLoopState.AwaitingEnd(1_000L), loop.state.value)

        fake.position = 1_500L
        assertTrue(loop.setStart(fake.player))
        assertEquals(SectionLoopState.AwaitingEnd(1_500L), loop.state.value)

        fake.position = 4_000L
        assertTrue(loop.setEnd(fake.player))
        assertEquals(SectionLoopState.Range(1_500L, 4_000L), loop.state.value)
        assertEquals(listOf(1_500L), fake.seeks)

        fake.position = 5_000L
        assertTrue(loop.setEnd(fake.player))
        assertEquals(SectionLoopState.Range(1_500L, 5_000L), loop.state.value)
        loop.clear()
        assertFalse(fake.pauseAtEnd)
    }

    @Test
    fun `a seek past B keeps the range and lets the track end until the listener seeks back`() = runBlocking {
        val fake = TestPlayer()
        var fade: SectionLoopFade? = null
        val loop = SectionLoop({ this }, { true }, {}) { _, current -> fade = current }
        loop.mark(fake.player)
        fake.position = 3_000L
        loop.mark(fake.player)
        assertEquals(0f, fade!!.gainAt(1_000.0), 0f)

        loop.onSeek(5_000L)
        assertEquals(null, fade)
        assertEquals(null, loop.armedEndMs)
        assertFalse(loop.isRestarting(fake.player))
        assertEquals(SectionLoopState.Range(1_000L, 3_000L, armed = false), loop.state.value)
        assertFalse(fake.pauseAtEnd)
        assertFalse(loop.wrapAtTrackEnd(fake.player))

        loop.onSeek(2_000L)
        assertEquals(SectionLoopState.Range(1_000L, 3_000L), loop.state.value)
        assertEquals(3_000L, loop.armedEndMs)
        assertEquals(1f, fade!!.gainAt(1_000.0), 0f)
        assertEquals(0f, fade!!.gainAt(3_000.0), 0f)
        assertTrue(fake.pauseAtEnd)
        fake.position = fake.duration
        assertTrue(loop.wrapAtTrackEnd(fake.player))
        assertTrue(fake.playing)
        assertEquals(listOf(1_000L, 1_000L), fake.seeks)
        loop.clear()
        assertEquals(null, fade)
    }

    @Test
    fun `B is reused on every pass and switching to remote playback clears the loop`() = runBlocking {
        val fake = TestPlayer()
        var local = true
        val loop = SectionLoop({ this }, { local }, {})
        loop.mark(fake.player)
        fake.position = 3_000L
        fake.playing = true
        loop.mark(fake.player)

        try {
            repeat(2) { pass ->
                fake.position = 3_000L
                withTimeout(2_000) {
                    while (fake.seeks.size < pass + 2) delay(5)
                }
            }
            assertEquals(listOf(1_000L, 1_000L, 1_000L), fake.seeks)

            fake.position = 5_000L
            assertTrue(loop.setEnd(fake.player))
            fake.position = 3_000L
            delay(SectionLoopTickMs * 3)
            assertEquals(4, fake.seeks.size)
            fake.position = 5_000L
            withTimeout(2_000) {
                while (fake.seeks.size < 5) delay(5)
            }

            local = false
            withTimeout(2_000) {
                while (loop.hasRange) delay(5)
            }
            assertEquals(SectionLoopState.Off, loop.state.value)
            assertFalse(loop.isRestarting(fake.player))
            assertFalse(fake.pauseAtEnd)
        } finally {
            loop.clear()
        }
    }

    private class TestPlayer {
        val duration = 10_000L
        var position = 1_000L
        var playing = false
        var playbackState = Player.STATE_BUFFERING
        var pauseAtEnd = false
        val seeks = mutableListOf<Long>()
        var onSeek: (() -> Unit)? = null

        val player = Proxy.newProxyInstance(
            ExoPlayer::class.java.classLoader,
            arrayOf(ExoPlayer::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getDuration" -> duration
                "getCurrentPosition" -> position
                "isPlaying" -> playing
                "getPlaybackState" -> playbackState
                "play" -> { playing = true; null }
                "getPauseAtEndOfMediaItems" -> pauseAtEnd
                "setPauseAtEndOfMediaItems" -> { pauseAtEnd = args[0] as Boolean; null }
                "seekTo" -> {
                    onSeek?.invoke()
                    position = args[0] as Long
                    seeks += position
                    null
                }
                else -> error("Unexpected player call: ${method.name}")
            }
        } as ExoPlayer
    }
}
