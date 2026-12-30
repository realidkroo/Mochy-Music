package com.mochyy.mochymusic.modules

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderRaceTest {
    @Test
    fun stalledFirstProviderCannotBlockPlayableAlternative() = runBlocking {
        val stalled = CompletableDeferred<String>()
        val winner = withTimeout(1_500L) {
            firstPlayable(mapOf("a" to stalled, "b" to CompletableDeferred("ok")), 15_000, 20) { id, _ -> id }
        }
        assertEquals("b", winner)
        stalled.cancel()
    }

    @Test
    fun preferredProviderFinishingWithinGraceWins() = runBlocking {
        val first = CompletableDeferred<String>()
        val answers = mapOf("first" to first, "fast" to CompletableDeferred("ok"))
        val winner = firstPlayable(answers, 2_000, 500) { id, _ ->
            if (id == "fast") first.complete("ok")
            id
        }
        assertEquals("first", winner)
    }

    @Test
    fun rejectedResponsesDoNotStartGrace() = runBlocking {
        val preferred = CompletableDeferred<String>()
        val answers = mapOf("preferred" to preferred, "invalid" to CompletableDeferred("bad"))
        val winner = firstPlayable(answers, 2_000, 0) { id, value ->
            if (value == "bad") preferred.complete("ok")
            id.takeIf { value == "ok" }
        }
        assertEquals("preferred", winner)
        assertNull(firstPlayable(answers, 20, 0) { _, value -> value.takeIf { false } })
    }

    @Test
    fun fastLowerProviderDoesNotPreemptHigherProviderWithinFullBudget() = runBlocking {
        val first = CompletableDeferred<String>()
        val answers = mapOf("first" to first, "fast" to CompletableDeferred("ok"))
        val winner = firstPlayable(answers, 2_000, 2_000) { id, _ ->
            if (id == "fast") {
                Thread {
                    Thread.sleep(600)
                    first.complete("ok")
                }.start()
            }
            id
        }
        assertEquals("first", winner)
    }
}
