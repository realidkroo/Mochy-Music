package com.mochyy.mochymusic.playback.queues

import com.mochyy.mochymusic.playback.queues.UpcomingKind.Autoplay
import com.mochyy.mochymusic.playback.queues.UpcomingKind.Manual
import com.mochyy.mochymusic.playback.queues.UpcomingKind.Own
import com.mochyy.mochymusic.playback.queues.UpcomingKind.Suggested
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShuffleStyleTest {
    private fun touching(order: List<Pair<String?, Int>>, after: String?) =
        (listOf(after) + order.map { it.first }).zipWithNext().count { (a, b) -> a != null && a == b }

    @Test
    fun `keeps every song and never puts an artist back to back when it can be avoided`() {
        val random = Random(7)
        repeat(500) {
            val songs = List(random.nextInt(1, 40)) { i -> "artist${random.nextInt(6)}" as String? to i }.shuffled(random)
            val after = "artist${random.nextInt(6)}"
            val spread = spreadArtists(songs, after) { it.first }
            assertEquals(songs.toSet(), spread.toSet())
            assertEquals(songs.size, spread.size)
            // the fewest clashes any order could have
            val best = songs.groupingBy { it.first }.eachCount().maxOf { (artist, n) ->
                val others = songs.size - n
                (n - others - if (artist == after) 0 else 1).coerceAtLeast(0)
            }
            assertEquals(best, touching(spread, after))
        }
    }

    @Test
    fun `leaves an order without clashes alone, songs without an artist included`() {
        val songs = listOf<Pair<String?, Int>>("a" to 1, null to 2, null to 3, "b" to 4, "a" to 5)
        assertEquals(songs, spreadArtists(songs, null) { it.first })
        assertTrue(spreadArtists(emptyList<Pair<String?, Int>>(), "a") { it.first }.isEmpty())
    }

    @Test
    fun `suggestions go behind every third song of your own and never into autoplay`() {
        assertEquals(listOf(3, 6), suggestionSlots(listOf(Own, Own, Own, Own, Own, Own, Own, Autoplay, Autoplay), 3))
        assertEquals(listOf(5), suggestionSlots(listOf(Manual, Manual, Own, Own, Own), 3))
        assertEquals(listOf(7), suggestionSlots(listOf(Own, Own, Own, Suggested, Own, Own, Own), 3))
        assertEquals(emptyList<Int>(), suggestionSlots(listOf(Own, Own), 3))
    }
}
