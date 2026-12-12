package com.mochyy.mochymusic.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvPhoneImportTest {
    private val id = "PLsample_playlist123"

    @Test
    fun extractsPlaylistFromSharedYouTubeLinks() {
        assertEquals(id, youtubePlaylistId("https://music.youtube.com/playlist?list=$id&si=share"))
        assertEquals(id, youtubePlaylistId("https://youtu.be/video?si=share&list=$id"))
    }

    @Test
    fun rejectsLookalikesAndAmbiguousIds() {
        assertNull(youtubePlaylistId("https://youtube.com.example.org/playlist?list=$id"))
        assertNull(youtubePlaylistId("https://example.org@youtube.com/playlist?list=$id"))
        assertNull(youtubePlaylistId("https://youtube.com/playlist?list=$id&list=PLanother_list"))
        assertNull(youtubePlaylistId("https://youtube.com/playlist?list=../../playlist"))
        assertNull(youtubePlaylistId("http://youtube.com/playlist?list=$id"))
        assertNull(youtubePlaylistId("https://youtube.com/watch?v=oneVideo"))
    }
}
