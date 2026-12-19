package com.mochyy.mochymusic.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal sealed interface SectionLoopState {
    data object Off : SectionLoopState
    data class AwaitingEnd(val startMs: Long) : SectionLoopState
    data class Range(val startMs: Long, val endMs: Long, val armed: Boolean = true) : SectionLoopState
}

/** Short, sample-level fades at the loop boundary. The range never changes the seek. */
internal class SectionLoopFade(
    private val range: SectionLoopState.Range,
    private val fadeIn: Boolean,
) {
    private val fadeMs = minOf(30.0, (range.endMs - range.startMs) / 4.0)
    private val fadeOutStart = range.endMs - fadeMs
    // Hold silence past B so high-speed ticks never hit the recovery ramp before AudioTrack flushes.
    private val fadeOutSilenceEnd = range.endMs + fadeMs * 3.0
    private val fadeOutEnd = fadeOutSilenceEnd + fadeMs

    fun affects(fromMs: Double, toMs: Double): Boolean =
        (fadeIn && fromMs < range.startMs + fadeMs && toMs >= range.startMs) ||
            (fromMs < fadeOutEnd && toMs >= fadeOutStart)

    fun gainAt(positionMs: Double): Float {
        val progress = when {
            fadeIn && positionMs >= range.startMs && positionMs < range.startMs + fadeMs ->
                (positionMs - range.startMs) / fadeMs
            positionMs >= fadeOutStart && positionMs <= range.endMs ->
                (range.endMs - positionMs) / fadeMs
            // Allow for the loop's position check landing just after B. Limit the
            // fade even if the renderer's clock or a seek lands outside the range.
            positionMs > range.endMs && positionMs < fadeOutEnd ->
                ((positionMs - fadeOutSilenceEnd) / fadeMs).coerceIn(0.0, 1.0)
            else -> return 1f
        }
        return (progress * progress * (3.0 - 2.0 * progress)).toFloat()
    }
}

@UnstableApi
internal class SectionLoop(
    private val scope: () -> CoroutineScope,
    private val stillLocal: () -> Boolean,
    private val onRangeChanged: () -> Unit,
    private val onFadeChanged: (ExoPlayer, SectionLoopFade?) -> Unit = { _, _ -> },
) {
    @Volatile
    private var previousPauseAtEnd: Boolean? = null
    @Volatile
    private var restartingPlayer: ExoPlayer? = null
    private val _state = MutableStateFlow<SectionLoopState>(SectionLoopState.Off)
    val state = _state.asStateFlow()
    val hasRange get() = _state.value is SectionLoopState.Range
    val holdsTrackEnd get() = previousPauseAtEnd != null
    val armedEndMs get() = (_state.value as? SectionLoopState.Range)?.takeIf { it.armed }?.endMs
    var isSelfSeeking: Boolean = false
        private set

    private var player: ExoPlayer? = null
    private var watchJob: Job? = null

    fun setStart(currentPlayer: ExoPlayer): Boolean {
        if (player !== currentPlayer) clear()
        val position = currentPlayer.currentPosition
        val duration = currentPlayer.duration
        if (position < 0 || position >= duration) return false
        val hadRange = hasRange
        restartingPlayer = null
        onFadeChanged(currentPlayer, null)
        player = currentPlayer
        holdTrackEnd(false)
        _state.value = SectionLoopState.AwaitingEnd(position)
        onPlaybackChanged()
        if (hadRange) onRangeChanged()
        return true
    }

    fun setEnd(currentPlayer: ExoPlayer): Boolean {
        if (player !== currentPlayer) return false
        val startMs = when (val current = _state.value) {
            is SectionLoopState.AwaitingEnd -> current.startMs
            is SectionLoopState.Range -> current.startMs
            SectionLoopState.Off -> return false
        }
        val position = currentPlayer.currentPosition
        val duration = currentPlayer.duration
        if (position <= startMs || position > duration) return false
        _state.value = SectionLoopState.Range(startMs, position)
        holdTrackEnd(true)
        onRangeChanged()
        seekToStart(currentPlayer, startMs)
        onPlaybackChanged()
        return true
    }

    fun mark(currentPlayer: ExoPlayer): Boolean = when (_state.value) {
        SectionLoopState.Off -> setStart(currentPlayer)
        is SectionLoopState.AwaitingEnd -> setEnd(currentPlayer)
        is SectionLoopState.Range -> {
            clear()
            true
        }
    }

    fun clear(notify: Boolean = true) {
        val hadRange = hasRange
        restartingPlayer = null
        player?.let { onFadeChanged(it, null) }
        _state.value = SectionLoopState.Off
        holdTrackEnd(false)
        player = null
        onPlaybackChanged()
        if (hadRange && notify) onRangeChanged()
    }

    fun onSeek(positionMs: Long) {
        restartingPlayer = null
        val loop = _state.value as? SectionLoopState.Range ?: return
        // Scrubbing past B lets the listener hear the rest. Scrubbing back re-arms the same range.
        val armed = positionMs <= loop.endMs
        holdTrackEnd(armed)
        _state.value = loop.copy(armed = armed)
        player?.let { onFadeChanged(it, if (holdsTrackEnd) SectionLoopFade(loop, fadeIn = false) else null) }
        onPlaybackChanged()
    }

    fun onPlaybackChanged() {
        val loop = _state.value as? SectionLoopState.Range
        val currentPlayer = player
        if (loop == null || currentPlayer == null || !holdsTrackEnd || !currentPlayer.isPlaying) {
            watchJob?.cancel()
            watchJob = null
            return
        }
        if (watchJob?.isActive == true) return
        watchJob = scope().launch {
            while (this.isActive) {
                if (!stillLocal()) {
                    clear()
                    return@launch
                }
                val range = _state.value as? SectionLoopState.Range ?: return@launch
                if (currentPlayer.isPlaying && currentPlayer.currentPosition >= range.endMs) {
                    seekToStart(currentPlayer, range.startMs)
                }
                delay(SectionLoopTickMs)
            }
        }
    }

    // ExoPlayer can get to the end of the item between two ticks, or slightly before container duration.
    fun wrapAtTrackEnd(currentPlayer: ExoPlayer): Boolean {
        val loop = _state.value as? SectionLoopState.Range ?: return false
        if (!holdsTrackEnd || player !== currentPlayer || !stillLocal()) return false
        val duration = currentPlayer.duration
        val nearEnd = currentPlayer.currentPosition >= loop.endMs - 1_000L ||
            (duration > 0L && currentPlayer.currentPosition >= duration - 1_000L)
        if (!nearEnd) {
            clear()
            return false
        }
        seekToStart(currentPlayer, loop.startMs)
        currentPlayer.play()
        return true
    }

    private fun seekToStart(currentPlayer: ExoPlayer, startMs: Long) {
        restartingPlayer = currentPlayer
        val range = _state.value as? SectionLoopState.Range
        if (range != null) onFadeChanged(currentPlayer, SectionLoopFade(range, fadeIn = true))
        isSelfSeeking = true
        try {
            // ExoPlayer processes seeks asynchronously; finishRestart clears restartingPlayer on READY/IDLE or discontinuity.
            currentPlayer.seekTo(startMs)
        } finally {
            isSelfSeeking = false
        }
    }

    fun isRestarting(currentPlayer: ExoPlayer?): Boolean =
        currentPlayer != null && restartingPlayer === currentPlayer

    fun finishRestart(currentPlayer: ExoPlayer) {
        if (isRestarting(currentPlayer)) restartingPlayer = null
    }

    private fun holdTrackEnd(hold: Boolean) {
        val currentPlayer = player ?: return
        if (hold && previousPauseAtEnd == null) {
            previousPauseAtEnd = currentPlayer.pauseAtEndOfMediaItems
            currentPlayer.pauseAtEndOfMediaItems = true
        } else if (!hold) {
            previousPauseAtEnd?.let { currentPlayer.pauseAtEndOfMediaItems = it }
            previousPauseAtEnd = null
        }
    }
}

internal const val SectionLoopTickMs = 20L

// Keep Mochy's regular loading policy and Media3's player lifecycle. Only a loop
// seek can start with a shorter buffer; a real rebuffer still uses the normal threshold.
@UnstableApi
internal class SectionLoopLoadControl(
    private val isRestarting: () -> Boolean,
) : DefaultLoadControl(
    DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
    // 15 s always, up to 60 s within the 6 MB target, even with high-bitrate DAC streams.
    15_000, 60_000, 1_500, 3_000, 6 * 1024 * 1024, true,
    DEFAULT_BACK_BUFFER_DURATION_MS, DEFAULT_RETAIN_BACK_BUFFER_FROM_KEYFRAME,
) {
    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean =
        super.shouldStartPlayback(parameters) ||
            (isRestarting() && !parameters.rebuffering &&
                Util.getPlayoutDurationForMediaDuration(
                    parameters.bufferedDurationUs,
                    parameters.playbackSpeed,
                ) >= 50_000L)
}
