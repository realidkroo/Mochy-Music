package com.mochyy.mochymusic.tv.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
    val isVideoMode: Boolean = false,
    val videoAspectRatio: Float = 16f / 9f,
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
    private var incomingPlayer: ExoPlayer? = null
    private var videoSurfaceView: SurfaceView? = null
    private var mediaSession: MediaSession? = null
    private var systemQueueJob: Job? = null
    private var radioJob: Job? = null
    private var resolveJob: Job? = null
    private var lyricsJob: Job? = null
    private var sleepJob: Job? = null
    private var progressJob: Job? = null
    private var settingsJob: Job? = null
    private var preloadJob: Job? = null
    private var crossfadeJob: Job? = null
    private var crossfadeSec: Int = 5
    private var preloadedTrackId: String? = null
    private var preloadedNextIndex: Int = -1
    private var preloadedStream: StreamResolver.ResolvedStream? = null
    private var crossfading: Boolean = false
    private var resolvingStream = false
    private var fallbackAttemptedTrackId: String? = null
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
                crossfadeSec = s.crossfadeSec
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
        exo.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT

        exo.addListener(object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    if (ratio in 0.25f..4.0f) {
                        _state.value = _state.value.copy(videoAspectRatio = ratio)
                    }
                }
            }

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
                val current = _state.value
                val track = current.currentTrack
                if (track != null && !current.isVideoMode && !track.isVideo && fallbackAttemptedTrackId != track.id && current.currentIndex in current.queue.indices) {
                    fallbackAttemptedTrackId = track.id
                    val wasMonochrome = current.streamSourceLabel?.startsWith("Monochrome", ignoreCase = true) == true
                    Log.w("TvPlayback", "Playback source error (${error.localizedMessage}); auto-retrying via ${if (wasMonochrome) "InnerTube" else "Monochrome"}")
                    loadAndPlayIndex(
                        index = current.currentIndex,
                        newSelection = false,
                        overrideForceMonochrome = !wasMonochrome,
                        overrideDisableMonochrome = wasMonochrome,
                    )
                    return
                }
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
        videoSurfaceView?.let { exo.setVideoSurfaceView(it) }
        startProgressLoop()
        return exo
    }

    fun attachVideoSurface(view: SurfaceView?) {
        videoSurfaceView = view
        player?.setVideoSurfaceView(view)
    }

    fun detachVideoSurface(view: SurfaceView) {
        if (videoSurfaceView === view) {
            videoSurfaceView = null
            player?.clearVideoSurfaceView(view)
        }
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
                    val pos = exo.currentPosition.coerceAtLeast(0L)
                    val dur = exo.duration.takeIf { it > 0 } ?: _state.value.durationMs
                    _state.value = _state.value.copy(
                        positionMs = pos,
                        positionUpdatedAtMs = System.currentTimeMillis(),
                        durationMs = dur,
                    )
                    maybeDriveAutoMix(pos, dur)
                }
                delay(250)
            }
        }
    }

    private fun cancelCrossfade(restoreVolume: Boolean = true) {
        preloadJob?.cancel()
        preloadJob = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        crossfading = false
        preloadedTrackId = null
        preloadedNextIndex = -1
        preloadedStream = null
        incomingPlayer?.release()
        incomingPlayer = null
        if (restoreVolume) player?.volume = 1f
    }

    private fun peekNextIndex(current: PlaybackUiState): Int {
        if (current.queue.isEmpty()) return -1
        return if (current.shuffleEnabled && current.queue.size > 1) {
            (current.queue.indices - current.currentIndex).firstOrNull() ?: -1
        } else {
            val next = current.currentIndex + 1
            if (next in current.queue.indices) next else -1
        }
    }

    private fun maybeDriveAutoMix(posMs: Long, durMs: Long) {
        val fadeSec = crossfadeSec
        if (fadeSec <= 0 || crossfading || resolvingStream) return
        val current = _state.value
        if (current.isVideoMode || current.repeatOne || durMs <= (fadeSec + 6) * 1000L) return
        val nextIdx = peekNextIndex(current)
        if (nextIdx !in current.queue.indices) return
        val nextTrack = current.queue[nextIdx]
        if (nextTrack.isVideo) return

        val remainingMs = durMs - posMs
        val fadeMs = fadeSec * 1000L

        if (remainingMs in (fadeMs + 500L)..(fadeMs + 7_000L) && preloadedTrackId != nextTrack.id && preloadJob?.isActive != true) {
            preloadedTrackId = nextTrack.id
            preloadedNextIndex = nextIdx
            preloadedStream = null
            preloadJob = scope.launch {
                val currentSettings = runCatching { store.settings.first() }.getOrNull()
                val quality = currentSettings?.audioQuality ?: TvAudioQuality.HIGH
                val autoMonochrome = (currentSettings?.preferMonochrome ?: true) &&
                    shouldPreferMonochromeForNetwork(quality)
                val res = StreamResolver.resolve(
                    videoId = nextTrack.id,
                    quality = quality,
                    hintIsVideo = false,
                    track = nextTrack,
                    preferMonochrome = autoMonochrome,
                )
                res.onSuccess { stream ->
                    if (!stream.isVideo && preloadedTrackId == nextTrack.id) {
                        preloadedStream = stream
                    }
                }
            }
        }

        val readyStream = preloadedStream
        if (remainingMs in 300L..fadeMs && readyStream != null && preloadedTrackId == nextTrack.id) {
            startAutoMixCrossfade(nextIdx, nextTrack, readyStream, remainingMs.coerceIn(1_500L, fadeMs))
        }
    }

    @OptIn(UnstableApi::class)
    private fun startAutoMixCrossfade(
        nextIndex: Int,
        nextTrack: TvTrack,
        stream: StreamResolver.ResolvedStream,
        durationMs: Long,
    ) {
        val outgoing = player ?: return
        crossfading = true
        preloadedStream = null
        preloadedTrackId = null

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(12_000, 24_000, 1_000, 2_000)
            .build()
        val incoming = ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                false,
            )
            .build()
        incomingPlayer = incoming

        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(stream.userAgent)
            .setAllowCrossProtocolRedirects(true)
            .apply {
                if (stream.requestHeaders.isNotEmpty()) setDefaultRequestProperties(stream.requestHeaders)
            }
        val mediaItem = MediaItem.Builder()
            .setUri(stream.url)
            .setMediaId(nextTrack.id)
            .build()
        val source = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)

        incoming.volume = 0f
        incoming.setMediaSource(source, 0L)
        incoming.prepare()
        incoming.play()

        crossfadeJob = scope.launch(Dispatchers.Main) {
            val steps = (durationMs / 50L).coerceAtLeast(10L).toInt()
            for (step in 1..steps) {
                val t = step.toFloat() / steps.toFloat()
                // Equal-power crossfade curve for seamless DJ-style AutoMix transition
                outgoing.volume = cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                incoming.volume = sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
                delay(50L)
            }
            incoming.volume = 1f
            outgoing.pause()

            // Hand off seamlessly to main player at incoming's exact position so MediaSession + AudioFX stay bound
            val handoffPos = incoming.currentPosition.coerceAtLeast(0L)
            incoming.release()
            incomingPlayer = null

            val metadata = MediaMetadata.Builder()
                .setTitle(nextTrack.title)
                .setArtist(nextTrack.artist)
                .setAlbumTitle(nextTrack.albumTitle)
                .apply { nextTrack.thumbnailUrl?.let { setArtworkUri(Uri.parse(it)) } }
                .build()
            val handoffItem = MediaItem.Builder()
                .setUri(stream.url)
                .setMediaId(nextTrack.id)
                .setMediaMetadata(metadata)
                .build()
            val handoffSource = ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(handoffItem)

            pendingHistory = nextTrack
            outgoing.volume = 1f
            outgoing.setMediaSource(handoffSource, handoffPos)
            outgoing.prepare()
            outgoing.play()

            crossfading = false
            _state.value = _state.value.copy(
                currentIndex = nextIndex,
                currentTrack = nextTrack,
                positionMs = handoffPos,
                positionUpdatedAtMs = System.currentTimeMillis(),
                durationMs = stream.durationMs.takeIf { it > 0L } ?: (nextTrack.durationSec * 1000L),
                formatBadge = stream.formatBadge,
                streamSourceLabel = stream.sourceLabel,
                isVideoMode = false,
                lyrics = emptyList(),
                lyricsLoading = true,
                lyricsOffsetMs = 0L,
                error = null,
            )
            loadLyrics(nextTrack, preferredSource = TvLyricSource.YOULY_PLUS, allowFallback = true)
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
                        .filter { if (!seed.isVideo) !it.isVideo else true }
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

    fun removeQueueIndex(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices || index == current.currentIndex) return
        val updated = current.queue.toMutableList().apply { removeAt(index) }
        val adjustedCurrent = if (index < current.currentIndex) current.currentIndex - 1 else current.currentIndex
        _state.value = current.copy(queue = updated, currentIndex = adjustedCurrent)
    }

    @OptIn(UnstableApi::class)
    private fun loadAndPlayIndex(
        index: Int,
        newSelection: Boolean,
        overrideForceMonochrome: Boolean = false,
        overrideDisableMonochrome: Boolean = false,
    ) {
        val current = _state.value
        val track = current.queue.getOrNull(index) ?: return
        cancelCrossfade(restoreVolume = true)
        if (newSelection) fallbackAttemptedTrackId = null
        resolveJob?.cancel()
        resolvingStream = true
        player?.pause()
        if (newSelection) pendingHistory = track
        val isVideoHint = track.isVideo
        if (isVideoHint) lyricsJob?.cancel()
        val needsLyrics = !isVideoHint && (newSelection || (current.lyrics.isEmpty() && !current.lyricsLoading))
        _state.value = current.copy(
            currentTrack = track,
            isBuffering = true,
            isPlaying = false,
            playWhenReady = true,
            positionMs = if (newSelection) 0L else current.positionMs,
            positionUpdatedAtMs = System.currentTimeMillis(),
            durationMs = if (newSelection) track.durationSec * 1000L else current.durationMs,
            lyrics = if (isVideoHint || newSelection) emptyList() else current.lyrics,
            lyricsLoading = if (isVideoHint) false else (needsLyrics || current.lyricsLoading),
            lyricsOffsetMs = if (newSelection) 0L else current.lyricsOffsetMs,
            formatBadge = null,
            streamSourceLabel = null,
            error = null,
            isVideoMode = isVideoHint,
        )

        if (needsLyrics) {
            val source = if (newSelection) TvLyricSource.YOULY_PLUS else current.lyricSource
            loadLyrics(track, preferredSource = source, allowFallback = true)
        }

        resolveJob = scope.launch {
            val currentSettings = runCatching { store.settings.first() }.getOrNull()
            val quality: TvAudioQuality = currentSettings?.audioQuality ?: TvAudioQuality.HIGH
            val maxVideoHeight = if (currentSettings?.lowPowerMode == true) 720 else 1080
            val autoMonochrome = !overrideDisableMonochrome &&
                (currentSettings?.preferMonochrome ?: true) &&
                shouldPreferMonochromeForNetwork(quality)
            val resolved = StreamResolver.resolve(
                videoId = track.id,
                quality = quality,
                hintIsVideo = isVideoHint,
                maxVideoHeight = maxVideoHeight,
                track = track,
                preferMonochrome = autoMonochrome,
                forceMonochrome = overrideForceMonochrome,
            )
            ensureActive()
            resolved.onSuccess { stream ->
                withContext(Dispatchers.Main) {
                    if (stream.isVideo) {
                        lyricsJob?.cancel()
                    }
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

                    val audioItem = MediaItem.Builder()
                        .setUri(stream.url)
                        .setMediaId(track.id)
                        .setMediaMetadata(metadata)
                        .build()

                    val sourceFactory = ProgressiveMediaSource.Factory(dataSourceFactory)
                    val audioSource = sourceFactory.createMediaSource(audioItem)
                    val source = if (stream.isVideo && !stream.videoUrl.isNullOrBlank()) {
                        val videoItem = MediaItem.Builder()
                            .setUri(stream.videoUrl)
                            .setMediaId("${track.id}_video")
                            .build()
                        val videoSource = sourceFactory.createMediaSource(videoItem)
                        MergingMediaSource(videoSource, audioSource)
                    } else {
                        audioSource
                    }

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
                        isVideoMode = stream.isVideo,
                        lyrics = if (stream.isVideo) emptyList() else _state.value.lyrics,
                        lyricsLoading = if (stream.isVideo) false else _state.value.lyricsLoading,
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

    private fun shouldPreferMonochromeForNetwork(quality: TvAudioQuality): Boolean {
        if (quality == TvAudioQuality.LOW) return false
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching true
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching false
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return@runCatching true
            val isUnmeteredWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            if (!isUnmeteredWifi) return@runCatching false
            val downKbps = caps.linkDownstreamBandwidthKbps
            // 5+ Mbps (or 0/unknown on older Android 9 TV Wi-Fi drivers) is ample for lossless FLAC
            downKbps <= 0 || downKbps >= 5_000
        }.getOrDefault(false)
    }

    fun selectLyricsSource(source: TvLyricSource) {
        val current = _state.value
        val track = current.currentTrack ?: return
        if (current.isVideoMode || track.isVideo) return
        _state.value = current.copy(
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

    private data class LyricQueryVariant(
        val title: String,
        val artist: String,
        val durationSec: Int,
        val album: String?,
        val id: String?,
    )

    private fun buildLyricQueryVariants(track: TvTrack): List<LyricQueryVariant> {
        val stripNoiseRegex = Regex(
            """\s*[\(\[](?:feat\.?|ft\.?|featuring|prod\.?|official\s+.*|audio|video|mv|m/v|lyric.*|remaster.*|ver\.?|version|korean\s+ver\.?|english\s+ver\.?)[^\)\]]*[\)\]]""",
            RegexOption.IGNORE_CASE,
        )
        val parenRegex = Regex("""[\(\[]([^\)\]]+)[\)\]]""")
        val hasHangul: (String) -> Boolean = { s -> s.any { it in '\uAC00'..'\uD7AF' || it in '\u3130'..'\u318F' } }
        val hasLatin: (String) -> Boolean = { s -> s.any { it in 'A'..'Z' || it in 'a'..'z' } }

        val rawTitle = track.title.trim()
        val rawArtist = track.artist.trim()
        val cleanTitle = stripNoiseRegex.replace(rawTitle, "").trim().ifBlank { rawTitle }
        val primaryArtist = rawArtist.substringBefore(",").substringBefore("&").substringBefore(" x ").trim().ifBlank { rawArtist }

        val titleCandidates = LinkedHashSet<String>()
        titleCandidates.add(rawTitle)
        titleCandidates.add(cleanTitle)
        // Bilingual Korean+English titles like "밤양갱 (Bam Yang Gang)" or "첫 만남은 계획대로 되지 않아 (plot twist)"
        val beforeParen = cleanTitle.substringBefore("(").substringBefore("[").trim()
        if (beforeParen.length >= 2) titleCandidates.add(beforeParen)
        parenRegex.findAll(cleanTitle).forEach { m ->
            val inside = m.groupValues[1].trim()
            if (inside.length >= 2 && !inside.contains("feat", ignoreCase = true) && !inside.contains("ver", ignoreCase = true)) {
                titleCandidates.add(inside)
            }
        }
        // Handle "English / 한국어" or "한국어 - English"
        if (cleanTitle.contains(" / ")) {
            cleanTitle.split(" / ").map { it.trim() }.filter { it.length >= 2 }.forEach { titleCandidates.add(it) }
        }

        val artistCandidates = LinkedHashSet<String>()
        artistCandidates.add(rawArtist)
        artistCandidates.add(primaryArtist)
        val artistBeforeParen = primaryArtist.substringBefore("(").substringBefore("[").trim()
        if (artistBeforeParen.length >= 2) artistCandidates.add(artistBeforeParen)
        parenRegex.findAll(primaryArtist).forEach { m ->
            val inside = m.groupValues[1].trim()
            if (inside.length >= 2) artistCandidates.add(inside)
        }
        // If mixed Hangul + Latin artist without parens (e.g. "아이유 IU"), also extract Latin-only & Hangul-only
        if (hasHangul(primaryArtist) && hasLatin(primaryArtist)) {
            val latinOnly = primaryArtist.replace(Regex("""[^\x20-\x7E]"""), " ").replace(Regex("""\s+"""), " ").trim()
            val hangulOnly = primaryArtist.replace(Regex("""[A-Za-z0-9()\[\]\-_,&]"""), " ").replace(Regex("""\s+"""), " ").trim()
            if (latinOnly.length >= 2) artistCandidates.add(latinOnly)
            if (hangulOnly.isNotEmpty()) artistCandidates.add(hangulOnly)
        }

        val variants = ArrayList<LyricQueryVariant>()
        val seen = HashSet<String>()
        fun addVariant(t: String, a: String, dur: Int, alb: String?, id: String?) {
            val key = "${t.lowercase()}|${a.lowercase()}|$dur|${alb.orEmpty()}"
            if (seen.add(key)) variants.add(LyricQueryVariant(t, a, dur, alb, id))
        }

        // 1. Exact metadata with track ID
        addVariant(rawTitle, rawArtist, if (track.durationSec > 0) track.durationSec else -1, track.albumTitle, track.id)
        // 2. Cleaned title + primary artist with relaxed album/duration (helps K-Pop tracks whose YT duration differs by 2-4s)
        addVariant(cleanTitle, primaryArtist, -1, null, track.id)
        // 3. Bilingual title/artist cross-variants (capped to keep network requests lean)
        for (t in titleCandidates.take(4)) {
            for (a in artistCandidates.take(3)) {
                addVariant(t, a, -1, null, null)
                if (variants.size >= 6) return variants
            }
        }
        return variants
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
            val variants = buildLyricQueryVariants(track)

            var bestLines: List<LyricLine> = emptyList()
            var bestSource: TvLyricSource = preferredSource
            var bestHasWordSync = false

            outer@ for (source in order) {
                when (source) {
                    TvLyricSource.YOULY_PLUS -> {
                        for (v in variants) {
                            val raw = YouLyPlus.getLyrics(
                                title = v.title,
                                artist = v.artist,
                                duration = v.durationSec,
                                album = v.album,
                                id = v.id,
                            ).getOrNull()
                            if (!raw.isNullOrBlank()) {
                                val parsed = LrcParser.parse(raw)
                                if (parsed.isNotEmpty()) {
                                    val wordSynced = parsed.any { it.words.isNotEmpty() }
                                    if (wordSynced) {
                                        bestLines = parsed
                                        bestSource = source
                                        bestHasWordSync = true
                                        break@outer
                                    } else if (bestLines.isEmpty()) {
                                        bestLines = parsed
                                        bestSource = source
                                    }
                                }
                            }
                        }
                        if (bestLines.isNotEmpty()) break@outer
                    }

                    TvLyricSource.LRCLIB -> {
                        for (v in variants.take(4)) {
                            val raw = LrcLib.getLyrics(
                                title = v.title,
                                artist = v.artist,
                                duration = v.durationSec,
                                album = v.album,
                            ).getOrNull()
                            if (!raw.isNullOrBlank()) {
                                val parsed = LrcParser.parse(raw)
                                if (parsed.isNotEmpty()) {
                                    val isSynced = parsed.first().timeMs >= 0L
                                    if (isSynced || bestLines.isEmpty()) {
                                        bestLines = parsed
                                        bestSource = source
                                        if (isSynced) break@outer
                                    }
                                }
                            }
                        }
                        if (bestLines.isNotEmpty()) break@outer
                    }

                    TvLyricSource.YOUTUBE_MUSIC -> {
                        val raw = runCatching {
                            val nextResult = YouTube.next(WatchEndpoint(videoId = track.id)).getOrNull()
                            val lyricsEndpoint = nextResult?.lyricsEndpoint ?: return@runCatching null
                            YouTube.lyrics(lyricsEndpoint).getOrNull()
                        }.getOrNull()
                        if (!raw.isNullOrBlank()) {
                            val parsed = LrcParser.parse(raw)
                            if (parsed.isNotEmpty() && bestLines.isEmpty()) {
                                bestLines = parsed
                                bestSource = source
                                break@outer
                            }
                        }
                    }
                }
            }

            val resolvedLines = bestLines
            val resolvedSource = if (bestHasWordSync || bestLines.isNotEmpty()) bestSource else preferredSource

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
            cancelCrossfade(restoreVolume = true)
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
        cancelCrossfade(restoreVolume = false)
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
