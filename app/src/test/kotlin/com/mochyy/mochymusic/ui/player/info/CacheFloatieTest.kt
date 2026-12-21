package com.mochyy.mochymusic.ui.player.info

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheFloatieTest {

    @Test
    fun onlyThisSongsCopiesCount() {
        assertEquals("youtube", cacheKeySource("abc", "abc"))
        assertEquals("muzo", cacheKeySource("module|muzo|abc", "abc"))
        assertNull(cacheKeySource("module|muzo|other", "abc"))
        assertNull(cacheKeySource("https://host/a|b|abc", "abc"))
    }

    @Test
    fun howFarStopsAtTheFirstGap() {
        // 40 of 100 MB saved, but only the first 25 without a gap, in a 200 s song
        val copy = CachedCopy("Muzo", true, savedBytes = 40, fromStartBytes = 25, totalBytes = 100)
        assertEquals(40, copy.percent)
        assertEquals(50_000L, copy.savedUntilMs(200))
        assertNull(copy.savedUntilMs(null))
        assertNull(copy.copy(totalBytes = -1).percent)
    }
}
