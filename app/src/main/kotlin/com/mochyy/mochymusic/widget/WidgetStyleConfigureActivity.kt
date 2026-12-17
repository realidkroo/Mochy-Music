package com.mochyy.mochymusic.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.di.WidgetPreviewEntryPoint
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.theme.MochyTheme
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay

// asked by the system right after a widget is placed, and again on reconfigure: pick this widget's style, everything else about it stays
class WidgetStyleConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // backing out of a fresh placement must remove the placeholder widget instead of leaving it stuck
        setResult(RESULT_CANCELED)

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge()
        val component = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider
        val options = choicesFor(component?.className)
        if (options.size < 2) {
            finish()
            return
        }
        val defaultLayout = options.first().layout

        setContent {
            MochyTheme {
                val context = LocalContext.current
                var picked by remember {
                    mutableIntStateOf(WidgetStyleStore.styleFor(context, appWidgetId, defaultLayout))
                }
                val live = rememberLiveWidgetState()
                val navBottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(top = sheetHandleRoom() + 24.dp, bottom = 12.dp + navBottom)
                            .padding(horizontal = 16.dp),
                    ) {
                        SheetLabel(stringResource(R.string.widget_config_title), Modifier.padding(start = 4.dp, bottom = 4.dp))
                        // the small 2x2 cards sit two per row, the wide 4x2 ones keep the full width
                        val columns = if (options.first().widthDp <= 110) 2 else 1
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            options.chunked(columns).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    row.forEach { option ->
                                        StyleCard(
                                            option = option,
                                            picked = picked == option.layout,
                                            state = live,
                                            onClick = {
                                                picked = option.layout
                                                applyStyle(option.layout)
                                            },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    // keep the last card the same width when a row has an odd number
                                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // a tap on a style is the whole choice: save it for this widget, redraw it and close the sheet
    private fun applyStyle(layout: Int) {
        WidgetStyleStore.save(this, appWidgetId, layout)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        // redraw this one widget straight away with its new style, the service draws the rest
        if (MusicService.isRunning) {
            val redraw = Intent(this, MusicService::class.java).apply { action = WidgetActions.UPDATE_WIDGET }
            try {
                ContextCompat.startForegroundService(this, redraw)
            } catch (_: Exception) {
            }
        }
        finish()
    }

    private data class StyleOption(
        @LayoutRes val layout: Int,
        @StringRes val title: Int,
        val widthDp: Int,
        val heightDp: Int,
        val receiver: Class<*>? = null,
    )

    private fun choicesFor(className: String?): List<StyleOption> = when (className) {
        NowPlaying2x2WidgetReceiver::class.java.name,
        -> listOf(
            StyleOption(
                R.layout.widget_np_2x2,
                R.string.widget_config_style_lyrics,
                110, 110,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2,
                R.string.widget_config_style_artwork,
                110, 110,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2_s2,
                R.string.widget_config_style_artwork_s2,
                110, 110,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2_s3,
                R.string.widget_config_style_artwork_s3,
                110, 110,
            ),
        )

        NowPlaying4x2WidgetReceiver::class.java.name,
        -> listOf(
            StyleOption(
                R.layout.widget_np_4x2,
                R.string.widget_config_style_lyrics,
                300, 138,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_art_4x2,
                R.string.widget_config_style_artwork_4x2,
                300, 138,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s2,
                R.string.widget_config_style_s2,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s3,
                R.string.widget_config_style_s3,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s4,
                R.string.widget_config_style_s4,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s5,
                R.string.widget_config_style_s5,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s6,
                R.string.widget_config_style_s6,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
        )

        else -> emptyList()
    }

    // the song playing right now, read from the running service: the preview draws exactly what the home screen widget would
    @Composable
    private fun rememberLiveWidgetState(): WidgetPreviewState? {
        val context = LocalContext.current
        // nothing playing means nothing live to show: the plain layout preview stands in
        val live = MusicService.isRunning
        var state by remember { mutableStateOf<WidgetPreviewState?>(null) }
        var mediaId by remember { mutableStateOf<String?>(null) }
        var isLiked by remember { mutableStateOf(false) }
        var controller by remember { mutableStateOf<MediaController?>(null) }

        DisposableEffect(live) {
            // only when something is already playing: connecting would otherwise start the service for a preview
            if (!live) return@DisposableEffect onDispose { }
            val token = SessionToken(context, ComponentName(context, MusicService::class.java))
            val pending = MediaController.Builder(context, token).buildAsync()
            pending.addListener({
                controller = runCatching { pending.get() }.getOrNull()
            }, ContextCompat.getMainExecutor(context))
            onDispose {
                controller?.release()
                controller = null
                MediaController.releaseFuture(pending)
            }
        }

        // follow the player: song, play state, modes and position
        LaunchedEffect(controller) {
            val active = controller ?: return@LaunchedEffect
            while (true) {
                val metadata = active.mediaMetadata
                mediaId = active.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
                state = WidgetPreviewState(
                    title = metadata.title?.toString()?.ifBlank { null } ?: context.getString(R.string.no_song_playing),
                    artist = metadata.artist?.toString()?.ifBlank { null } ?: context.getString(R.string.tap_to_open),
                    artworkUri = metadata.artworkUri?.toString(),
                    isPlaying = active.isPlaying,
                    duration = active.duration.takeIf { it > 0 } ?: 0,
                    currentPosition = active.currentPosition.coerceAtLeast(0),
                    repeatMode = active.repeatMode,
                    shuffleEnabled = active.shuffleModeEnabled,
                )
                delay(1_000)
            }
        }

        // the heart is the song's own liked flag in the library, not something the player carries
        LaunchedEffect(mediaId) {
            val id = mediaId ?: return@LaunchedEffect
            val database = EntryPointAccessors.fromApplication(context.applicationContext, WidgetPreviewEntryPoint::class.java).database()
            isLiked = database.getSongById(id)?.song?.liked == true
        }

        return state?.copy(isLiked = isLiked)
    }

    // one style: the widget drawn full width on top, then its name and the radio mark below
    @Composable
    private fun StyleCard(option: StyleOption, picked: Boolean, state: WidgetPreviewState?, onClick: () -> Unit, modifier: Modifier = Modifier) {
        val shape = RoundedCornerShape(16.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = modifier
                .clip(shape)
                .background(MenuRowSurface)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = RemoteFocus,
                    onClick = onClick,
                )
                .semantics { selected = picked }
                .padding(12.dp),
        ) {
            StylePreview(option, state, picked)
            Text(
                text = stringResource(option.title),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    // the widget exactly as the launcher will draw it, through the widget's own drawing code, inflated here in our own process
    @Composable
    private fun StylePreview(option: StyleOption, state: WidgetPreviewState?, picked: Boolean) {
        val context = LocalContext.current
        val shape = RoundedCornerShape(16.dp)
        // only the picked card follows the clock, redrawing every card once a second would jank the sheet
        val position = if (picked) state?.currentPosition ?: 0L else 0L
        var views by remember(option.layout) { mutableStateOf<android.widget.RemoteViews?>(null) }

        var widthDp by remember { mutableIntStateOf(option.widthDp) }
        var heightDp by remember { mutableIntStateOf(option.heightDp) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(option.widthDp.toFloat() / option.heightDp)
                .clip(shape)
                .onSizeChanged {
                    val density = context.resources.displayMetrics.density
                    widthDp = (it.width / density).toInt()
                    heightDp = (it.height / density).toInt()
                }
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
        ) {
            val current = state
            LaunchedEffect(option.layout, current?.title, current?.artist, current?.artworkUri, current?.isPlaying, current?.isLiked, current?.repeatMode, current?.shuffleEnabled, position) {
                if (current == null) {
                    // nothing live to draw: fall back to the plain layout
                    views = null
                    return@LaunchedEffect
                }
                val manager = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    WidgetPreviewEntryPoint::class.java,
                ).widgetManager()
                val options = Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
                }
                views = manager.previewRemoteViews(
                    layout = option.layout,
                    receiver = option.receiver ?: NowPlaying2x2WidgetReceiver::class.java,
                    options = options,
                    state = current.copy(currentPosition = position),
                )
            }
            val drawn = views
            AndroidView(
                factory = { FrameLayout(it) },
                update = { host ->
                    host.removeAllViews()
                    // before the first drawing lands, the plain layout keeps the card from flashing empty
                    val child = drawn?.apply(context, host)
                        ?: android.view.LayoutInflater.from(context).inflate(option.layout, host, false)
                    child.disableClicks()
                    host.addView(child)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

// the preview must never fire a widget's real pending intents when a control is tapped
private fun android.view.View.disableClicks() {
    isClickable = false
    if (this is android.view.ViewGroup) {
        for (i in 0 until childCount) getChildAt(i).disableClicks()
    }
}
