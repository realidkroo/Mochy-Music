// keeping this phone's player in step with the room: the host's player drives it, every guest's follows the room's clock

package com.mochyy.mochymusic.together

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.link.LinkPlayer
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.social.SharedTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sign

internal class TogetherPlayback(private val together: Together, private val scope: CoroutineScope) {
    private var connection: PlayerConnection? = null
    private var listener: Player.Listener? = null
    // the service's player the listener sits on right now; it changes under us on every swap
    private var listenedPlayer: Player? = null
    private var playerJob: Job? = null
    private var attachJob: Job? = null
    private var driftJob: Job? = null
    private var heartbeatJob: Job? = null
    private var startJob: Job? = null
    private var readyJob: Job? = null
    private var barrierWatchdogJob: Job? = null
    // suppresses echo play/pause/seek events right after the room moved the player
    private var quietUntil = 0L
    private var sentNextId: String? = null
    private var lastHostMediaId: String? = null
    private var hostPausedForBarrier = false
    private var loadingTrackId: String? = null
    private var loadingStartedAt = 0L
    private var pendingWelcome: RoomPlayState? = null
    // suggestions already queued; the server resends the rest of the list after each unsuggest
    private val takenSuggestions = mutableSetOf<String>()
    private var latency = OutputLatency()

    private val isHost get() = together.room.value?.isHost == true
    private val state get() = together.room.value?.state

    fun attach() {
        val current = LinkPlayer.current()
        if (current != null && connection === current) return
        if (current != null) {
            bindConnection(current)
            return
        }
        // if the room opened before music service bound, keep watching briefly until the player connects
        if (attachJob?.isActive == true) return
        attachJob = scope.launch {
            while (isActive && together.room.value != null) {
                val found = LinkPlayer.current()
                if (found != null) {
                    bindConnection(found)
                    pendingWelcome?.let {
                        pendingWelcome = null
                        onWelcome(it)
                    }
                    return@launch
                }
                delay(250)
            }
        }
    }

    private fun bindConnection(conn: PlayerConnection) {
        if (connection === conn) return
        unlisten()
        attachJob?.cancel()
        connection = conn
        latency = OutputLatency(conn.service)
        conn.service.roomMode.value = true
        conn.service.roomGuestMode.value = !isHost
        val player = { conn.player }
        val roomListener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (isHost && mediaItem != null) {
                    val sameItem = mediaItem.mediaId == lastHostMediaId
                    // ignore queue reorders that leave the same track playing; always sync real song picks and skips
                    if (!sameItem || reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                        hostSongChanged(mediaItem, fromTransition = true)
                    }
                }
                sendNextUp()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!isHost || isQuiet()) return
                if (state?.track == null && playWhenReady) {
                    player().currentMediaItem?.let { hostSongChanged(it, fromTransition = false) }
                    return
                }
                if (state?.waiting == false) sendState()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isHost || isQuiet()) return
                if (state?.track == null && isPlaying) {
                    player().currentMediaItem?.let { hostSongChanged(it, fromTransition = false) }
                    return
                }
                if (state?.waiting == false) sendState()
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (isHost && !isQuiet() && reason == Player.DISCONTINUITY_REASON_SEEK && state?.waiting == false) {
                    sendState()
                }
            }
        }
        listener = roomListener

        // a crossfade, a gapless handoff or a move onto a song's better copy swaps the service's player, and the room has to follow it or the host's skips never reach anyone
        playerJob?.cancel()
        playerJob = scope.launch {
            conn.service.playerFlow.collect { published ->
                val next = published ?: runCatching { conn.player }.getOrNull() ?: return@collect
                if (next === listenedPlayer) return@collect
                listenedPlayer?.removeListener(roomListener)
                next.addListener(roomListener)
                val swapped = listenedPlayer != null
                listenedPlayer = next
                // a crossfade lands on the next song before we listen to its player, so its song change is told here
                val item = next.currentMediaItem
                if (swapped && isHost && item != null && item.mediaId != lastHostMediaId) {
                    hostSongChanged(item, fromTransition = false)
                }
                sendNextUp()
            }
        }

        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HeartbeatMs)
                if (isHost && player().isPlaying && state?.waiting == false) sendState()
            }
        }
        driftJob?.cancel()
        driftJob = scope.launch {
            while (isActive) {
                delay(DriftCheckMs)
                if (!isHost) followRoom()
            }
        }
    }

    // off whichever player the room was listening to, the swapped-in one included
    private fun unlisten() {
        playerJob?.cancel()
        listener?.let { listenedPlayer?.removeListener(it) }
        listenedPlayer = null
        listener = null
    }

    fun detach() {
        attachJob?.cancel()
        unlisten()
        val conn = connection
        if (conn != null) {
            conn.service.roomSpeedNudge.value = 1f
            conn.service.roomMode.value = false
            conn.service.roomGuestMode.value = false
        }
        listOf(driftJob, heartbeatJob, startJob, readyJob, barrierWatchdogJob).forEach { it?.cancel() }
        connection = null
        sentNextId = null
        lastHostMediaId = null
        hostPausedForBarrier = false
        loadingTrackId = null
        loadingStartedAt = 0L
        pendingWelcome = null
        takenSuggestions.clear()
    }

    fun syncRole(host: Boolean) {
        val conn = connection ?: return
        conn.service.roomGuestMode.value = !host
        if (host) conn.service.roomSpeedNudge.value = 1f
    }

    // joining a room that's already playing: load its song where it is now and go
    fun onWelcome(roomState: RoomPlayState) {
        val conn = connection
        if (conn == null) {
            pendingWelcome = roomState
            attach()
            return
        }
        conn.service.roomGuestMode.value = !isHost
        if (isHost) {
            val currentItem = conn.player.currentMediaItem
            if (roomState.track == null && currentItem != null) {
                hostSongChanged(currentItem, fromTransition = false)
            } else {
                lastHostMediaId = roomState.track?.yt ?: currentItem?.mediaId
            }
            return
        }
        val track = roomState.track ?: return
        if (roomState.waiting) {
            if (load(track, roomState.positionMs, playWhenReady = false)) {
                waitReadyThenSend(roomState.rev, expectedMediaId = track.yt)
            }
        } else {
            val pos = if (roomState.playing) expectedPosition(roomState) ?: roomState.positionMs else roomState.positionMs
            load(track, pos, playWhenReady = roomState.playing)
        }
    }

    fun onLoad(rev: Int, track: SharedTrack, positionMs: Long) {
        val conn = connection ?: run {
            attach()
            return
        }
        startJob?.cancel()
        readyJob?.cancel()
        if (isHost) {
            waitReadyThenSend(rev, expectedMediaId = track.yt)
            return
        }
        if (load(track, positionMs, playWhenReady = false)) {
            waitReadyThenSend(rev, expectedMediaId = track.yt)
        } else {
            quiet()
            conn.player.pause()
        }
    }

    // every phone presses play at one server moment; a phone that's late jumps ahead by however late it is
    fun onStart(rev: Int, atServerMs: Long, positionMs: Long) {
        barrierWatchdogJob?.cancel()
        if (connection == null) return
        startJob?.cancel()
        startJob = scope.launch {
            val localAt = together.clock.localAt(atServerMs)
            if (localAt != null) {
                val waitMs = (localAt - SystemClock.elapsedRealtime()).coerceIn(0L, MaxStartLeadWaitMs)
                if (waitMs > 0) delay(waitMs)
            }
            if (state?.rev != rev) return@launch
            val currentPlayer = { connection?.player }

            // host playing solo wasn't paused for guests, so leave smooth playback undisturbed
            if (isHost && !hostPausedForBarrier) {
                val p = currentPlayer() ?: return@launch
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                if (!p.playWhenReady) {
                    quiet()
                    p.play()
                }
                return@launch
            }
            hostPausedForBarrier = false

            // wait briefly if guest's async playQueue hasn't swapped to the target song yet
            val roomTrack = state?.track
            val wantedId = roomTrack?.yt
            if (!isHost && wantedId != null && currentPlayer()?.currentMediaItem?.mediaId != wantedId) {
                val until = SystemClock.elapsedRealtime() + 3_000L
                while (currentPlayer()?.currentMediaItem?.mediaId != wantedId && SystemClock.elapsedRealtime() < until) {
                    delay(40)
                }
                if (state?.rev != rev) return@launch
            }
            val p = currentPlayer() ?: return@launch
            val late = together.clock.serverNow()?.let { it - atServerMs } ?: 0L
            val rawTarget = positionMs + max(0L, late) + if (isHost) 0L else latency.ms()
            if (!isHost && wantedId != null && p.currentMediaItem?.mediaId != wantedId) {
                // never press play on a stale track: trigger a guarded reload of the room's track instead
                val inFlight = loadingTrackId == wantedId && (SystemClock.elapsedRealtime() - loadingStartedAt) < ReloadGuardMs
                if (!inFlight) load(roomTrack, rawTarget, playWhenReady = true)
                return@launch
            }
            loadingTrackId = null
            quiet()
            val target = clampRoomPosition(rawTarget, p.duration, roomTrack?.durationMs)
            if (abs(p.currentPosition - target) > SeekToleranceMs) {
                p.seekTo(target)
            }
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    fun onState(roomState: RoomPlayState) {
        if (isHost) return
        val player = connection?.player ?: return
        if (!roomState.playing && !roomState.waiting) {
            val track = roomState.track
            val targetId = track?.yt
            if (targetId != null && player.currentMediaItem?.mediaId != targetId) {
                val inFlight = loadingTrackId == targetId && (SystemClock.elapsedRealtime() - loadingStartedAt) < ReloadGuardMs
                if (!inFlight) load(track, roomState.positionMs, playWhenReady = false)
                return
            }
            quiet()
            player.pause()
            val targetPos = clampRoomPosition(roomState.positionMs, player.duration, track?.durationMs)
            if (abs(player.currentPosition - targetPos) > 200) player.seekTo(targetPos)
        } else {
            followRoom()
        }
    }

    fun onNext(track: SharedTrack?) {
        // guests warm the next song while this one plays, so the switch doesn't wait on the network
        val id = track?.yt ?: return
        if (!isHost) connection?.service?.preloader?.preloadForRoom(id)
    }

    // clears guest drift nudging when host control is transferred to this phone
    fun onBecameHost() {
        val conn = connection ?: return
        conn.service.roomGuestMode.value = false
        conn.service.roomSpeedNudge.value = 1f
        sentNextId = null
        loadingTrackId = null
        lastHostMediaId = state?.track?.yt ?: conn.player.currentMediaItem?.mediaId
        sendNextUp()
        val item = conn.player.currentMediaItem
        if (state?.track == null && item != null) {
            hostSongChanged(item, fromTransition = false)
        } else if (state?.waiting == false) {
            sendState()
        }
        val queued = together.room.value?.suggestions.orEmpty()
        if (queued.isNotEmpty()) takeSuggestions(queued)
    }

    // the host puts guests' suggestions after the current song, then clears them from the room's list
    fun takeSuggestions(items: List<RoomSuggestion>) {
        val conn = connection ?: return
        for (item in items.asReversed()) {
            if (!takenSuggestions.add(item.id)) continue
            mediaItemOf(item.track)?.let { conn.playNext(listOf(it)) }
            together.send(buildJsonObject {
                put("t", "unsuggest")
                put("id", item.id)
            })
        }
    }

    private fun hostSongChanged(mediaItem: MediaItem, fromTransition: Boolean) {
        val conn = connection ?: return
        val track = trackOf(mediaItem, conn.mediaMetadata.value) ?: return together.problem(RoomProblem.CantPlay)
        startJob?.cancel()
        readyJob?.cancel()
        barrierWatchdogJob?.cancel()
        lastHostMediaId = mediaItem.mediaId

        val player = conn.player
        val positionMs = if (fromTransition) 0L else player.currentPosition.coerceAtLeast(0L)
        val hasGuests = (together.room.value?.listening ?: 1) > 1
        val shouldPause = hasGuests && (player.isPlaying || player.playWhenReady)
        hostPausedForBarrier = shouldPause

        if (shouldPause) {
            quiet()
            // pause briefly only when other listeners are in the room so everyone starts together
            player.pause()
            // safety net so a dropped barrier packet can never leave the host stuck paused
            barrierWatchdogJob = scope.launch {
                delay(BarrierWatchdogMs)
                if (hostPausedForBarrier && isHost) {
                    hostPausedForBarrier = false
                    quiet()
                    val active = connection?.player ?: return@launch
                    if (active.playbackState == Player.STATE_IDLE) active.prepare()
                    active.play()
                }
            }
        }
        together.send(buildJsonObject {
            put("t", "play")
            put("positionMs", positionMs)
            put("track", together.json.encodeToJsonElement(SharedTrack.serializer(), track))
        })
    }

    private fun sendState() {
        val player = connection?.player ?: return
        val roomState = state ?: return
        together.send(buildJsonObject {
            put("t", "state")
            put("rev", roomState.rev)
            put("positionMs", player.currentPosition.coerceAtLeast(0L))
            put("playing", player.playbackState != Player.STATE_ENDED && (player.isPlaying || player.playWhenReady))
            put("speed", player.playbackParameters.speed / (connection?.service?.roomSpeedNudge?.value ?: 1f))
        })
    }

    private fun sendNextUp() {
        if (!isHost) return
        val player = connection?.player ?: return
        val next = player.nextMediaItemIndex.takeIf { it != androidx.media3.common.C.INDEX_UNSET }?.let(player::getMediaItemAt) ?: return
        if (next.mediaId == sentNextId) return
        sentNextId = next.mediaId
        val track = SharedTrack(
            yt = next.mediaId.takeIf(::isShareableTrackId),
            title = next.mediaMetadata.title?.toString() ?: return,
            artists = listOfNotNull(next.mediaMetadata.artist?.toString()),
        )
        together.send(buildJsonObject {
            put("t", "next")
            put("track", together.json.encodeToJsonElement(SharedTrack.serializer(), track))
        })
    }

    // the drift check: under 50 ms leave it, under 750 ms ease the speed a touch, past that jump
    private fun followRoom() {
        val conn = connection ?: return
        val player = conn.player
        val roomState = state ?: return
        val nudge = conn.service.roomSpeedNudge
        val track = roomState.track
        if (!roomState.playing || roomState.waiting || track == null) {
            nudge.value = 1f
            return
        }
        val expected = expectedPosition(roomState) ?: roomState.positionMs
        val targetId = track.yt
        if (targetId != null && player.currentMediaItem?.mediaId != targetId) {
            // do not cancel an already in-flight load for this exact track on every 500ms tick
            val inFlight = loadingTrackId == targetId && (SystemClock.elapsedRealtime() - loadingStartedAt) < ReloadGuardMs
            if (!inFlight) {
                load(track, expected, playWhenReady = true)
            }
            return
        }
        loadingTrackId = null
        val desiredPos = clampRoomPosition(expected + latency.ms(), player.duration, track.durationMs)
        if (player.playbackState == Player.STATE_ENDED) {
            val dur = player.duration.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0L }
            // if the room's clock is already at the end of this track, rest here until the host moves on
            if (dur != null && expected >= dur - EndHoldWindowMs) {
                nudge.value = 1f
                return
            }
            quiet()
            player.seekTo(desiredPos)
            player.play()
            nudge.value = 1f
            return
        }
        if (player.playbackState == Player.STATE_IDLE) {
            quiet()
            player.prepare()
        }
        if (!player.playWhenReady) {
            quiet()
            player.play()
        }
        if (player.playbackState != Player.STATE_READY) {
            nudge.value = 1f
            return
        }
        val drift = desiredPos - player.currentPosition
        nudge.value = when {
            abs(drift) < SettledMs -> 1f
            abs(drift) < SeekPastMs -> 1f + sign(drift.toFloat()) * min(abs(drift) / 20_000f, MaxNudge)
            else -> {
                quiet()
                player.seekTo(desiredPos)
                1f
            }
        }
    }

    private fun expectedPosition(roomState: RoomPlayState): Long? {
        val now = together.clock.serverNow() ?: return null
        return roomState.positionMs + ((now - roomState.at) * roomState.speed).roundToLong().coerceAtLeast(0)
    }

    // a guest loads the room's song; false when this phone can't play it
    private fun load(track: SharedTrack, positionMs: Long, playWhenReady: Boolean): Boolean {
        val conn = connection ?: return false
        val item = mediaItemOf(track) ?: run {
            together.problem(RoomProblem.CantPlay)
            return false
        }
        val clampedPos = clampRoomPosition(positionMs, androidx.media3.common.C.TIME_UNSET, track.durationMs)
        loadingTrackId = track.yt
        loadingStartedAt = SystemClock.elapsedRealtime()
        quiet()
        conn.service.playQueue(
            ListQueue(items = listOf(item), position = clampedPos, exactHandoff = true, disableShuffle = true),
            playWhenReady = playWhenReady,
        )
        return true
    }

    private fun waitReadyThenSend(rev: Int, expectedMediaId: String?) {
        if (connection == null) return
        readyJob?.cancel()
        readyJob = scope.launch {
            connection?.player?.let { if (it.playbackState == Player.STATE_IDLE) it.prepare() }
            // wait for the actual new song to be loaded and ready so we never trigger off the old song's state
            val until = SystemClock.elapsedRealtime() + ReadyWaitMs
            while (SystemClock.elapsedRealtime() < until) {
                val p = connection?.player
                val idMatches = expectedMediaId == null || p?.currentMediaItem?.mediaId == expectedMediaId
                val stateReady = p?.playbackState == Player.STATE_READY
                if (idMatches && stateReady) break
                delay(50)
            }
            if (state?.rev == rev) {
                together.send(buildJsonObject {
                    put("t", "ready")
                    put("rev", rev)
                })
            }
        }
    }

    private fun quiet() {
        quietUntil = SystemClock.elapsedRealtime() + QuietMs
    }

    private fun isQuiet() = SystemClock.elapsedRealtime() < quietUntil

    private fun mediaItemOf(track: SharedTrack): MediaItem? {
        val id = track.yt ?: return null
        return MediaMetadata(
            id = id,
            title = track.title,
            artists = track.artists.map { MediaMetadata.Artist(id = null, name = it) },
            duration = ((track.durationMs ?: 0) / 1000).toInt().takeIf { it > 0 } ?: -1,
            thumbnailUrl = track.thumb,
        ).toMediaItem()
    }

    // reads directly from the transitioning media item so skipping never sends stale metadata
    private fun trackOf(mediaItem: MediaItem, fallbackMeta: MediaMetadata?): SharedTrack? {
        val tagMeta = (mediaItem.localConfiguration?.tag as? MediaMetadata)
            ?: fallbackMeta?.takeIf { it.id == mediaItem.mediaId }
        if (tagMeta != null) {
            return SharedTrack(
                yt = tagMeta.id.takeIf(::isShareableTrackId),
                title = tagMeta.title,
                artists = tagMeta.artists.map { it.name },
                album = tagMeta.album?.title,
                durationMs = tagMeta.duration.takeIf { it > 0 }?.let { it * 1000L },
                thumb = tagMeta.thumbnailUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            )
        }
        val mm = mediaItem.mediaMetadata
        val title = mm.title?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val artist = mm.artist?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val thumb = (mm.extras?.getString("artwork_uri") ?: mm.artworkUri?.toString())
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        return SharedTrack(
            yt = mediaItem.mediaId.takeIf(::isShareableTrackId),
            title = title,
            artists = listOfNotNull(artist),
            album = mm.albumTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() },
            durationMs = null,
            thumb = thumb,
        )
    }

    private fun isShareableTrackId(id: String): Boolean =
        YouTubeId.matches(id) || id.startsWith("svc:navidrome:")

    private companion object {
        const val HeartbeatMs = 20_000L
        const val DriftCheckMs = 500L
        const val QuietMs = 1_000L
        const val SettledMs = 50L
        const val SeekToleranceMs = 80L
        const val SeekPastMs = 750L
        const val MaxNudge = 0.015f
        const val ReadyWaitMs = 5_500L
        const val ReloadGuardMs = 6_000L
        const val MaxStartLeadWaitMs = 2_500L
        const val BarrierWatchdogMs = 7_500L
        const val EndHoldWindowMs = 1_500L
        const val EndMarginMs = 250L
        val YouTubeId = Regex("^[A-Za-z0-9_-]{11}$")
    }
}

/** Keeps a room seek position inside [0, duration - 250ms] so an overshot clock never bounces a guest straight into EOS. */
internal fun clampRoomPosition(positionMs: Long, playerDurationMs: Long, trackDurationMs: Long?): Long {
    val safePos = positionMs.coerceAtLeast(0L)
    val duration = playerDurationMs.takeIf { it != androidx.media3.common.C.TIME_UNSET && it > 0L }
        ?: trackDurationMs?.takeIf { it > 0L }
        ?: return safePos
    return safePos.coerceAtMost((duration - 250L).coerceAtLeast(0L))
}

// how long the sound takes from the player to your ears; bluetooth adds a lot, wired and speaker very little
internal class OutputLatency(context: Context? = null) {
    private val audio = context?.getSystemService(AudioManager::class.java)
    private var checkedAt = 0L
    private var cached = 0L

    fun ms(): Long {
        val now = SystemClock.elapsedRealtime()
        if (now - checkedAt > 10_000) {
            checkedAt = now
            val wireless = audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
            } == true
            cached = if (wireless) BluetoothMs else WiredMs
        }
        return cached
    }

    private companion object {
        const val BluetoothMs = 180L
        const val WiredMs = 30L
    }
}
