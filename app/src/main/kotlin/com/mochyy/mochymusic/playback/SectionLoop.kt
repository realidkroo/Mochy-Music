package com.mochyy.mochymusic.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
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
    data class Active(val startMs: Long, val endMs: Long) : SectionLoopState
}

@UnstableApi
internal class SectionLoop(
    private val scope: () -> CoroutineScope,
    private val stillLocal: () -> Boolean,
    private val onActiveChanged: () -> Unit,
) {
    @Volatile
    private var previousPauseAtEnd: Boolean? = null
    private val _state = MutableStateFlow<SectionLoopState>(SectionLoopState.Off)
    val state = _state.asStateFlow()
    val isActive get() = _state.value is SectionLoopState.Active
    val holdsTrackEnd get() = previousPauseAtEnd != null
    var isSelfSeeking: Boolean = false
        private set

    private var player: ExoPlayer? = null
    private var watchJob: Job? = null

    fun setStart(currentPlayer: ExoPlayer): Boolean {
        if (player !== currentPlayer) clear()
        val position = currentPlayer.currentPosition
        val duration = currentPlayer.duration
        if (position < 0 || position >= duration) return false
        val wasActive = isActive
        player = currentPlayer
        holdTrackEnd(false)
        _state.value = SectionLoopState.AwaitingEnd(position)
        onPlaybackChanged()
        if (wasActive) onActiveChanged()
        return true
    }

    fun setEnd(currentPlayer: ExoPlayer): Boolean {
        if (player !== currentPlayer) return false
        val startMs = when (val current = _state.value) {
            is SectionLoopState.AwaitingEnd -> current.startMs
            is SectionLoopState.Active -> current.startMs
            SectionLoopState.Off -> return false
        }
        val position = currentPlayer.currentPosition
        val duration = currentPlayer.duration
        if (position <= startMs || position > duration) return false
        _state.value = SectionLoopState.Active(startMs, position)
        holdTrackEnd(true)
        onActiveChanged()
        seekToStart(currentPlayer, startMs)
        onPlaybackChanged()
        return true
    }

    fun mark(currentPlayer: ExoPlayer): Boolean = when (_state.value) {
        SectionLoopState.Off -> setStart(currentPlayer)
        is SectionLoopState.AwaitingEnd -> setEnd(currentPlayer)
        is SectionLoopState.Active -> {
            clear()
            true
        }
    }

    fun clear(notify: Boolean = true) {
        val wasActive = isActive
        _state.value = SectionLoopState.Off
        holdTrackEnd(false)
        player = null
        onPlaybackChanged()
        if (wasActive && notify) onActiveChanged()
    }

    fun onSeek(positionMs: Long) {
        val loop = _state.value as? SectionLoopState.Active ?: return
        // Scrubbing past B lets the listener hear the rest. Scrubbing back re-arms the same range.
        holdTrackEnd(positionMs <= loop.endMs)
        onPlaybackChanged()
    }

    fun onPlaybackChanged() {
        val loop = _state.value as? SectionLoopState.Active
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
                if (currentPlayer.isPlaying && currentPlayer.currentPosition >= loop.endMs) {
                    seekToStart(currentPlayer, loop.startMs)
                }
                delay(SectionLoopTickMs)
            }
        }
    }

    // ExoPlayer can get to the end of the item between two ticks.
    fun wrapAtTrackEnd(currentPlayer: ExoPlayer): Boolean {
        val loop = _state.value as? SectionLoopState.Active ?: return false
        if (!holdsTrackEnd || player !== currentPlayer || !stillLocal()) return false
        if (currentPlayer.currentPosition < loop.endMs) {
            clear()
            return false
        }
        seekToStart(currentPlayer, loop.startMs)
        currentPlayer.play()
        return true
    }

    private fun seekToStart(currentPlayer: ExoPlayer, startMs: Long) {
        isSelfSeeking = true
        try {
            currentPlayer.seekTo(startMs)
        } finally {
            isSelfSeeking = false
        }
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
