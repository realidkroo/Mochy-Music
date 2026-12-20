// WidgetStyleConfigureActivity.kt

package com.mochyy.mochymusic.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.di.WidgetPreviewEntryPoint
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.playback.MusicService.MusicBinder
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.PopupSheetHost
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.screens.update.SheetPrimaryButton
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.MochyTheme
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.lookFill
import com.mochyy.mochymusic.ui.utils.MochyMotion
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay

// asked by the system right after a widget is placed, and again on reconfigure: pick this widget's style, everything else about it stays
class WidgetStyleConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    // the running player, read for the live preview; null while nothing is playing
    private var musicService by mutableStateOf<MusicService?>(null)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicBinder) musicService = service.service
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            musicService = null
        }
    }

    override fun onStart() {
        super.onStart()
        // only ever join the service that is already playing: binding would otherwise start it just for a preview
        if (MusicService.isRunning) {
            runCatching { bindService(Intent(this, MusicService::class.java), serviceConnection, BIND_AUTO_CREATE) }
        }
    }

    override fun onStop() {
        runCatching { unbindService(serviceConnection) }
        musicService = null
        super.onStop()
    }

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
                val picked by remember {
                    mutableIntStateOf(WidgetStyleStore.styleFor(context, appWidgetId, defaultLayout))
                }
                // the style being confirmed, null shows the list
                var selected by remember { mutableStateOf<StyleOption?>(null) }
                val live = rememberLiveWidgetState(musicService)
                // kept across the list and the confirmation, so coming back lands where you left off
                val listScroll = rememberScrollState()
                val sheet = remember { PopupSheetState() }

                // the list, or the confirmation of the tapped style: both live in the one sheet and cross-fade between
                LaunchedEffect(sheet) {
                    sheet.show(onClosed = ::finish) {
                        // back from the confirmation returns to the list rather than closing the sheet
                        BackHandler(enabled = selected != null) { selected = null }
                        // the style card's preview flies into the confirmation's slot, so both screens share one bounds space
                        SharedTransitionLayout {
                        CompositionLocalProvider(LocalWidgetMorphScope provides this) {
                        BoxWithConstraints {
                        // one width for every preview: the list card is the narrowest place a preview lives,
                        // so the confirmation shows it at the same size instead of growing it, and the morph
                        // has no size to animate
                        val columns = if (options.first().widthDp <= 140) 2 else 1
                        val previewWidth = (if (columns == 2) (maxWidth - 8.dp) / 2 else maxWidth) - 24.dp
                        AnimatedContent(
                            targetState = selected,
                            contentKey = { it?.layout },
                            transitionSpec = {
                                (fadeIn(tween(350)) togetherWith fadeOut(tween(350)))
                                    .using(SizeTransform(clip = true) { _, _ -> MochyMotion.SheetSize })
                            },
                            label = "style_screen",
                        ) { confirming ->
                        CompositionLocalProvider(LocalWidgetMorphVisibility provides this) {
                            if (confirming == null) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.verticalScroll(listScroll),
                                ) {
                                    SheetLabel(
                                        stringResource(R.string.widget_config_title),
                                        Modifier.padding(start = 4.dp, bottom = 4.dp),
                                    )
                                    options.chunked(columns).forEach { row ->
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            row.forEach { option ->
                                                StyleCard(
                                                    option = option,
                                                    // frozen while confirming: the flying preview owns the live clock, a second ticking copy behind it just redraws twice
                                                    picked = selected == null && picked == option.layout,
                                                    previewWidth = previewWidth,
                                                    state = live,
                                                    onClick = { selected = option },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            // keep the last card the same width when a row has an odd number
                                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                    // room under the last row so it clears the navigation bar
                                    Spacer(Modifier.navigationBarsPadding().height(16.dp))
                                }
                            } else {
                                StyleConfirm(
                                    option = confirming,
                                    previewWidth = previewWidth,
                                    state = live,
                                    onBack = { selected = null },
                                    onAdd = { applyStyle(confirming.layout) },
                                )
                            }
                        }
                        }
                        }
                        }
                        }
                    }
                }

                // the sheet flies up over whatever is behind the window, the homescreen, with its own dim and drag to dismiss
                PopupSheetHost(states = listOf(sheet)) {
                    Box(Modifier.fillMaxSize())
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
        @StringRes val description: Int,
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
                R.string.widget_config_style_lyrics_desc,
                140, 140,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2,
                R.string.widget_config_style_artwork,
                R.string.widget_config_style_artwork_desc,
                140, 140,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2_s2,
                R.string.widget_config_style_artwork_s2,
                R.string.widget_config_style_artwork_s2_desc,
                140, 140,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2_s3,
                R.string.widget_config_style_artwork_s3,
                R.string.widget_config_style_artwork_s3_desc,
                140, 140,
            ),
            StyleOption(
                R.layout.widget_turntable,
                R.string.widget_config_style_turntable,
                R.string.widget_np_turntable_2x2_description,
                140, 140,
            ),
        )

        NowPlaying4x2WidgetReceiver::class.java.name,
        -> listOf(
            StyleOption(
                R.layout.widget_np_4x2,
                R.string.widget_config_style_lyrics,
                R.string.widget_config_style_lyrics_desc,
                300, 138,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_art_4x2,
                R.string.widget_config_style_artwork_4x2,
                R.string.widget_config_style_artwork_4x2_desc,
                300, 138,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s2,
                R.string.widget_config_style_s2,
                R.string.widget_config_style_s2_desc,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s3,
                R.string.widget_config_style_s3,
                R.string.widget_config_style_s3_desc,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s4,
                R.string.widget_config_style_s4,
                R.string.widget_config_style_s4_desc,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s5,
                R.string.widget_config_style_s5,
                R.string.widget_config_style_s5_desc,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
            StyleOption(
                R.layout.widget_np_4x2_s6,
                R.string.widget_config_style_s6,
                R.string.widget_config_style_s6_desc,
                380, 180,
                NowPlaying4x2WidgetReceiver::class.java,
            ),
        )

        else -> emptyList()
    }

    // the song playing right now, read straight from the running player: the preview draws exactly what the home screen widget would
    @Composable
    private fun rememberLiveWidgetState(service: MusicService?): WidgetPreviewState? {
        val context = LocalContext.current
        if (service == null) return null
        var state by remember { mutableStateOf<WidgetPreviewState?>(null) }

        // follow the player: song, artwork, play state, modes and position
        LaunchedEffect(service) {
            val database = EntryPointAccessors.fromApplication(context.applicationContext, WidgetPreviewEntryPoint::class.java).database()
            while (true) {
                // the player may still be starting up right after the bind, so a miss just waits for the next tick
                val player = runCatching { service.player }.getOrNull()
                if (player == null) {
                    delay(1_000)
                    continue
                }
                val metadata = player.currentMediaItem?.mediaMetadata
                val mediaId = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
                // the widget draws the library song's own cover and liked flag, so the preview reads the same row
                val song = mediaId?.let { runCatching { database.getSongById(it) }.getOrNull() }
                state = WidgetPreviewState(
                    title = metadata?.title?.toString()?.ifBlank { null } ?: context.getString(R.string.no_song_playing),
                    artist = metadata?.artist?.toString()?.ifBlank { null } ?: context.getString(R.string.tap_to_open),
                    artworkUri = song?.song?.thumbnailUrl,
                    isPlaying = player.isPlaying,
                    isLiked = song?.song?.liked == true,
                    duration = player.duration.takeIf { it > 0 } ?: 0,
                    currentPosition = player.currentPosition.coerceAtLeast(0),
                    repeatMode = player.repeatMode,
                    shuffleEnabled = player.shuffleModeEnabled,
                )
                delay(1_000)
            }
        }

        return state
    }

    // one style: the widget drawn full width on top, then its centred name below
    @Composable
    private fun StyleCard(option: StyleOption, picked: Boolean, previewWidth: Dp, state: WidgetPreviewState?, onClick: () -> Unit, modifier: Modifier = Modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = RemoteFocus,
                    onClick = onClick,
                )
                .semantics { selected = picked }
                .padding(12.dp),
        ) {
            StylePreview(option, state, picked, previewWidth, modifier = Modifier.widgetPreviewSource("widget-style-${option.layout}"))
            Text(
                text = stringResource(option.title),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    // the second screen: the tapped style big and live, what it looks like, and the one button that actually saves it
    @Composable
    private fun StyleConfirm(option: StyleOption, previewWidth: Dp, state: WidgetPreviewState?, onBack: () -> Unit, onAdd: () -> Unit) {
        val haptics = LocalMochyHaptics.current
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // the round back button the app's own screens use
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .lookFill(Color(0xFF2C2C2E), CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = RemoteFocus,
                        ) {
                            haptics.play(HapticCue.TAP)
                            onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back_ios),
                        contentDescription = stringResource(R.string.widget_config_back),
                        tint = LookTheme.ink ?: Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Text(
                    text = stringResource(option.title),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            // the widget at its own size, centred: a 2x2 blown up to the full width would stretch its art and break its look
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                // the vertical room is outside the morph: inside it would animate the height too, which is exactly what we are removing
                Box(Modifier.padding(vertical = 60.dp)) {
                    StylePreview(
                        option,
                        state,
                        picked = true,
                        previewWidth,
                        modifier = Modifier.widgetPreviewTarget("widget-style-${option.layout}"),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(option.description),
                color = Color.White.copy(alpha = 0.64f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(20.dp))
            SheetPrimaryButton(stringResource(R.string.widget_config_add_to_home), onAdd, primary = true)
            // room under the button so it clears the navigation bar
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }

    // the widget exactly as the launcher will draw it, through the widget's own drawing code, inflated here in our own process
    @Composable
    private fun StylePreview(option: StyleOption, state: WidgetPreviewState?, picked: Boolean, previewWidth: Dp? = null, modifier: Modifier = Modifier) {
        val context = LocalContext.current
        val shape = RoundedCornerShape(16.dp)
        // only the picked card follows the clock, redrawing every card once a second would jank the sheet
        val position = if (picked) state?.currentPosition ?: 0L else 0L
        var views by remember(option.layout) { mutableStateOf<android.widget.RemoteViews?>(null) }

        var widthDp by remember { mutableIntStateOf(option.widthDp) }
        var heightDp by remember { mutableIntStateOf(option.heightDp) }
        Box(
            modifier = modifier
                // one shared width on both screens, so the morph only moves the preview and never resizes it
                .width(previewWidth ?: option.widthDp.dp)
                .aspectRatio(option.widthDp.toFloat() / option.heightDp)
                .clip(shape)
                .onSizeChanged {
                    val density = context.resources.displayMetrics.density
                    widthDp = (it.width / density).toInt()
                    heightDp = (it.height / density).toInt()
                },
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
