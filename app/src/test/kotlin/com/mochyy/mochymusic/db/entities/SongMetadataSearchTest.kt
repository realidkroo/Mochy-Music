package com.mochyy.mochymusic.db.entities

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongMetadataSearchTest {
    private val song = Song(
        SongEntity("LOCAL_1", "Two voices", albumName = "Artist collection", year = 2023,
            genre = "Chamber pop", isLocal = true),
        listOf(ArtistEntity("a", "Soloist"), ArtistEntity("b", "Guest singer")),
    )

    @Test fun matchesFeaturedCreditsGenreAlbumAndReleaseYear() {
        for (text in listOf("voices", "GUEST", "2023", "chamber", "collection")) {
            assertTrue(text, song.matchesMetadata(text))
        }
        assertFalse(song.matchesMetadata("202"))
        assertFalse(song.matchesMetadata("2024"))
    }
}
