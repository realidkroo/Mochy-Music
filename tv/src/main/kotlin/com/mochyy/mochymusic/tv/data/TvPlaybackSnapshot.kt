package com.mochyy.mochymusic.tv.data

import kotlinx.serialization.Serializable

@Serializable
internal data class TvPlaybackSnapshot(
    val queue: List<TvTrack>,
    val currentIndex: Int,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatOne: Boolean = false,
) {
    val currentTrack: TvTrack? get() = queue.getOrNull(currentIndex)

    fun resumePosition(): Long =
        if (durationMs > 0L && positionMs >= durationMs) 0L else positionMs.coerceAtLeast(0L)

    companion object {
        private const val MAX_TRACKS = 200
        private const val POSITION_INTERVAL_MS = 10_000L

        fun capture(
            queue: List<TvTrack>,
            currentIndex: Int,
            positionMs: Long,
            durationMs: Long,
            isPlaying: Boolean,
            shuffleEnabled: Boolean,
            repeatOne: Boolean,
        ): TvPlaybackSnapshot? {
            if (currentIndex !in queue.indices) return null
            val start = (currentIndex - MAX_TRACKS / 2).coerceIn(0, (queue.size - MAX_TRACKS).coerceAtLeast(0))
            val position = positionMs.coerceAtLeast(0L)
            return TvPlaybackSnapshot(
                queue = if (queue.size <= MAX_TRACKS) queue else queue.subList(start, start + MAX_TRACKS),
                currentIndex = currentIndex - start,
                positionMs = if (isPlaying) position / POSITION_INTERVAL_MS * POSITION_INTERVAL_MS else position,
                durationMs = durationMs,
                shuffleEnabled = shuffleEnabled,
                repeatOne = repeatOne,
            )
        }
    }
}
