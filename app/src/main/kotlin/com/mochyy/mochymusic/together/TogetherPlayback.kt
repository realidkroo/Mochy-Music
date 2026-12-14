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
    private var driftJob: Job? = null
    private var heartbeatJob: Job? = null
    private var startJob: Job? = null
    private var readyJob: Job? = null
    // the player's own events right after the room moved it are the room's doing, not the host's, so they aren't sent back
    private var quietUntil = 0L
    private var sentNextId: String? = null
    private var latency = OutputLatency()

    private val isHost get() = together.room.value?.isHost == true
    private val state get() = together.room.value?.state

    fun attach() {
        if (connection != null) return
        val conn = LinkPlayer.current() ?: return
        connection = conn
        latency = OutputLatency(conn.service)
        conn.service.roomMode.value = true
        val player = conn.player
        listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (isHost && !isQuiet() && mediaItem != null && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) hostSongChanged()
                sendNextUp()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isHost && !isQuiet() && state?.waiting == false) sendState()
            }

            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                if (isHost && !isQuiet() && reason == Player.DISCONTINUITY_REASON_SEEK && state?.waiting == false) sendState()
            }
        }.also(player::addListener)
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HeartbeatMs)
                if (isHost && player.isPlaying && state?.waiting == false) sendState()
            }
        }
        driftJob = scope.launch {
            while (isActive) {
                delay(DriftCheckMs)
                if (!isHost) followRoom()
            }
        }
        sendNextUp()
    }

    fun detach() {
        val conn = connection ?: return
        listener?.let(conn.player::removeListener)
        listOf(driftJob, heartbeatJob, startJob, readyJob).forEach { it?.cancel() }
        conn.service.roomSpeedNudge.value = 1f
        conn.service.roomMode.value = false
        connection = null
        listener = null
        sentNextId = null
    }

    // joining a room that's already playing: load its song where it is now and go
    fun onWelcome(roomState: RoomPlayState) {
        if (isHost) {
            // a new room's host sends what's already on so everyone starts from it
            if (roomState.track == null && connection?.mediaMetadata?.value != null) hostSongChanged()
            return
        }
        val track = roomState.track ?: return
        if (roomState.playing && !roomState.waiting) load(track, expectedPosition(roomState) ?: roomState.positionMs, playWhenReady = true)
    }

    fun onLoad(rev: Int, track: SharedTrack, positionMs: Long) {
        val conn = connection ?: return
        if (isHost) {
            waitReadyThenSend(rev)
            return
        }
        if (load(track, positionMs, playWhenReady = false)) waitReadyThenSend(rev)
        else conn.player.pause()
    }

    // every phone presses play at one server moment; a phone that's late jumps ahead by however late it is
    fun onStart(rev: Int, atServerMs: Long, positionMs: Long) {
        val player = connection?.player ?: return
        startJob?.cancel()
        startJob = scope.launch {
            val localAt = together.clock.localAt(atServerMs)
            if (localAt != null) delay(max(0, localAt - SystemClock.elapsedRealtime()))
            if (state?.rev != rev) return@launch
            quiet()
            val late = together.clock.serverNow()?.let { it - atServerMs } ?: 0
            if (late > 30 || abs(player.currentPosition - positionMs) > 30) player.seekTo(positionMs + max(0, late) + latency.ms())
            player.play()
        }
    }

    fun onState(roomState: RoomPlayState) {
        if (isHost) return
        val player = connection?.player ?: return
        if (!roomState.playing && !roomState.waiting) {
            quiet()
            player.pause()
            if (abs(player.currentPosition - roomState.positionMs) > 200) player.seekTo(roomState.positionMs)
        } else {
            followRoom()
        }
    }

    fun onNext(track: SharedTrack?) {
        // guests warm the next song while this one plays, so the switch doesn't wait on the network
        val id = track?.yt ?: return
        if (!isHost) connection?.service?.warmRoomNext(id)
    }

    // clears guest drift nudging when host control is transferred to this phone
    fun onBecameHost() {
        val conn = connection ?: return
        conn.service.roomSpeedNudge.value = 1f
        sentNextId = null
        sendNextUp()
        if (state?.track == null && conn.mediaMetadata.value != null) hostSongChanged()
    }

    // the host puts guests' suggestions after the current song, then clears them from the room's list
    fun takeSuggestions(items: List<RoomSuggestion>) {
        val conn = connection ?: return
        for (item in items.asReversed()) {
            mediaItemOf(item.track)?.let { conn.playNext(listOf(it)) }
            together.send(buildJsonObject {
                put("t", "unsuggest")
                put("id", item.id)
            })
        }
    }

    private fun hostSongChanged() {
        val conn = connection ?: return
        val metadata = conn.mediaMetadata.value ?: return
        val track = trackOf(metadata) ?: return together.problem(RoomProblem.CantPlay)
        quiet()
        // the host waits with everyone else, so the room starts together
        conn.player.pause()
        together.send(buildJsonObject {
            put("t", "play")
            put("positionMs", conn.player.currentPosition)
            put("track", together.json.encodeToJsonElement(SharedTrack.serializer(), track))
        })
    }

    private fun sendState() {
        val player = connection?.player ?: return
        val roomState = state ?: return
        together.send(buildJsonObject {
            put("t", "state")
            put("rev", roomState.rev)
            put("positionMs", player.currentPosition)
            put("playing", player.isPlaying || player.playWhenReady)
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
            yt = next.mediaId.takeIf { YouTubeId.matches(it) },
            title = next.mediaMetadata.title?.toString() ?: return,
            artists = listOfNotNull(next.mediaMetadata.artist?.toString()),
        )
        together.send(buildJsonObject {
            put("t", "next")
            put("track", together.json.encodeToJsonElement(SharedTrack.serializer(), track))
        })
    }

    // the drift check: under 40 ms leave it, under 750 ms ease the speed a touch, past that jump
    private fun followRoom() {
        val conn = connection ?: return
        val player = conn.player
        val roomState = state ?: return
        val nudge = conn.service.roomSpeedNudge
        if (!roomState.playing || roomState.waiting || roomState.track == null) {
            nudge.value = 1f
            return
        }
        val expected = expectedPosition(roomState) ?: return
        if (player.currentMediaItem?.mediaId != roomState.track.yt) {
            load(roomState.track, expected, playWhenReady = true)
            return
        }
        if (!player.playWhenReady) {
            quiet()
            player.play()
        }
        val drift = expected + latency.ms() - player.currentPosition
        nudge.value = when {
            abs(drift) < SettledMs -> 1f
            abs(drift) < SeekPastMs -> 1f + sign(drift.toFloat()) * min(abs(drift) / 20_000f, MaxNudge)
            else -> {
                quiet()
                player.seekTo(expected + latency.ms())
                1f
            }
        }
    }

    private fun expectedPosition(roomState: RoomPlayState): Long? {
        val now = together.clock.serverNow() ?: return null
        return roomState.positionMs + ((now - roomState.at) * roomState.speed).roundToLong().coerceAtLeast(0)
    }

    // a guest loads the room's song paused; false when this phone can't play it
    private fun load(track: SharedTrack, positionMs: Long, playWhenReady: Boolean): Boolean {
        val conn = connection ?: return false
        val item = mediaItemOf(track) ?: run {
            together.problem(RoomProblem.CantPlay)
            return false
        }
        quiet()
        conn.service.playQueue(ListQueue(items = listOf(item), position = positionMs), playWhenReady = playWhenReady)
        return true
    }

    private fun waitReadyThenSend(rev: Int) {
        val player = connection?.player ?: return
        readyJob?.cancel()
        readyJob = scope.launch {
            // the server starts without a phone that takes longer than six seconds, so there's no point waiting much past that
            val until = SystemClock.elapsedRealtime() + 8_000
            while (player.playbackState != Player.STATE_READY && SystemClock.elapsedRealtime() < until) delay(50)
            together.send(buildJsonObject {
                put("t", "ready")
                put("rev", rev)
            })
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

    private fun trackOf(metadata: MediaMetadata): SharedTrack? {
        if (!YouTubeId.matches(metadata.id)) return null
        return SharedTrack(
            yt = metadata.id,
            title = metadata.title,
            artists = metadata.artists.map { it.name },
            album = metadata.album?.title,
            durationMs = metadata.duration.takeIf { it > 0 }?.let { it * 1000L },
            thumb = metadata.thumbnailUrl?.takeIf { it.startsWith("https://") },
        )
    }

    private companion object {
        const val HeartbeatMs = 20_000L
        const val DriftCheckMs = 500L
        const val QuietMs = 1_200L
        const val SettledMs = 40L
        const val SeekPastMs = 750L
        const val MaxNudge = 0.015f
        val YouTubeId = Regex("^[A-Za-z0-9_-]{11}$")
    }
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
