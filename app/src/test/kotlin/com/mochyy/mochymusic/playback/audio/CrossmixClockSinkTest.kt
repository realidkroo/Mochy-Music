package com.mochyy.mochymusic.playback.audio

import androidx.media3.exoplayer.audio.AudioSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.nio.ByteBuffer

class CrossmixClockSinkTest {

    // the precision sink takes a decoder's buffer whole and can still hold its sound back, so an emptied buffer has to be offered again
    @Test
    fun anEmptiedBufferIsStillOfferedUntilTheSinkIsDoneWithIt() {
        var calls = 0
        val holding = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            check(method.name == "handleBuffer")
            (args[0] as ByteBuffer).run { position(limit()) }
            ++calls == 2
        } as AudioSink
        val sink = CrossmixClockSink(holding, CrossmixTransitionAudioProcessor(), skip = StreamSkip())
        val buffer = ByteBuffer.allocateDirect(64)
        assertFalse(sink.handleBuffer(buffer, 1_000L, 1))
        assertTrue(sink.handleBuffer(buffer, 1_000L, 1))
        assertEquals(2, calls)
    }
}
