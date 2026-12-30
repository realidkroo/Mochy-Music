// gets the next songs ready while the current one plays, so a skip or a song change doesn't wait on the network; the whole story is in docs/notes/preloading.md

package com.mochyy.mochymusic.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.ExoPlayer
import com.mochyy.mochymusic.constants.MaxSongCacheSizeKey
import com.mochyy.mochymusic.constants.PreloadAheadKey
import com.mochyy.mochymusic.constants.PreloadAheadMax
import com.mochyy.mochymusic.constants.PreloadModulesKey
import com.mochyy.mochymusic.constants.PreloadSecondsDefault
import com.mochyy.mochymusic.constants.PreloadSecondsKey
import com.mochyy.mochymusic.constants.PreloadSecondsMax
import com.mochyy.mochymusic.constants.PreloadSecondsMin
import com.mochyy.mochymusic.constants.PreloadWholeSong
import com.mochyy.mochymusic.constants.PreloadWholeSongKey
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.utils.DataSaver
import com.mochyy.mochymusic.utils.OfflineMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** the numbers behind preloading that aren't settings; their names and ranges in settings are in PreferenceKeys */
internal object PreloadTuning {
    /** how long the song that just started has the network to itself */
    const val StartDelayMs = 4_000L

    /** how long the modules get to find a song before youtube is used instead */
    const val ModuleTimeoutMs = 8_000L

    /** how long a module's link found ahead is trusted, it may stop working after */
    const val ModuleLinkFreshMs = 10 * 60_000L

    /** how often a download checks whether the player needs the network */
    const val PlayerCheckMs = 500L

    /** at or under this battery percent nothing is preloaded, unless it's charging */
    const val LowBatteryPercent = 15

    /** the least worth saving of a song */
    const val MinBytes = 64L * 1024L

    /** what a second of audio takes when the stream doesn't say its size: about 192 kbps, and about 1.1 mbps for lossless */
    const val LossyBytesPerSecond = 24_000L
    const val LosslessBytesPerSecond = 140_000L
}

/** what the user picked in settings > playback > preloading */
data class PreloadSettings(
    val modules: Boolean = true,
    val wholeSong: PreloadWholeSong = PreloadWholeSong.OFF,
    val wifi: Amount = Amount(1, PreloadSecondsDefault),
    /** the song cache is off in storage, so nothing that's downloaded ahead would be kept */
    val cacheOff: Boolean = false,
) {
    /** how many songs coming up are preloaded, and how many seconds of each */
    data class Amount(val songs: Int, val seconds: Int)

    /** mobile data gets one song and half the seconds, so the same settings never cost much data */
    val mobile: Amount get() = Amount(1, (wifi.seconds / 2).coerceAtLeast(PreloadSecondsMin))

    companion object {
        fun from(prefs: Preferences) = PreloadSettings(
            modules = prefs[PreloadModulesKey] ?: true,
            wholeSong = prefs[PreloadWholeSongKey].toEnum(PreloadWholeSong.OFF),
            wifi = Amount(
                (prefs[PreloadAheadKey] ?: 1).coerceIn(1, PreloadAheadMax),
                (prefs[PreloadSecondsKey] ?: PreloadSecondsDefault).coerceIn(PreloadSecondsMin, PreloadSecondsMax),
            ),
            cacheOff = prefs[MaxSongCacheSizeKey] == 0,
        )
    }
}

/** how far the next song's preload is, for stream info */
sealed interface NextPreload {
    data object Working : NextPreload
    data object OnPhone : NextPreload
    data object PausedBatterySaver : NextPreload
    data object PausedLowBattery : NextPreload

    data class Ready(
        /** where the next song will play from, null when nothing had it */
        val using: String?,
        /** each provider asked before youtube with what it said, null when it didn't need asking */
        val modules: List<Pair<String, SourceModules.Answer?>>,
        /** what was saved from the module in [using], null when it plays from youtube */
        val module: Fetch?,
        /** null when youtube isn't on */
        val youTube: Fetch?,
        /** the whole song, null until it's done or when only its start is saved */
        val whole: Fetch? = null,
    ) : NextPreload
}

sealed interface Fetch {
    /** [bytes] is what had to be downloaded, 0 when it was all saved already */
    data class Done(val bytes: Long) : Fetch
    data object Failed : Fetch
    /** a module had the song, so youtube's copy wasn't fetched */
    data object NotNeeded : Fetch
    /** it can't be saved ahead (hls, dash, protected, or the song cache is off), only its link is ready */
    data object LookupOnly : Fetch
}

@UnstableApi
class Preloader(
    private val context: Context,
    private val sourceModules: SourceModules,
    private val cache: Cache,
    private val connectivity: ConnectivityManager,
    private val host: Host,
) {
    // what it needs from the service
    interface Host {
        val scope: CoroutineScope
        val player: ExoPlayer
        /** how many songs ahead "blend skips" wants, 0 while it's off */
        val blendAhead: Int
        /** returns once music is playing, right away when it already is */
        suspend fun awaitPlaying()
        /** the player's own source, which keeps what it reads in the song cache */
        fun openSource(): DataSource
        /** the key a module's stream is saved under and the source the player reads it through, website checks included */
        fun moduleSource(moduleId: String, mediaId: String, stream: SourceStream): Pair<String, DataSource.Factory>
        suspend fun isOnPhone(mediaId: String): Boolean
        /** songs start on youtube: it's first, or fast start plays it until a module's copy is loaded; not on the main thread */
        fun startsOnYouTube(): Boolean
        /** the user picked this song's provider by hand */
        fun isForced(mediaId: String): Boolean
        /** the providers that just failed on this song */
        fun recentFailures(mediaId: String): Set<String>
        suspend fun trackQuery(mediaId: String): TrackQuery?
    }

    // [urgent] is one the listener is waiting for, so it doesn't hold back for the playing song
    private class Song(val id: String, val lengthSec: Int?, val urgent: Boolean = false)
    private class FoundStream(val route: SourceModules.Route.Module, val at: Long = System.currentTimeMillis()) {
        /** its first seconds are in the cache, so it can start right away */
        @Volatile var saved = false
        val fresh get() = System.currentTimeMillis() - at < PreloadTuning.ModuleLinkFreshMs
    }

    private val _next = MutableStateFlow<NextPreload?>(null)

    /** null while there's nothing to preload */
    val next: StateFlow<NextPreload?> = _next.asStateFlow()

    @Volatile private var settings = PreloadSettings()
    private var job: Job? = null
    // the songs the last run went for, so a queue change that leaves them as they were doesn't start over
    private var lastIds: List<String> = emptyList()
    /** the songs coming up it gets ready, next one first, for the cache floatie */
    @Volatile var upcoming: List<MediaItem> = emptyList()
        private set
    // by media id: the module stream found ahead, and what each provider said
    private val foundStreams = ConcurrentHashMap<String, FoundStream>()
    private val answers = ConcurrentHashMap<String, Map<String, SourceModules.Answer>>()

    fun onSettingsChanged(new: PreloadSettings) {
        settings = new
        if (!new.modules) foundStreams.clear()
        refresh()
    }

    /** starts over for the songs coming up now; with [onlyIfChanged] only when they aren't the same ones; main thread only */
    fun refresh(onlyIfChanged: Boolean = false) {
        val player = host.player
        val blendAhead = host.blendAhead
        // the most it could want, wifi's amount is never under mobile's; data saver and the network are asked off the main thread, they're calls into the system
        val upcoming = upcomingItems(player, maxOf(settings.wifi.songs, blendAhead))
        // a blended skip back needs the previous song too, a plain one finds it saved from when it just played
        val previous = player.previousMediaItemIndex.takeIf { blendAhead > 0 && it != C.INDEX_UNSET && it < player.mediaItemCount }
            ?.let(player::getMediaItemAt)
        val ids = (upcoming.take(1) + listOfNotNull(previous) + upcoming.drop(1)).map { it.mediaId }.distinct()
        this.upcoming = upcoming
        if (onlyIfChanged && ids == lastIds) return

        job?.cancel()
        _next.value = null
        lastIds = ids
        if (ids.isEmpty()) return
        job = host.scope.launch(Dispatchers.IO) { run(upcoming.map(::songOf), previous?.let(::songOf), blendAhead) }
    }

    private fun songOf(item: MediaItem) = Song(item.mediaId, item.metadata?.duration?.takeIf { length -> length > 0 })

    /** the stream found ahead for a starting song, handed out once if playback would still pick that module; [onlySaved] when youtube would start it faster than a module stream still loading */
    fun takeStream(mediaId: String, onlySaved: Boolean): SourceModules.Route.Module? {
        val found = foundStreams.remove(mediaId)?.takeIf { it.fresh && (it.saved || !onlySaved) } ?: return null
        if (OfflineMode.isOn || !AppRoutes.isLive(Slot.Stream)) return null
        val failed = host.recentFailures(mediaId)
        val id = found.route.module.info.id
        if (id in failed || !sourceModules.isUsableForStream(id)) return null
        val askedBefore = answers[mediaId].orEmpty()
        val ahead = sourceModules.order.value
            .takeWhile { it != id }
            .filter { it !in failed && sourceModules.isUsableForStream(it) }
        if (SourceModules.YouTubeId in ahead) return null
        // reuse #2/#3 hits only when every active module ahead already missed cleanly
        val higherAllMissed = ahead.all {
            val ans = askedBefore[it]
            ans is SourceModules.Answer.NotFound ||
                ans is SourceModules.Answer.Unavailable ||
                ans is SourceModules.Answer.Unplayable
        }
        return found.route.takeIf { higherAllMissed }
    }

    /** a song the user just picked: its first seconds, when it starts on youtube; it carries on when the caller stops waiting */
    suspend fun preloadPicked(mediaId: String) {
        if (!host.startsOnYouTube()) return
        host.scope.async(Dispatchers.IO) {
            if (!host.isOnPhone(mediaId)) attempt("picked $mediaId") { saveFromYouTube(Song(mediaId, null, urgent = true), amountNow().seconds) }
        }.await()
    }

    /** listen 2gather's next song, so switching to it doesn't wait on the network */
    fun preloadForRoom(mediaId: String) {
        host.scope.launch(Dispatchers.IO) { attempt("the room's $mediaId") { saveFromYouTube(Song(mediaId, null, urgent = true), amountNow().seconds) } }
    }

    /** lets go of every song that isn't in [ids] */
    fun keepOnly(ids: Set<String>) {
        foundStreams.keys.retainAll(ids)
        answers.keys.retainAll(ids)
    }

    private suspend fun run(upcoming: List<Song>, previous: Song?, blendAhead: Int) {
        // a saved song waiting for play on app open loads nothing, so nothing is looked up for the next one either
        host.awaitPlaying()
        if (OfflineMode.isOn) return
        // asking a pack whether it's signed in is a call into its sandbox, too slow for the main thread
        val askModules = settings.modules && !playsFromYouTubeFirst()
        if (!askModules && !host.startsOnYouTube()) return
        pausedByBattery()?.let { return show(it) }

        val amount = amountNow()
        // data saver keeps it to one song, mobile data to its own smaller amount
        val ahead = upcoming.take(if (DataSaver.isActive(context)) 1 else maxOf(amount.songs, blendAhead))
        val songs = (ahead.take(1) + listOfNotNull(previous) + ahead.drop(1)).distinctBy { it.id }
        val next = ahead.firstOrNull()
        if (next != null) show(NextPreload.Working)
        delay(PreloadTuning.StartDelayMs)
        for (song in songs) {
            // paused halfway, the rest waits for play like the first one did
            host.awaitPlaying()
            val result = if (host.isOnPhone(song.id)) NextPreload.OnPhone else saveStart(song, amount.seconds, askModules)
            if (song.id == next?.id) show(result)
        }

        val ready = _next.value as? NextPreload.Ready ?: return
        if (next == null) return
        host.awaitPlaying()
        saveWhole(next, ready)?.let { show(ready.copy(whole = it)) }
    }

    // a song's first seconds, from a module or else from youtube
    private suspend fun saveStart(song: Song, seconds: Int, askModules: Boolean): NextPreload.Ready {
        val youTubeOn = sourceModules.isUsableForStream(SourceModules.YouTubeId)
        val route = if (askModules) attempt("a module for ${song.id}") { findInModules(song.id) } else null
        val module = route?.let { saveFromModule(song, it, seconds) }
        val youTube = when {
            !youTubeOn -> null
            !needsYouTubeStart(module, host.startsOnYouTube(), settings.cacheOff) -> Fetch.NotNeeded
            else -> attempt("the start of ${song.id}") { saveFromYouTube(song, seconds) } ?: Fetch.Failed
        }
        val using = route?.module?.info?.name ?: if (youTubeOn) "YouTube" else null
        Timber.tag(TAG).d("Preloaded ${song.id}: using ${using ?: "nothing"}, youtube=$youTube, module=$module, answers=${answers[song.id]}")
        return NextPreload.Ready(using, if (askModules) answersInOrder(song.id, found = route != null) else emptyList(), module, youTube)
    }

    // the whole next song, null when it isn't allowed or can't be saved; the playing song's rest can't be saved this way, the player holds its cache lock
    private suspend fun saveWhole(song: Song, ready: NextPreload.Ready): Fetch? {
        // youtube's copy isn't worth it when a module's hls or dash stream will play instead
        if (settings.wholeSong == PreloadWholeSong.OFF || settings.cacheOff || ready.using == null || ready.module == Fetch.LookupOnly) return null
        // fast start only needs the beginning of youtube's copy, a module's takes over from there
        if (ready.module == null && !settings.modules && !playsFromYouTubeFirst()) return null
        waitForPlayer()
        // asked after the wait, the network or the battery may have changed by then
        if (!networkAllowsWhole() || DataSaver.isActive(context) || pausedByBattery() != null) return null
        return attempt("all of ${song.id}") {
            if (ready.module == null) saveFromYouTube(song, null) else findInModules(song.id)?.let { saveFromModule(song, it, null) }
        } ?: Fetch.Failed
    }

    // asks the modules in the order playback will; a link found a moment ago is used again
    private suspend fun findInModules(mediaId: String): SourceModules.Route.Module? {
        if (host.isForced(mediaId)) return null
        foundStreams[mediaId]?.takeIf { it.fresh }?.let { return it.route }
        val said = ConcurrentHashMap<String, SourceModules.Answer>()
        val route = withTimeoutOrNull(PreloadTuning.ModuleTimeoutMs) {
            sourceModules.route(host.trackQuery(mediaId), host.recentFailures(mediaId), onAnswer = { id, answer -> said[id] = answer })
        } as? SourceModules.Route.Module
        answers[mediaId] = said
        if (route != null) foundStreams[mediaId] = FoundStream(route)
        return route
    }

    private suspend fun saveFromModule(song: Song, route: SourceModules.Route.Module, seconds: Int?): Fetch {
        val stream = route.stream
        if (settings.cacheOff || stream.format != StreamFormat.Progressive || stream.drm != null) return Fetch.LookupOnly
        // the same key and source the player will use, so the saved start is what plays and a module's websites are still checked
        val (key, source) = host.moduleSource(route.module.info.id, song.id, stream)
        val codec = stream.codec.orEmpty().uppercase()
        val lossless = listOf("FLAC", "ALAC", "WAV").any { it in codec }
        val rate = if (lossless) PreloadTuning.LosslessBytesPerSecond else PreloadTuning.LossyBytesPerSecond
        return attempt("${song.id} from ${route.module.info.name}") { save(song, stream.url.toUri(), key, seconds, rate, source::createDataSource) }
            ?.also { foundStreams[song.id]?.saved = true } ?: Fetch.Failed
    }

    private suspend fun saveFromYouTube(song: Song, seconds: Int?): Fetch =
        save(song, song.id.toUri(), song.id, seconds, PreloadTuning.LossyBytesPerSecond, host::openSource)

    // reads the first [seconds] of a stream, or all of it when null, through a source that keeps what it reads in the cache
    private suspend fun save(song: Song, uri: Uri, key: String, seconds: Int?, usualBytesPerSecond: Long, open: () -> DataSource): Fetch.Done {
        // a stream fetched before has its size saved, so one that's all there needs no request
        val knownSize = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        if (knownSize > 0 && cache.isCached(key, 0, preloadBytes(seconds, knownSize, song.lengthSec, usualBytesPerSecond))) return Fetch.Done(0)
        if (!song.urgent) waitForPlayer()
        val source = open()
        try {
            // opened without a length, so the answer says how big the whole stream is
            val size = source.open(DataSpec.Builder().setUri(uri).setKey(key).build())
            val wanted = preloadBytes(seconds, size, song.lengthSec, usualBytesPerSecond)
            val alreadySaved = cache.getCachedBytes(key, 0, wanted).coerceAtLeast(0L)
            val buffer = ByteArray(32 * 1024)
            var total = 0L
            var checkedAt = 0L
            while (total < wanted) {
                currentCoroutineContext().ensureActive()
                if (!song.urgent && SystemClock.elapsedRealtime() - checkedAt >= PreloadTuning.PlayerCheckMs) {
                    waitForPlayer()
                    if (seconds == null && !networkAllowsWhole()) throw IOException("wifi is gone, and whole songs aren't allowed on mobile data")
                    checkedAt = SystemClock.elapsedRealtime()
                }
                val read = source.read(buffer, 0, buffer.size)
                if (read == C.RESULT_END_OF_INPUT) break
                total += read
            }
            return Fetch.Done((total - alreadySaved).coerceAtLeast(0L))
        } finally {
            source.close()
        }
    }

    // the player loads in bursts and rests in between; preloading only downloads in the rests, so the playing song always comes first
    private suspend fun waitForPlayer() {
        while (withContext(Dispatchers.Main) { host.player.run { playbackState != Player.STATE_READY || isLoading } }) {
            delay(PreloadTuning.PlayerCheckMs)
        }
    }

    // on the main thread, where a skip cancels the run, so a cancelled one can't write over the new song's card
    private suspend fun show(state: NextPreload) = withContext(Dispatchers.Main) { _next.value = state }

    // null when it fails, so the next option gets its turn; a cancelled run stops here instead of counting as a failure
    private suspend fun <T : Any> attempt(what: String, block: suspend () -> T?): T? = try {
        block()
    } catch (e: Throwable) {
        if (e is CancellationException) currentCoroutineContext().ensureActive()
        Timber.tag(TAG).d(e, "Couldn't preload $what")
        null
    }

    private fun networkAllowsWhole() = settings.wholeSong == PreloadWholeSong.ALWAYS || !connectivity.isActiveNetworkMetered

    private fun amountNow() = if (connectivity.isActiveNetworkMetered) settings.mobile else settings.wifi

    private fun playsFromYouTubeFirst(): Boolean =
        !OfflineMode.isOn && sourceModules.order.value.firstOrNull { sourceModules.isUsable(it) } == SourceModules.YouTubeId

    private fun pausedByBattery(): NextPreload? {
        if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return NextPreload.PausedBatterySaver
        // xiaomi's own battery saver leaves android's flag off and keeps its switch in this setting instead
        if (Settings.System.getInt(context.contentResolver, "POWER_SAVE_MODE_OPEN", 0) == 1) return NextPreload.PausedBatterySaver
        val battery = context.getSystemService(BatteryManager::class.java) ?: return null
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return NextPreload.PausedLowBattery.takeIf { level in 1..PreloadTuning.LowBatteryPercent && !battery.isCharging }
    }

    // every provider that comes before youtube, in order; with the song found, one without an answer wasn't asked, otherwise it ran out of time
    private fun answersInOrder(mediaId: String, found: Boolean): List<Pair<String, SourceModules.Answer?>> {
        val said = answers[mediaId].orEmpty()
        return sourceModules.order.value
            .takeWhile { it != SourceModules.YouTubeId }
            .filter { sourceModules.isUsableForStream(it) }
            .map { sourceModules.nameOf(it) to (said[it] ?: if (found) null else SourceModules.Answer.NoAnswer) }
    }

    // the next [count] songs in play order, shuffle included; repeat one counts as off here, the way the skip buttons see it
    private fun upcomingItems(player: Player, count: Int): List<MediaItem> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val repeat = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
        val current = player.currentMediaItemIndex
        val indices = generateSequence(timeline.getNextWindowIndex(current, repeat, player.shuffleModeEnabled)) {
            timeline.getNextWindowIndex(it, repeat, player.shuffleModeEnabled)
        }
        return indices.takeWhile { it != C.INDEX_UNSET && it != current }.take(count)
            .filter { it < player.mediaItemCount }.map(player::getMediaItemAt).toList()
    }

    private companion object {
        const val TAG = "Preloader"
    }
}

/** youtube's start is saved when no module had the song ([module] is null), or when it starts there because the module's copy isn't saved */
internal fun needsYouTubeStart(module: Fetch?, startsOnYouTube: Boolean, cacheOff: Boolean): Boolean =
    module == null || (module !is Fetch.Done && startsOnYouTube && !cacheOff)

/** [seconds] of a stream in bytes, or all of it when null; worked out from its size over its length, so a flac and a 128k stream get the same seconds */
internal fun preloadBytes(seconds: Int?, totalBytes: Long, lengthSec: Int?, usualBytesPerSecond: Long): Long {
    if (seconds == null) return if (totalBytes > 0) totalBytes else Long.MAX_VALUE
    val perSecond = if (totalBytes > 0 && lengthSec != null && lengthSec > 0) totalBytes / lengthSec else usualBytesPerSecond
    return (perSecond * seconds).coerceAtLeast(PreloadTuning.MinBytes)
}
