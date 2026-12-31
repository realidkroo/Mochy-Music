// animated cover cache and lookup delegated solely to installed .mochypck canvas providers; zero built-in online sources

package com.mochyy.mochymusic.ui.player

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.getSystemService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.mochyy.mochymusic.backend.CanvasBackend
import com.mochyy.mochymusic.constants.CanvasOrder
import com.mochyy.mochymusic.constants.CanvasOrderKey
import com.mochyy.mochymusic.constants.CanvasSourcesKey
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.GraphMigration
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SlotItems
import com.mochyy.mochymusic.constants.KeepCanvasesKey
import com.mochyy.mochymusic.constants.SpotifyCanvasKey
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.catalog.CanvasArtwork
import com.mochyy.mochymusic.utils.DataSaver
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

object PlayerCanvasPlayback {
    var playingSide by mutableIntStateOf(0)
        private set
    private var owner: Any? = null

    fun report(owner: Any, side: Int) {
        if (side > 0) {
            this.owner = owner
            playingSide = side
        } else if (this.owner === owner) {
            this.owner = null
            playingSide = 0
        }
    }
}

object CanvasArtworkPlaybackCache {
    private const val defaultMaxSize = 256
    private val map = LinkedHashMap<String, CanvasArtwork>(defaultMaxSize, 0.75f, true)
    @Volatile private var maxSize = defaultMaxSize

    @Synchronized
    fun get(mediaId: String): CanvasArtwork? = if (maxSize <= 0) null else map[mediaId]

    @Synchronized
    fun put(mediaId: String, artwork: CanvasArtwork) {
        val limit = maxSize
        if (limit <= 0 || mediaId.isBlank()) return
        map[mediaId] = artwork
        while (map.size > limit) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else break
        }
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun setMaxSize(value: Int) {
        maxSize = value.coerceAtLeast(0)
        if (maxSize == 0) {
            map.clear()
            return
        }
        while (map.size > maxSize) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else break
        }
    }
}

/** the canvas sources in the app graph's order, paused ones left out; empty when canvas is unplugged */
internal fun canvasSources(context: Context): List<String> {
    if (!AppRoutes.isLive(Slot.Canvas)) return emptyList()
    val saved = context.dataStore[CanvasSourcesKey]?.split(',')?.map { it.trim() }?.filter { it in SlotItems.CanvasSources }
    // before the graph's first start the old six-way order and the spotify switch still decide
    val order = saved ?: context.dataStore[CanvasOrderKey].toEnum(CanvasOrder.APPLE_TIDAL_SPOTIFY).sources.map(GraphMigration::canvasKeyOf)
        .filter { it != SlotItems.CanvasSpotify || context.dataStore.get(SpotifyCanvasKey, false) }
    return (order + SlotItems.CanvasSources.filter { saved != null && it !in order }).distinct().filterNot { AppRoutes.isPaused(Slot.Canvas, it) }
}

// asks the canvas sources in the app graph's order and keeps the first loop one of them has; with keep animated covers on, a song seen before is answered from the phone
internal suspend fun findCanvas(
    context: Context,
    title: String,
    artist: String,
    album: String? = null,
    storefront: String = "us",
    durationSec: Int? = null,
): CanvasArtwork? {
    if (CanvasBackend.providers.isEmpty()) return null
    val orderKeys = canvasSources(context).takeIf { it.isNotEmpty() } ?: return null
    val spotify = SlotItems.CanvasSpotify in orderKeys
    val key = if (context.dataStore.get(KeepCanvasesKey, true)) {
        CanvasLookupStore.keyFor(orderKeys.joinToString("-"), storefront, title, artist, album, durationSec)
    } else null
    if (key != null) CanvasLookupStore.find(context, key)?.let { return it.artwork }
    val query = TrackQuery(
        title = title,
        artists = listOf(artist).filter { it.isNotBlank() },
        album = album,
        durationMs = durationSec?.takeIf { it > 0 }?.times(1000L),
    )
    val found = withContext(Dispatchers.IO) {
        CanvasBackend.canvasForTrack(
            track = query,
            preferredOrder = orderKeys,
            allowSpotify = spotify,
            storefront = storefront,
        )
    }
    if (key != null) CanvasLookupStore.keep(context, key, found)
    return found
}

// check the connection once off the ui thread before either a saved url or a fresh lookup can start a video
internal suspend fun findPlaybackCanvas(
    context: Context,
    mediaId: String,
    title: String,
    artist: String,
    wifiOnly: Boolean,
    durationSec: Int? = null,
    album: String? = null,
    home: Boolean = false,
    settleMillis: Long = 0L,
): CanvasArtwork? = withContext(Dispatchers.IO) {
    val cached = CanvasArtworkPlaybackCache.get(mediaId)
    if (cached == null && CanvasBackend.providers.isEmpty()) return@withContext null
    val metered = context.getSystemService<ConnectivityManager>()?.isActiveNetworkMetered == true
    if ((wifiOnly && metered) || DataSaver.isActive(metered)) return@withContext null
    if (cached != null) return@withContext cached
    if (settleMillis > 0L) {
        // wait only for a new lookup, another surface may have found it while the song settled
        delay(settleMillis)
        CanvasArtworkPlaybackCache.get(mediaId)?.let { return@withContext it }
    }

    val cleanTitle = normalizeCanvasSongTitle(title)
    val cleanArtist = normalizeCanvasArtistName(artist)
    // home also matches single letter names and looks up the album in the local store
    val minLength = if (home) 1 else 2
    if (cleanTitle.length < minLength || cleanArtist.length < minLength) return@withContext null
    val storefront = if (home) Locale.getDefault().country.takeIf { it.length == 2 }?.lowercase(Locale.ROOT) ?: "us" else "us"
    findCanvas(context, cleanTitle, cleanArtist, album, storefront, durationSec)?.also { CanvasArtworkPlaybackCache.put(mediaId, it) }
}

private object CanvasPatterns {
    val Brackets = Regex("\\s*\\[[^]]*]")
    val FeaturedArtists = Regex("\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)", RegexOption.IGNORE_CASE)
    val ParenthesizedVersion = Regex("\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)", RegexOption.IGNORE_CASE)
    val VersionSuffix = Regex("\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$", RegexOption.IGNORE_CASE)
    val Spaces = Regex("\\s+")
    val ArtistSeparator = Regex("(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)", RegexOption.IGNORE_CASE)
}

internal fun normalizeCanvasSongTitle(raw: String): String {
    val stripped = raw
        .replace(CanvasPatterns.Brackets, "")
        .replace(CanvasPatterns.FeaturedArtists, "")
        .replace(CanvasPatterns.ParenthesizedVersion, "")
        .replace(CanvasPatterns.VersionSuffix, "")
        .replace(CanvasPatterns.Spaces, " ")
        .trim()
    return stripped.trim('-').replace(CanvasPatterns.Spaces, " ").trim()
}

internal fun normalizeCanvasArtistName(raw: String): String {
    val first = raw
        .split(CanvasPatterns.ArtistSeparator, limit = 2)
        .firstOrNull().orEmpty()
    return first.replace(CanvasPatterns.Spaces, " ").trim()
}

// apple now bakes .jpg into some templates (artist name logos), and a jpg logo comes back on a white box instead of see-through
private val BakedArtworkFormat = Regex("""(\d+x\d+(?:bb|sr|cc)(?:-\d+)?)\.(jpg|png|webp)$""")

/** rewrites an apple music artwork template url to a requested pixel size; pure string helper */
fun appleArtworkUrl(template: String, width: Int, height: Int, format: String = "jpg"): String =
    template
        .replace("{w}", width.toString())
        .replace("{h}", height.toString())
        .replace("{f}", format)
        .replace("{c}", "bb")
        .replace(BakedArtworkFormat, "$1.$format")
