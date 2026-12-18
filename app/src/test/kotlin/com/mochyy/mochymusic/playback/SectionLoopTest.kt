package com.mochyy.mochymusic.playback

import androidx.media3.exoplayer.ExoPlayer
import java.lang.reflect.Proxy
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionLoopTest {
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
        assertEquals(SectionLoopState.Active(1_000L, 3_000L), loop.state.value)
        assertEquals(listOf(1_000L), fake.seeks)
        assertEquals(listOf(true), selfSeekingObserved)
        assertFalse(loop.isSelfSeeking)
        assertTrue(fake.pauseAtEnd)
        assertTrue(loop.mark(fake.player))
        assertEquals(SectionLoopState.Off, loop.state.value)
        assertFalse(fake.pauseAtEnd)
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
        assertEquals(SectionLoopState.Active(1_500L, 4_000L), loop.state.value)
        assertEquals(listOf(1_500L), fake.seeks)

        fake.position = 5_000L
        assertTrue(loop.setEnd(fake.player))
        assertEquals(SectionLoopState.Active(1_500L, 5_000L), loop.state.value)
        loop.clear()
        assertFalse(fake.pauseAtEnd)
    }

    @Test
    fun `a seek past B keeps the range and lets the track end until the listener seeks back`() = runBlocking {
        val fake = TestPlayer()
        val loop = SectionLoop({ this }, { true }, {})
        loop.mark(fake.player)
        fake.position = 3_000L
        loop.mark(fake.player)

        loop.onSeek(5_000L)
        assertEquals(SectionLoopState.Active(1_000L, 3_000L), loop.state.value)
        assertFalse(fake.pauseAtEnd)
        assertFalse(loop.wrapAtTrackEnd(fake.player))

        loop.onSeek(2_000L)
        assertTrue(fake.pauseAtEnd)
        fake.position = fake.duration
        assertTrue(loop.wrapAtTrackEnd(fake.player))
        assertTrue(fake.playing)
        assertEquals(listOf(1_000L, 1_000L), fake.seeks)
        loop.clear()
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
            local = false
            withTimeout(2_000) {
                while (loop.isActive) delay(5)
            }
            assertEquals(SectionLoopState.Off, loop.state.value)
            assertFalse(fake.pauseAtEnd)
        } finally {
            loop.clear()
        }
    }

    private class TestPlayer {
        val duration = 10_000L
        var position = 1_000L
        var playing = false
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
