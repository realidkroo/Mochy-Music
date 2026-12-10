package com.mochyy.mochymusic.importer

import com.mochyy.mochymusic.module.catalog.extractBrandPageId
import com.mochyy.mochymusic.module.catalog.hasYouTubeAuthCookie
import com.mochyy.mochymusic.module.catalog.normalizeDataSyncId
import com.mochyy.mochymusic.module.catalog.parseCookieString
import com.mochyy.mochymusic.utils.SyncUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeSyncHardeningTest {

    @Test
    fun parseCookieStringHandlesMissingSpacesAndWhitespace() {
        val parsed = parseCookieString("SID=abc;__Secure-3PAPISID=xyz/123 ; SAPISID=foo=bar;")
        assertEquals("abc", parsed["SID"])
        assertEquals("xyz/123", parsed["__Secure-3PAPISID"])
        assertEquals("foo=bar", parsed["SAPISID"])
    }

    @Test
    fun hasYouTubeAuthCookieRecognizesAllSapisidVariants() {
        assertTrue(hasYouTubeAuthCookie("SAPISID=abc"))
        assertTrue(hasYouTubeAuthCookie("foo=1;__Secure-3PAPISID=abc"))
        assertTrue(hasYouTubeAuthCookie("foo=1; __Secure-1PAPISID=abc"))
        assertFalse(hasYouTubeAuthCookie("foo=1; SID=abc"))
        assertFalse(hasYouTubeAuthCookie("SAPISID="))
        assertFalse(hasYouTubeAuthCookie(""))
        assertFalse(hasYouTubeAuthCookie(null))
    }

    @Test
    fun dataSyncIdAndBrandPageIdNormalizePersonalAndBrandAccounts() {
        // Brand account format: "<pageId>||<ownerId>"
        assertEquals("112233445566", normalizeDataSyncId("112233445566||998877665544"))
        assertEquals("112233445566", extractBrandPageId(null, "112233445566||998877665544"))
        assertEquals("explicitPage", extractBrandPageId("explicitPage", "112233445566||998877665544"))

        // Personal account format: "<ownerId>||"
        assertEquals("998877665544", normalizeDataSyncId("998877665544||"))
        assertNull(extractBrandPageId(null, "998877665544||"))

        // Personal account alternate format: "||<ownerId>"
        assertEquals("998877665544", normalizeDataSyncId("||998877665544"))
        assertNull(extractBrandPageId(null, "||998877665544"))

        // Plain ID / null / blank
        assertEquals("plainId", normalizeDataSyncId("plainId"))
        assertNull(normalizeDataSyncId("null"))
        assertNull(normalizeDataSyncId("   "))
        assertNull(extractBrandPageId("null", "plainId"))
    }

    @Test
    fun mergePlaylistIdsPreservesDuplicateOccurrences() {
        val merged = SyncUtils.mergePlaylistIdsPreservingDuplicates(
            stillPendingAdds = listOf("local1", "songA"),
            effectiveRemoteIds = listOf("songA", "songB", "songA", "songC"),
        )
        // Only one occurrence of songA is deduplicated against stillPendingAdds; the second stays!
        assertEquals(listOf("local1", "songA", "songB", "songA", "songC"), merged)
    }

    @Test
    fun mergePlaylistIdsReturnsRemoteUnchangedWhenNoPendingAdds() {
        val remote = listOf("a", "b", "a", "c")
        assertEquals(remote, SyncUtils.mergePlaylistIdsPreservingDuplicates(emptyList(), remote))
    }

    @Test
    fun suspiciousLibraryDropGuardsEmptyAndMassWipes() {
        assertTrue(SyncUtils.isSuspiciousLibraryDrop(localCount = 5, remoteCount = 0, droppedCount = 5))
        assertFalse(SyncUtils.isSuspiciousLibraryDrop(localCount = 2, remoteCount = 0, droppedCount = 2))
        assertTrue(SyncUtils.isSuspiciousLibraryDrop(localCount = 30, remoteCount = 15, droppedCount = 15))
        assertFalse(SyncUtils.isSuspiciousLibraryDrop(localCount = 30, remoteCount = 25, droppedCount = 5))
        assertFalse(SyncUtils.isSuspiciousLibraryDrop(localCount = 30, remoteCount = 30, droppedCount = 0))
    }
}
