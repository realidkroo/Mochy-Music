package com.mochyy.mochymusic.importer

import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavidromeLocalMatcherTest {

    private fun navSong(
        id: String = "tr-1",
        title: String = "Photo Finish",
        artist: String = "Metrik",
        album: String? = "Ex Machina",
        durationSec: Int = 248,
    ) = NavidromeSong(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationSec = durationSec,
    )

    @Test
    fun `matches exact title, artist, album, and duration within tolerance`() {
        val local = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Photo Finish",
            artists = listOf("Metrik"),
            album = "Ex Machina",
            durationSec = 247, // 1s rounding difference from MediaMetadataRetriever truncation
        )
        assertTrue(NavidromeLocalMatcher.isStrictMatch(local, navSong()))
    }

    @Test
    fun `matches split local artists against joined Navidrome artists strictly`() {
        val local = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Can\u2019t Let Go",
            artists = listOf("Metrik", "Thomas Mundell"),
            album = "Immortal",
            durationSec = 248,
        )
        val nav = navSong(
            title = "Can't Let Go",
            artist = "Metrik • Thomas Mundell",
            album = "Immortal",
            durationSec = 248,
        )
        assertTrue(NavidromeLocalMatcher.isStrictMatch(local, nav))

        // Extra collaborator on Navidrome side must NOT match
        val extraArtist = nav.copy(artist = "Metrik, Thomas Mundell, Grafix")
        assertFalse(NavidromeLocalMatcher.isStrictMatch(local, extraArtist))
    }

    @Test
    fun `repairs mojibake tags, unmatched outer parens, and lead-artist Navidrome metadata`() {
        // Android LocalArtistNames trims outer ')' from "tripperbeats (uk)"
        val coldLocal = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Cold",
            artists = listOf("tripperbeats (uk"),
            album = "Cold - DnB",
            durationSec = 192,
        )
        val coldNav = navSong(
            title = "Cold",
            artist = "tripperbeats (uk)",
            album = "Cold - DnB",
            durationSec = 192,
        )
        assertTrue(NavidromeLocalMatcher.isStrictMatch(coldLocal, coldNav))

        // CP1250 mojibake ("TE CONOCĂŤ" -> "TE CONOCÍ") + lead artist in Navidrome ("bxkq")
        val mojibakeLocal = NavidromeLocalMatcher.LocalTrackInfo(
            title = "TE CONOC\u0102\u0164",
            artists = listOf("bxkq", "PXLWYSE"),
            album = "TE CONOC\u0102\u0164",
            durationSec = 151,
        )
        val cleanNav = navSong(
            title = "TE CONOC\u00CD",
            artist = "bxkq",
            album = "TE CONOC\u00CD",
            durationSec = 151,
        )
        assertEquals("TE CONOC\u00CD", NavidromeLocalMatcher.repairMojibake("TE CONOC\u0102\u0164"))
        assertEquals("TE CONOC\u00CD", NavidromeLocalMatcher.repairMojibake("TE CONOC\u00CD"))
        assertTrue(NavidromeLocalMatcher.isStrictMatch(mojibakeLocal, cleanNav))
    }

    @Test
    fun `matches Navidrome artist strings that append composer credits after bullet`() {
        val localSingle = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Breathe",
            artists = listOf("ÆON:MODE"),
            album = "Breathe",
            durationSec = 248,
        )
        assertTrue(
            NavidromeLocalMatcher.isStrictMatch(
                localSingle,
                navSong(title = "Breathe", artist = "ÆON:MODE • John Orchison", album = "Breathe", durationSec = 248),
            ),
        )

        val localMulti = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Lilies",
            artists = listOf("Goddard.", "Jazmine Johnson"),
            album = "Lilies",
            durationSec = 249,
        )
        assertTrue(
            NavidromeLocalMatcher.isStrictMatch(
                localMulti,
                navSong(
                    title = "Lilies",
                    artist = "Goddard.; Jazmine Johnson • Andrew Goddard; Jasmine Grace Johnson",
                    album = "Lilies",
                    durationSec = 249,
                ),
            ),
        )

        // Different primary artist before bullet must STILL be rejected
        assertFalse(
            NavidromeLocalMatcher.isStrictMatch(
                localSingle,
                navSong(title = "Breathe", artist = "Other Artist • John Orchison", album = "Breathe", durationSec = 248),
            ),
        )
    }

    @Test
    fun `rejects different album, missing album, or duration mismatch`() {
        val local = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Photo Finish",
            artists = listOf("Metrik"),
            album = "Ex Machina",
            durationSec = 248,
        )
        // Different album (single vs compilation)
        assertFalse(NavidromeLocalMatcher.isStrictMatch(local, navSong(album = "Hospital Mix")))
        // Missing album on either side
        assertFalse(NavidromeLocalMatcher.isStrictMatch(local, navSong(album = null)))
        assertFalse(NavidromeLocalMatcher.isStrictMatch(local.copy(album = null), navSong()))
        // Duration differs by more than 2s (e.g. radio edit / extended mix)
        assertFalse(NavidromeLocalMatcher.isStrictMatch(local, navSong(durationSec = 251)))
        assertFalse(NavidromeLocalMatcher.isStrictMatch(local.copy(durationSec = 0), navSong()))
    }

    @Test
    fun `findBestMatch prefers closest duration among strict matches`() {
        val local = NavidromeLocalMatcher.LocalTrackInfo(
            title = "Gravity",
            artists = listOf("Metrik"),
            album = "Ex Machina",
            durationSec = 240,
        )
        val candidates = listOf(
            navSong(id = "wrong-album", title = "Gravity", album = "Other", durationSec = 240),
            navSong(id = "off-by-2", title = "Gravity", album = "Ex Machina", durationSec = 242),
            navSong(id = "exact", title = "Gravity", album = "Ex Machina", durationSec = 240),
        )
        assertEquals("exact", NavidromeLocalMatcher.findBestMatch(local, candidates)?.id)
        assertNull(NavidromeLocalMatcher.findBestMatch(local.copy(title = "Other"), candidates))
    }
}
