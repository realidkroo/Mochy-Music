package com.mochyy.mochymusic.module.monochrome

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleServer
import com.mochyy.mochymusic.module.ModuleStorage
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ServerProblem
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.WebCheck
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

/** The module against conductor.monochrome.st's v2 API and legacy custom servers. */
class MonochromeModuleTest {

    private fun resource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource(name)) { "missing fixture $name" }.readText()

    private class FakeHost(val routes: (HttpRequest) -> HttpResponse) : ModuleHost {
        val requests = ArrayList<HttpRequest>()
        override val storage = object : ModuleStorage {
            val map = HashMap<String, String>()
            override fun get(key: String) = map[key]
            override fun set(key: String, value: String?) {
                if (value == null) map.remove(key) else map[key] = value
            }
        }
        override fun http(request: HttpRequest): HttpResponse {
            requests += request
            return routes(request)
        }
        override fun log(message: String) = Unit
        override val folder: File = createTempDirectory("monochrome").toFile()
        override val userAgent = "Mochy/10.3.1 (Android 13)"

        // what cloudflare's check gives back, null when nobody passed it
        var checkToken: String? = "turnstile-token"
        var checks = 0
        override fun webCheck(check: WebCheck): String? {
            checks++
            return checkToken
        }
    }

    // monochrome's api trading a passed check for a session good for an hour
    private fun session(value: String) =
        HttpResponse(200, """{"session":"$value","expires":${System.currentTimeMillis() / 1000 + 3600}}""".toByteArray())

    private fun playResponse(
        url: String = "https://node.example.monochrome.st/a/OPAQUE_TOKEN",
        rid: String = "rid-1",
    ) = HttpResponse(
        200,
        """{"url":"$url","rid":"$rid","exp":${System.currentTimeMillis() / 1000 + 600},"quality":"lossless","lossless":true,"format":"flac","source":"node-a"}""".toByteArray(),
    )

    private fun module(routes: (HttpRequest) -> HttpResponse? = { null }): Pair<MonochromeModule, FakeHost> {
        val host = FakeHost { request ->
            routes(request) ?: when {
                "/catalog/search/tracks?" in request.url -> HttpResponse(200, resource("search_eastside_conductor.json").toByteArray())
                "/session" in request.url -> session("abc")
                "/v2/play/" in request.url -> playResponse()
                "/v2/report/" in request.url -> HttpResponse(204, ByteArray(0))
                "/a/" in request.url -> HttpResponse(206, eastsideHead, mapOf("x-lossless" to "1", "content-type" to "audio/flac"))
                else -> HttpResponse(404, ByteArray(0))
            }
        }
        val mod = MonochromeModule().also {
            it.runReport = { block -> block() }
            it.attach(host)
        }
        return mod to host
    }

    // the real first 42 bytes of Eastside's FLAC
    private val eastsideHead = byteArrayOf(
        0x66, 0x4c, 0x61, 0x43, 0x00, 0x00, 0x00, 0x22, 0x04, 0x80.toByte(), 0x04, 0x80.toByte(), 0x00, 0x00, 0x0e, 0x00,
        0x11, 0x2d, 0x0a, 0xc4.toByte(), 0x42, 0xf0.toByte(), 0x00, 0x74, 0xf3.toByte(), 0xbf.toByte(), 0xdc.toByte(), 0xee.toByte(),
        0xc0.toByte(), 0x89.toByte(), 0xf2.toByte(), 0x89.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
    )

    // as YouTube names it: no "(with Halsey & Khalid)", a couple seconds off
    private val eastside = TrackQuery("Eastside", listOf("benny blanco", "Halsey", "Khalid"), durationMs = 173_000)
    private val eastsideConductorId = "x:CvYk8qA7Rg9ctaeBzs08OVABQSVc_lIoufUEI_Dg3Xg"
    private val eastsideEncodedId = "x%3ACvYk8qA7Rg9ctaeBzs08OVABQSVc_lIoufUEI_Dg3Xg"

    @Test
    fun `finds the song on conductor v2, streams its FLAC, and reports playback`() = runBlocking {
        val (module, host) = module()
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://node.example.monochrome.st/a/OPAQUE_TOKEN", stream.url)
        assertEquals(StreamFormat.Progressive, stream.format)
        assertNull(stream.drm)
        assertEquals("FLAC", stream.qualityLabel)
        assertEquals("FLAC", stream.codec)
        assertEquals(44_100, stream.sampleRateHz)
        assertEquals(eastsideConductorId, stream.matched.id)

        // 44.1 kHz, 16-bit, read from the file's own STREAMINFO
        val info = MonochromeModule().flacInfo(eastsideHead)!!
        assertEquals(44_100, info.sampleRate)
        assertEquals(16, info.bitsPerSample)
        assertEquals("FLAC · 16-bit / 44.1 kHz", info.label)

        // searched on /catalog/search/tracks with artist first
        assertTrue(host.requests.first().url.startsWith("https://conductor.monochrome.st/catalog/search/tracks?q=benny%20blanco%20eastside"))
        // session exchanged at conductor.monochrome.st/session
        assertTrue(host.requests.any { it.method == "POST" && it.url == "https://conductor.monochrome.st/session" })
        // track ID URL-encoded on /v2/play with q=lossless and s=session
        assertTrue(host.requests.any { it.url == "https://conductor.monochrome.st/v2/play/$eastsideEncodedId?q=lossless&s=abc" })
        // signed audio URL does not carry ?s=
        val audioReq = host.requests.first { it.url.contains("/a/OPAQUE_TOKEN") }
        assertFalse("s=" in audioReq.url)
        assertEquals("bytes=0-41", audioReq.headers["Range"])
        // playback report posted as text/plain with ok:true and lossless:true
        val reportReq = host.requests.first { it.url == "https://conductor.monochrome.st/v2/report/rid-1" }
        assertEquals("POST", reportReq.method)
        assertEquals("text/plain", reportReq.contentType)
        val reportBody = reportReq.body!!.decodeToString()
        assertTrue("\"ok\":true" in reportBody)
        assertTrue("\"lossless\":true" in reportBody)
    }

    @Test
    fun `resolves relative playback URLs against the conductor base URL`() = runBlocking {
        val (module, host) = module { request ->
            if ("/v2/play/" in request.url) playResponse(url = "/a/REL_TOKEN", rid = "rid-rel") else null
        }
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://conductor.monochrome.st/a/REL_TOKEN", stream.url)
        assertTrue(host.requests.any { it.url == "https://conductor.monochrome.st/a/REL_TOKEN" })
    }

    @Test
    fun `every request says it's mochy, never a browser`() = runBlocking {
        val (module, host) = module()
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertTrue(host.requests.size >= 5)
        host.requests.forEach { assertEquals("Mochy/10.3.1 (Android 13)", it.headers["User-Agent"]) }
        // playback and downloads fetch the file with these
        assertEquals("Mochy/10.3.1 (Android 13)", stream.headers["User-Agent"])
        assertTrue((host.requests.flatMap { it.headers.values } + stream.headers.values).none { "Mozilla" in it })
    }

    @Test
    fun `reports failure and fails over with failed rid when a node link fails`() = runBlocking {
        val (module, host) = module { request ->
            when {
                "/v2/play/" in request.url && "failed=rid-1" in request.url ->
                    playResponse(url = "https://node2.example.monochrome.st/a/GOOD_TOKEN", rid = "rid-2")
                "/v2/play/" in request.url ->
                    playResponse(url = "https://node1.example.monochrome.st/a/EXPIRED_TOKEN", rid = "rid-1")
                "/a/EXPIRED_TOKEN" in request.url ->
                    HttpResponse(410, """{"error":"EXPIRED"}""".toByteArray())
                "/a/GOOD_TOKEN" in request.url ->
                    HttpResponse(206, eastsideHead, mapOf("x-lossless" to "1"))
                else -> null
            }
        }
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://node2.example.monochrome.st/a/GOOD_TOKEN", stream.url)

        val failReport = host.requests.first { it.url == "https://conductor.monochrome.st/v2/report/rid-1" }
        assertTrue("\"ok\":false" in failReport.body!!.decodeToString())
        val okReport = host.requests.first { it.url == "https://conductor.monochrome.st/v2/report/rid-2" }
        assertTrue("\"ok\":true" in okReport.body!!.decodeToString())
        assertTrue(host.requests.any { "failed=rid-1" in it.url && "q=lossless" in it.url })
    }

    @Test
    fun `respects 429 Retry-After without rotating sessions or hammering`() = runBlocking {
        val (module, host) = module { request ->
            if ("/v2/play/" in request.url) {
                HttpResponse(429, """{"error":"RATE_LIMITED","retryAfter":30}""".toByteArray(), mapOf("retry-after" to "30"))
            } else null
        }
        val first = module.resolve(eastside, emptyMap())
        assertTrue(first is ResolveResult.Unavailable)
        assertTrue((first as ResolveResult.Unavailable).reason.contains("30s"))
        assertEquals(1, host.checks)

        val callsBefore = host.requests.size
        val second = module.resolve(eastside, emptyMap())
        assertTrue(second is ResolveResult.Unavailable)
        // cooldown honored without hitting the server again
        assertEquals(callsBefore, host.requests.size)
        assertEquals(1, host.checks)
    }

    @Test
    fun `a 404 NOT_AVAILABLE from v2 play returns NotFound without retrying`() = runBlocking {
        val (module, host) = module { request ->
            if ("/v2/play/" in request.url) HttpResponse(404, """{"error":"NOT_AVAILABLE"}""".toByteArray()) else null
        }
        assertTrue(module.resolve(eastside, emptyMap()) is ResolveResult.NotFound)
        assertEquals(1, host.requests.count { "/v2/play/" in it.url })
    }

    @Test
    fun `a file that isn't FLAC isn't played`() = runBlocking {
        val (module, host) = module { if ("/a/" in it.url) HttpResponse(200, "<html".toByteArray()) else null }
        assertEquals(ResolveResult.Unavailable("Monochrome's stream isn't FLAC"), module.resolve(eastside, emptyMap()))
        assertTrue(host.requests.any { "/v2/report/" in it.url && "\"ok\":false" in it.body!!.decodeToString() })
    }

    @Test
    fun `a song it doesn't have is a miss, remembered`() = runBlocking {
        val (module, host) = module()
        val other = TrackQuery("Some Song Nobody Has", listOf("Nobody"), durationMs = 200_000)
        assertTrue(module.resolve(other, emptyMap()) is ResolveResult.NotFound)
        val searches = host.requests.size
        assertTrue(module.resolve(other, emptyMap()) is ResolveResult.NotFound)
        assertEquals(searches, host.requests.size)
    }

    @Test
    fun `needs no account, and says when the server is down`() = runBlocking {
        val (module, _) = module { HttpResponse(503, ByteArray(0)) }
        assertTrue(module.accountState() is AccountState.SignedIn)
        assertTrue(module.verifyAccount() is AccountState.Expired)
        assertTrue(module.accountState() is AccountState.Expired)
    }

    @Test
    fun `a lookup the server doesn't answer passes the module over for a while`() = runBlocking {
        val (module, _) = module { throw java.io.IOException("no route to host") }
        assertTrue(module.resolve(eastside, emptyMap()) is ResolveResult.Unavailable)
        assertTrue(module.accountState() is AccountState.Expired)
    }

    @Test
    fun `an old unreachable mark is tried again`() {
        val (module, host) = module()
        host.storage.set("unreachable@https://conductor.monochrome.st", "conductor.monochrome.st didn't answer")
        host.storage.set("unreachable_at@https://conductor.monochrome.st", (System.currentTimeMillis() - 11 * 60 * 1000).toString())
        assertTrue(module.accountState() is AccountState.SignedIn)
        // a mark with no time is old too
        host.storage.set("unreachable_at@https://conductor.monochrome.st", null)
        assertTrue(module.accountState() is AccountState.SignedIn)
    }

    // the audio relay indiachrome plays from, as it answered on 2026-11-01
    private val relaySearch =
        """{"data":[{"id":"r1","title":"Eastside","artist":"benny blanco&Halsey&Khalid","album":"Eastside","duration":173,"subtitle":""}]}"""

    private fun relay(request: HttpRequest): HttpResponse? {
        if (!request.url.startsWith("https://audio-relay.example.dev")) return null
        // like the real one, it turns away anyone who doesn't say which api they speak
        if (request.headers["X-Relay-Client"] != "relay/2") return HttpResponse(404, """{"error":"not found"}""".toByteArray())
        return when {
            "/search?" in request.url -> HttpResponse(200, relaySearch.toByteArray())
            "/s/r1?q=flac" in request.url -> HttpResponse(206, eastsideHead, mapOf("x-relay-stream" to "https://audio-relay.example.dev/s/token"))
            else -> HttpResponse(404, ByteArray(0))
        }
    }

    // a monochrome fork: a page that answers every path with itself, and a script naming its relay
    private fun site(request: HttpRequest): HttpResponse? = when {
        request.url.startsWith("https://audio-relay.example.dev") -> relay(request)
        request.url == "https://fork.example.dev/assets/index-abc.js" ->
            HttpResponse(200, """const a="https://fonts.googleapis.com",b="https://audio-relay.example.dev",c="https://canvas-relay.example.dev";""".toByteArray())
        request.url.startsWith("https://fork.example.dev") ->
            HttpResponse(200, """<!doctype html><html><head><script type="module" crossorigin src="./assets/index-abc.js"></script></head></html>""".toByteArray())
        request.url.startsWith("https://canvas-relay.example.dev") -> HttpResponse(404, ByteArray(0))
        else -> null
    }

    @Test
    fun `a relay server is found from its own link and plays from the link it hands back`() = runBlocking {
        val (module, _) = module(::relay)
        assertNull(module.addServer("audio-relay.example.dev"))
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://audio-relay.example.dev/s/token", stream.url)
        assertEquals("FLAC", stream.qualityLabel)
        assertEquals("benny blanco, Halsey, Khalid", stream.matched.artist)
    }

    @Test
    fun `a custom legacy streamer server still works`() = runBlocking {
        val (module, _) = module { request ->
            when {
                request.url.startsWith("https://tracks.fork.example.dev/search/tracks?") ->
                    HttpResponse(200, resource("search_eastside.json").toByteArray())
                request.url == "https://tracks.fork.example.dev/track/157948484734181376" ->
                    HttpResponse(206, eastsideHead)
                request.url.startsWith("https://tracks.fork.example.dev") ->
                    HttpResponse(404, ByteArray(0))
                else -> null
            }
        }
        assertNull(module.addServer("https://tracks.fork.example.dev"))
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://tracks.fork.example.dev/track/157948484734181376", stream.url)
    }

    @Test
    fun `a site link finds the server its scripts name, and it's remembered`() = runBlocking {
        val (module, host) = module(::site)
        assertNull(module.addServer("https://fork.example.dev/search/what%20if%20i%20call"))
        val server = ModuleServer("https://audio-relay.example.dev", "fork.example.dev", builtIn = false)
        assertEquals(listOf(server, ModuleServer("https://conductor.monochrome.st", "conductor.monochrome.st", builtIn = true)), module.servers)
        assertEquals(ServerProblem.AlreadyAdded, module.addServer("fork.example.dev"))
        // a restart reads it back from storage
        assertEquals(server, MonochromeModule().also { it.attach(host) }.servers.first())
        module.removeServer(server.url)
        assertEquals(1, module.servers.size)
    }

    @Test
    fun `a conductor fork site is discovered from its preconnect link`() = runBlocking {
        val (module, _) = module { request ->
            when {
                request.url.startsWith("https://conductor.fork.example.dev/catalog/search/tracks?") ->
                    HttpResponse(200, resource("search_eastside_conductor.json").toByteArray())
                request.url.startsWith("https://conductor.fork.example.dev/v2/play/") ->
                    playResponse(url = "https://conductor.fork.example.dev/a/FORK_TOKEN", rid = "rid-fork")
                request.url == "https://conductor.fork.example.dev/a/FORK_TOKEN" ->
                    HttpResponse(206, eastsideHead)
                request.url.startsWith("https://conductor.fork.example.dev/v2/report/") ->
                    HttpResponse(204, ByteArray(0))
                request.url == "https://v2fork.example.dev" ->
                    HttpResponse(200, """<!doctype html><html><head><link rel="preconnect" href="https://conductor.fork.example.dev" crossorigin /></head></html>""".toByteArray())
                request.url.startsWith("https://v2fork.example.dev") ->
                    HttpResponse(404, ByteArray(0))
                else -> null
            }
        }
        assertNull(module.addServer("https://v2fork.example.dev"))
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://conductor.fork.example.dev/a/FORK_TOKEN", stream.url)
    }

    @Test
    fun `a page with no server in it isn't added`() = runBlocking {
        val (module, _) = module { request ->
            if (request.url.startsWith("https://plain.example.dev")) HttpResponse(200, "<html>hi</html>".toByteArray()) else null
        }
        assertEquals(ServerProblem.NotAServer, module.addServer("plain.example.dev"))
        assertEquals(ServerProblem.NotALink, module.addServer("   "))
        assertEquals(1, module.servers.size)
    }

    @Test
    fun `while one server is down the next one plays`() = runBlocking {
        var relayUp = true
        val (module, _) = module { request ->
            if (!relayUp && "audio-relay" in request.url) throw java.io.IOException("timeout") else relay(request)
        }
        assertNull(module.addServer("audio-relay.example.dev"))
        relayUp = false
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://node.example.monochrome.st/a/OPAQUE_TOKEN", stream.url)
        assertTrue(module.accountState() is AccountState.SignedIn)
    }

    @Test
    fun `a session the server turns down is swapped for a new check's`() = runBlocking {
        var handedOut = 0
        val (module, host) = module { request ->
            when {
                "/session" in request.url -> session(if (++handedOut == 1) "stale" else "fresh")
                "/v2/play/" in request.url && "s=fresh" !in request.url -> HttpResponse(401, """{"error":"SESSION_REQUIRED"}""".toByteArray())
                else -> null
            }
        }
        val stream = (module.resolve(eastside, emptyMap()) as ResolveResult.Found).stream
        assertEquals("https://node.example.monochrome.st/a/OPAQUE_TOKEN", stream.url)
        assertEquals(2, host.checks)
        assertTrue(host.requests.any { "/v2/play/" in it.url && "s=fresh" in it.url })
    }

    @Test
    fun `a check nobody passed leaves the song to the next source and says why`() = runBlocking {
        val (module, host) = module()
        host.checkToken = null
        assertEquals(ResolveResult.Unavailable("Monochrome's quick check hasn't passed yet"), module.resolve(eastside, emptyMap()))
    }

    @Test
    fun `a 24-bit 96 kHz file reads as Hi-Res`() {
        // STREAMINFO for 96000 Hz, 2 channels, 24 bits: rate 0x17700 -> 0x17 0x70 0x0., then (ch-1)=1, (bits-1)=23
        val streamInfo = ByteArray(18).also {
            it[10] = 0x17
            it[11] = 0x70.toByte()
            it[12] = (0x00 or (1 shl 1) or ((23 shr 4) and 1)).toByte()
            it[13] = ((23 and 0x0f) shl 4).toByte()
        }
        val head = "fLaC".toByteArray() + byteArrayOf(0, 0, 0, 0x22) + streamInfo
        val info = MonochromeModule().flacInfo(head)!!
        assertEquals(96_000, info.sampleRate)
        assertEquals(24, info.bitsPerSample)
        assertEquals("Hi-Res FLAC · 24-bit / 96 kHz", info.label)
    }

    @Test
    fun `durations in milliseconds and seconds both read right, and artists array works without artistNames`() {
        val (module, _) = module()
        val tracks = module.tracksIn(
            """{"tracks":[
                {"id":"x:1","title":"A","artists":[{"artistId":"a1","name":"Daft Punk","displayName":"Daft Punk"}],"duration":173799},
                {"trackId":"2","title":"B","artistNames":["X"],"duration":174},
                {"trackId":"3","title":"C","playable":false}
            ]}""",
        )
        assertEquals(listOf("x:1", "2"), tracks.map { it.id })
        assertEquals(listOf("Daft Punk", "X"), tracks.map { it.artist })
        assertEquals(listOf(173_799L, 174_000L), tracks.map { it.durationMs })
    }
}
