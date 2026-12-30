package com.mochyy.mochymusic.viewmodels

import com.mochyy.mochymusic.db.entities.SearchHistory
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.SongItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogPreviewTest {
    private fun song(id: String) = SongItem(id, id, listOf(CatalogArtistRef("Artist", "channel")), thumbnail = "")

    @Test
    fun oneTopSongWithDistinctRecommendationsAndLinkedCredit() {
        val preview = catalogPreview(listOf(song("a"), song("b")), emptyList(),
            listOf(song("a"), song("b"), song("c")), false, false, false)
        assertEquals(listOf("a"), preview.topMatches.map { it.id })
        assertEquals(listOf("b", "c"), preview.recommendedSongs.map { it.id })
        assertEquals(listOf(ArtistItem("channel", "Artist")), preview.items)
    }

    @Test
    fun preferExistingArtistAndAvoidInventingCreditsOnPastedLinks() {
        val card = ArtistItem("artist", "Official", "cover")
        val preview = catalogPreview(listOf(card), listOf(song("a")), emptyList(), false, false, false)
        assertEquals(listOf(card), preview.items)
        assertTrue(catalogPreview(listOf(song("a")), emptyList(), emptyList(), false, false, true).items.isEmpty())
    }

    @Test
    fun libraryRowsTakeOneOfEachKindBeforeASecond() {
        val artist = ArtistItem("artist", "Artist")
        val library = listOf(song("a"), song("b"), song("c"), artist)
        assertEquals(listOf("a", "artist", "b"), mixedKinds(library, 3).map { it.id })
    }

    @Test
    fun aSavedSongIsOnlyListedInTheLibraryRows() {
        val state = SearchSuggestionViewState(topMatches = listOf(song("a")), recommendedSongs = listOf(song("a"), song("b")))
            .withLibrary(emptyList(), listOf(song("a")))
            .withoutLibraryRepeats()
        assertEquals(listOf("a"), state.libraryItems.map { it.id })
        assertTrue(state.topMatches.isEmpty())
        assertEquals(listOf("b"), state.recommendedSongs.map { it.id })
    }

    @Test
    fun pastSearchesAreNotSuggestedAgain() {
        val state = SearchSuggestionViewState(suggestions = listOf("daft punk", "daft", "daft"))
            .withLibrary(listOf(SearchHistory(query = "Daft Punk")), emptyList())
        assertEquals(listOf("daft"), state.suggestions)
    }
}
