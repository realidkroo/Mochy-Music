package com.mochyy.mochymusic.tv.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.mochyy.mochymusic.tv.data.LrcParser
import com.mochyy.mochymusic.tv.data.LyricLine
import com.mochyy.mochymusic.tv.data.TvAudioQuality
import com.mochyy.mochymusic.tv.data.TvStore
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import com.music.lrclib.LrcLib
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PlaybackUiState(
    val currentTrack: TvTrack? = null,
    val queue: List<TvTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatOne: Boolean = false,
    val lyrics: List<LyricLine> = emptyList(),
    val lyricsLoading: Boolean = false,
    val error: String? = null,
    val sleepRemainingMinutes: Int? = null,
)

class TvPlaybackController(
    private val context: Context,
    private val store: TvStore,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var resolveJob: Job? = null
    private var lyricsJob: Job? = null
    private var sleepJob: Job? = null
    private var progressJob: Job? = null

    @OptIn(UnstableApi::class)
    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        // Compact buffers keep RAM footprint tight on 1-2 GB Android TV boxes
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 30_000, 1_500, 3_000)
            .build()

        val exo = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.value = _state.value.copy(isPlaying = isPlaying)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.value = _state.value.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = exo.duration.takeIf { it > 0 } ?: _state.value.durationMs,
                )
                if (playbackState == Player.STATE_ENDED) {
                    if (_state.value.repeatOne) {
                        exo.seekTo(0)
                        exo.play()
                    } else {
                        skipNext()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                _state.value = _state.value.copy(
                    isBuffering = false,
                    isPlaying = false,
                    error = error.localizedMessage ?: "Playback failed",
                )
            }
        })

        player = exo
        startProgressLoop()
        return exo
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val exo = player
                if (exo != null && exo.isPlaying) {
                    _state.value = _state.value.copy(
                        positionMs = exo.currentPosition.coerceAtLeast(0L),
                        durationMs = exo.duration.takeIf { it > 0 } ?: _state.value.durationMs,
                    )
                }
                delay(400)
            }
        }
    }

    fun playTracks(tracks: List<TvTrack>, startIndex: Int = 0, fetchRadioIfSingle: Boolean = true) {
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = index,
            error = null,
        )
        loadAndPlayIndex(index)

        if (fetchRadioIfSingle && tracks.size == 1) {
            val seed = tracks[0]
            scope.launch(Dispatchers.IO) {
                val radio = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()
                    ?.items
                    .orEmpty()
                    .map { it.toTvTrack() }
                    .filterNot { it.id == seed.id }
                    .take(20)
                if (radio.isNotEmpty() && _state.value.currentTrack?.id == seed.id) {
                    _state.value = _state.value.copy(queue = _state.value.queue + radio)
                }
            }
        }
    }

    fun playNextInQueue(track: TvTrack) {
        val current = _state.value
        if (current.queue.isEmpty()) {
            playTracks(listOf(track))
            return
        }
        val insertAt = (current.currentIndex + 1).coerceAtMost(current.queue.size)
        val updated = current.queue.toMutableList().apply { add(insertAt, track) }
        _state.value = current.copy(queue = updated)
    }

    fun addToQueue(track: TvTrack) {
        val current = _state.value
        if (current.queue.isEmpty()) {
            playTracks(listOf(track))
            return
        }
        _state.value = current.copy(queue = current.queue + track)
    }

    fun playQueueIndex(index: Int) {
        if (index !in _state.value.queue.indices) return
        _state.value = _state.value.copy(currentIndex = index, error = null)
        loadAndPlayIndex(index)
    }

    @OptIn(UnstableApi::class)
    private fun loadAndPlayIndex(index: Int) {
        val track = _state.value.queue.getOrNull(index) ?: return
        _state.value = _state.value.copy(
            currentTrack = track,
            isBuffering = true,
            positionMs = 0L,
            durationMs = track.durationSec * 1000L,
            lyrics = emptyList(),
            lyricsLoading = true,
            error = null,
        )

        scope.launch(Dispatchers.IO) { store.recordPlayed(track) }
        loadLyrics(track)

        resolveJob?.cancel()
        resolveJob = scope.launch {
            val quality: TvAudioQuality = runCatching { store.settings.first().audioQuality }
                .getOrDefault(TvAudioQuality.MEDIUM)
            val resolved = StreamResolver.resolve(track.id, quality)
            resolved.onSuccess { stream ->
                withContext(Dispatchers.Main) {
                    val exo = ensurePlayer()
                    val dataSourceFactory = DefaultHttpDataSource.Factory()
                        .setUserAgent(stream.userAgent)
                        .setAllowCrossProtocolRedirects(true)
                    val source = ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(MediaItem.fromUri(stream.url))
                    exo.setMediaSource(source)
                    exo.prepare()
                    exo.play()
                    if (stream.durationMs > 0L) {
                        _state.value = _state.value.copy(durationMs = stream.durationMs)
                    }
                }
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    isBuffering = false,
                    isPlaying = false,
                    error = err.message ?: "Unable to load stream",
                )
            }
        }
    }

    private fun loadLyrics(track: TvTrack) {
        lyricsJob?.cancel()
        lyricsJob = scope.launch(Dispatchers.IO) {
            val raw = LrcLib.getLyrics(
                title = track.title,
                artist = track.artist,
                duration = if (track.durationSec > 0) track.durationSec else -1,
                album = track.albumTitle,
            ).getOrNull()
            val parsed = raw?.let(LrcParser::parse).orEmpty()
            if (_state.value.currentTrack?.id == track.id) {
                _state.value = _state.value.copy(lyrics = parsed, lyricsLoading = false)
            }
        }
    }

    fun togglePlayPause() {
        scope.launch(Dispatchers.Main) {
            val exo = player ?: return@launch
            if (exo.isPlaying) exo.pause() else exo.play()
        }
    }

    fun pause() {
        scope.launch(Dispatchers.Main) { player?.pause() }
    }

    fun seekBy(deltaMs: Long) {
        scope.launch(Dispatchers.Main) {
            val exo = player ?: return@launch
            val dur = exo.duration.takeIf { it > 0 } ?: _state.value.durationMs
            val target = (exo.currentPosition + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
            exo.seekTo(target)
            _state.value = _state.value.copy(positionMs = target)
        }
    }

    fun skipNext() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        val nextIdx = if (current.shuffleEnabled && current.queue.size > 1) {
            (current.queue.indices - current.currentIndex).random()
        } else {
            current.currentIndex + 1
        }
        if (nextIdx in current.queue.indices) {
            playQueueIndex(nextIdx)
        }
    }

    fun skipPrevious() {
        scope.launch(Dispatchers.Main) {
            val exo = player
            if (exo != null && exo.currentPosition > 4_000L) {
                exo.seekTo(0L)
                _state.value = _state.value.copy(positionMs = 0L)
                return@launch
            }
            val prevIdx = _state.value.currentIndex - 1
            if (prevIdx in _state.value.queue.indices) {
                playQueueIndex(prevIdx)
            }
        }
    }

    fun toggleShuffle() {
        _state.value = _state.value.copy(shuffleEnabled = !_state.value.shuffleEnabled)
    }

    fun toggleRepeatOne() {
        _state.value = _state.value.copy(repeatOne = !_state.value.repeatOne)
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.value = _state.value.copy(sleepRemainingMinutes = null)
            return
        }
        _state.value = _state.value.copy(sleepRemainingMinutes = minutes)
        sleepJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                _state.value = _state.value.copy(sleepRemainingMinutes = remaining.takeIf { it > 0 })
            }
            pause()
        }
    }

    fun release() {
        resolveJob?.cancel()
        lyricsJob?.cancel()
        sleepJob?.cancel()
        progressJob?.cancel()
        player?.release()
        player = null
    }
}
