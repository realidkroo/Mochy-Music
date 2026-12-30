package com.mochyy.mochymusic.module.navidrome

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.HttpRequest
import com.mochyy.mochymusic.module.HttpResponse
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleStorage
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ServiceHeaders
import com.mochyy.mochymusic.module.TrackQuery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NavidromeModuleTest {

    private class FakeHost(private val handler: (HttpRequest) -> HttpResponse) : ModuleHost {
        private val map = HashMap<String, String>()
        val requests = mutableListOf<String>()
        override val storage = object : ModuleStorage {
            override fun get(key: String): String? = map[key]
            override fun set(key: String, value: String?) {
                if (value == null) map.remove(key) else map[key] = value
            }
        }
        override fun http(request: HttpRequest): HttpResponse {
            requests += request.url
            return handler(request)
        }
        override fun log(message: String) {}
        override val folder: File = File(System.getProperty("java.io.tmpdir"), "navidrome-test")
    }

    private fun jsonOk(body: String): HttpResponse =
        HttpResponse(200, """{"subsonic-response":{"status":"ok","version":"1.16.1","type":"navidrome","serverVersion":"0.54.3",$body}}""".toByteArray())

    @Test
    fun `normalizeServerUrl cleans trailing paths and adds scheme`() {
        assertEquals("https://music.example.com", NavidromeModule.normalizeServerUrl("music.example.com/app/#/album"))
        assertEquals("http://100.64.0.10:4533", NavidromeModule.normalizeServerUrl("http://100.64.0.10:4533/rest/"))
    }

    @Test
    fun `sign in, lossless resolve, search, categories, shelves, and two-way writes work end-to-end`() = runBlocking {
        val host = FakeHost { req ->
            val u = req.url
            when {
                "/rest/ping.view" in u -> jsonOk(""""openSubsonic":true""")
                "/rest/search3.view" in u -> jsonOk(
                    """
                    "searchResult3":{
                      "song":[{"id":"tr-1","title":"Midnight City","artist":"M83","album":"Hurry Up, We're Dreaming","duration":243,"suffix":"flac","bitRate":1040,"samplingRate":96000,"bitDepth":24,"coverArt":"al-1"}],
                      "album":[{"id":"al-1","name":"Hurry Up, We're Dreaming","artist":"M83","songCount":22,"year":2011,"coverArt":"al-1"}],
                      "artist":[{"id":"ar-1","name":"M83","coverArt":"ar-1"}]
                    }
                    """.trimIndent(),
                )
                "/rest/getStarred2.view" in u -> jsonOk(
                    """
                    "starred2":{
                      "song":[{"id":"tr-1","title":"Midnight City","artist":"M83","album":"Hurry Up, We're Dreaming","duration":243,"suffix":"flac","coverArt":"al-1"}]
                    }
                    """.trimIndent(),
                )
                "/rest/getPlaylists.view" in u -> jsonOk(
                    """
                    "playlists":{
                      "playlist":[{"id":"pl-1","name":"Synthwave","owner":"roo","songCount":12,"coverArt":"pl-1"}]
                    }
                    """.trimIndent(),
                )
                "/rest/getGenres.view" in u -> jsonOk(
                    """
                    "genres":{
                      "genre":[{"value":"Electronic","songCount":120},{"value":"Indie Rock","songCount":85}]
                    }
                    """.trimIndent(),
                )
                "/rest/getAlbumList2.view" in u -> jsonOk(
                    """
                    "albumList2":{
                      "album":[{"id":"al-1","name":"Hurry Up, We're Dreaming","artist":"M83","songCount":22,"year":2011,"coverArt":"al-1"}]
                    }
                    """.trimIndent(),
                )
                "/rest/getRandomSongs.view" in u -> jsonOk(
                    """
                    "randomSongs":{
                      "song":[
                        {"id":"tr-1","title":"Midnight City","artist":"M83","duration":243},
                        {"id":"tr-2","title":"Wait","artist":"M83","duration":343},
                        {"id":"tr-3","title":"Intro","artist":"M83","duration":322},
                        {"id":"tr-4","title":"Outro","artist":"M83","duration":247}
                      ]
                    }
                    """.trimIndent(),
                )
                "/rest/getSong.view" in u -> jsonOk(
                    """
                    "song":{"id":"tr-99","title":"Wait","artist":"M83","artistId":"ar-1","album":"Hurry Up, We're Dreaming","albumId":"al-1","duration":343,"suffix":"flac","bitRate":1040,"samplingRate":96000,"bitDepth":24,"coverArt":"al-1"}
                    """.trimIndent(),
                )
                "/rest/getArtists.view" in u -> jsonOk(
                    """
                    "artists":{"index":[{"name":"M","artist":[{"id":"ar-1","name":"M83","albumCount":3,"coverArt":"ar-1"}]}]}
                    """.trimIndent(),
                )
                "/rest/getArtist.view" in u -> jsonOk(
                    """
                    "artist":{"id":"ar-1","name":"M83","albumCount":1,"coverArt":"ar-1","album":[{"id":"al-1","name":"Hurry Up, We're Dreaming","artist":"M83","artistId":"ar-1","songCount":22,"year":2011,"coverArt":"al-1"}]}
                    """.trimIndent(),
                )
                "/rest/getAlbum.view" in u -> jsonOk(
                    """
                    "album":{"id":"al-1","name":"Hurry Up, We're Dreaming","artist":"M83","artistId":"ar-1","songCount":1,"year":2011,"coverArt":"al-1","song":[{"id":"tr-1","title":"Midnight City","artist":"M83","artistId":"ar-1","album":"Hurry Up, We're Dreaming","albumId":"al-1","duration":243,"track":2,"suffix":"flac","coverArt":"al-1"}]}
                    """.trimIndent(),
                )
                "/rest/getSongsByGenre.view" in u -> jsonOk(
                    """
                    "songsByGenre":{"song":[{"id":"tr-1","title":"Midnight City","artist":"M83","album":"Hurry Up, We're Dreaming","duration":243,"genre":"Electronic","coverArt":"al-1"}]}
                    """.trimIndent(),
                )
                "/rest/getLyricsBySongId.view" in u -> jsonOk(
                    """
                    "lyricsList":{"structuredLyrics":[{"synced":true,"line":[{"start":12340,"value":"Waiting in a car"},{"start":15600,"value":"Waiting for a ride in the dark"}]}]}
                    """.trimIndent(),
                )
                "/rest/scrobble.view" in u -> jsonOk(""""ignored":true""")
                "/rest/deletePlaylist.view" in u -> jsonOk(""""ignored":true""")
                "/rest/star.view" in u || "/rest/unstar.view" in u || "/rest/updatePlaylist.view" in u -> jsonOk(""""ignored":true""")
                "/rest/createPlaylist.view" in u -> jsonOk(""""playlist":{"id":"pl-2","name":"Late Night"}""")
                else -> jsonOk(""""ignored":true""")
            }
        }

        val mod = NavidromeModule().apply { attach(host) }
        val accepted = mod.onSignInHeader(
            name = ServiceHeaders.NAVIDROME_CREDENTIALS,
            value = """{"url":"http://100.64.0.10:4533/app/","username":"roo","password":"secret123","authMode":"token"}""",
            url = "http://100.64.0.10:4533/app/",
        )
        assertTrue(accepted)
        val state = mod.verifyAccount()
        assertTrue(state is AccountState.SignedIn)
        assertEquals("roo", mod.profile()?.displayName)
        assertEquals("Navidrome 0.54.3", mod.profile()?.planLabel)

        val resolved = mod.resolve(TrackQuery(title = "Midnight City", artists = listOf("M83"), durationMs = 243_000L), emptyMap())
        assertTrue(resolved is ResolveResult.Found)
        val stream = (resolved as ResolveResult.Found).stream
        assertEquals("FLAC", stream.codec)
        assertEquals("FLAC 24-bit 96 kHz", stream.qualityLabel)
        assertEquals(96_000, stream.sampleRateHz)
        assertTrue(stream.url.contains("/rest/stream.view"))
        assertTrue(stream.url.contains("format=raw"))
        assertTrue(stream.url.contains("t=") && stream.url.contains("s="))

        // direct Navidrome ID resolution uses getSong.view + transcoded quality sets estimateContentLength=true
        val directResolved = mod.resolve(
            TrackQuery(title = "Wait", artists = listOf("M83"), videoId = NavidromeModule.songMediaId("tr-99")),
            mapOf(NavidromeModule.ChoiceQuality to NavidromeModule.OptionMp3_320),
        )
        assertTrue(directResolved is ResolveResult.Found)
        val mp3Stream = (directResolved as ResolveResult.Found).stream
        assertEquals("MP3", mp3Stream.codec)
        assertTrue(mp3Stream.url.contains("format=mp3"))
        assertTrue(mp3Stream.url.contains("maxBitRate=320"))
        assertTrue(mp3Stream.url.contains("estimateContentLength=true"))
        assertTrue(host.requests.any { "/rest/getSong.view" in it && "id=tr-99" in it })

        // synced lyrics via OpenSubsonic getLyricsBySongId.view
        val lyrics = mod.lyrics(TrackQuery(title = "Midnight City", artists = listOf("M83"), videoId = NavidromeModule.songMediaId("tr-1")))
        assertTrue(lyrics != null && "[00:12.34]Waiting in a car" in lyrics)

        // scrobbling (Now Playing + submission)
        assertTrue(mod.scrobble("tr-1", submission = false))
        assertTrue(mod.scrobble("tr-1", submission = true, timeMs = 1_700_000_000_000L))
        assertTrue(host.requests.any { "/rest/scrobble.view" in it && "submission=false" in it })
        assertTrue(host.requests.any { "/rest/scrobble.view" in it && "submission=true" in it && "time=1700000000000" in it })

        // rich library browsing + deterministic cover art URLs
        val artists = mod.allArtists()
        assertEquals(1, artists.size)
        assertEquals("M83", artists[0].name)
        val artistDetail = mod.artistDetail("ar-1")
        assertEquals(1, artistDetail?.albums?.size)
        val albumDetail = mod.albumDetail("al-1")
        assertEquals(1, albumDetail?.songs?.size)
        val genreSongs = mod.songsByGenre("Electronic")
        assertEquals(1, genreSongs.size)
        assertEquals(artists[0].coverArtUrl, artistDetail?.coverArtUrl)

        val search = mod.search("Midnight City", 10)
        assertEquals(1, search.tracks.size)
        assertEquals(1, search.albums.size)
        assertEquals(1, search.artists.size)

        val genres = mod.categories()
        assertEquals(listOf("Electronic", "Indie Rock"), genres.map { it.title })

        val playlists = mod.playlists(50)
        assertEquals(2, playlists.size)
        assertTrue(playlists[0].isLiked)
        assertEquals("Synthwave", playlists[1].name)

        val shelves = mod.personalizedShelves()
        assertTrue(shelves.any { it.id == "navidrome:recent" })
        assertTrue(shelves.any { it.id == "navidrome:starred" })
        assertTrue(shelves.none { it.id == "navidrome:random" })

        assertTrue(mod.setTrackLiked("tr-1", true))
        assertEquals("pl-2", mod.createServicePlaylist("Late Night")?.id)
        assertTrue(mod.renameServicePlaylist("pl-2", "Night Drive"))
        assertTrue(mod.addTracksToPlaylist("pl-2", listOf("tr-1")))
        assertTrue(mod.deleteServicePlaylist("pl-2"))
    }

    @Test
    fun `refreshCoverArtUrl rewrites stale server URLs and old password tokens`() = runBlocking {
        val host = FakeHost { req ->
            when {
                "/rest/ping.view" in req.url -> jsonOk(""""openSubsonic":true""")
                else -> HttpResponse(404, ByteArray(0))
            }
        }
        val mod = NavidromeModule()
        mod.attach(host)
        mod.onSignInHeader(
            ServiceHeaders.NAVIDROME_CREDENTIALS,
            """{"url":"https://music.example.com","username":"alice","password":"new-password","authMode":"token"}""",
            "",
        )
        assertTrue(mod.verifyAccount() is AccountState.SignedIn)

        val staleLan = "http://192.168.1.50:4533/rest/getCoverArt.view?u=alice&t=oldtoken&s=oldsalt&v=1.16.1&c=Mochy&f=json&id=mf-123_abc&size=600"
        val refreshed = mod.refreshCoverArtUrl(staleLan)
        assertEquals(mod.coverArtUrl("mf-123_abc", 600), refreshed)
        assertTrue(refreshed != null && refreshed.startsWith("https://music.example.com/rest/getCoverArt.view?"))
        assertTrue(refreshed != null && !refreshed.contains("oldtoken"))

        // Changing password immediately invalidates cached cover prefix and produces a new token
        mod.onSignInHeader(
            ServiceHeaders.NAVIDROME_CREDENTIALS,
            """{"url":"https://music.example.com","username":"alice","password":"rotated-password","authMode":"token"}""",
            "",
        )
        val rotated = mod.refreshCoverArtUrl(staleLan)
        assertTrue(rotated != null && rotated != refreshed)

        // Non-Navidrome URLs are ignored
        assertEquals(null, mod.refreshCoverArtUrl("https://i.ytimg.com/vi/abc/hqdefault.jpg"))
    }

    @Test
    fun `uncached song checks distinguish permissions from expired login or an invalid reply`() = runBlocking {
        var reply = jsonOk(""""song":{"id":"track"}""")
        val host = FakeHost { reply }
        val mod = NavidromeModule().apply { attach(host) }
        mod.onSignInHeader(
            ServiceHeaders.NAVIDROME_CREDENTIALS,
            """{"url":"https://music.example.com","username":"alice","password":"test"}""",
            "",
        )
        assertTrue(mod.verifyAccount() is AccountState.SignedIn)
        assertEquals(true, mod.canAccessSong("track"))
        for (code in listOf(50, 70, 40, 0)) {
            reply = HttpResponse(200, """{"subsonic-response":{"status":"failed","error":{"code":$code}}}""".toByteArray())
            assertEquals(if (code == 50 || code == 70) false else null, mod.canAccessSong("track"))
        }
        reply = HttpResponse(503, ByteArray(0))
        assertEquals(null, mod.canAccessSong("track"))
        reply = jsonOk(""""song":{"id":"other"}""")
        assertEquals(null, mod.canAccessSong("track"))
        reply = jsonOk(""""song":{"id":"track"}""")
        assertEquals(true, mod.canAccessSong("track"))
        mod.signOut()
        assertEquals(null, mod.canAccessSong("track"))
    }

    @Test
    fun `catalog pages respect offsets and preserve filter metadata without extra calls`() = runBlocking {
        val host = FakeHost { req ->
            when {
                "/rest/ping.view" in req.url -> jsonOk(""""openSubsonic":true""")
                "/rest/search3.view" in req.url -> jsonOk("""
                    "searchResult3":{"song":[{"id":"a","title":"North","artist":"Red & Blue",
                    "artists":[{"name":"Red"},{"name":"Blue"}],"genres":[{"name":"Rock"},{"name":"Pop"}],
                    "starred":"2025-01-01T00:00:00Z","playCount":12}]}
                """.trimIndent())
                "/rest/updatePlaylist.view" in req.url -> jsonOk(""""ok":true""")
                else -> HttpResponse(503, ByteArray(0))
            }
        }
        val mod = NavidromeModule().apply { attach(host) }
        mod.onSignInHeader(ServiceHeaders.NAVIDROME_CREDENTIALS,
            """{"url":"https://music.example.com","username":"alice","password":"test"}""", "")
        assertTrue(mod.verifyAccount() is AccountState.SignedIn)
        host.requests.clear()
        val song = mod.songPage(250, 250)!!.single()
        assertTrue("songOffset=250" in host.requests.single())
        assertEquals(listOf("Red", "Blue"), song.artists)
        assertEquals(listOf("Rock", "Pop"), song.genres)
        assertEquals(1735689600000L, song.starredAt)
        assertEquals(12, song.playCount)
        assertEquals(null, mod.starredPage())
        host.requests.clear()
        mod.searchLibrary("North", includePlaylists = false)
        assertEquals(1, host.requests.size)
        host.requests.clear()
        assertTrue(mod.addTracksToPlaylist("p", (1..124).map { "track-$it" }))
        assertEquals(listOf(60, 60, 4), host.requests.map { Regex("songIdToAdd=").findAll(it).count() })
        val sent = host.requests.flatMap { url -> Regex("songIdToAdd=([^&]+)").findAll(url).map { it.groupValues[1] } }
        assertEquals((1..124).map { "track-$it" }, sent)
    }
}
