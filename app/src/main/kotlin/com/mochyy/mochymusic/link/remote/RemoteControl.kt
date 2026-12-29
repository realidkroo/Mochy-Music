// RemoteControl.kt

package com.mochyy.mochymusic.link.remote

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.di.ApplicationScope
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.link.LinkPlayer
import com.mochyy.mochymusic.link.LinkSongs
import com.mochyy.mochymusic.link.isTelevision
import com.mochyy.mochymusic.link.handoffQueue
import com.mochyy.mochymusic.link.phone.LiveDevice
import com.mochyy.mochymusic.link.phone.PairedDevice
import com.mochyy.mochymusic.link.phone.PhoneLinkHost
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.playback.queues.Queue
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.TopToaster
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RemoteControlEntryPoint {
    fun remoteControl(): RemoteControl
}

// the phone as a remote: which paired device it steers, what that device plays, and the songs and buttons pressed here that go there instead
@Singleton
class RemoteControl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val host: PhoneLinkHost,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _target = MutableStateFlow<RemoteTarget?>(null)
    val target: StateFlow<RemoteTarget?> = _target.asStateFlow()

    private val _now = MutableStateFlow<RemoteNow?>(null)
    val now: StateFlow<RemoteNow?> = _now.asStateFlow()

    private val _reachable = MutableStateFlow(true)
    val reachable: StateFlow<Boolean> = _reachable.asStateFlow()
    private val handoff = Mutex()

    // the volume slider's latest spot; only the newest waits while one is on its way, so a drag isn't a request every frame
    private val wantedVolume = MutableSharedFlow<Float>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        if (!context.isTelevision()) {
            // defer all remote-control watchers until at least one device is paired so 0-device users pay zero idle coroutines
            scope.launch {
                host.devices.first { it.isNotEmpty() }
                launch { poll() }
                // an arrival looks at this phone's player, which only answers on the main thread
                launch(Dispatchers.Main.immediate) { host.arrivals.collect(::onArrival) }
                launch {
                    wantedVolume.collect { volume ->
                        command("volume", JSONObject().put("value", volume.toDouble()))
                        delay(VolumeEveryMs)
                    }
                }
                // a device unlinked, or with remote control switched off, can't be steered any more
                launch {
                    host.devices.collect { list ->
                        val steered = _target.value ?: return@collect
                        if (list.none { it.id == steered.id && it.remoteControl }) stop()
                    }
                }
                SettingsFollow(context, this@RemoteControl, host.foreground, scope).start()
                // mochy may open after the device already turned up, which is an arrival too
                host.liveDevices().firstOrNull { live -> autoControls(live.id) }?.let { withContext(Dispatchers.Main.immediate) { onArrival(it) } }
            }
        }
    }

    // steer a device from here on; this phone goes quiet since its player now shows the device, and when asked what it played moves there first
    fun start(device: PairedDevice, handOver: Boolean) {
        if (handoff.isLocked) return
        val target = RemoteTarget(device.id, device.name, device.kind)
        val connection = LinkPlayer.connection
        if (handOver && connection?.player?.currentMediaItem?.metadata != null) {
            sendPlayback(target)
            return
        }
        selectTarget(target)
        if (connection?.player?.isPlaying == true) connection.pauseHere()
    }

    private fun selectTarget(target: RemoteTarget) {
        _target.value = target
        _now.value = null
        _reachable.value = host.liveDevice(target.id) != null
    }

    fun stop() {
        _target.value = null
        _now.value = null
    }

    fun isSteering(id: String) = _target.value?.id == id

    fun toggle() {
        val now = System.currentTimeMillis()
        // the button answers at once, the device's own answer follows a moment later
        _now.update { it?.copy(playing = !it.playing, position = it.positionAt(now), readAt = now) }
        command("toggle")
    }

    fun play() {
        val now = System.currentTimeMillis()
        _now.update { it?.copy(playing = true, position = it.positionAt(now), readAt = now) }
        command("play")
    }

    fun pause() {
        val now = System.currentTimeMillis()
        _now.update { it?.copy(playing = false, position = it.positionAt(now), readAt = now) }
        command("pause")
    }

    // the next song shows straight away so the player's slide doesn't wait on the wi-fi
    fun next() {
        _now.update { now -> now?.upNext?.firstOrNull()?.let { now.movedTo(it) } ?: now }
        command("next")
    }

    fun previous() = command("previous")

    fun seek(position: Long) {
        _now.update { it?.copy(position = position, readAt = System.currentTimeMillis()) }
        command("seek", JSONObject().put("position", position))
    }

    // the heart is set to what this phone shows, so the two can't end up flipped the other way round
    fun like(liked: Boolean) {
        _now.update { it?.copy(liked = liked) }
        command("like", JSONObject().put("value", liked))
    }

    fun shuffle(on: Boolean) {
        _now.update { it?.copy(shuffle = on) }
        command("shuffle", JSONObject().put("value", on))
    }

    fun repeat(mode: Int) {
        _now.update { it?.copy(repeat = mode) }
        command("repeat", JSONObject().put("value", mode))
    }

    // shows or hides the music video on the steered device when "see video" is tapped here
    fun setVideo(on: Boolean) {
        command("video", JSONObject().put("value", on))
    }

    // starts a station from the song playing on the steered device
    fun startRadio() {
        command("radio")
    }

    // mirrors sleep timer start, end-of-song, or cancel onto the steered device
    fun setSleepTimer(seconds: Long? = null, endOfSong: Boolean = false, clear: Boolean = false) {
        val payload = JSONObject().apply {
            if (clear) put("clear", true)
            else if (endOfSong) put("endOfSong", true)
            else if (seconds != null && seconds > 0L) put("seconds", seconds)
        }
        command("sleep_timer", JSONObject().put("value", payload))
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _now.update { it?.copy(volume = clamped) }
        wantedVolume.tryEmit(clamped)
    }

    // a held volume key repeats every few frames, so steps closer together than that are let go instead of each being a request
    private var lastStepAt = 0L

    fun stepVolume(up: Boolean) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastStepAt < VolumeEveryMs) return
        lastStepAt = now
        command(if (up) "volume_up" else "volume_down")
    }

    // the phone's volume keys go to the steered device while the phone plays nothing itself and the device can be turned up from here
    fun takesVolumeKeys(): Boolean =
        _target.value != null && _reachable.value && _now.value?.volume != null && LinkPlayer.connection?.isPlaying?.value != true

    // a tv pulls the phone's library now, so a playlist change made here shows there straight away
    fun syncLibrary() = command("sync")

    fun jump(index: Int) {
        _now.update { now -> now?.upNext?.firstOrNull { it.index == index }?.let { now.movedTo(it) } ?: now }
        send("/jump", JSONObject().put("index", index))
    }

    fun remove(indexes: Collection<Int>) {
        _now.update { now -> now?.copy(upNext = now.upNext.filterNot { it.index in indexes }) }
        // back to front, so the earlier places stay where they were while the later ones go
        // one at a time, since calls sent together can land out of order and take the wrong songs
        val target = _target.value ?: return
        scope.launch {
            for (index in indexes.sortedDescending()) {
                if (call(target, "/remove", JSONObject().put("index", index)) == null) {
                    TopToaster.error(context.getString(R.string.tv_menu_unreachable, target.name))
                    break
                }
            }
            refresh(target)
        }
    }

    // a queue picked anywhere in the app plays on the steered device instead; false when nothing is steered
    fun takeQueue(queue: Queue): Boolean {
        val target = _target.value ?: return false
        scope.launch {
            val status = runCatching { withContext(Dispatchers.IO) { queue.getInitialStatus() } }.getOrNull()
            val picked = status?.items?.getOrNull(status.mediaItemIndex)?.mediaId
            val songs = status?.items?.mapNotNull { it.metadata }.orEmpty()
            if (status == null || songs.isEmpty()) {
                TopToaster.error(context.getString(R.string.tv_menu_unreachable, target.name))
                return@launch
            }
            // a long playlist goes over as a window around the song picked
            val start = songs.indexOfFirst { it.id == picked }.coerceAtLeast(0)
            val from = (start - MaxBefore).coerceAtLeast(0)
            val window = songs.subList(from, minOf(songs.size, from + MaxSent))
            val body = JSONObject()
                .put("songs", LinkSongs.listToJson(window))
                .put("index", start - from)
                .put("position", status.position)
                .apply { status.title?.let { put("title", it) } }
            announce(target, ask("/play", body), R.string.tv_menu_sent, window.getOrNull(start - from))
        }
        return true
    }

    fun takeNext(items: List<MediaItem>): Boolean = takeSongs(items, "/next", R.string.tv_menu_next_sent)

    fun takeQueueEnd(items: List<MediaItem>): Boolean = takeSongs(items, "/queue", R.string.remote_queued_on)

    // what this phone plays moves to the steered device, at the same spot, and the phone goes quiet
    fun handOver() {
        val target = _target.value ?: return
        sendPlayback(target)
    }

    private fun sendPlayback(target: RemoteTarget) {
        scope.launch(Dispatchers.Main.immediate) {
            if (!handoff.tryLock()) return@launch
            try {
                val coordinated = call(target, "/now", null)?.optInt("handoffVersion") == 1
                val connection = LinkPlayer.connection ?: return@launch
                val player = connection.player
                val current = player.currentMediaItem?.metadata ?: return@launch
                val queue = player.handoffQueue()
                if (queue.songs.getOrNull(queue.index)?.id != current.id) return@launch
                val paused = !player.playWhenReady
                val position = player.currentPosition.coerceAtLeast(0L)
                val token = UUID.randomUUID().toString()
                val body = JSONObject().put("songs", LinkSongs.listToJson(queue.songs)).put("index", queue.index)
                    .put("position", position).put("paused", paused)
                if (coordinated) {
                    body.put("handoff", token).put("sourceIndex", player.currentMediaItemIndex)
                }
                val started = SystemClock.elapsedRealtime()
                val sent = call(target, "/play", body)
                val confirmed = if (sent == null) null else withTimeoutOrNull(15_000L) {
                    while (true) {
                        val now = call(target, "/now", null)
                        if (now != null && now.optJSONObject("song")?.optString("id") == current.id &&
                            (!coordinated || now.optString("handoff") == token) &&
                            now.optBoolean("playing") == !paused &&
                            now.optLong("position") in (position - 500L)..(position + 2_000L + SystemClock.elapsedRealtime() - started) &&
                            (paused || !now.has("ready") || now.optBoolean("ready"))) {
                            return@withTimeoutOrNull now
                        }
                        delay(PollMs)
                    }
                    @Suppress("UNREACHABLE_CODE")
                    null
                }
                if (confirmed != null) {
                    if (!coordinated) connection.pauseHere()
                    selectTarget(target)
                }
                announce(target, confirmed, R.string.tv_menu_sent, current)
            } finally {
                handoff.unlock()
            }
        }
    }

    // "Play on this phone" while steering a PC fetches the PC queue and position.
    fun bringPlaybackHere() {
        scope.launch(Dispatchers.Main.immediate) {
            val target = _target.value ?: return@launch
            if (!handoff.tryLock()) return@launch
            try {
                if (!receivePlayback(target)) {
                    TopToaster.error(context.getString(R.string.tv_menu_unreachable, target.name))
                }
            } finally {
                handoff.unlock()
            }
        }
    }

    private suspend fun receivePlayback(target: RemoteTarget): Boolean {
        val connection = LinkPlayer.connection ?: return false
        val now = call(target, "/playback", null) ?: call(target, "/now", null) ?: return false
        val current = now.optJSONObject("song")?.let(LinkSongs::fromJson)
        if (current == null) {
            stop()
            return true
        }
        val fullQueue = now.optJSONArray("songs")
        val queueIndex = if (fullQueue != null) now.optInt("queueIndex", -1) else 0
        val songs = if (fullQueue != null) LinkSongs.listFromJson(fullQueue) else {
            val next = now.optJSONArray("upNext") ?: JSONArray()
            listOf(current) + (0 until next.length()).mapNotNull { i ->
                next.optJSONObject(i)?.optJSONObject("song")?.let(LinkSongs::fromJson)
            }
        }
        if (songs.getOrNull(queueIndex)?.id != current.id) return false
        val position = now.optLong("position").coerceAtLeast(0L)
        val index = now.optInt("index", -1)
        val player = connection.player
        var activated = false
        try {
            connection.service.playQueue(
                ListQueue(items = songs.map { it.toMediaItem() }, startIndex = queueIndex, position = position, exactHandoff = fullQueue != null),
                playWhenReady = false,
            )
            val localReady = withTimeoutOrNull(18_000L) {
                delay(125)
                while (player.currentMediaItem?.mediaId != current.id ||
                    (fullQueue != null && (player.mediaItemCount != songs.size || player.currentMediaItemIndex != queueIndex)) ||
                    player.playbackState != Player.STATE_READY ||
                    player.playWhenReady || player.currentPosition !in (position - 500L)..(position + 500L)) {
                    if (_target.value != target || player.playerError != null) return@withTimeoutOrNull false
                    delay(125)
                }
                true
            } == true
            if (!localReady || _target.value != target) return false
            val latest = call(target, "/now", null) ?: return false
            fun sameSong(state: JSONObject) = state.optJSONObject("song")?.optString("id") == current.id &&
                state.optInt("index", -1) == index
            if (!sameSong(latest)) return false
            val playing = latest.optBoolean("playing")
            val stopped = if (!playing) latest else {
                call(target, "/control", JSONObject().put("action", "pause").put("expectedSong", current.id)
                    .put("expectedIndex", index)) ?: return false
                withTimeoutOrNull(4_000L) {
                    var state = call(target, "/now", null) ?: return@withTimeoutOrNull null
                    while (sameSong(state) && state.optBoolean("playing")) {
                        delay(150)
                        state = call(target, "/now", null) ?: return@withTimeoutOrNull null
                    }
                    state.takeIf(::sameSong)
                } ?: return false
            }
            connection.seekToHere(stopped.optLong("position", position).coerceAtLeast(0L))
            stop()
            player.playWhenReady = playing
            activated = true
            return true
        } finally {
            if (!activated) connection.pauseHere()
        }
    }

    // the steered device's own settings take these values, the ones that follow this phone
    internal suspend fun applySettings(values: JSONObject): Boolean = ask("/settings", JSONObject().put("values", values)) != null

    private fun takeSongs(items: List<MediaItem>, path: String, done: Int): Boolean {
        val target = _target.value ?: return false
        val songs = items.mapNotNull { it.metadata }
        if (songs.isEmpty()) return true
        scope.launch { announce(target, ask(path, JSONObject().put("songs", LinkSongs.listToJson(songs))), done, songs.first()) }
        return true
    }

    private fun announce(target: RemoteTarget, answer: JSONObject?, done: Int, song: MediaMetadata?) {
        if (answer == null) {
            TopToaster.error(context.getString(R.string.tv_menu_unreachable, target.name))
            return
        }
        TopToaster.show(context.getString(done, target.name), thumbnail = song?.thumbnailUrl, iconRes = R.drawable.cast_connected)
        scope.launch { refresh(target) }
    }

    private fun command(action: String, extra: JSONObject = JSONObject()) = send("/control", extra.put("action", action))

    private fun send(path: String, body: JSONObject) {
        val target = _target.value ?: return
        scope.launch {
            if (ask(path, body) == null) TopToaster.error(context.getString(R.string.tv_menu_unreachable, target.name))
            refresh(target)
        }
    }

    // one call to the steered device: a get without a body, a post with one
    private suspend fun ask(path: String, body: JSONObject?): JSONObject? {
        val target = _target.value ?: return null
        return call(target, path, body)
    }

    private suspend fun call(target: RemoteTarget, path: String, body: JSONObject?): JSONObject? {
        val live = host.liveDevice(target.id)
        if (live == null) {
            _reachable.value = false
            return null
        }
        return host.tell(live, path, body)
    }

    private suspend fun refresh(target: RemoteTarget) {
        val answer = ask("/now", null)
        if (_target.value?.id != target.id) return
        _reachable.value = answer != null
        if (answer != null) _now.value = RemoteNow.fromJson(answer, System.currentTimeMillis())
    }

    // every second while mochy is on screen, since the player itself shows the device now; never while it's hidden
    private suspend fun poll() {
        combine(_target, host.foreground) { target, shown -> target to shown }
            .distinctUntilChanged()
            .collectLatest { (target, shown) ->
                if (target == null || !shown) return@collectLatest
                while (true) {
                    refresh(target)
                    delay(PollMs)
                }
            }
    }

    private fun autoControls(id: String) = host.devices.value.any { it.id == id && it.autoControl && it.remoteControl }

    // a device that just turned up is taken over when it asked for that, nothing else is steered, and this phone isn't busy playing its own music
    private fun onArrival(device: LiveDevice) {
        if (_target.value != null || !autoControls(device.id)) return
        if (LinkPlayer.connection?.isPlaying?.value == true) return
        val paired = host.devices.value.firstOrNull { it.id == device.id } ?: return
        start(paired, handOver = false)
        TopToaster.show(context.getString(R.string.remote_controlling, paired.name), iconRes = R.drawable.cast_connected)
    }

    private companion object {
        const val PollMs = 1_000L
        const val VolumeEveryMs = 120L
        const val MaxSent = 300
        const val MaxBefore = 50
    }
}

// the device moved on to one of its queued songs, so what played before it drops off the front
private fun RemoteNow.movedTo(item: RemoteQueueItem): RemoteNow = copy(
    song = item.song,
    index = item.index,
    upNext = upNext.dropWhile { it.index != item.index }.drop(1),
    position = 0L,
    duration = (item.song.duration.takeIf { it > 0 } ?: 0) * 1000L,
    liked = false,
    readAt = System.currentTimeMillis(),
)

// the player shows the device's repeat with the same three modes it has for its own
internal fun nextRepeat(mode: Int): Int = when (mode) {
    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}
