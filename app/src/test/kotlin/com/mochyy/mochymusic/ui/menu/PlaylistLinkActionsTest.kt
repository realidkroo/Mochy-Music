package com.mochyy.mochymusic.ui.menu

import com.mochyy.mochymusic.db.entities.ImportedPlaylist
import com.mochyy.mochymusic.social.SharedPlaylists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class PlaylistLinkActionsTest {

    @Test
    fun `youtubePlaylistUrl strips VL prefix from browseId and supports youtube_music imports`() {
        assertEquals(
            "https://music.youtube.com/playlist?list=PL1234567890",
            youtubePlaylistUrl("VLPL1234567890"),
        )
        assertEquals(
            "https://music.youtube.com/playlist?list=PL1234567890",
            youtubePlaylistUrl("PL1234567890"),
        )

        val ytImport = ImportedPlaylist(
            playlistId = "LP1",
            source = "youtube_music",
            sessionId = null,
            importedAt = LocalDateTime.now(),
            remoteId = "VLPL987654321",
        )
        assertEquals(
            "https://music.youtube.com/playlist?list=PL987654321",
            youtubePlaylistUrl(null, ytImport),
        )
    }

    @Test
    fun `externalPlaylistUrl resolves non-YouTube imported playlists and omits YouTube links`() {
        val spotify = ImportedPlaylist(
            playlistId = "LP2",
            source = "spotify",
            sessionId = null,
            importedAt = LocalDateTime.now(),
            remoteId = "37i9dQZF1DXcBWIGoYBM5M",
        )
        assertNull(youtubePlaylistUrl(null, spotify))
        assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", externalPlaylistUrl(spotify))

        val ytUrlImport = ImportedPlaylist(
            playlistId = "LP3",
            source = "other",
            sessionId = null,
            importedAt = LocalDateTime.now(),
            remoteUrl = "https://music.youtube.com/playlist?list=PLabc",
        )
        assertEquals("https://music.youtube.com/playlist?list=PLabc", youtubePlaylistUrl(null, ytUrlImport))
        assertNull(externalPlaylistUrl(ytUrlImport))
    }

    @Test
    fun `mochy playlist web url points to mochy_fun`() {
        assertEquals("https://mochy.fun/playlist/abc123", SharedPlaylists.webUrl("abc123"))
    }
}
