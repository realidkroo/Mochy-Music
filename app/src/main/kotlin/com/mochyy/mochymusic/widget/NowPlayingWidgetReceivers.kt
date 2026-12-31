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
    const val SHUFFLE = "com.mochyy.mochymusic.widget.SHUFFLE"

    fun isOne(action: String?): Boolean = action?.startsWith("com.mochyy.mochymusic.widget.") == true
}

// one request-code slot per action, so the idle card and the service never wire the same button differently
internal fun slotFor(action: String): Int = when (action) {
    WidgetActions.PREVIOUS -> 0
    WidgetActions.PLAY_PAUSE -> 1
    WidgetActions.NEXT -> 2
    WidgetActions.LIKE -> 3
    WidgetActions.REPEAT -> 4
    WidgetActions.SHUFFLE -> 6
    else -> 5
}

// the buttons of each 4x2 style, in one place so the idle card and the service wire the same views
internal fun buttonsFor4x2(layout: Int): List<Pair<Int, String>> = when (layout) {
    R.layout.widget_np_4x2 -> listOf(
        R.id.widget_np_like to WidgetActions.LIKE,
        R.id.widget_np_prev to WidgetActions.PREVIOUS,
        R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
        R.id.widget_np_next to WidgetActions.NEXT,
    )
    R.layout.widget_np_4x2_s4 -> listOf(
        R.id.widget_np_like to WidgetActions.LIKE,
        R.id.widget_np_shuffle to WidgetActions.SHUFFLE,
        R.id.widget_np_repeat to WidgetActions.REPEAT,
        R.id.widget_np_prev to WidgetActions.PREVIOUS,
        R.id.widget_np_next to WidgetActions.NEXT,
        R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
    )
    R.layout.widget_np_4x2_s5 -> listOf(
        R.id.widget_np_shuffle to WidgetActions.SHUFFLE,
        R.id.widget_np_repeat to WidgetActions.REPEAT,
        R.id.widget_np_prev to WidgetActions.PREVIOUS,
        R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
        R.id.widget_np_next to WidgetActions.NEXT,
    )
    R.layout.widget_np_4x2_s3, R.layout.widget_np_4x2_s6 -> listOf(
        R.id.widget_np_prev to WidgetActions.PREVIOUS,
        R.id.widget_np_next to WidgetActions.NEXT,
        R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
    )
    else -> listOf(
        R.id.widget_np_prev to WidgetActions.PREVIOUS,
        R.id.widget_np_play to WidgetActions.PLAY_PAUSE,
        R.id.widget_np_next to WidgetActions.NEXT,
    )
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
            R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2, R.layout.widget_np_art_2x2_s3, R.layout.widget_np_art_4x2,
            R.layout.widget_np_4x2_s2, R.layout.widget_np_4x2_s3, R.layout.widget_np_4x2_s4,
            R.layout.widget_np_4x2_s5, R.layout.widget_np_4x2_s6 -> {
                views.setTextViewText(R.id.widget_np_title, context.getString(R.string.not_playing))
                views.setTextViewText(R.id.widget_np_artist, context.getString(R.string.tap_to_play))
            }
            R.layout.widget_np_4x1 -> {
                views.setTextViewText(R.id.widget_np_title, context.getString(R.string.not_playing))
            }
            R.layout.widget_np_4x2 -> {
                views.setTextViewText(R.id.widget_np_lyric_a, context.getString(R.string.not_playing))
                views.setTextViewText(R.id.widget_np_next_a, context.getString(R.string.tap_to_play))
            }
            // the turntable has no text, its default art already stands in for a cover
            R.layout.widget_turntable ->
                views.setContentDescription(R.id.widget_turntable_album_art, context.getString(R.string.not_playing))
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
                buttonsFor(layout).forEach { (viewId, action) ->
                    views.setOnClickPendingIntent(
                        viewId,
                        NowPlayingWidgetIntents.broadcast(context, this::class.java, action, slotFor(action))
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
            WidgetActions.REPEAT,
            WidgetActions.SHUFFLE -> {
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

    override val styleLayouts = listOf(
        R.layout.widget_np_2x2, R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2, R.layout.widget_np_art_2x2_s3,
        R.layout.widget_turntable,
    )

    override fun buttonsFor(layout: Int) = when (layout) {
        R.layout.widget_np_art_2x2, R.layout.widget_np_art_2x2_s2 -> listOf(R.id.widget_np_play to WidgetActions.PLAY_PAUSE)
        R.layout.widget_turntable -> listOf(
            R.id.widget_turntable_prev_button to WidgetActions.PREVIOUS,
            R.id.widget_turntable_play_container to WidgetActions.PLAY_PAUSE,
            R.id.widget_turntable_next_button to WidgetActions.NEXT,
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

    override val styleLayouts = listOf(
        R.layout.widget_np_4x2, R.layout.widget_np_art_4x2,
        R.layout.widget_np_4x2_s2, R.layout.widget_np_4x2_s3, R.layout.widget_np_4x2_s4,
        R.layout.widget_np_4x2_s5, R.layout.widget_np_4x2_s6,
    )

    override fun buttonsFor(layout: Int) = buttonsFor4x2(layout)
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
