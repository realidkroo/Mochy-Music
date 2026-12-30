package com.mochyy.mochymusic.ui.screens.navidrome

import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.viewmodels.NavidromePages
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavidromeFiltersTest {
    private val songs = listOf(
        NavidromeSong("a", "North", "Blue", album = "Spring", durationSec = 179, year = 2001,
            genre = "Rock", suffix = "flac", playCount = 12, starredAt = 9),
        NavidromeSong("b", "West", "Red", album = "Fall", durationSec = 300, year = 2009,
            genre = "Rock", suffix = "mp3", starredAt = 6),
        NavidromeSong("c", "East", "Blue & Red", artists = listOf("Blue", "Red"), genres = listOf("Pop", "Jazz"),
            durationSec = 302, year = 2010, suffix = "FLAC", starredAt = 10),
        NavidromeSong("d", "South", "Green"),
    )
    private fun visible(
        filters: SongFilters = SongFilters(),
        query: String = "",
        sort: SongOrder = SongOrder.Original,
        descending: Boolean = false,
    ) = browseSongs(songs, query, filters, sort, descending,
        setOf(NavidromeModule.songMediaId("a")), setOf(NavidromeModule.songMediaId("b"))).map { it.id }

    @Test fun combinesArtistsWithDecadeAndSearch() {
        val artist = SongFilters().toggle(Facet.Artist, "Red").toggle(Facet.Artist, "Blue")
        val decade = artist.toggle(Facet.Year, "2000s")
        assertEquals(listOf("a", "b"), visible(decade))
        assertEquals(listOf("b"), visible(decade, "  FALL "))
        assertEquals(listOf("c"), visible(artist.toggle(Facet.Genre, "Jazz")))
        assertEquals(listOf("a"), visible(decade.toggle(Facet.Artist, "Red")))
        assertEquals(listOf("Blue", "Green", "Red"), facetOptions(Facet.Artist, songs))
    }

    @Test fun availabilityIncludesLocalAndDownloadsOnly() {
        fun filter(value: String) = visible(SongFilters().toggle(Facet.Availability, value))
        assertEquals(listOf("a", "b"), filter("On device"))
        assertEquals(listOf("a"), filter("Local file"))
        assertEquals(listOf("b"), filter("Downloaded"))
        assertEquals(listOf("c", "d"), filter("Streaming only"))
    }

    @Test fun rangesAreInclusiveAndUnknownsDoNotMatch() {
        assertEquals(listOf("b"), visible(SongFilters(yearFrom = 2002, yearTo = 2009, secondsFrom = 300)))
        assertEquals(listOf("a"), visible(SongFilters(secondsTo = 179)))
        assertEquals(listOf("b"), visible(SongFilters().toggle(Facet.Duration, "3–5 min")))
        assertEquals(listOf("a"), visible(SongFilters().toggle(Facet.Plays, "10+ plays").toggle(Facet.Format, "FLAC")))
        assertEquals(listOf("c", "a", "b", "d"), visible(sort = SongOrder.Starred, descending = true))
        assertEquals(listOf("c", "a", "d", "b"), visible(sort = SongOrder.Title))
    }

    @Test fun largeListUsesOnlyMatchingTracksInDisplayOrder() {
        val source = List(12000) { songs[it % 4].copy(id = it.toString()) }
        val matches = browseSongs(source, "blue", SongFilters().toggle(Facet.Format, "FLAC"),
            SongOrder.Duration, true, emptySet(), emptySet())
        assertEquals(6000, matches.size)
        assertEquals("2", matches.first().id)
        assertTrue(matches.all { it.suffix.equals("flac", true) })
    }

    @Test fun retryKeepsOffsetAndOverlappingPagesCannotLoop() = runBlocking {
        withTimeout(5000) {
            val offsets = mutableListOf<Int>()
            val pages = NavidromePages<String>(this, 2, { it }) { offset, _ ->
                offsets += offset
                when (offsets.size) {
                    1 -> listOf("a", "b")
                    2 -> null
                    else -> listOf("b", "c")
                }
            }
            suspend fun next() {
                pages.next()
                pages.state.first { !it.loading }
            }
            next()
            next()
            assertTrue(pages.state.value.failed)
            next()
            next()
            assertEquals(listOf(0, 2, 2, 4), offsets)
            assertEquals(listOf("a", "b", "c"), pages.state.value.items)
            assertTrue(!pages.state.value.more)
            pages.reset()
            assertTrue(pages.state.value.items.isEmpty())
        }
    }
}
