package com.mochyy.mochymusic.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.SheetIcon
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetOptionRow
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.theme.MochyTheme
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.playback.MusicService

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
        val defaultLayout = when (component?.className) {
            NowPlayingArt2x2S2WidgetReceiver::class.java.name -> R.layout.widget_np_art_2x2_s2
            NowPlayingArt2x2S3WidgetReceiver::class.java.name -> R.layout.widget_np_art_2x2_s3
            NowPlayingArt2x2WidgetReceiver::class.java.name -> R.layout.widget_np_art_2x2
            NowPlayingArt4x2WidgetReceiver::class.java.name -> R.layout.widget_np_art_4x2
            else -> options.first().layout
        }

        setContent {
            MochyTheme {
                val context = LocalContext.current
                var picked by remember {
                    mutableIntStateOf(WidgetStyleStore.styleFor(context, appWidgetId, defaultLayout))
                }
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
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            options.forEach { option ->
                                val isPicked = picked == option.layout
                                SheetOptionRow(
                                    title = stringResource(option.title),
                                    subtitle = stringResource(option.description),
                                    subtitleLines = 2,
                                    modifier = Modifier.semantics { selected = isPicked },
                                    onClick = { picked = option.layout },
                                    leading = { StylePreview(option.layout, option.widthDp, option.heightDp, isPicked) },
                                    trailing = { ChoiceMark(isPicked) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        SheetPillButton(
                            text = stringResource(android.R.string.ok),
                            onClick = {
                                WidgetStyleStore.save(this@WidgetStyleConfigureActivity, appWidgetId, picked)
                                setResult(
                                    RESULT_OK,
                                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId),
                                )
                                // redraw this one widget straight away with its new style, the service draws the rest
                                if (MusicService.isRunning) {
                                    val redraw = Intent(
                                        this@WidgetStyleConfigureActivity,
                                        MusicService::class.java,
                                    ).apply { action = WidgetActions.UPDATE_WIDGET }
                                    try {
                                        ContextCompat.startForegroundService(this@WidgetStyleConfigureActivity, redraw)
                                    } catch (_: Exception) {
                                    }
                                }
                                finish()
                            },
                        )
                    }
                }
            }
        }
    }

    private data class StyleOption(
        @LayoutRes val layout: Int,
        @StringRes val title: Int,
        @StringRes val description: Int,
        val widthDp: Int,
        val heightDp: Int,
    )

    private fun choicesFor(className: String?): List<StyleOption> = when (className) {
        NowPlaying2x2WidgetReceiver::class.java.name,
        NowPlayingArt2x2WidgetReceiver::class.java.name,
        NowPlayingArt2x2S2WidgetReceiver::class.java.name,
        NowPlayingArt2x2S3WidgetReceiver::class.java.name,
        -> listOf(
            StyleOption(
                R.layout.widget_np_2x2,
                R.string.widget_config_style_lyrics,
                R.string.widget_config_style_lyrics_desc,
                110, 110,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2,
                R.string.widget_config_style_artwork,
                R.string.widget_config_style_artwork_desc,
                110, 110,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2_s2,
                R.string.widget_config_style_artwork_s2,
                R.string.widget_config_style_artwork_s2_desc,
                110, 110,
            ),
            StyleOption(
                R.layout.widget_np_art_2x2_s3,
                R.string.widget_config_style_artwork_s3,
                R.string.widget_config_style_artwork_s3_desc,
                110, 110,
            ),
        )

        NowPlaying4x2WidgetReceiver::class.java.name,
        NowPlayingArt4x2WidgetReceiver::class.java.name,
        -> listOf(
            StyleOption(
                R.layout.widget_np_4x2,
                R.string.widget_config_style_lyrics,
                R.string.widget_config_style_lyrics_desc,
                300, 180,
            ),
            StyleOption(
                R.layout.widget_np_art_4x2,
                R.string.widget_config_style_artwork,
                R.string.widget_config_style_artwork_desc,
                300, 180,
            ),
        )

        else -> emptyList()
    }

    // the widget exactly as the launcher will draw it, inflated here in our own process where every view is allowed
    @Composable
    private fun StylePreview(@LayoutRes layout: Int, widthDp: Int, heightDp: Int, picked: Boolean) {
        val context = LocalContext.current
        val shape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .width(widthDp.dp.coerceAtMost(180.dp))
                .height((widthDp.dp.coerceAtMost(180.dp) * heightDp / widthDp))
                .clip(shape)
                .border(if (picked) 2.dp else 1.dp, Color.White.copy(alpha = if (picked) 0.9f else 0.12f), shape),
        ) {
            AndroidView(
                factory = { ctx ->
                    LayoutInflater.from(ctx).inflate(layout, null).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    // the radio mark a pick-one sheet's rows show
    @Composable
    private fun ChoiceMark(selected: Boolean) {
        SheetIcon(
            icon = if (selected) R.drawable.radio_button_checked else R.drawable.radio_button_unchecked,
            tint = if (selected) Color.White else Color.White.copy(alpha = 0.4f),
        )
    }
}
