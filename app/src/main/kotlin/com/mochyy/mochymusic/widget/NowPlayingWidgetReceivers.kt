// NowPlayingWidgetReceivers.kt

package com.mochyy.mochymusic.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.mochyy.mochymusic.MainActivity
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.playback.MusicService

// the actions the widgets send to the playback service, shared by every widget
object WidgetActions {
    const val PLAY_PAUSE = "com.mochyy.mochymusic.widget.PLAY_PAUSE"
    const val LIKE = "com.mochyy.mochymusic.widget.LIKE"
    const val NEXT = "com.mochyy.mochymusic.widget.NEXT"
    const val PREVIOUS = "com.mochyy.mochymusic.widget.PREVIOUS"
    const val UPDATE_WIDGET = "com.mochyy.mochymusic.widget.UPDATE_WIDGET"
    const val REPEAT = "com.mochyy.mochymusic.widget.REPEAT"
}

// the three now playing widgets, each its own receiver so the launcher lists them apart; they share the other widgets' actions
abstract class NowPlayingWidgetReceiver : AppWidgetProvider() {

    protected abstract val layoutRes: Int

    // every style this size can be drawn in, picked per widget on placement
    protected abstract val styleLayouts: List<Int>

    // this style's buttons as (view id, action) pairs
    protected abstract fun buttonsFor(layout: Int): List<Pair<Int, String>>

    // the "nothing is playing yet" text, shown before the service has drawn anything
    protected fun bindIdle(context: Context, views: RemoteViews, layout: Int) {
        when (layout) {
            R.layout.widget_np_2x2 -> views.setTextViewText(R.id.widget_np_lyric_a, context.getString(R.string.not_playing))
            R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2, R.layout.widget_np_art_2x2_s3, R.layout.widget_np_art_4x2 -> {
                views.setTextViewText(R.id.widget_np_title, context.getString(R.string.not_playing))
                views.setTextViewText(R.id.widget_np_artist, context.getString(R.string.tap_to_play))
            }
            R.layout.widget_np_4x2 -> {
                views.setTextViewText(R.id.widget_np_lyric_a, context.getString(R.string.not_playing))
                views.setTextViewText(R.id.widget_np_next_a, context.getString(R.string.tap_to_play))
            }
            else -> views.setTextViewText(R.id.widget_np_title, context.getString(R.string.not_playing))
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (MusicService.isRunning) {
            // the service redraws every placed widget, this one included
            val intent = Intent(context, MusicService::class.java).apply {
                action = WidgetActions.UPDATE_WIDGET
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {

            }
        } else {
            // the app isn't running: show a tappable card instead of the preview text, in each widget's picked style
            appWidgetIds.groupBy { id ->
                WidgetStyleStore.styleFor(context, id, layoutRes).takeIf {it in styleLayouts} ?: layoutRes
            }.forEach { (layout, ids) ->
                val views = RemoteViews(context.packageName, layout)
                bindIdle(context, views, layout)
                views.setOnClickPendingIntent(android.R.id.background, NowPlayingWidgetIntents.openApp(context))
                buttonsFor(layout).forEachIndexed { index, (viewId, action) ->
                    views.setOnClickPendingIntent(
                        viewId,
                        NowPlayingWidgetIntents.broadcast(context, this::class.java, action, index)
                    )
                }
                ids.forEach { appWidgetManager.updateAppWidget(it, views) }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        WidgetStyleStore.remove(context, appWidgetIds)
    }

    // resizing changes how much room the lyrics have (a short 2x2 drops the next line), so the service redraws
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        if (!MusicService.isRunning) return
        val intent = Intent(context, MusicService::class.java).apply {
            action = WidgetActions.UPDATE_WIDGET
        }
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {

        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            WidgetActions.PLAY_PAUSE,
            WidgetActions.NEXT,
            WidgetActions.PREVIOUS,
            WidgetActions.LIKE,
            WidgetActions.REPEAT -> {
                val serviceIntent = Intent(context, MusicService::class.java).apply {
                    action = intent.action
                    putExtras(intent)
                }
                try {
                    ContextCompat.startForegroundService(context, serviceIntent)
                } catch (e: Exception) {

                }
            }
        }
    }
}

class NowPlaying2x2WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_2x2

    override val styleLayouts = listOf(R.layout.widget_np_2x2, R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2, R.layout.widget_np_art_2x2_s3)

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2 -> listOf(R.id.widget_np_play to WidgetActions.PLAY_PAUSE)
        else -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
    }
}

class NowPlayingArt2x2WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_art_2x2

    override val styleLayouts = listOf(R.layout.widget_np_art_2x2, R.layout.widget_np_2x2, R.layout.widget_np_art_2x2_s2, R.layout.widget_np_art_2x2_s3)

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_2x2, R.layout.widget_np_art_2x2_s3 -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
        else -> listOf(R.id.widget_np_play to WidgetActions.PLAY_PAUSE)
    }
}

class NowPlayingArt2x2S2WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_art_2x2_s2

    override val styleLayouts = listOf(R.layout.widget_np_art_2x2_s2, R.layout.widget_np_2x2, R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s3)

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_2x2, R.layout.widget_np_art_2x2_s3 -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
        else -> listOf(R.id.widget_np_play to WidgetActions.PLAY_PAUSE)
    }
}

class NowPlayingArt2x2S3WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_art_2x2_s3

    override val styleLayouts = listOf(R.layout.widget_np_art_2x2_s3, R.layout.widget_np_2x2, R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2)

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_2x2, R.layout.widget_np_art_2x2_s3 -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
        else -> listOf(R.id.widget_np_play to WidgetActions.PLAY_PAUSE)
    }
}

class NowPlayingArt4x2WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_art_4x2

    override val styleLayouts = listOf(R.layout.widget_np_art_4x2, R.layout.widget_np_4x2)

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_4x2 -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
            R.id.widget_np_like to WidgetActions.LIKE,
        )
        else -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
    }
}

class NowPlaying4x1WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_4x1

    override val styleLayouts = listOf(R.layout.widget_np_4x1)

    override fun buttonsFor(layout: Int) = listOf(
        R.id.widget_np_like to WidgetActions.LIKE,
        R.id.widget_np_prev to WidgetActions.PREVIOUS,
        R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
        R.id.widget_np_next to WidgetActions.NEXT,
        R.id.widget_np_repeat to WidgetActions.REPEAT,
    )
}

class NowPlaying4x2WidgetReceiver : NowPlayingWidgetReceiver() {
    override val layoutRes = R.layout.widget_np_4x2

    override val styleLayouts = listOf(R.layout.widget_np_4x2, R.layout.widget_np_art_4x2)

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_art_4x2 -> listOf(
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
        else -> listOf(
            R.id.widget_np_like to WidgetActions.LIKE,
            R.id.widget_np_prev to WidgetActions.PREVIOUS,
            R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
            R.id.widget_np_next to WidgetActions.NEXT,
        )
    }
}

// the pending intents the now playing widgets share, whether the receiver or the manager draws them
object NowPlayingWidgetIntents {

    fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    // slot keeps the request codes of one widget's buttons apart
    fun broadcast(context: Context, receiver: Class<*>, action: String, slot: Int): PendingIntent {
        val intent = Intent(context, receiver).apply { this.action = action }
        return PendingIntent.getBroadcast(
            context,
            100 + slot,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
