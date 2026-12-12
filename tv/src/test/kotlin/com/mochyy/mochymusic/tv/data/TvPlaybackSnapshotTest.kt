package com.mochyy.mochymusic.tv.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvPlaybackSnapshotTest {
    private val queue = List(300) { index -> TvTrack("id$index", "Track $index", "Artist", null) }

    @Test
    fun snapshotKeepsCurrentTrackAndQueueOrderWithinTheStorageLimit() {
        val snapshot = capture(index = 150, positionMs = 12_345, isPlaying = false)!!

        assertEquals(200, snapshot.queue.size)
        assertEquals(queue.subList(50, 250), snapshot.queue)
        assertEquals(100, snapshot.currentIndex)
        assertEquals(queue[150], snapshot.currentTrack)
        assertEquals(queue.last(), capture(index = 299, positionMs = 0, isPlaying = false)?.currentTrack)
        assertNull(capture(index = -1, positionMs = 0, isPlaying = false))
    }

    @Test
    fun playingCheckpointsUseTenSecondIntervalsAndPausesKeepTheExactPosition() {
        val playing = capture(index = 0, positionMs = 23_456, isPlaying = true)!!
        val paused = capture(index = 0, positionMs = 23_456, isPlaying = false)!!

        assertEquals(20_000L, playing.resumePosition())
        assertEquals(23_456L, paused.resumePosition())
    }

    @Test
    fun roundTripKeepsPlaybackOptionsAndRestartsACompletedTrack() {
        val saved = capture(index = 42, positionMs = 180_000, isPlaying = false)!!
        val restored = Json.decodeFromString<TvPlaybackSnapshot>(Json.encodeToString(saved))

        assertEquals(saved, restored)
        assertTrue(restored.shuffleEnabled)
        assertFalse(restored.repeatOne)
        assertEquals(0L, restored.resumePosition())
        assertEquals(0L, restored.copy(positionMs = -500L).resumePosition())
    }

    private fun capture(index: Int, positionMs: Long, isPlaying: Boolean) =
        TvPlaybackSnapshot.capture(
            queue = queue,
            currentIndex = index,
            positionMs = positionMs,
            durationMs = 180_000L,
            isPlaying = isPlaying,
            shuffleEnabled = true,
            repeatOne = false,
        )
}
