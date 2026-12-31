package com.mochyy.mochymusic.playback

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSwitchTest {
    private class Host : ProviderSwitch.Host {
        var id = "song"
        var playing = true
        var switched: Boolean? = null
        var attempts = 0
        val answer = CompletableDeferred<ForcedRoute?>()
        val started = CompletableDeferred<Unit>()

        override fun currentMediaId() = id
        override fun wantsPlayback() = playing
        override suspend fun resolve(providerId: String, mediaId: String): ForcedRoute? {
            attempts++
            started.complete(Unit)
            return answer.await()
        }
        override fun switchTo(mediaId: String, route: ForcedRoute, play: Boolean, fromStart: Boolean) {
            switched = play
        }
    }

    @Test
    fun pauseDuringResolutionIsRespected() = runBlocking {
        val host = Host()
        val switch = ProviderSwitch({ this }, host)
        switch.force("new")
        withTimeout(2000) {
            host.started.await()
            host.playing = false
            host.answer.complete(ForcedRoute("new", null))
            switch.state.first { it is ProviderSwitchState.Done }
        }
        assertEquals(false, host.switched)
    }

    @Test
    fun failedResolutionLeavesPlaybackAloneAndStopsRetrying() = runBlocking {
        val host = Host()
        val switch = ProviderSwitch({ this }, host)
        host.answer.complete(null)
        switch.force("missing")
        withTimeout(3000) { switch.state.first { it is ProviderSwitchState.Failed } }
        assertEquals(ProviderSwitch.MaxTries, host.attempts)
        assertTrue(host.playing)
        assertNull(host.switched)
    }

    @Test
    fun cancelledSwitchCannotCommitOrRetry() = runBlocking {
        val host = Host()
        val switch = ProviderSwitch({ this }, host)
        switch.force("old")
        withTimeout(2000) { host.started.await() }
        switch.cancel()
        host.answer.complete(ForcedRoute("old", null))
        kotlinx.coroutines.yield()
        assertEquals(ProviderSwitchState.Idle, switch.state.value)
        assertEquals(1, host.attempts)
        assertNull(host.switched)
    }

    @Test
    fun lateResultCannotReplaceNextTrack() = runBlocking {
        val host = Host()
        val switch = ProviderSwitch({ this }, host)
        switch.force("new")
        withTimeout(2000) {
            host.started.await()
            host.id = "next"
            host.answer.complete(ForcedRoute("new", null))
            switch.state.first { it is ProviderSwitchState.Idle }
        }
        assertNull(host.switched)
    }
}
