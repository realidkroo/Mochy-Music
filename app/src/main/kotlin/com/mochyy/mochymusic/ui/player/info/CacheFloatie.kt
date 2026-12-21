// the debug floatie over the app: how much of the playing song and the ones after it is saved on the phone, from settings > experimental

package com.mochyy.mochymusic.ui.player.info

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.datasource.cache.ContentMetadata
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.CacheFloatieKey
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.utils.makeTimeString
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** one saved copy of a song; a song can have one from each source it was fetched from */
internal data class CachedCopy(val source: String, val inUse: Boolean, val savedBytes: Long, val fromStartBytes: Long, val totalBytes: Long) {
    val percent: Int? get() = if (totalBytes > 0) (savedBytes * 100 / totalBytes).toInt().coerceIn(0, 100) else null

    /** how far in it's saved without a gap, as if every second were the same size */
    fun savedUntilMs(lengthSec: Int?): Long? =
        if (totalBytes > 0 && lengthSec != null && lengthSec > 0) (lengthSec * 1000L * fromStartBytes / totalBytes).coerceAtMost(lengthSec * 1000L) else null
}

private data class SongCache(val title: String, val lengthSec: Int?, val copies: List<CachedCopy>)
private data class CacheFacts(val playing: SongCache?, val loadedAheadSec: Long, val next: List<SongCache>, val cacheBytes: Long)

@Composable
fun CacheFloatieHost() {
    val (on) = rememberPreference(CacheFloatieKey, defaultValue = false)
    val service = LocalPlayerConnection.current?.service
    if (on && service != null) CacheFloatie(service)
}

@Composable
private fun CacheFloatie(service: MusicService) {
    val lifecycle = LocalLifecycleOwner.current
    // once a second and only with the app on screen, so watching the cache doesn't cost much itself
    val facts by produceState<CacheFacts?>(null, service) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = readCacheFacts(service)
                delay(1_000)
            }
        }
    }
    val shown = facts ?: return
    var x by rememberSaveable { mutableFloatStateOf(0f) }
    var y by rememberSaveable { mutableFloatStateOf(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val maxX = (constraints.maxWidth - size.width).coerceAtLeast(0).toFloat()
        val maxY = (constraints.maxHeight - size.height).coerceAtLeast(0).toFloat()
        Column(
            Modifier
                .offset { IntOffset(x.coerceIn(0f, maxX).roundToInt(), y.coerceIn(0f, maxY).roundToInt()) }
                .onSizeChanged { size = it }
                .pointerInput(maxX, maxY) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        x = (x + drag.x).coerceIn(0f, maxX)
                        y = (y + drag.y).coerceIn(0f, maxY)
                    }
                }
                .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .widthIn(max = 250.dp),
        ) {
            shown.playing?.let {
                Line(stringResource(R.string.cache_floatie_playing, shown.loadedAheadSec.toInt()), dim = true)
                SongLines(it)
            }
            if (shown.next.isNotEmpty()) Line(stringResource(R.string.cache_floatie_next), dim = true)
            shown.next.forEach { SongLines(it) }
            Line(stringResource(R.string.cache_floatie_total, Formatter.formatShortFileSize(LocalContext.current, shown.cacheBytes)), dim = true)
        }
    }
}

@Composable
private fun SongLines(song: SongCache) {
    val context = LocalContext.current
    Line(song.title, bold = true)
    if (song.copies.isEmpty()) Line(stringResource(R.string.cache_floatie_nothing))
    song.copies.forEach { copy ->
        val saved = Formatter.formatShortFileSize(context, copy.savedBytes)
        val size = if (copy.totalBytes > 0) "$saved / ${Formatter.formatShortFileSize(context, copy.totalBytes)}" else saved
        val until = copy.savedUntilMs(song.lengthSec)?.let { stringResource(R.string.cache_floatie_until, makeTimeString(it)) }
        Line((if (copy.inUse) "▶ " else "") + copy.source)
        Line(listOfNotNull(size, copy.percent?.let { "$it%" }, until).joinToString(" · "))
    }
}

@Composable
private fun Line(text: String, bold: Boolean = false, dim: Boolean = false) = Text(
    text = text,
    color = Color.White.copy(alpha = if (dim) 0.6f else 1f),
    fontSize = 11.sp,
    lineHeight = 14.sp,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
)

// the player is only read on the main thread, the cache off it
private suspend fun readCacheFacts(service: MusicService): CacheFacts {
    val (current, ahead) = withContext(Dispatchers.Main) {
        service.player.currentMediaItem to (service.player.totalBufferedDuration / 1000)
    }
    val upcoming = service.preloader.upcoming.filter { it.mediaId != current?.mediaId }
    return withContext(Dispatchers.IO) {
        val keys = service.playerCache.keys
        CacheFacts(
            playing = current?.let { songCache(service, it, keys) },
            loadedAheadSec = ahead,
            next = upcoming.map { songCache(service, it, keys) },
            cacheBytes = service.playerCache.cacheSpace,
        )
    }
}

private suspend fun songCache(service: MusicService, item: MediaItem, keys: Set<String>): SongCache {
    val id = item.mediaId
    val cache = service.playerCache
    val from = service.playingFrom.value[id]?.providerId
    val copies = keys.mapNotNull { key ->
        val source = cacheKeySource(key, id) ?: return@mapNotNull null
        // youtube's copies often don't know their size, the song's saved format does
        val total = ContentMetadata.getContentLength(cache.getContentMetadata(key)).takeIf { it > 0 }
            ?: if (key == id) service.database.format(id).first()?.contentLength ?: -1L else -1L
        val end = if (total > 0) total else Long.MAX_VALUE
        CachedCopy(
            source = if (key == id) "YouTube" else service.sourceModules.nameOf(source),
            inUse = source == from,
            savedBytes = cache.getCachedBytes(key, 0, end),
            fromStartBytes = cache.getCachedLength(key, 0, end).coerceAtLeast(0L),
            totalBytes = total,
        ).takeIf { it.savedBytes > 0 }
    }
    return SongCache(item.metadata?.title ?: id, item.metadata?.duration, copies.sortedByDescending { it.inUse })
}

/** which provider a cache key's copy of [mediaId] came from, null when it's another song's; a module's key is module|its id|the song */
internal fun cacheKeySource(key: String, mediaId: String): String? {
    if (key == mediaId) return "youtube"
    val parts = key.split('|')
    return parts.getOrNull(1)?.takeIf { parts[0] == "module" && parts.getOrNull(2) == mediaId }
}
