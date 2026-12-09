package com.mochyy.mochymusic.linkresolver

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

private const val SOURCE = "https://music.youtube.com/watch?v=abc"

private fun link(platform: StreamingPlatform, resolver: String, exact: Boolean = true) =
    ResolvedLink(platform, "https://example.com/${platform.id}", "Title", "Artist", exact, null, resolver)

private class FakeResolver(
    override val name: String,
    private val onResolve: suspend (StreamingPlatform) -> ResolvedLink = { link(it, name) },
) : LinkResolver {
    var calls = 0
    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform): ResolvedLink {
        calls++
        return onResolve(target)
    }
}

private fun failing(kind: ResolveException.Kind): suspend (StreamingPlatform) -> ResolvedLink =
    { throw ResolveException(kind, kind.name) }

class ResolverSessionTest {
    @Test
    fun firstResolverWinsAndSecondIsNeverCalled() = runBlocking {
        val first = FakeResolver("first")
        val second = FakeResolver("second")
        val result = ResolverSession(listOf(first, second), SOURCE).resolve(StreamingPlatform.SPOTIFY)
        assertEquals("first", result.resolver)
        assertEquals(1, first.calls)
        assertEquals(0, second.calls)
    }

    @Test
    fun fallsBackWhenFirstFails() = runBlocking {
        for (kind in ResolveException.Kind.values()) {
            val session = ResolverSession(listOf(FakeResolver("first", failing(kind)), FakeResolver("second")), SOURCE)
            assertEquals("second", session.resolve(StreamingPlatform.TIDAL).resolver)
        }
    }

    @Test
    fun fallsBackWhenFirstThrowsUnexpectedly() = runBlocking {
        val first = FakeResolver("first", { throw IllegalStateException("boom") })
        val result = ResolverSession(listOf(first, FakeResolver("second")), SOURCE).resolve(StreamingPlatform.DEEZER)
        assertEquals("second", result.resolver)
    }

    @Test
    fun timeoutFallsBackAndResolverIsSkippedAfterwards() = runBlocking {
        val slow = FakeResolver("slow", { delay(5_000); link(it, "slow") })
        val session = ResolverSession(listOf(slow, FakeResolver("second")), SOURCE, timeoutMs = 50)
        assertEquals("second", session.resolve(StreamingPlatform.SPOTIFY).resolver)
        assertEquals("second", session.resolve(StreamingPlatform.TIDAL).resolver)
        assertEquals(1, slow.calls)
    }

    @Test
    fun notFoundOnlySkipsThatPlatform() = runBlocking {
        val first = FakeResolver("first", {
            if (it == StreamingPlatform.BEATPORT) throw ResolveException(ResolveException.Kind.NOT_FOUND, "no") else link(it, "first")
        })
        val session = ResolverSession(listOf(first, FakeResolver("second")), SOURCE)
        assertEquals("second", session.resolve(StreamingPlatform.BEATPORT).resolver)
        assertEquals("first", session.resolve(StreamingPlatform.SPOTIFY).resolver)
    }

    @Test
    fun failedResolverIsNotRetriedAndKnownAnswersAreReused() = runBlocking {
        val first = FakeResolver("first", failing(ResolveException.Kind.NETWORK))
        val second = FakeResolver("second")
        val session = ResolverSession(listOf(first, second), SOURCE)
        session.resolve(StreamingPlatform.SPOTIFY)
        session.resolve(StreamingPlatform.SPOTIFY)
        session.resolve(StreamingPlatform.TIDAL)
        assertEquals(1, first.calls)
        assertEquals(2, second.calls)
    }

    @Test
    fun allFailingGivesAFailureListingEveryResolver() = runBlocking {
        val session = ResolverSession(
            listOf(FakeResolver("a", failing(ResolveException.Kind.HTTP)), FakeResolver("b", failing(ResolveException.Kind.TIMEOUT))),
            SOURCE,
        )
        try {
            session.resolve(StreamingPlatform.SPOTIFY)
            fail("expected ResolveFailure")
        } catch (e: ResolveFailure) {
            assertEquals(listOf("a", "b"), e.attempts.map { it.resolver })
        }
    }

    @Test
    fun noResolversGivesEmptyFailure() = runBlocking {
        try {
            ResolverSession(emptyList(), SOURCE).resolve(StreamingPlatform.SPOTIFY)
            fail("expected ResolveFailure")
        } catch (e: ResolveFailure) {
            assertTrue(e.attempts.isEmpty())
        }
    }

    @Test
    fun searchOnlyResultIsKeptAsLastResort() = runBlocking {
        val approx = FakeResolver("first", { link(it, "first", exact = false) })
        val exact = FakeResolver("second")
        assertEquals("second", ResolverSession(listOf(approx, exact), SOURCE).resolve(StreamingPlatform.AMAZON_MUSIC).resolver)

        val notFound = FakeResolver("second", failing(ResolveException.Kind.NOT_FOUND))
        val result = ResolverSession(listOf(approx, notFound), SOURCE).resolve(StreamingPlatform.AMAZON_MUSIC)
        assertEquals("first", result.resolver)
        assertFalse(result.exact)
    }
}

class ResolverConfigsTest {
    @Test
    fun blankAndCorruptStorageGiveDefaults() {
        for (stored in listOf("", "not json", "[]")) {
            assertEquals(listOf("kurl"), ResolverConfigs.decode(stored).map { it.id })
        }
    }

    @Test
    fun orderAndEnabledFlagSurviveARoundTrip() {
        val custom = ResolverConfigs.custom("https://my.workers.dev")!!
        val reordered = listOf(custom, ResolverConfigs.defaults().first().copy(enabled = false))
        val decoded = ResolverConfigs.decode(ResolverConfigs.encode(reordered))
        assertEquals(listOf(custom.id, "kurl"), decoded.map { it.id })
        assertFalse(decoded.last().enabled)
    }

    @Test
    fun entriesWithBadEndpointsAreDropped() {
        val stored = """[{"id":"x","name":"x","endpoint":"http://insecure.example"},{"id":"kurl","name":"Kurl","endpoint":"https://kurl-api.fromlost.com"}]"""
        assertEquals(listOf("kurl"), ResolverConfigs.decode(stored).map { it.id })
    }

    @Test
    fun customEndpointIsValidatedAndNormalized() {
        assertEquals("https://my.workers.dev", ResolverConfigs.custom("https://my.workers.dev/api/kurl/")?.endpoint)
        assertEquals("my.workers.dev", ResolverConfigs.custom("https://my.workers.dev")?.name)
        assertNull(ResolverConfigs.custom("http://insecure.example"))
        assertNull(ResolverConfigs.custom("javascript:alert(1)"))
        assertNull(ResolverConfigs.custom("https://"))
        assertNotNull(ResolverConfigs.custom("https://my.workers.dev"))
    }
}

class KurlResolverTest {
    private fun transport(code: Int, body: String, capture: (HttpRequest) -> Unit = {}) =
        HttpTransport { capture(it); HttpResponse(code, body) }

    private fun kurl(t: HttpTransport) = KurlResolver("Kurl", KurlResolver.PUBLIC_ENDPOINT, t)

    @Test
    fun sendsExpectedRequestAndParsesSuccess() = runBlocking {
        var seen: HttpRequest? = null
        val body = """{"status":"success","data":{"title":"T","artist":"A","resolved_url":"https://open.spotify.com/track/1","via":"isrc"}}"""
        val result = kurl(transport(200, body) { seen = it }).resolve(SOURCE, StreamingPlatform.SPOTIFY)
        assertEquals("https://kurl-api.fromlost.com/api/kurl", seen?.url)
        assertTrue(seen!!.body!!.contains("\"target_platform\":\"spotify\""))
        assertEquals("https://open.spotify.com/track/1", result.url)
        assertTrue(result.exact)
    }

    @Test
    fun searchViaIsNotExact() = runBlocking {
        val body = """{"status":"success","data":{"resolved_url":"https://music.amazon.com/search/x","via":"search"}}"""
        assertFalse(kurl(transport(200, body)).resolve(SOURCE, StreamingPlatform.AMAZON_MUSIC).exact)
    }

    @Test
    fun rejectsBadResponses() = runBlocking {
        val cases = mapOf(
            "garbage" to (200 to "<html>"),
            "no data" to (200 to """{"status":"success"}"""),
            "http scheme" to (200 to """{"status":"success","data":{"resolved_url":"http://x.com/a"}}"""),
            "intent scheme" to (200 to """{"status":"success","data":{"resolved_url":"intent://x"}}"""),
            "server error" to (500 to """{"status":"error"}"""),
            "not found" to (404 to """{"status":"error","message":"nope"}"""),
        )
        for ((label, c) in cases) {
            try {
                kurl(transport(c.first, c.second)).resolve(SOURCE, StreamingPlatform.SPOTIFY)
                fail("$label should have failed")
            } catch (_: ResolveException) {
            }
        }
    }

    @Test
    fun transportErrorsBecomeResolveExceptions() = runBlocking {
        try {
            kurl { throw IOException("offline") }.resolve(SOURCE, StreamingPlatform.SPOTIFY)
            fail("expected failure")
        } catch (e: ResolveException) {
            assertEquals(ResolveException.Kind.NETWORK, e.kind)
        }
    }
}
