package com.mochyy.mochymusic.module.catalog

import com.mochyy.mochymusic.module.catalog.WatchEndpoint.Companion.MUSIC_VIDEO_TYPE_ATV
import com.mochyy.mochymusic.module.catalog.WatchEndpoint.Companion.MUSIC_VIDEO_TYPE_OMV
import com.mochyy.mochymusic.module.catalog.WatchEndpoint.Companion.MUSIC_VIDEO_TYPE_PODCAST_EPISODE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastSearchTest {

    private fun song(id: String, type: String?) = SongItem(
        id = id,
        title = "Title $id",
        artists = emptyList(),
        musicVideoType = type,
        thumbnail = "",
    )

    @Test
    fun podcastEpisodeIsNotAVideoSong() {
        val episode = song("ep", MUSIC_VIDEO_TYPE_PODCAST_EPISODE)
        assertTrue(episode.isPodcastEpisode)
        assertFalse(episode.isVideoSong)

        // the hide-video-songs filter must keep episodes, they are audio shows
        val kept = listOf(song("song", MUSIC_VIDEO_TYPE_ATV), episode).filterVideoSongs(disableVideos = true)
        assertEquals(listOf("song", "ep"), kept.map { it.id })
    }

    @Test
    fun musicVideosAreStillVideoSongs() {
        val video = song("mv", MUSIC_VIDEO_TYPE_OMV)
        assertTrue(video.isVideoSong)
        assertFalse(video.isPodcastEpisode)
    }

    @Test
    fun episodesShowTheirShowInsteadOfTheAirDate() {
        val dated = song("ep", MUSIC_VIDEO_TYPE_PODCAST_EPISODE).copy(
            artists = listOf(CatalogArtistRef("Sep 3")),
            album = CatalogAlbumRef("Some Show", "MPSP1"),
        )
        val resolved = song("ep2", MUSIC_VIDEO_TYPE_PODCAST_EPISODE).copy(artists = listOf(CatalogArtistRef("Some Show")))
        val track = song("song", MUSIC_VIDEO_TYPE_ATV).copy(
            artists = listOf(CatalogArtistRef("Artist")),
            album = CatalogAlbumRef("Album", "MPRE1"),
        )

        assertEquals(
            listOf(dated.copy(artists = resolved.artists, album = null), resolved, track),
            listOf(dated, resolved, track).withEpisodeShows(),
        )
    }

    @Test
    fun episodesFilterSendsTheEpisodesChipParam() {
        // music.youtube.com's Episodes search chip; pods come back as podcast episodes
        assertEquals("EgWKAQJIAWoKEAkQChAFEAMQBA%3D%3D", SearchFilter.FILTER_EPISODES.value)
    }
}
