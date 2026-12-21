package com.mochyy.mochymusic.viewmodels

import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ModuleHost
import com.mochyy.mochymusic.module.ModuleInfo
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.catalog.CatalogItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeExtraShelvesTest {

    private class FakeHomeModule(
        override val serviceId: String,
        override val contributesExtraHomeShelves: Boolean,
    ) : ServiceIntegrationModule {
        override val info = ModuleInfo(serviceId, serviceId, "1.0", "")
        override val adds = setOf(ModuleFeature.Integration)
        override val integrationCapabilities = emptySet<IntegrationCapability>()
        override fun attach(host: ModuleHost) = Unit
    }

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

    @Test
    fun extraShelvesRequireExplicitModuleOptIn() {
        val existing = listOf(row("catalog", HomeCategory.Kind.BecauseYouLike))
        val shelves = listOf(row("soundcloud:stream", HomeCategory.Kind.ServiceShelf))
        val plain = FakeHomeModule("applemusic", contributesExtraHomeShelves = false)
        val soundcloud = FakeHomeModule("soundcloud", contributesExtraHomeShelves = true)

        assertSame(existing, appendServiceShelfRows(existing, emptyList()))
        assertTrue(extraHomeShelvesFor(plain, shelves).isEmpty())
        assertEquals(shelves, extraHomeShelvesFor(soundcloud, shelves))
    }
}
