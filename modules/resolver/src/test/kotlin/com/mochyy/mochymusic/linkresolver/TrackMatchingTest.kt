package com.mochyy.mochymusic.linkresolver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatchingTest {
    @Test
    fun featAndRemasterSuffixesAreIgnored() {
        val base = TrackMatching.canonicalTitle("Blinding Lights")
        assertEquals(base, TrackMatching.canonicalTitle("Blinding Lights (feat. Someone)"))
        assertEquals(base, TrackMatching.canonicalTitle("Blinding Lights [Remastered 2011]"))
        assertEquals(base, TrackMatching.canonicalTitle("Blinding Lights - 2011 Remaster"))
        assertEquals(base, TrackMatching.canonicalTitle("Blinding Lights - Remastered"))
        assertEquals(base, TrackMatching.canonicalTitle("Blinding Lights - feat. Someone"))
    }

    @Test
    fun realVersionMarkersAndSimilarWordsSurvive() {
        assertEquals("song live", TrackMatching.canonicalTitle("Song - Live"))
        assertEquals("song remix", TrackMatching.canonicalTitle("Song (Remix)"))
        assertEquals("feature film", TrackMatching.canonicalTitle("Feature Film"))
        assertEquals("song feature film", TrackMatching.canonicalTitle("Song (Feature Film)"))
        assertEquals("with or without you", TrackMatching.canonicalTitle("With Or Without You"))
    }

    @Test
    fun leadArtistMatchesWhateverGuestsAreListed() {
        assertTrue(TrackMatching.artistsMatch("Calvin Harris, Dua Lipa", "Calvin Harris"))
        assertTrue(TrackMatching.artistsMatch("Calvin Harris", "Calvin Harris & Dua Lipa"))
        assertTrue(TrackMatching.artistsMatch("Beyoncé", "Beyonce"))
        assertTrue(TrackMatching.artistsMatch("Simon & Garfunkel", "Simon & Garfunkel"))
        assertFalse(TrackMatching.artistsMatch("Calvin Harris", "Dua Lipa"))
        assertFalse(TrackMatching.artistsMatch("", "Dua Lipa"))
    }

    @Test
    fun strictArtistMatchingRequiresAllCreditedArtists() {
        assertTrue(TrackMatching.artistsMatchStrict("Calvin Harris, Dua Lipa", "Dua Lipa & Calvin Harris"))
        assertTrue(TrackMatching.artistsMatchStrict("Beyoncé", "Beyonce"))
        assertFalse(TrackMatching.artistsMatchStrict("Calvin Harris, Dua Lipa", "Calvin Harris"))
        assertFalse(TrackMatching.artistsMatchStrict("Calvin Harris", "Dua Lipa"))
        assertFalse(TrackMatching.artistsMatchStrict("", "Dua Lipa"))
    }

    @Test
    fun primaryArtistForQueries() {
        assertEquals("Calvin Harris", TrackMatching.primaryArtistRaw("Calvin Harris, Dua Lipa"))
        assertEquals("Drake", TrackMatching.primaryArtistRaw("Drake feat. Rihanna"))
        assertEquals("Solo", TrackMatching.primaryArtistRaw("Solo"))
    }

    @Test
    fun balancedTitleSimilarityIsBoundedAndDoesNotAcceptSubstrings() {
        assertTrue(TrackMatching.titlesSimilar("Blinding Lights", "Blinding Light"))
        assertFalse(TrackMatching.titlesSimilar("Beyonce Halo", "Beyonce Helo"))
        assertFalse(TrackMatching.titlesSimilar("Blinding Lights", "Lights"))
        assertFalse(TrackMatching.titlesSimilar("Blinding Lights", "Starboy"))
        assertFalse(TrackMatching.titlesSimilar("", "Starboy"))
    }

    @Test
    fun titleSanityCheckRejectsAnotherSong() {
        assertTrue(TrackMatching.titlesCompatible("Song (feat. X)", "Song"))
        assertTrue(TrackMatching.titlesCompatible("Blinding Lights", "Blinding Lights - Remastered"))
        assertFalse(TrackMatching.titlesCompatible("Blinding Lights", "Starboy"))
        assertFalse(TrackMatching.titlesCompatible("", "Starboy"))
    }
}
