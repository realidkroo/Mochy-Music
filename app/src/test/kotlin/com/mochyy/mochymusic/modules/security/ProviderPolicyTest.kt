package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.modules.web.ProviderRequests
import com.mochyy.mochymusic.playback.QualityAutoUpgrade
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ProviderPolicyTest {
    @Test fun onlyApprovedHosts() {
        val id = "web.test-policy"
        ModuleTraffic.restrict(id, ModuleTraffic.domains(listOf("MUSIC.example.org", "*.example.org", "example.org/path")))
        assertTrue(ModuleTraffic.permits(id, "https://music.example.org/song".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://music.example.org.example.net".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://art.example.org".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "https://example.org".toHttpUrl()))
        assertFalse(ModuleTraffic.permits(id, "http://music.example.org".toHttpUrl()))
    }

    @Test fun retryAfterIsScopedAndHistoryIsBounded() {
        ModuleTraffic.record("a", "music.example.org", 429, "60")
        assertTrue(ModuleTraffic.cooling("a", "music.example.org"))
        assertFalse(ModuleTraffic.cooling("b", "music.example.org"))
        assertFalse(ModuleTraffic.cooling("a", "art.example.org"))
        repeat(20) { ModuleTraffic.record("a", "art.example.org", 200 + it) }
        assertEquals(8, ModuleTraffic.recent("a").size)
    }

    @Test fun durationGuardRejectsUnknownAndDifferentCuts() {
        assertFalse(QualityAutoUpgrade.durationMatches(-1, 180000))
        assertFalse(QualityAutoUpgrade.durationMatches(180000, 0))
        assertTrue(QualityAutoUpgrade.durationMatches(180000, 181900))
        assertFalse(QualityAutoUpgrade.durationMatches(180000, 182001))
        assertFalse(QualityAutoUpgrade.durationMatches(20000, 20500))
    }

    @Test fun cancellingOneReaderDoesNotRestartOrCancelTheOther() = runBlocking {
        val requests = ProviderRequests()
        val gate = CountDownLatch(1)
        val calls = AtomicInteger()
        suspend fun read() = requests.get("same") {
            calls.incrementAndGet()
            check(gate.await(3, TimeUnit.SECONDS))
            HttpResponse(200, byteArrayOf())
        }
        val first = async(start = CoroutineStart.UNDISPATCHED) { read() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { read() }
        first.cancel()
        gate.countDown()
        assertEquals(200, second.await().code)
        assertEquals(1, calls.get())
        assertEquals(200, read().code)
        assertEquals(2, calls.get())
    }
}
