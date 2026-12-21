// MetrolistWidgetManager.kt

package com.mochyy.mochymusic.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import coil3.toBitmap
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.MusicDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MochyWidgetManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase
) {
    // share the app's singleton image loader instead of keeping a second untrimmed coil memory cache
    private val imageLoader: ImageLoader get() = coil3.SingletonImageLoader.get(context)

    private var cachedArtworkUri: String? = null
    private var cachedAlbumArt: Bitmap? = null

    // the now playing widgets' frosted backdrop, rounded thumbnail and header colour, made once per song instead of every tick
    private var npArtworkUri: String? = null
    private var npBackdrop: Bitmap? = null
    private var npThumb: Bitmap? = null
    // the turntable style's round cover
    private var npCircle: Bitmap? = null
    private var npAccent: Int = Color.WHITE

    // the sharp-to-frosted backdrops, baked per widget size since a ramp made for one size looks wrong at another; oldest first, so the cap drops the oldest
    private val npProgressiveBackdrops = LinkedHashMap<Long, Bitmap>()

    // widgets that already hold a full drawing of this song, so a tick only sends them text and nothing flashes
    private val npDrawn = HashSet<Int>()

    // two lyric blocks take turns: new lines go into the hidden one and the flipper crossfades to it
    private var lyricNow = ""
    private var lyricNext = ""
    // one index per size, a shared one gets toggled twice on the same tick and flips a widget back to itself
    private var lyricChild2x2 = 0
    private var lyricChild4x2 = 0
    private var progressSecond = -1L

    // whether a lyric widget is on the home screen, so the service only follows lyrics when someone can see them
    @Volatile
    var hasLyricWidgets = false
        private set

    // starts false until a placed widget is discovered so phones with no widgets skip the background tick loop
    @Volatile
    var hasTickingWidgets = false
        private set

    /** One update at a time: they share the cached artwork, and they no longer run on one thread. */
    private val updating = kotlinx.coroutines.sync.Mutex()

    // redraws every placed widget off the main thread since the system calls and bitmap work here used to run on it every 200ms while music played and took frames from whatever was on screen, and does nothing at all not even load the artwork when no widget is placed
    suspend fun updateWidgets(
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long = 0,
        currentPosition: Long = 0,
        currentLyric: String = "",
        nextLyric: String = "",
        // the once-a-second tick, it also moves the lyric widgets on to the line being sung
        progressOnly: Boolean = false,
        // one of Player.REPEAT_MODE_*, for the repeat button of the now playing 4x1 widget
        repeatMode: Int = 0,
        // shown by the shuffle button of the 4x2 styles that have one
        shuffleEnabled: Boolean = false,
    ) = withContext(Dispatchers.Default) {
        updating.withLock {
            drawWidgets(title, artist, artworkUri, isPlaying, isLiked, duration, currentPosition, currentLyric, nextLyric, progressOnly, repeatMode, shuffleEnabled)
        }
    }

    // one widget drawn exactly as the home screen would draw it, for the style picker's preview
    suspend fun previewRemoteViews(
        layout: Int,
        receiver: Class<*>,
        options: Bundle,
        state: WidgetPreviewState,
    ): RemoteViews = withContext(Dispatchers.Default) {
        // the same lock the widget tick takes: both share the artwork caches and the lyric flipper index
        updating.withLock {
            val albumArt = state.artworkUri?.let { loadAlbumArt(it, 300) }
                ?: cachedAlbumArt.takeIf { state.artworkUri == cachedArtworkUri }
            prepareNowPlayingArtwork(state.artworkUri, albumArt)
            drawPreview(layout, receiver, options, state, albumArt)
        }
    }

    private fun drawPreview(
        layout: Int,
        receiver: Class<*>,
        options: Bundle,
        state: WidgetPreviewState,
        albumArt: Bitmap?,
    ): RemoteViews {

        // bindLyric flips the shared flipper index, a preview must not move the placed widgets on to another line
        val child2x2 = lyricChild2x2
        val child4x2 = lyricChild4x2
        val views = try {
            when (layout) {
                R.layout.widget_np_2x2 -> createNowPlaying2x2RemoteViews(state.title, state.artist, state.isPlaying, isCompact(options))
                R.layout.widget_np_4x2 -> createNowPlaying4x2RemoteViews(state.title, state.artist, state.isPlaying, state.isLiked, state.duration, state.currentPosition)
                R.layout.widget_np_4x1 -> createNowPlaying4x1RemoteViews(state.title, state.artist, albumArt?.let { getCircularBitmap(it) }, state.isPlaying, state.isLiked, state.repeatMode)
                R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2, R.layout.widget_np_art_2x2_s3, R.layout.widget_turntable ->
                    create2x2RemoteViews(layout, state.title, state.artist, state.isPlaying, isCompact(options), options, albumArt)
                else -> createStyled4x2RemoteViews(
                    layout, receiver, state.title, state.artist, state.isPlaying, state.isLiked,
                    state.duration, state.currentPosition, state.repeatMode, state.shuffleEnabled, options, albumArt,
                )
            }
        } finally {
            lyricChild2x2 = child2x2
            lyricChild4x2 = child4x2
        }
        return views
    }

    // frees cached widget bitmaps when paused or when no widgets are placed
    suspend fun trimMemory(isPlaying: Boolean) = withContext(Dispatchers.Default) {
        updating.withLock {
            if (!isPlaying || !hasTickingWidgets) {
                clearArtworkCaches()
            }
        }
    }

    private fun clearArtworkCaches() {
        cachedArtworkUri = null
        cachedAlbumArt = null
        npArtworkUri = null
        npBackdrop = null
        npThumb = null
        npCircle = null
        npProgressiveBackdrops.clear()
        npDrawn.clear()
    }

    private suspend fun drawWidgets(
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long,
        currentLyric: String,
        nextLyric: String,
        progressOnly: Boolean,
        repeatMode: Int,
        shuffleEnabled: Boolean,
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val np2x2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlaying2x2WidgetReceiver::class.java))
        val np4x1Ids = if (progressOnly) IntArray(0) else appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlaying4x1WidgetReceiver::class.java))
        val np4x2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlaying4x2WidgetReceiver::class.java))

        // each placed widget draws in the style picked for it, whatever receiver it was placed through
        val all2x2 = np2x2Ids.map { it to R.layout.widget_np_2x2 }
        val all4x2 = np4x2Ids.map { it to R.layout.widget_np_4x2 }
        val style2x2 = all2x2.associate { (id, defaultLayout) -> id to WidgetStyleStore.styleFor(context, id, defaultLayout) }
        val style4x2 = all4x2.associate { (id, defaultLayout) -> id to WidgetStyleStore.styleFor(context, id, defaultLayout) }

        // both lyric widgets refresh on the tick so their line keeps up with the song
        hasLyricWidgets = style2x2.values.any { it == R.layout.widget_np_2x2 } || style4x2.values.any { it == R.layout.widget_np_4x2 }
        hasTickingWidgets = hasLyricWidgets || style4x2.values.any { it in ProgressStyles }
        if (all2x2.isEmpty() && all4x2.isEmpty() && np4x1Ids.isEmpty()) {
            if (!progressOnly) clearArtworkCaches()
            return
        }

        val albumArt: Bitmap?

        if (artworkUri != null && artworkUri == cachedArtworkUri && cachedAlbumArt != null) {
            albumArt = cachedAlbumArt
        } else {
            albumArt = artworkUri?.let { loadAlbumArt(it, 300) }

            cachedArtworkUri = artworkUri
            cachedAlbumArt = albumArt
        }

        if (all2x2.isNotEmpty() || all4x2.isNotEmpty() || np4x1Ids.isNotEmpty()) {
            prepareNowPlayingArtwork(artworkUri, albumArt)
        }
        val lyricChanged = advanceLyric(currentLyric, nextLyric)
        val progressSecondNow = currentPosition / 1000L
        val progressDue = progressSecondNow != progressSecond
        progressSecond = progressSecondNow

        val lyric2x2Ids = all2x2.map { it.first }.filter { style2x2[it] == R.layout.widget_np_2x2 }
        val styled2x2 = all2x2.map { it.first }
            .filter { style2x2[it] != R.layout.widget_np_2x2 }
            .groupBy { style2x2.getValue(it) }
        val lyric4x2Ids = all4x2.map { it.first }.filter { style4x2[it] == R.layout.widget_np_4x2 }
        // the styles that share one generic drawing path, grouped by the layout they picked
        val styled4x2 = all4x2.map { it.first }
            .filter { style4x2[it] != R.layout.widget_np_4x2 }
            .groupBy { style4x2.getValue(it) }

        if (lyric2x2Ids.isNotEmpty()) {
            val (full, tick) = lyric2x2Ids.partition { !progressOnly || it !in npDrawn }
            full.forEach { id ->
                val compact = isCompact(appWidgetManager.getAppWidgetOptions(id))
                appWidgetManager.updateAppWidget(id, createNowPlaying2x2RemoteViews(title, artist, isPlaying, compact))
                npDrawn += id
            }
            if (tick.isNotEmpty() && lyricChanged) {
                val partial = RemoteViews(context.packageName, R.layout.widget_np_2x2)
                bindLyric(partial, fourByTwo = false)
                appWidgetManager.partiallyUpdateAppWidget(tick.toIntArray(), partial)
            }
        }

        styled2x2.forEach { (layout, ids) ->
            if (!progressOnly) {
                ids.forEach { id ->
                    appWidgetManager.updateAppWidget(
                        id,
                        create2x2RemoteViews(layout, title, artist, isPlaying, isCompact(appWidgetManager.getAppWidgetOptions(id)), appWidgetManager.getAppWidgetOptions(id)),
                    )
                }
            }
        }

        if (np4x1Ids.isNotEmpty()) {
            val views = createNowPlaying4x1RemoteViews(title, artist, albumArt?.let { getCircularBitmap(it) }, isPlaying, isLiked, repeatMode)
            np4x1Ids.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        styled4x2.forEach { (layout, ids) ->
            if (progressOnly) {
                if (progressDue && layout in ProgressStyles) {
                    val partial = RemoteViews(context.packageName, layout)
                    bindProgress(partial, duration, currentPosition)
                    appWidgetManager.partiallyUpdateAppWidget(ids.toIntArray(), partial)
                }
            } else {
                ids.forEach { id ->
                    val views = createStyled4x2RemoteViews(
                        layout, NowPlaying4x2WidgetReceiver::class.java,
                        title, artist, isPlaying, isLiked, duration, currentPosition, repeatMode, shuffleEnabled,
                        appWidgetManager.getAppWidgetOptions(id), albumArt,
                    )
                    appWidgetManager.updateAppWidget(id, views)
                }
            }
        }

        if (lyric4x2Ids.isNotEmpty()) {
            val (full, tick) = lyric4x2Ids.partition { !progressOnly || it !in npDrawn }
            if (full.isNotEmpty()) {
                val views = createNowPlaying4x2RemoteViews(title, artist, isPlaying, isLiked, duration, currentPosition)
                full.forEach { id ->
                    appWidgetManager.updateAppWidget(id, views)
                    npDrawn += id
                }
            }
            if (tick.isNotEmpty() && (lyricChanged || progressDue)) {
                if (lyricChanged) {
                    // the only update that flips, any other partial would replay the flip (see docs/notes/widgets.md)
                    val partial = RemoteViews(context.packageName, R.layout.widget_np_4x2)
                    bindLyric(partial, fourByTwo = true)
                    bindProgress(partial, duration, currentPosition)
                    appWidgetManager.partiallyUpdateAppWidget(tick.toIntArray(), partial)
                } else {
                    // a full drawing drops the old flip, built once and reused across every 4x2 instance
                    val views = createNowPlaying4x2RemoteViews(
                        title, artist, isPlaying, isLiked, duration, currentPosition,
                        staticLyric = true,
                    )
                    tick.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
                }
            }
        }
    }

    // a short 2x2 has room for the line being sung but not the next one under it
    private fun isCompact(options: Bundle): Boolean {
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        return minHeight in 1 until CompactBelowDp
    }

    private fun createNowPlaying2x2RemoteViews(
        title: String,
        artist: String,
        isPlaying: Boolean,
        compact: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_2x2)
        views.setTextViewText(R.id.widget_np_track, "$title · $artist")
        views.setTextColor(R.id.widget_np_track, npAccent)
        bindLyric(views, fresh = true, fourByTwo = false)
        val nextVisibility = if (compact) View.GONE else View.VISIBLE
        views.setViewVisibility(R.id.widget_np_next_a, nextVisibility)
        views.setViewVisibility(R.id.widget_np_next_b, nextVisibility)
        bindBackdrop(views)
        views.setImageViewResource(R.id.widget_np_play, playIconFor(isPlaying))

        val receiver = NowPlaying2x2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
        views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
        return views
    }

    // every 2x2 style but the lyric card: the layout decides which views exist, so each binding is guarded by layout
    private fun create2x2RemoteViews(
        layout: Int,
        title: String,
        artist: String,
        isPlaying: Boolean,
        compact: Boolean,
        options: Bundle,
        // the style picker previews with art it just loaded; the placed widgets use the cache the tick fills
        albumArt: Bitmap? = cachedAlbumArt,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layout)
        val receiver = NowPlaying2x2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))

        if (layout == R.layout.widget_np_art_2x2 || layout == R.layout.widget_np_art_2x2_s2) {
            views.setTextViewText(R.id.widget_np_title, title)
            views.setTextViewText(R.id.widget_np_artist, artist)
            bindBackdrop(views)
            npThumb?.let { views.setImageViewBitmap(R.id.widget_np_art, it) }
                ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder_icon)
            views.setImageViewResource(R.id.widget_np_play, playIconFor(isPlaying))
            views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
            views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 0))
            return views
        }

        if (layout == R.layout.widget_np_art_2x2_s3) {
            views.setTextViewText(R.id.widget_np_title, title)
            views.setTextViewText(R.id.widget_np_artist, artist)
            bindProgressiveBackdrop(views, options, albumArt)
            views.setImageViewResource(R.id.widget_np_play, playIconFor(isPlaying))
            views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
            views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
            views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
            return views
        }

        if (layout == R.layout.widget_turntable) {
            // the original turntable: round cover, play pill bottom left, previous and next pill top right
            views.setImageViewBitmap(R.id.widget_turntable_album_art, npCircle ?: getCircularDefaultIcon())
            views.setImageViewResource(
                R.id.widget_turntable_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause_secondary else R.drawable.ic_widget_play_secondary,
            )
            views.setOnClickPendingIntent(R.id.widget_turntable_album_art, NowPlayingWidgetIntents.openApp(context))
            views.setOnClickPendingIntent(R.id.widget_turntable_play_container, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
            views.setOnClickPendingIntent(R.id.widget_turntable_prev_button, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
            views.setOnClickPendingIntent(R.id.widget_turntable_next_button, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
            return views
        }

        return views
    }

    private fun createNowPlaying4x1RemoteViews(
        title: String,
        artist: String,
        circularAlbumArt: Bitmap?,
        isPlaying: Boolean,
        isLiked: Boolean,
        repeatMode: Int,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_4x1)
        views.setTextViewText(R.id.widget_np_title, "$title - $artist")
        bindBackdrop(views)
        views.setImageViewBitmap(R.id.widget_np_art, circularAlbumArt ?: getCircularDefaultIcon())
        views.setImageViewResource(R.id.widget_np_play, playIconFor(isPlaying))
        views.setImageViewResource(R.id.widget_np_like, if (isLiked) R.drawable.favorite else R.drawable.favorite_border)
        views.setFloat(R.id.widget_np_like, "setAlpha", if (isLiked) 1f else 0.4f)
        views.setImageViewResource(
            R.id.widget_np_repeat,
            when (repeatMode) {
                Player.REPEAT_MODE_ALL -> R.drawable.ic_np_repeat_on
                Player.REPEAT_MODE_ONE -> R.drawable.ic_np_repeat_one
                else -> R.drawable.ic_np_repeat
            }
        )
        views.setFloat(R.id.widget_np_repeat, "setAlpha", if (repeatMode == Player.REPEAT_MODE_OFF) 0.4f else 1f)

        val receiver = NowPlaying4x1WidgetReceiver::class.java
        views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_title, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_like, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.LIKE, 0))
        views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 1))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 2))
        views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 3))
        views.setOnClickPendingIntent(R.id.widget_np_repeat, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.REPEAT, 4))
        return views
    }

    private fun createNowPlaying4x2RemoteViews(
        title: String,
        artist: String,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long,
        // progress ticks draw the line into both children, the flipper keeps whichever one it shows
        staticLyric: Boolean = false,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_4x2)
        views.setTextViewText(R.id.widget_np_track, "$title · $artist")
        views.setTextColor(R.id.widget_np_track, npAccent)
        bindLyric(views, fresh = true, fourByTwo = true, staticLyric = staticLyric)
        bindBackdrop(views)
        npThumb?.let { views.setImageViewBitmap(R.id.widget_np_art, it) }
            ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder_icon)
        views.setImageViewResource(R.id.widget_np_play, playIconFor(isPlaying))
        views.setImageViewResource(R.id.widget_np_like, if (isLiked) R.drawable.favorite else R.drawable.favorite_border)
        views.setFloat(R.id.widget_np_like, "setAlpha", if (isLiked) 1f else 0.4f)
        bindProgress(views, duration, currentPosition)

        val receiver = NowPlaying4x2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
        views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
        views.setOnClickPendingIntent(R.id.widget_np_like, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.LIKE, 3))
        return views
    }

    // the six 4x2 styles that are not the original lyric or artwork card: one drawing path, small differences per layout
    private fun createStyled4x2RemoteViews(
        layout: Int,
        receiver: Class<*>,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isLiked: Boolean,
        duration: Long,
        currentPosition: Long,
        repeatMode: Int,
        shuffleEnabled: Boolean,
        options: Bundle,
        albumArt: Bitmap?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layout)
        views.setTextViewText(R.id.widget_np_title, title)
        views.setTextViewText(R.id.widget_np_artist, artist)
        // the full-bleed 4x2 wears the same sharp-to-frosted backdrop as the full-bleed 2x2, with a lighter blur
        if (layout == R.layout.widget_np_4x2_s6) bindProgressiveBackdrop(views, options, albumArt, ProgressivePassesWide) else bindBackdrop(views)
        if (layout in ArtworkStyles) {
            npThumb?.let { views.setImageViewBitmap(R.id.widget_np_art, it) }
                ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder_icon)
        }
        // the watermark sits on the cover, so it only shows when there's a cover to sit on
        if (layout == R.layout.widget_np_4x2_s2) {
            views.setViewVisibility(R.id.widget_np_art_mark, if (npThumb != null) View.VISIBLE else View.GONE)
        }
        views.setImageViewResource(R.id.widget_np_play, playIconFor(isPlaying))
        if (layout in ProgressStyles) bindProgress(views, duration, currentPosition)

        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        if (layout in ArtworkStyles) views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
        buttonsFor4x2(layout).forEach { (viewId, action) ->
            views.setOnClickPendingIntent(viewId, NowPlayingWidgetIntents.broadcast(context, receiver, action, slotFor(action)))
        }
        // only bind a view the layout actually has, RemoteViews throws for a missing id
        if (layout == R.layout.widget_np_4x2_s4) {
            views.setImageViewResource(R.id.widget_np_like, if (isLiked) R.drawable.favorite else R.drawable.favorite_border)
            views.setFloat(R.id.widget_np_like, "setAlpha", if (isLiked) 1f else 0.4f)
        }
        if (layout == R.layout.widget_np_4x2_s4 || layout == R.layout.widget_np_4x2_s5) {
            views.setImageViewResource(
                R.id.widget_np_repeat,
                when (repeatMode) {
                    Player.REPEAT_MODE_ALL -> R.drawable.ic_np_repeat_on
                    Player.REPEAT_MODE_ONE -> R.drawable.ic_np_repeat_one
                    else -> R.drawable.ic_np_repeat
                }
            )
            views.setFloat(R.id.widget_np_repeat, "setAlpha", if (repeatMode == Player.REPEAT_MODE_OFF) 0.4f else 1f)
            views.setImageViewResource(R.id.widget_np_shuffle, R.drawable.shuffle)
            views.setFloat(R.id.widget_np_shuffle, "setAlpha", if (shuffleEnabled) 1f else 0.4f)
        }
        return views
    }

    // widgets can't animate, so each state shows the AVD's resting frame: play triangle when paused, pause bars when playing
    private fun playIconFor(isPlaying: Boolean): Int =
        if (isPlaying) R.drawable.avd_pause_to_play else R.drawable.avd_play_to_pause

    private fun bindBackdrop(views: RemoteViews) {
        npBackdrop?.let { views.setImageViewBitmap(R.id.widget_np_backdrop, it) }
            ?: views.setImageViewResource(R.id.widget_np_backdrop, R.drawable.widget_np_art_placeholder)
    }

    // the sharp-to-frosted backdrop, baked once at this widget's own pixel size and reused until it's resized or the song changes
    private fun bindProgressiveBackdrop(views: RemoteViews, options: Bundle, albumArt: Bitmap?, passes: Int = ProgressivePasses) {
        if (albumArt == null) {
            views.setImageViewResource(R.id.widget_np_backdrop, R.drawable.widget_np_art_placeholder)
            return
        }
        val density = context.resources.displayMetrics.density
        val widthPx = (options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) * density).toInt()
            .takeIf { it > 0 } ?: (Default2x2Px * density).toInt()
        val heightPx = (options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) * density).toInt()
            .takeIf { it > 0 } ?: (Default2x2Px * density).toInt()
        // the pass count is part of the key, so a soft and a sharp bake of the same size can't share a cache entry
        val key = ((widthPx.toLong() shl 32) or heightPx.toLong()) * 31 + passes
        val baked = npProgressiveBackdrops.getOrPut(key) { progressiveBackdrop(albumArt, widthPx, heightPx, passes) }
        // a widget dragged through many sizes shouldn't grow this without bound; never recycled, the picker's preview may still be drawing one
        while (npProgressiveBackdrops.size > ProgressiveCacheSize) {
            npProgressiveBackdrops.remove(npProgressiveBackdrops.keys.first())
        }
        views.setImageViewBitmap(R.id.widget_np_backdrop, baked)
    }

    private fun bindProgress(views: RemoteViews, duration: Long, position: Long) {
        val safeDuration = duration.coerceAtLeast(0L)
        val safePosition = position.coerceIn(0L, safeDuration.takeIf { it > 0 } ?: Long.MAX_VALUE)
        val progress = if (safeDuration > 0L) ((safePosition.toDouble() / safeDuration.toDouble()) * 1000).toInt() else 0
        views.setProgressBar(R.id.widget_np_progress, 1000, progress, false)
        views.setTextViewText(R.id.widget_np_elapsed, formatWidgetTime(safePosition))
        views.setTextViewText(R.id.widget_np_duration, formatWidgetTime(safeDuration))
    }

    // keeps the lines to show and says whether they differ from what the widgets show now
    private fun advanceLyric(current: String, next: String): Boolean {
        if (current == lyricNow && next == lyricNext) return false
        lyricNow = current
        lyricNext = next
        return true
    }

    // only the lyric change partial flips, every other drawing writes both children and leaves the flipper alone
    private fun bindLyric(
        views: RemoteViews,
        fresh: Boolean = false,
        fourByTwo: Boolean = false,
        staticLyric: Boolean = false,
    ) {
        if (fresh || staticLyric) {
            views.setTextViewText(R.id.widget_np_lyric_a, lyricNow)
            views.setTextViewText(R.id.widget_np_next_a, lyricNext)
            views.setTextViewText(R.id.widget_np_lyric_b, lyricNow)
            views.setTextViewText(R.id.widget_np_next_b, lyricNext)
            return
        }
        val current = if (fourByTwo) lyricChild4x2 else lyricChild2x2
        val target = 1 - current
        val first = target == 0
        views.setTextViewText(if (first) R.id.widget_np_lyric_a else R.id.widget_np_lyric_b, lyricNow)
        views.setTextViewText(if (first) R.id.widget_np_next_a else R.id.widget_np_next_b, lyricNext)
        views.setDisplayedChild(R.id.widget_np_lyric_flipper, target)
        if (fourByTwo) lyricChild4x2 = target else lyricChild2x2 = target
    }

    // the frosted backdrop, thumbnail and accent colour, made once for each new cover
    private fun prepareNowPlayingArtwork(artworkUri: String?, albumArt: Bitmap?) {
        if (artworkUri == npArtworkUri && (albumArt == null || npBackdrop != null)) return
        npArtworkUri = artworkUri
        npBackdrop = albumArt?.let { frostedBackdrop(it) }
        npThumb = albumArt?.let { thumbnailOf(it) }
        npCircle = albumArt?.let { getCircularBitmap(it) }
        npAccent = albumArt?.let { accentOf(it) } ?: Color.WHITE
        // a new cover means every widget needs a full drawing again, bitmaps included
        npProgressiveBackdrops.clear()
        npDrawn.clear()
    }

    // a small blurred copy the widget scales up, a few kb to send instead of a few hundred
    private fun frostedBackdrop(source: Bitmap): Bitmap {
        val small = Bitmap.createScaledBitmap(source, BackdropPx, BackdropPx, true)
        val width = small.width
        val height = small.height
        var from = IntArray(width * height).also { small.getPixels(it, 0, width, 0, 0, width, height) }
        if (small !== source) small.recycle()
        var into = IntArray(width * height)
        repeat(3) {
            blurPass(from, into, width, height, horizontal = true)
            blurPass(into, from, width, height, horizontal = false)
        }
        // bake a dark tint into the cover so white text stays readable now that the bottom shadow is gone
        for (i in from.indices) {
            from[i] = blendColors(from[i], BackdropTint, BackdropTintStrength)
        }
        return Bitmap.createBitmap(from, width, height, Bitmap.Config.ARGB_8888)
    }

    // sharp at the top easing into the frosted blur toward the bottom, baked at the widget's own size so the ramp starts at the same share of the height
    private fun progressiveBackdrop(source: Bitmap, widthPx: Int, heightPx: Int, passes: Int = ProgressivePasses): Bitmap {
        val width = widthPx.coerceIn(1, ProgressiveMaxPx)
        val height = heightPx.coerceIn(1, ProgressiveMaxPx)

        // centre-crop the cover to the widget's shape, then scale it to the size we bake
        val targetAspect = width.toFloat() / height
        val cropWidth: Int
        val cropHeight: Int
        if (source.width.toFloat() / source.height > targetAspect) {
            cropHeight = source.height
            cropWidth = (cropHeight * targetAspect).toInt().coerceIn(1, source.width)
        } else {
            cropWidth = source.width
            cropHeight = (cropWidth / targetAspect).toInt().coerceIn(1, source.height)
        }
        val cropped = Bitmap.createBitmap(
            source,
            (source.width - cropWidth) / 2,
            (source.height - cropHeight) / 2,
            cropWidth,
            cropHeight,
        )
        val sharpBitmap = Bitmap.createScaledBitmap(cropped, width, height, true)
        if (cropped != source && cropped != sharpBitmap) cropped.recycle()

        val sharp = IntArray(width * height).also { sharpBitmap.getPixels(it, 0, width, 0, 0, width, height) }
        if (sharpBitmap != source) sharpBitmap.recycle()

        // the fully frosted copy the bottom rows fade into
        val blurred = sharp.copyOf()
        val into = IntArray(width * height)
        repeat(passes) {
            blurPass(blurred, into, width, height, horizontal = true)
            blurPass(into, blurred, width, height, horizontal = false)
        }

        val mixed = IntArray(width * height)
        for (y in 0 until height) {
            val t = ((y.toFloat() / height) - ProgressiveStart) / (1f - ProgressiveStart)
            val alpha = if (t <= 0f) 0f else (t * t).coerceAtMost(1f)
            val row = y * width
            for (x in 0 until width) {
                mixed[row + x] = if (alpha <= 0f) sharp[row + x] else blendColors(sharp[row + x], blurred[row + x], alpha)
            }
        }
        return Bitmap.createBitmap(mixed, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun blendColors(from: Int, to: Int, alpha: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * alpha).toInt().coerceIn(0, 0xFF)
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun blurPass(from: IntArray, into: IntArray, width: Int, height: Int, horizontal: Boolean) {
        val radius = BackdropBlur
        val taps = radius * 2 + 1
        val length = if (horizontal) width else height
        val step = if (horizontal) 1 else width
        // a running sum along each row or column: the pixel entering the window is added and the one leaving dropped, so a wide blur costs what a narrow one does
        for (line in 0 until if (horizontal) height else width) {
            val base = if (horizontal) line * width else line
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val pixel = from[base + k.coerceIn(0, length - 1) * step]
                a += pixel ushr 24
                r += (pixel shr 16) and 0xFF
                g += (pixel shr 8) and 0xFF
                b += pixel and 0xFF
            }
            for (i in 0 until length) {
                into[base + i * step] = ((a / taps) shl 24) or ((r / taps) shl 16) or ((g / taps) shl 8) or (b / taps)
                val leaving = from[base + (i - radius).coerceIn(0, length - 1) * step]
                val entering = from[base + (i + radius + 1).coerceIn(0, length - 1) * step]
                a += (entering ushr 24) - (leaving ushr 24)
                r += ((entering shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
                g += ((entering shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
                b += (entering and 0xFF) - (leaving and 0xFF)
            }
        }
    }

    // the cover as a rounded square, scaled down so the widget isn't sent more pixels than it shows
    private fun thumbnailOf(source: Bitmap): Bitmap {
        val rounded = getRoundedCornerBitmap(source, minOf(source.width, source.height) * 0.08f)
        val scaled = Bitmap.createScaledBitmap(rounded, ThumbPx, ThumbPx, true)
        if (scaled !== rounded) rounded.recycle()
        return scaled
    }

    // a light, lively colour from the cover for the header line, white when the cover has none
    private fun accentOf(source: Bitmap): Int {
        val palette = Palette.from(source).maximumColorCount(12).generate()
        return palette.getLightVibrantColor(palette.getVibrantColor(palette.getLightMutedColor(Color.WHITE)))
    }

    private fun formatWidgetTime(milliseconds: Long): String {
        val totalSeconds = (milliseconds.coerceAtLeast(0L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d".format(java.util.Locale.ROOT, minutes, seconds)
    }

    private suspend fun loadAlbumArt(artworkUri: String, size: Int = 200): Bitmap? {
        return withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(size, size)
                    .allowHardware(false)
                    .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
                    .crossfade(false)
                    .build()
                val result = imageLoader.execute(request)
                result.image?.toBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun getRoundedCornerBitmap(bitmap: Bitmap, cornerRadius: Float): Bitmap {

        val size = minOf(bitmap.width, bitmap.height)
        val xOffset = (bitmap.width - size) / 2
        val yOffset = (bitmap.height - size) / 2
        val squareBitmap = Bitmap.createBitmap(bitmap, xOffset, yOffset, size, size)

        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            shader = BitmapShader(squareBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)

        if (squareBitmap != bitmap) {
            squareBitmap.recycle()
        }

        return output
    }

    private fun getCircularBitmap(bitmap: Bitmap): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)

        val xOffset = (bitmap.width - size) / 2
        val yOffset = (bitmap.height - size) / 2
        val squareBitmap = Bitmap.createBitmap(bitmap, xOffset, yOffset, size, size)

        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            shader = BitmapShader(squareBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = size / 2f
        canvas.drawCircle(radius, radius, radius, paint)

        if (squareBitmap != bitmap) {
            squareBitmap.recycle()
        }
        return output
    }

    private fun getCircularDefaultIcon(): Bitmap {
        val drawable = context.packageManager.getApplicationIcon(context.packageName)
        val size = 300
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        val circular = getCircularBitmap(bitmap)
        bitmap.recycle()
        return circular
    }

    private companion object {
        // a 2x2 shorter than this (in dp) drops the next lyric line
        const val CompactBelowDp = 140
        // the shared frosted background: how many pixels it is made of, how far each one is blurred, and the dark tint baked into it
        const val BackdropPx = 120
        const val BackdropBlur = 10
        const val BackdropTint = 0xFF0A0A16.toInt()
        const val BackdropTintStrength = 0.2f
        const val ThumbPx = 192
        // the sharp-to-frosted backdrop: at most this many pixels a side, blurring past this share of the height, and a few sizes kept
        const val ProgressiveMaxPx = 420
        const val ProgressiveStart = 0.55f
        const val ProgressivePasses = 15
        // the full-bleed 4x2 takes a lighter blur, its dark overlay already keeps the text readable
        const val ProgressivePassesWide = 3
        const val ProgressiveCacheSize = 4
        const val Default2x2Px = 110

        // the six styles drawn by createStyled4x2RemoteViews: which show progress, and which show a cover thumbnail
        val ProgressStyles = setOf(
            R.layout.widget_np_art_4x2,
            R.layout.widget_np_4x2_s2, R.layout.widget_np_4x2_s3, R.layout.widget_np_4x2_s4, R.layout.widget_np_4x2_s5,
        )
        val ArtworkStyles = setOf(
            R.layout.widget_np_art_4x2,
            R.layout.widget_np_4x2_s2, R.layout.widget_np_4x2_s3, R.layout.widget_np_4x2_s4,
            R.layout.widget_np_4x2_s5,
        )
    }
}

// everything one widget drawing needs, shared by the home screen widgets and the style picker's live preview
data class WidgetPreviewState(
    val title: String,
    val artist: String,
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val isLiked: Boolean = false,
    val duration: Long = 0,
    val currentPosition: Long = 0,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val shuffleEnabled: Boolean = false,
)
