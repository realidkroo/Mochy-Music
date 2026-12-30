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
        assertEquals(2, slow.calls)
    }

    @Test
    fun nativeTimeoutSettingAlsoBoundsNativeWhenNoFallbackIsConfigured() = runBlocking {
        val native = FakeResolver("native", { delay(500); link(it, "native") })
        val session = ResolverSession(listOf(native), SOURCE, timeoutMs = 2_000, fallbackDelayMs = 40)
        try {
            session.resolve(StreamingPlatform.SPOTIFY)
            fail("expected Native timeout")
        } catch (e: ResolveFailure) {
            assertEquals(ResolveException.Kind.TIMEOUT, e.attempts.single().kind)
        }
        assertEquals(1, native.calls)
    }



    @Test
    fun notFoundOnlySkipsThatPlatform() = runBlocking {
        val first = FakeResolver("first", {
            if (it == StreamingPlatform.YOUTUBE) throw ResolveException(ResolveException.Kind.NOT_FOUND, "no") else link(it, "first")
        })
        val session = ResolverSession(listOf(first, FakeResolver("second")), SOURCE)
        assertEquals("second", session.resolve(StreamingPlatform.YOUTUBE).resolver)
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
        assertEquals(2, first.calls)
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
    fun approximateResultIsNotReturnedByDefault() = runBlocking {
        val approx = FakeResolver("first", { link(it, "first", exact = false) })
        val notFound = FakeResolver("second", failing(ResolveException.Kind.NOT_FOUND))
        try {
            ResolverSession(listOf(approx, notFound), SOURCE).resolve(StreamingPlatform.AMAZON_MUSIC)
            fail("approximate results are disabled by default")
        } catch (e: ResolveFailure) {
            assertTrue(e.attempts.any { it.resolver == "Matching" })
        }
    }

    @Test
    fun approximateResultCanBeEnabled() = runBlocking {
        val approx = FakeResolver("first", { link(it, "first", exact = false) })
        val notFound = FakeResolver("second", failing(ResolveException.Kind.NOT_FOUND))
        val result = ResolverSession(listOf(approx, notFound), SOURCE, allowApproximateResults = true)
            .resolve(StreamingPlatform.AMAZON_MUSIC)
        assertEquals("first", result.resolver)
        assertFalse(result.exact)
    }

}

class MochyNativeResolverTest {
    private fun transport(vararg responses: Pair<String, String>) = HttpTransport { request ->
        val match = responses.firstOrNull { (fragment, _) -> request.url.contains(fragment) }
            ?: throw IOException("Unexpected request: ${request.url}")
        HttpResponse(200, match.second)
    }



    @Test
    fun resolvesDeezerSourceToAppleMusicOnlyWhenMetadataMatches() = runBlocking {
        val http = transport(
            "/track/123" to """{"title":"Harder Better Faster Stronger","duration":224,"isrc":"USFIU0500001","artist":{"name":"Daft Punk"}}""",
            "itunes.apple.com/lookup?isrc=USFIU0500001" to """{"resultCount":1,"results":[{"wrapperType":"track","trackName":"Harder Better Faster Stronger","artistName":"Daft Punk","trackTimeMillis":224000,"isrc":"USFIU0500001","trackViewUrl":"https://music.apple.com/us/album/x/123"}]}""",
        )
        val result = MochyNativeResolver(http)
            .resolve("https://www.deezer.com/track/123", StreamingPlatform.APPLE_MUSIC)
        assertTrue(result.exact)
        assertEquals("Mochy Native", result.resolver)
        assertEquals("https://music.apple.com/us/album/x/123", result.url)
    }

    @Test
    fun resolvesDeezerSourceToSpotifyKeylesslyThroughMusicBrainz() = runBlocking {
        val http = HttpTransport { request ->
            when {
                request.url.contains("api.deezer.com/track/123") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","duration":224,"isrc":"USFIU0500001","artist":{"name":"Daft Punk"}}""")
                request.url.contains("musicbrainz.org/ws/2/recording?") -> HttpResponse(200, """{"recordings":[{"id":"mb-recording"}]}""")
                request.url.contains("musicbrainz.org/ws/2/recording/mb-recording") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","length":224000,"artist-credit":[{"artist":{"name":"Daft Punk"}}],"relations":[{"url":{"resource":"https://open.spotify.com/track/spotify123"}}]}""")
                else -> throw IOException("Unexpected request: ${request.url}")
            }
        }
        val resolver = MochyNativeResolver(http)
        val result = resolver.resolve("https://www.deezer.com/track/123", StreamingPlatform.SPOTIFY)
        assertTrue(result.exact)
        assertEquals("musicbrainz_relationship", result.via)
        assertEquals("https://open.spotify.com/track/spotify123", result.url)
    }

    @Test
    fun resolvesDeezerSourceToTidalByVerifiedIsrcWithClientCredentials() = runBlocking {
        val http = HttpTransport { request ->
            when {
                request.url.contains("api.deezer.com/track/123") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","duration":224,"isrc":"USFIU0500001","artist":{"name":"Daft Punk"}}""")
                request.url.contains("auth.tidal.com/v1/oauth2/token") -> HttpResponse(200, """{"access_token":"test-token","expires_in":3600}""")
                request.url.contains("openapi.tidal.com/v2/tracks") -> HttpResponse(200, """{"data":[{"id":"55","attributes":{"title":"Harder Better Faster Stronger","duration":"PT3M44S","isrc":"USFIU0500001"},"relationships":{"artists":{"data":[{"id":"a1","type":"artists"}]}}}],"included":[{"id":"a1","type":"artists","attributes":{"name":"Daft Punk"}}]}""")
                else -> throw IOException("Unexpected request: ${request.url}")
            }
        }
        val resolver = MochyNativeResolver(http, credentials = NativeResolverCredentials(tidalClientId = "client", tidalClientSecret = "secret"))
        val result = resolver.resolve("https://www.deezer.com/track/123", StreamingPlatform.TIDAL)
        assertTrue(result.exact)
        assertEquals("isrc_verified", result.via)
        assertEquals("https://tidal.com/browse/track/55", result.url)
    }

    @Test
    fun tidalWithoutCredentialsReturnsSearchUrl() = runBlocking {
        val http = transport(
            "/track/123" to """{"title":"Harder Better Faster Stronger","duration":224,"isrc":"USFIU0500001","artist":{"name":"Daft Punk"}}""",
        )
        val result = MochyNativeResolver(http).resolve("https://www.deezer.com/track/123", StreamingPlatform.TIDAL)
        assertFalse(result.exact)
        assertEquals("search", result.via)
        assertTrue(result.url.startsWith("https://listen.tidal.com/search"))
    }

    @Test
    fun tidalRejectsDifferentIsrcAndReturnsSearchUrl() = runBlocking {
        val http = HttpTransport { request ->
            when {
                request.url.contains("api.deezer.com/track/123") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","duration":224,"isrc":"USFIU0500001","artist":{"name":"Daft Punk"}}""")
                request.url.contains("auth.tidal.com/v1/oauth2/token") -> HttpResponse(200, """{"access_token":"test-token","expires_in":3600}""")
                request.url.contains("openapi.tidal.com/v2/tracks") -> HttpResponse(200, """{"data":[{"id":"55","attributes":{"title":"Harder Better Faster Stronger","duration":"PT3M44S","isrc":"GBBKS0600155"},"relationships":{"artists":{"data":[{"id":"a1","type":"artists"}]}}}],"included":[{"id":"a1","type":"artists","attributes":{"name":"Daft Punk"}}]}""")
                request.url.contains("openapi.tidal.com/v2/searchResults") -> HttpResponse(200, """{"data":{},"included":[]}""")
                else -> throw IOException("Unexpected request: ${request.url}")
            }
        }
        val resolver = MochyNativeResolver(http, credentials = NativeResolverCredentials(tidalClientId = "client", tidalClientSecret = "secret"))
        val result = resolver.resolve("https://www.deezer.com/track/123", StreamingPlatform.TIDAL)
        assertFalse(result.exact)
        assertEquals("search", result.via)
        assertTrue(result.url.startsWith("https://listen.tidal.com/search"))
    }

    @Test
    fun resolvesDeezerSourceToSoundCloudByIsrcThroughMusicBrainz() = runBlocking {
        val http = HttpTransport { request ->
            when {
                request.url.contains("api.deezer.com/track/123") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","duration":224,"isrc":"USFIU0500001","artist":{"name":"Daft Punk"}}""")
                request.url.contains("musicbrainz.org/ws/2/recording?") -> HttpResponse(200, """{"recordings":[{"id":"mb-recording"}]}""")
                request.url.contains("musicbrainz.org/ws/2/recording/mb-recording") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","length":224000,"artist-credit":[{"artist":{"name":"Daft Punk"}}],"relations":[{"url":{"resource":"https://soundcloud.com/daftpunk/hbfs"}}]}""")
                else -> throw IOException("Unexpected request: ${request.url}")
            }
        }
        val result = MochyNativeResolver(http).resolve("https://www.deezer.com/track/123", StreamingPlatform.SOUNDCLOUD)
        assertTrue(result.exact)
        assertEquals("musicbrainz_relationship", result.via)
        assertEquals("https://soundcloud.com/daftpunk/hbfs", result.url)
    }

    @Test
    fun youtubeMusicWithoutCredentialsReturnsSearchLinkInsteadOfCallingDataApi() = runBlocking {
        val http = HttpTransport { request ->
            when {
                request.url.contains("api.deezer.com/track/123") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","duration":224,"artist":{"name":"Daft Punk"}}""")
                request.url.contains("googleapis.com/youtube/v3") -> throw AssertionError("YouTube API credentials must not be required or used")
                else -> throw IOException("Unexpected request: ${request.url}")
            }
        }
        val result = MochyNativeResolver(http).resolve("https://www.deezer.com/track/123", StreamingPlatform.YOUTUBE_MUSIC)
        assertFalse(result.exact)
        assertEquals("search", result.via)
        assertTrue(result.url.startsWith("https://music.youtube.com/search"))
    }

    @Test
    fun youtubeWithoutCredentialsReturnsSearchLinkInsteadOfCallingDataApi() = runBlocking {
        val http = HttpTransport { request ->
            when {
                request.url.contains("api.deezer.com/track/123") -> HttpResponse(200, """{"title":"Harder Better Faster Stronger","duration":224,"artist":{"name":"Daft Punk"}}""")
                request.url.contains("googleapis.com/youtube/v3") -> throw AssertionError("YouTube API credentials must not be required or used")
                else -> throw IOException("Unexpected request: ${request.url}")
            }
        }
        val result = MochyNativeResolver(http).resolve("https://www.deezer.com/track/123", StreamingPlatform.YOUTUBE)
        assertFalse(result.exact)
        assertEquals("search", result.via)
        assertTrue(result.url.startsWith("https://www.youtube.com/results"))
        assertEquals(StreamingPlatform.YOUTUBE, result.platform)
    }

    @Test
    fun unicodeMetadataDoesNotCollapseDifferentTrackTitlesToTheSameValue() = runBlocking {
        val http = transport(
            "/track/123" to """{"title":"夜に駆ける","duration":240,"artist":{"name":"YOASOBI"}}""",
            "itunes.apple.com/search" to """{"resultCount":1,"results":[{"wrapperType":"track","trackName":"群青","artistName":"YOASOBI","trackTimeMillis":240000,"trackViewUrl":"https://music.apple.com/us/song/gunjou/123"}]}""",
        )
        val result = MochyNativeResolver(http)
            .resolve("https://www.deezer.com/track/123", StreamingPlatform.APPLE_MUSIC)
        assertFalse(result.exact)
        assertEquals("search", result.via)
    }

    @Test
    fun pandoraOnlyGivesASearchLink() = runBlocking {
        val http = HttpTransport { request ->
            if (request.url.contains("pandora.com")) throw AssertionError("Pandora must not be called")
            throw IOException("offline")
        }
        val hint = SourceHint("Harder Better Faster Stronger", listOf("Daft Punk"), 224_000L)
        val result = MochyNativeResolver(http).resolve("", StreamingPlatform.PANDORA, hint)
        assertFalse(result.exact)
        assertEquals("https://www.pandora.com/search/Harder%20Better%20Faster%20Stronger%20Daft%20Punk/all", result.url)
    }

    @Test
    fun doesNotMarkDifferentTrackVersionAsExact() = runBlocking {
        val http = transport(
            "/track/123" to """{"title":"Song (Live)","duration":224,"artist":{"name":"The Band"}}""",
            "itunes.apple.com/search" to """{"resultCount":1,"results":[{"wrapperType":"track","trackName":"Song","artistName":"The Band","trackTimeMillis":224000,"trackViewUrl":"https://music.apple.com/us/song/song/123"}]}""",
        )
        val result = MochyNativeResolver(http)
            .resolve("https://www.deezer.com/track/123", StreamingPlatform.APPLE_MUSIC)
        assertFalse(result.exact)
        assertEquals("search", result.via)
        assertTrue(result.url.contains("music.apple.com/us/search"))
    }

    @Test
    fun spotifySourceWithoutArtistMetadataStillProducesSearchResult() = runBlocking {
        val http = transport(
            "open.spotify.com/oembed" to """{"title":"Track Name","author_name":"Spotify"}""",
        )
        val result = MochyNativeResolver(http).resolve("https://open.spotify.com/track/abc123", StreamingPlatform.SPOTIFY)
        assertFalse(result.exact)
        assertEquals("https://open.spotify.com/search/results/Track%20Name", result.url)
        assertEquals("Track Name", result.title)
        assertEquals("", result.artist)
    }

    @Test
    fun unsupportedNativeDestinationReturnsSearchLink() = runBlocking {
        val http = transport(
            "/track/123" to """{"title":"Track Name","duration":200,"artist":{"name":"Artist Name"}}""",
        )
        val result = MochyNativeResolver(http).resolve("https://www.deezer.com/track/123", StreamingPlatform.SPOTIFY)
        assertFalse(result.exact)
        assertEquals("https://open.spotify.com/search/results/Track%20Name%20Artist%20Name", result.url)
    }

    @Test
    fun rejectsUnsafeSourceUrlsBeforeNetworkAccess() = runBlocking {
        val resolver = MochyNativeResolver(HttpTransport { throw IOException("should not be called") })
        try {
            resolver.resolve("intent://bad", StreamingPlatform.APPLE_MUSIC)
            fail("Expected unsafe URL to be rejected")
        } catch (e: ResolveException) {
            assertEquals(ResolveException.Kind.INVALID_RESPONSE, e.kind)
        }
    }
}

private fun direct(platform: StreamingPlatform, resolver: String, exact: Boolean = false, reported: Boolean = false) =
    ResolvedLink(platform, "https://example.com/${platform.id}/$resolver", "Title", "Artist", exact, null, resolver, reported)

private class HintResolver(override val name: String) : LinkResolver {
    var seen: SourceHint? = null
    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform): ResolvedLink = error("hint overload expected")
    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform, hint: SourceHint?): ResolvedLink {
        seen = hint
        return direct(target, name, exact = true)
    }
}

class ReportedTierTest {
    @Test
    fun reportedDirectLinkBeatsSearchPageEvenWhenApproximateResultsAreOff() = runBlocking {
        val native = FakeResolver("native", { link(it, "native", exact = false) })
        val fallback = FakeResolver("fallback", { direct(it, "fallback", reported = true) })
        val result = ResolverSession(listOf(native, fallback), SOURCE).resolve(StreamingPlatform.SPOTIFY)
        assertEquals("fallback", result.resolver)
        assertTrue(result.reported)
        assertFalse(result.exact)
    }

    @Test
    fun exactResultStillBeatsReported() = runBlocking {
        val reported = FakeResolver("first", { direct(it, "first", reported = true) })
        val exact = FakeResolver("second", { direct(it, "second", exact = true) })
        assertEquals("second", ResolverSession(listOf(reported, exact), SOURCE).resolve(StreamingPlatform.TIDAL).resolver)
    }

    @Test
    fun searchPageIsStillRefusedWhenNothingDirectWasFound() = runBlocking {
        val native = FakeResolver("native", { link(it, "native", exact = false) })
        val fallback = FakeResolver("fallback", { direct(it, "fallback") })
        try {
            ResolverSession(listOf(native, fallback), SOURCE).resolve(StreamingPlatform.DEEZER)
            fail("a search page must not be returned while approximate results are off")
        } catch (e: ResolveFailure) {
            assertTrue(e.attempts.isNotEmpty())
        }
    }

    @Test
    fun sessionHandsTheHintToEveryResolver() = runBlocking {
        val hint = SourceHint("Song", listOf("A", "B"), 201_000L)
        val resolver = HintResolver("native")
        ResolverSession(listOf(resolver), SOURCE, hint = hint).resolve(StreamingPlatform.APPLE_MUSIC)
        assertEquals(hint, resolver.seen)
    }
}


class StreamingPlatformRegressionTest {
    @org.junit.Test
    fun exposesExactlyTheNineAgreedShareDestinations() {
        assertEquals(
            setOf("spotify", "appleMusic", "deezer", "tidal", "pandora", "amazonMusic", "soundcloud", "youtubeMusic", "youtube"),
            StreamingPlatform.entries.map { it.id }.toSet(),
        )
        assertEquals(9, StreamingPlatform.entries.size)
    }
}
