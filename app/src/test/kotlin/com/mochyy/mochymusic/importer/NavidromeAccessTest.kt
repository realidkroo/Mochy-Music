package com.mochyy.mochymusic.importer

import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class NavidromeAccessTest {
    @Test fun denialAndRestorationRequireAnAnswer() = runBlocking {
        val ids = setOf("svc:navidrome:a", "svc:navidrome:b", "svc:navidrome:c")
        val previous = setOf("svc:navidrome:b", "svc:navidrome:c")
        val hidden = NavidromeAccess.checkAccess(ids, previous, { _, _ -> error("small library") }) {
            when (it) {
                "a" -> false
                "b" -> true
                else -> null
            }
        }
        assertEquals(setOf("svc:navidrome:a", "svc:navidrome:c"), hidden)
    }

    @Test fun partialPageIsNeverUsedAsADenial() = runBlocking {
        val ids = (1..32).map { NavidromeModule.songMediaId(it.toString()) }.toSet()
        val checked = mutableListOf<String>()
        val hidden = NavidromeAccess.checkAccess(ids, ids, { _, _ -> (1..30).map(Int::toString) }) {
            checked.add(it)
            it == "31"
        }
        assertEquals(listOf("31", "32"), checked)
        assertEquals(setOf("svc:navidrome:32"), hidden)
    }

    @Test fun networkFailureDoesNotHideSongsOrStartHundredsOfRetries() = runBlocking {
        val ids = (1..714).map { NavidromeModule.songMediaId(it.toString()) }.toSet()
        var calls = 0
        val hidden = NavidromeAccess.checkAccess(ids, emptySet(), { _, _ -> null }) { calls++; null }
        assertEquals(1, calls)
        assertEquals(emptySet<String>(), hidden)
    }
}
