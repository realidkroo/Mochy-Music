package com.mochyy.mochymusic.playback

import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.lang.reflect.Proxy

class SleepTimerTest {
    private fun fakePlayer(onPause: () -> Unit): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, method, _ ->
        if (method.name == "pause") onPause()
        when (method.returnType) {
            Boolean::class.javaPrimitiveType -> false
            Int::class.javaPrimitiveType -> 0
            Long::class.javaPrimitiveType -> 0L
            Float::class.javaPrimitiveType -> 0f
            else -> null
        }
    } as Player

    @Test
    fun `trimming a paused timer to zero pauses playback like a finished timer`() {
        var pauses = 0
        val timer = SleepTimer(CoroutineScope(Dispatchers.Unconfined), fakePlayer { pauses++ })
        timer.startSeconds(120)
        timer.pause()
        timer.adjust(-120)
        assertEquals(1, pauses)
        assertFalse(timer.isActive)
    }

    @Test
    fun `paused timer that is trimmed below zero clears the timer and pauses`() {
        var pauses = 0
        val timer = SleepTimer(CoroutineScope(Dispatchers.Unconfined), fakePlayer { pauses++ })
        timer.startSeconds(30)
        timer.pause()
        timer.adjust(-300)
        assertEquals(1, pauses)
        assertFalse(timer.isActive)
    }
}
