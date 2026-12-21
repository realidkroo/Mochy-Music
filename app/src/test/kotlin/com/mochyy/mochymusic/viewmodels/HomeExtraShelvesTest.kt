package com.mochyy.mochymusic.viewmodels

import com.mochyy.mochymusic.module.catalog.CatalogItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HomeExtraShelvesTest {

    private fun row(id: String, kind: HomeCategory.Kind) = HomeCategory(
        id = id,
        kind = kind,
        title = id,
        items = emptyList<CatalogItem>(),
    )

    @Test
    fun noShelvesReturnsExistingRowsUnchanged() {
        val existing = listOf(row("catalog", HomeCategory.Kind.BecauseYouLike))
        assertSame(existing, appendServiceShelfRows(existing, emptyList()))
    }

    @Test
    fun moduleShelvesAppendAfterExistingRowsWithoutReorderingOrFilteringThem() {
        val existing = listOf(
            row("a", HomeCategory.Kind.BecauseYouLike),
            row("b", HomeCategory.Kind.MoreLikeArtist),
        )
        val shelves = listOf(row("soundcloud:stream", HomeCategory.Kind.ServiceShelf))
        val result = appendServiceShelfRows(existing, shelves)
        assertEquals(existing, result.take(existing.size))
        assertEquals(shelves, result.drop(existing.size))
        assertEquals(existing.size + 1, result.size)
    }
}
