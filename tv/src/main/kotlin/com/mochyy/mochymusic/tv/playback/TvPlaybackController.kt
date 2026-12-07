package com.mochyy.mochymusic.tv.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.mochyy.mochymusic.tv.MainActivity
import com.mochyy.mochymusic.tv.data.LrcParser
import com.mochyy.mochymusic.tv.data.LyricLine
import com.mochyy.mochymusic.tv.data.TvAudioQuality
import com.mochyy.mochymusic.tv.data.TvLyricSource
import com.mochyy.mochymusic.tv.data.TvPlaybackSnapshot
import com.mochyy.mochymusic.tv.data.TvStore
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import com.music.lrclib.LrcLib
import com.music.youlyplus.YouLyPlus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

data class PlaybackUiState(
    val currentTrack: TvTrack? = null,
    val queue: List<TvTrack> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val positionUpdatedAtMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatOne: Boolean = false,
    val lyrics: List<LyricLine> = emptyList(),
    val lyricsLoading: Boolean = false,
    val lyricSource: TvLyricSource = TvLyricSource.YOULY_PLUS,
    val lyricsOffsetMs: Long = 0L,
    val formatBadge: String? = null,
    val streamSourceLabel: String? = null,
    val audioSessionId: Int = 0,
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

    private val audioFx = TvAudioEffectsEngine()
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var systemQueueJob: Job? = null
    private var radioJob: Job? = null
    private var resolveJob: Job? = null
    private var lyricsJob: Job? = null
    private var sleepJob: Job? = null
    private var progressJob: Job? = null
    private var settingsJob: Job? = null
    private var resolvingStream = false
    private var pendingHistory: TvTrack? = null

    private val snapshotJob = scope.launch(Dispatchers.Main) {
        val snapshot = try {
            store.readPlaybackSnapshot()
        } catch (error: IOException) {
            Log.w("TvPlayback", "Unable to read the playback snapshot", error)
            null
        }
        if (snapshot != null && _state.value.currentTrack == null) {
            pendingHistory = snapshot.currentTrack
            _state.value = _state.value.copy(
                queue = snapshot.queue,
                currentIndex = snapshot.currentIndex,
                currentTrack = snapshot.currentTrack,
                positionMs = snapshot.resumePosition(),
                durationMs = snapshot.durationMs,
                shuffleEnabled = snapshot.shuffleEnabled,
                repeatOne = snapshot.repeatOne,
            )
        }
        state.map {
            TvPlaybackSnapshot.capture(
                it.queue, it.currentIndex, it.positionMs, it.durationMs,
                it.isPlaying, it.shuffleEnabled, it.repeatOne,
            )
        }.filterNotNull().distinctUntilChanged().collect { snapshotToSave ->
            try {
                store.savePlaybackSnapshot(snapshotToSave)
            } catch (error: IOException) {
                Log.w("TvPlayback", "Unable to save the playback snapshot", error)
            }
        }
    }

    init {
        settingsJob = scope.launch(Dispatchers.Main) {
            store.settings.collectLatest { s ->
                audioFx.updateSettings(s.eqPreset, s.spatialAudio, s.loudnessBoost)
            }
        }
    }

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
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                audioFx.attachToSession(audioSessionId)
                _state.value = _state.value.copy(audioSessionId = audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (resolvingStream) return
                _state.value = _state.value.copy(
                    isPlaying = isPlaying,
                    positionMs = exo.currentPosition.coerceAtLeast(0L),
                    positionUpdatedAtMs = System.currentTimeMillis(),
                )
                if (isPlaying) {
                    val track = pendingHistory ?: return
                    if (exo.currentMediaItem?.mediaId != track.id) return
                    pendingHistory = null
                    scope.launch(Dispatchers.Main) {
                        try {
                            store.recordPlayed(track)
                        } catch (error: IOException) {
                            Log.w("TvPlayback", "Unable to record playback history", error)
                        }
                    }
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!resolvingStream) _state.value = _state.value.copy(playWhenReady = playWhenReady)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (resolvingStream) return
                _state.value = _state.value.copy(
                    positionMs = newPosition.positionMs.coerceAtLeast(0L),
                    positionUpdatedAtMs = System.currentTimeMillis(),
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (resolvingStream) return
                val sid = exo.audioSessionId
                if (sid > 0 && !audioFx.isAttached) {
                    audioFx.attachToSession(sid)
                }
                _state.value = _state.value.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = exo.duration.takeIf { it > 0 } ?: _state.value.durationMs,
                    audioSessionId = sid.takeIf { it > 0 } ?: _state.value.audioSessionId,
                )
                if (playbackState == Player.STATE_ENDED) {
                    val current = _state.value
                    when {
                        current.repeatOne -> {
                            exo.seekTo(0)
                            exo.play()
                        }
                        current.hasNextTrack() -> skipNext()
                        else -> exo.pause()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (resolvingStream) return
                _state.value = _state.value.copy(
                    isBuffering = false,
                    isPlaying = false,
                    playWhenReady = false,
                    error = error.localizedMessage ?: "Playback failed",
                )
            }
        })

        if (exo.audioSessionId > 0) {
            audioFx.attachToSession(exo.audioSessionId)
            _state.value = _state.value.copy(audioSessionId = exo.audioSessionId)
        }

        player = exo
        startProgressLoop()
        return exo
    }

    @OptIn(UnstableApi::class)
    fun systemSession(): MediaSession {
        mediaSession?.let { return it }
        val exo = ensurePlayer()
        val transport = object : ForwardingSimpleBasePlayer(exo) {
            override fun getState(): SimpleBasePlayer.State {
                val base = super.getState()
                val current = _state.value
                val commands = base.availableCommands.buildUpon()
                    .addIf(Player.COMMAND_SEEK_TO_NEXT, current.hasNextTrack() && exo.mediaItemCount > 0)
                    .addIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, current.hasNextTrack() && exo.mediaItemCount > 0)
                    .addIf(Player.COMMAND_SEEK_TO_PREVIOUS, exo.mediaItemCount > 0)
                    .addIf(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, current.currentIndex > 0 && exo.mediaItemCount > 0)
                    .build()
                return base.buildUpon().setAvailableCommands(commands).build()
            }

            override fun handleSeek(index: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> =
                when (seekCommand) {
                    Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                        skipNext()
                        Futures.immediateVoidFuture()
                    }
                    Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                        skipPrevious()
                        Futures.immediateVoidFuture()
                    }
                    else -> super.handleSeek(index, positionMs, seekCommand)
                }

            override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
                when {
                    resolvingStream -> _state.value = _state.value.copy(playWhenReady = playWhenReady)
                    playWhenReady && _state.value.error != null -> retryCurrentTrack()
                    playWhenReady && exo.playbackState == Player.STATE_ENDED -> {
                        exo.seekTo(0L)
                        exo.play()
                    }
                    else -> return super.handleSetPlayWhenReady(playWhenReady)
                }
                return Futures.immediateVoidFuture()
            }

            fun refreshQueueCommands() = invalidateState()
        }
        systemQueueJob = scope.launch(Dispatchers.Main) {
            state.map { it.hasNextTrack() to (it.currentIndex > 0) }
                .distinctUntilChanged()
                .collect { transport.refreshQueueCommands() }
        }
        val openPlayer = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_NOW_PLAYING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return MediaSession.Builder(context, transport)
            .setId("mochy_tv_session")
            .setSessionActivity(openPlayer)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    if (!controller.isTrusted && controller.packageName != context.packageName) {
                        return MediaSession.ConnectionResult.reject()
                    }
                    val commands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_SET_MEDIA_ITEM)
                        .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailablePlayerCommands(commands)
                        .build()
                }
            })
            .build()
            .also { mediaSession = it }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (true) {
                val exo = player
                if (exo != null && exo.isPlaying) {
                    _state.value = _state.value.copy(
                        positionMs = exo.currentPosition.coerceAtLeast(0L),
                        positionUpdatedAtMs = System.currentTimeMillis(),
                        durationMs = exo.duration.takeIf { it > 0 } ?: _state.value.durationMs,
                    )
                }
                delay(250)
            }
        }
    }

    fun playTracks(tracks: List<TvTrack>, startIndex: Int = 0, fetchRadioIfSingle: Boolean = true) {
        if (tracks.isEmpty()) return
        radioJob?.cancel()
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        _state.value = _state.value.copy(
            queue = tracks,
            currentIndex = index,
            error = null,
        )
        loadAndPlayIndex(index, newSelection = true)

        if (fetchRadioIfSingle && tracks.size == 1) {
            val seed = tracks[0]
            radioJob = scope.launch(Dispatchers.Main) {
                val radio = withContext(Dispatchers.IO) {
                    YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()
                        ?.items.orEmpty()
                        .map { it.toTvTrack() }
                        .filterNot { it.id == seed.id }
                        .take(24)
                }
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
        loadAndPlayIndex(index, newSelection = true)
    }

    @OptIn(UnstableApi::class)
    private fun loadAndPlayIndex(index: Int, newSelection: Boolean) {
        val current = _state.value
        val track = current.queue.getOrNull(index) ?: return
        resolveJob?.cancel()
        resolvingStream = true
        player?.pause()
        if (newSelection) pendingHistory = track
        val needsLyrics = newSelection || (current.lyrics.isEmpty() && !current.lyricsLoading)
        _state.value = current.copy(
            currentTrack = track,
            isBuffering = true,
            isPlaying = false,
            playWhenReady = true,
            positionMs = if (newSelection) 0L else current.positionMs,
            positionUpdatedAtMs = System.currentTimeMillis(),
            durationMs = if (newSelection) track.durationSec * 1000L else current.durationMs,
            lyrics = if (newSelection) emptyList() else current.lyrics,
            lyricsLoading = needsLyrics || current.lyricsLoading,
            lyricsOffsetMs = if (newSelection) 0L else current.lyricsOffsetMs,
            formatBadge = null,
            streamSourceLabel = null,
            error = null,
        )

        if (needsLyrics) {
            val source = if (newSelection) TvLyricSource.YOULY_PLUS else current.lyricSource
            loadLyrics(track, preferredSource = source, allowFallback = true)
        }

        resolveJob = scope.launch {
            val quality: TvAudioQuality = runCatching { store.settings.first().audioQuality }
                .getOrDefault(TvAudioQuality.HIGH)
            val resolved = StreamResolver.resolve(track.id, quality)
            ensureActive()
            resolved.onSuccess { stream ->
                withContext(Dispatchers.Main) {
                    val exo = ensurePlayer()
                    val dataSourceFactory = DefaultHttpDataSource.Factory()
                        .setUserAgent(stream.userAgent)
                        .setAllowCrossProtocolRedirects(true)
                        .apply {
                            if (stream.requestHeaders.isNotEmpty()) {
                                setDefaultRequestProperties(stream.requestHeaders)
                            }
                        }

                    val metadata = MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.albumTitle)
                        .apply {
                            track.thumbnailUrl?.let { setArtworkUri(Uri.parse(it)) }
                        }
                        .build()

                    val mediaItem = MediaItem.Builder()
                        .setUri(stream.url)
                        .setMediaId(track.id)
                        .setMediaMetadata(metadata)
                        .build()

                    val source = ProgressiveMediaSource.Factory(dataSourceFactory)
                        .createMediaSource(mediaItem)
                    val selected = _state.value
                    val resumeAt = selected.positionMs.takeIf {
                        stream.durationMs <= 0L || it < stream.durationMs
                    } ?: 0L
                    resolvingStream = false
                    exo.setMediaSource(source, resumeAt)
                    exo.prepare()
                    if (selected.playWhenReady) exo.play()

                    _state.value = _state.value.copy(
                        durationMs = stream.durationMs.takeIf { it > 0L } ?: _state.value.durationMs,
                        formatBadge = stream.formatBadge,
                        streamSourceLabel = stream.sourceLabel,
                    )
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    player?.clearMediaItems()
                    resolvingStream = false
                    _state.value = _state.value.copy(
                        isBuffering = false,
                        isPlaying = false,
                        playWhenReady = false,
                        error = err.message ?: "Unable to load stream",
                    )
                }
            }
        }
    }

    fun selectLyricsSource(source: TvLyricSource) {
        val track = _state.value.currentTrack ?: return
        _state.value = _state.value.copy(
            lyricSource = source,
            lyrics = emptyList(),
            lyricsLoading = true,
        )
        loadLyrics(track, preferredSource = source, allowFallback = false)
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val next = (_state.value.lyricsOffsetMs + deltaMs).coerceIn(-5_000L, 5_000L)
        _state.value = _state.value.copy(lyricsOffsetMs = next)
    }

    fun resetLyricsOffset() {
        _state.value = _state.value.copy(lyricsOffsetMs = 0L)
    }

    private fun loadLyrics(
        track: TvTrack,
        preferredSource: TvLyricSource = TvLyricSource.YOULY_PLUS,
        allowFallback: Boolean = true,
    ) {
        lyricsJob?.cancel()
        lyricsJob = scope.launch(Dispatchers.IO) {
            val order = if (allowFallback) {
                listOf(preferredSource) + TvLyricSource.entries.filterNot { it == preferredSource }
            } else {
                listOf(preferredSource)
            }

            var resolvedLines: List<LyricLine> = emptyList()
            var resolvedSource: TvLyricSource = preferredSource

            for (source in order) {
                val raw = when (source) {
                    TvLyricSource.YOULY_PLUS -> YouLyPlus.getLyrics(
                        title = track.title,
                        artist = track.artist,
                        duration = if (track.durationSec > 0) track.durationSec else -1,
                        album = track.albumTitle,
                        id = track.id,
                    ).getOrNull()

                    TvLyricSource.LRCLIB -> LrcLib.getLyrics(
                        title = track.title,
                        artist = track.artist,
                        duration = if (track.durationSec > 0) track.durationSec else -1,
                        album = track.albumTitle,
                    ).getOrNull()

                    TvLyricSource.YOUTUBE_MUSIC -> runCatching {
                        val nextResult = YouTube.next(WatchEndpoint(videoId = track.id)).getOrNull()
                        val lyricsEndpoint = nextResult?.lyricsEndpoint ?: return@runCatching null
                        YouTube.lyrics(lyricsEndpoint).getOrNull()
                    }.getOrNull()
                }

                if (!raw.isNullOrBlank()) {
                    val parsed = LrcParser.parse(raw)
                    if (parsed.isNotEmpty()) {
                        resolvedLines = parsed
                        resolvedSource = source
                        break
                    }
                }
            }

            withContext(Dispatchers.Main) {
                if (_state.value.currentTrack?.id == track.id) {
                    _state.value = _state.value.copy(
                        lyrics = resolvedLines,
                        lyricSource = resolvedSource,
                        lyricsLoading = false,
                    )
                }
            }
        }
    }

    fun togglePlayPause() {
        scope.launch(Dispatchers.Main) {
            val exo = player
            val current = _state.value
            when {
                resolvingStream -> _state.value = current.copy(playWhenReady = !current.playWhenReady)
                current.error != null || exo == null || exo.mediaItemCount == 0 -> retryCurrentTrack()
                exo.playbackState == Player.STATE_ENDED -> {
                    exo.seekTo(0L)
                    exo.play()
                }
                exo.playWhenReady -> exo.pause()
                else -> exo.play()
            }
        }
    }

    fun retryCurrentTrack() {
        if (!resolvingStream) loadAndPlayIndex(_state.value.currentIndex, newSelection = false)
    }

    fun pause() {
        scope.launch(Dispatchers.Main) {
            if (resolvingStream) _state.value = _state.value.copy(playWhenReady = false) else player?.pause()
        }
    }

    fun seekTo(targetMs: Long) {
        scope.launch(Dispatchers.Main) {
            updatePlaybackPosition(targetMs)
        }
    }

    fun seekBy(deltaMs: Long) {
        scope.launch(Dispatchers.Main) {
            val position = activePlayer()?.currentPosition ?: _state.value.positionMs
            updatePlaybackPosition(position + deltaMs)
        }
    }

    private fun activePlayer(): ExoPlayer? =
        player?.takeIf { !resolvingStream && it.currentMediaItem != null }

    private fun updatePlaybackPosition(targetMs: Long) {
        val exo = activePlayer()
        val duration = exo?.duration?.takeIf { it > 0 } ?: _state.value.durationMs
        val target = targetMs.coerceIn(0L, duration.coerceAtLeast(0L))
        exo?.seekTo(target)
        _state.value = _state.value.copy(positionMs = target, positionUpdatedAtMs = System.currentTimeMillis())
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
            val position = activePlayer()?.currentPosition ?: _state.value.positionMs
            if (position > 4_000L) {
                updatePlaybackPosition(0L)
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
        sleepJob = scope.launch(Dispatchers.Main) {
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
        snapshotJob.cancel()
        radioJob?.cancel()
        systemQueueJob?.cancel()
        resolveJob?.cancel()
        lyricsJob?.cancel()
        sleepJob?.cancel()
        progressJob?.cancel()
        settingsJob?.cancel()
        audioFx.release()
        runCatching { mediaSession?.release() }
        mediaSession = null
        player?.release()
        player = null
    }
}

private fun PlaybackUiState.hasNextTrack(): Boolean =
    currentIndex + 1 in queue.indices || (shuffleEnabled && queue.size > 1)
