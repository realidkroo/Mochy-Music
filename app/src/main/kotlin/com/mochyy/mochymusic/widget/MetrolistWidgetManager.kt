// MetrolistWidgetManager.kt

package com.mochyy.mochymusic.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import com.mochyy.mochymusic.MainActivity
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
    private var npAccent: Int = Color.WHITE

    // Style 3's progressive blur, baked per widget size (a blur ramp tuned for one size looks wrong at another)
    private val npProgressiveBackdrops = HashMap<Long, Bitmap>()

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
    ) = withContext(Dispatchers.Default) {
        updating.withLock {
            drawWidgets(title, artist, artworkUri, isPlaying, isLiked, duration, currentPosition, currentLyric, nextLyric, progressOnly, repeatMode)
        }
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
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val np2x2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlaying2x2WidgetReceiver::class.java))
        val npArt2x2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlayingArt2x2WidgetReceiver::class.java))
        val npArt2x2S2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlayingArt2x2S2WidgetReceiver::class.java))
        val npArt2x2S3Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlayingArt2x2S3WidgetReceiver::class.java))
        val npArt4x2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlayingArt4x2WidgetReceiver::class.java))
        val np4x1Ids = if (progressOnly) IntArray(0) else appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlaying4x1WidgetReceiver::class.java))
        val np4x2Ids = appWidgetManager.getAppWidgetIds(ComponentName(context, NowPlaying4x2WidgetReceiver::class.java))

        // each placed widget draws in the style picked for it, whatever receiver it was placed through
        val all2x2 = np2x2Ids.map { it to R.layout.widget_np_2x2 } + npArt2x2Ids.map { it to R.layout.widget_np_art_2x2 } +
            npArt2x2S2Ids.map { it to R.layout.widget_np_art_2x2_s2 } + npArt2x2S3Ids.map { it to R.layout.widget_np_art_2x2_s3 }
        val all4x2 = np4x2Ids.map { it to R.layout.widget_np_4x2 } + npArt4x2Ids.map { it to R.layout.widget_np_art_4x2 }
        val style2x2 = all2x2.associate { (id, defaultLayout) -> id to WidgetStyleStore.styleFor(context, id, defaultLayout) }
        val style4x2 = all4x2.associate { (id, defaultLayout) -> id to WidgetStyleStore.styleFor(context, id, defaultLayout) }

        // both lyric widgets refresh on the tick so their line keeps up with the song
        hasLyricWidgets = style2x2.values.any { it == R.layout.widget_np_2x2 } || style4x2.values.any { it == R.layout.widget_np_4x2 }
        hasTickingWidgets = hasLyricWidgets || style4x2.values.any { it == R.layout.widget_np_art_4x2 }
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

        if (all2x2.isNotEmpty() || all4x2.isNotEmpty()) {
            prepareNowPlayingArtwork(artworkUri, albumArt)
        }
        val lyricChanged = advanceLyric(currentLyric, nextLyric)
        val progressSecondNow = currentPosition / 1000L
        val progressDue = progressSecondNow != progressSecond
        progressSecond = progressSecondNow

        val lyric2x2Ids = all2x2.map { it.first }.filter { style2x2[it] == R.layout.widget_np_2x2 }
        val art2x2Ids = all2x2.map { it.first }.filter { style2x2[it] == R.layout.widget_np_art_2x2 }
        val art2x2S2Ids = all2x2.map { it.first }.filter { style2x2[it] == R.layout.widget_np_art_2x2_s2 }
        val art2x2S3Ids = all2x2.map { it.first }.filter { style2x2[it] == R.layout.widget_np_art_2x2_s3 }
        val lyric4x2Ids = all4x2.map { it.first }.filter { style4x2[it] == R.layout.widget_np_4x2 }
        val art4x2Ids = all4x2.map { it.first }.filter { style4x2[it] == R.layout.widget_np_art_4x2 }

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

        if (art2x2Ids.isNotEmpty() && !progressOnly) {
            val views = createNowPlayingArt2x2RemoteViews(title, artist, isPlaying)
            art2x2Ids.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        if (art2x2S2Ids.isNotEmpty() && !progressOnly) {
            val views = createNowPlayingArt2x2S2RemoteViews(title, artist, isPlaying)
            art2x2S2Ids.forEach { appWidgetManager.updateAppWidget(it, views) }
        }

        if (art2x2S3Ids.isNotEmpty() && !progressOnly) {
            art2x2S3Ids.forEach { id ->
                val views = createNowPlayingArt2x2S3RemoteViews(
                    title, artist, isPlaying,
                    appWidgetManager.getAppWidgetOptions(id),
                    albumArt,
                )
                appWidgetManager.updateAppWidget(id, views)
            }
        }

        if (art4x2Ids.isNotEmpty()) {
            val partial = RemoteViews(context.packageName, R.layout.widget_np_art_4x2)
            if (progressOnly && progressDue) {
                bindProgress(partial, duration, currentPosition)
                appWidgetManager.partiallyUpdateAppWidget(art4x2Ids.toIntArray(), partial)
            } else if (!progressOnly) {
                val views = createNowPlayingArt4x2RemoteViews(title, artist, isPlaying, duration, currentPosition)
                art4x2Ids.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }

        if (np4x1Ids.isNotEmpty()) {
            val views = createNowPlaying4x1RemoteViews(title, artist, albumArt?.let { getCircularBitmap(it) }, isPlaying, isLiked, repeatMode)
            np4x1Ids.forEach { appWidgetManager.updateAppWidget(it, views) }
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
        views.setImageViewResource(R.id.widget_np_play, if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play)

        val receiver = NowPlaying2x2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
        views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
        return views
    }

    private fun createNowPlayingArt2x2RemoteViews(
        title: String,
        artist: String,
        isPlaying: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_art_2x2)
        views.setTextViewText(R.id.widget_np_title, title)
        views.setTextViewText(R.id.widget_np_artist, artist)
        bindBackdrop(views)
        npThumb?.let { views.setImageViewBitmap(R.id.widget_np_art, it) }
            ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder)
        views.setImageViewResource(R.id.widget_np_play, if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play)

        val receiver = NowPlayingArt2x2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 0))
        return views
    }

    private fun createNowPlayingArt2x2S2RemoteViews(
        title: String,
        artist: String,
        isPlaying: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_art_2x2_s2)
        views.setTextViewText(R.id.widget_np_title, title)
        views.setTextViewText(R.id.widget_np_artist, artist)
        bindBackdrop(views)
        npThumb?.let { views.setImageViewBitmap(R.id.widget_np_art, it) }
            ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder)
        views.setImageViewResource(R.id.widget_np_play, if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play)

        val receiver = NowPlayingArt2x2S2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 0))
        return views
    }

    private fun createNowPlayingArt2x2S3RemoteViews(
        title: String,
        artist: String,
        isPlaying: Boolean,
        options: Bundle,
        albumArt: Bitmap?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_art_2x2_s3)
        views.setTextViewText(R.id.widget_np_title, title)
        views.setTextViewText(R.id.widget_np_artist, artist)
        bindProgressiveBackdrop(views, options, albumArt)
        views.setImageViewResource(R.id.widget_np_play, if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play)

        val receiver = NowPlayingArt2x2S3WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
        views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
        return views
    }

    private fun createNowPlayingArt4x2RemoteViews(
        title: String,
        artist: String,
        isPlaying: Boolean,
        duration: Long,
        currentPosition: Long,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_np_art_4x2)
        views.setTextViewText(R.id.widget_np_title, title)
        views.setTextViewText(R.id.widget_np_artist, artist)
        bindBackdrop(views)
        npThumb?.let { views.setImageViewBitmap(R.id.widget_np_art, it) }
            ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder)
        val playIcon = if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play
        views.setImageViewResource(R.id.widget_np_play, playIcon)
        bindProgress(views, duration, currentPosition)

        val receiver = NowPlayingArt4x2WidgetReceiver::class.java
        views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_art, NowPlayingWidgetIntents.openApp(context))
        views.setOnClickPendingIntent(R.id.widget_np_prev, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PREVIOUS, 0))
        views.setOnClickPendingIntent(R.id.widget_np_play, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.PLAY_PAUSE, 1))
        views.setOnClickPendingIntent(R.id.widget_np_next, NowPlayingWidgetIntents.broadcast(context, receiver, WidgetActions.NEXT, 2))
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
        views.setImageViewBitmap(R.id.widget_np_art, circularAlbumArt ?: getCircularDefaultIcon())
        views.setImageViewResource(R.id.widget_np_play, if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play)
        views.setImageViewResource(R.id.widget_np_like, if (isLiked) R.drawable.ic_np_star_filled else R.drawable.ic_np_star)
        views.setImageViewResource(
            R.id.widget_np_repeat,
            when (repeatMode) {
                Player.REPEAT_MODE_ALL -> R.drawable.ic_np_repeat_on
                Player.REPEAT_MODE_ONE -> R.drawable.ic_np_repeat_one
                else -> R.drawable.ic_np_repeat
            }
        )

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
            ?: views.setImageViewResource(R.id.widget_np_art, R.drawable.widget_np_art_placeholder)
        views.setImageViewResource(R.id.widget_np_play, if (isPlaying) R.drawable.ic_np_pause else R.drawable.ic_np_play)
        views.setImageViewResource(R.id.widget_np_like, if (isLiked) R.drawable.ic_np_star_filled else R.drawable.ic_np_star)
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

    private fun bindBackdrop(views: RemoteViews) {
        npBackdrop?.let { views.setImageViewBitmap(R.id.widget_np_backdrop, it) }
            ?: views.setImageViewResource(R.id.widget_np_backdrop, R.drawable.widget_np_art_placeholder)
    }

    // Style 3's backdrop, baked (once) at this widget's own pixel size and reused until it is resized or the song changes
    private fun bindProgressiveBackdrop(views: RemoteViews, options: Bundle, albumArt: Bitmap?) {
        if (albumArt == null) {
            views.setImageViewResource(R.id.widget_np_backdrop, R.drawable.widget_np_art_placeholder)
            return
        }
        val density = context.resources.displayMetrics.density
        val widthPx = (options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) * density).toInt()
            .takeIf { it > 0 } ?: (Default2x2Px * density).toInt()
        val heightPx = (options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) * density).toInt()
            .takeIf { it > 0 } ?: (Default2x2Px * density).toInt()
        val key = (widthPx.toLong() shl 32) or heightPx.toLong()
        val baked = npProgressiveBackdrops.getOrPut(key) { progressiveBackdrop(albumArt, widthPx, heightPx) }
        // a widget dragged through many sizes shouldn't grow this without bound
        while (npProgressiveBackdrops.size > ProgressiveCacheSize) {
            val oldest = npProgressiveBackdrops.keys.first()
            npProgressiveBackdrops.remove(oldest)?.recycle()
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
        repeat(2) {
            blurPass(from, into, width, height, horizontal = true)
            blurPass(into, from, width, height, horizontal = false)
        }
        return Bitmap.createBitmap(from, width, height, Bitmap.Config.ARGB_8888)
    }

    // Style 3's background: sharp at the top easing into the frosted blur toward the bottom, baked at the widget's own size
    // so the ramp starts at the same share of the height whatever size the widget is
    private fun progressiveBackdrop(source: Bitmap, widthPx: Int, heightPx: Int): Bitmap {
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

        // the fully frosted copy the bottom rows fade into, one more round than the other widgets so the foot is softer
        val blurred = sharp.copyOf()
        val into = IntArray(width * height)
        repeat(15) {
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
        for (y in 0 until height) {
            for (x in 0 until width) {
                var a = 0
                var r = 0
                var g = 0
                var b = 0
                for (k in -radius..radius) {
                    val sx = if (horizontal) (x + k).coerceIn(0, width - 1) else x
                    val sy = if (horizontal) y else (y + k).coerceIn(0, height - 1)
                    val pixel = from[sy * width + sx]
                    a += pixel ushr 24
                    r += (pixel shr 16) and 0xFF
                    g += (pixel shr 8) and 0xFF
                    b += pixel and 0xFF
                }
                into[y * width + x] = ((a / taps) shl 24) or ((r / taps) shl 16) or ((g / taps) shl 8) or (b / taps)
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

    private fun getOpenAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private companion object {
        // a 2x2 shorter than this (in dp) drops the next lyric line
        const val CompactBelowDp = 140
        // the frosted background: how many pixels it is made of, and how far each one is blurred
        const val BackdropPx = 120
        const val BackdropBlur = 6
        const val ThumbPx = 192
        // Style 3's progressive blur: bake at most this many pixels a side, start blurring past this share of the height, and keep a few sizes
        const val ProgressiveMaxPx = 420
        const val ProgressiveStart = 0.55f
        const val ProgressiveCacheSize = 4
        const val Default2x2Px = 110
    }
}
