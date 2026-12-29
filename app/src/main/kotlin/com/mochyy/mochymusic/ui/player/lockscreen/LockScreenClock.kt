package com.mochyy.mochymusic.ui.player.lockscreen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.Player
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.extensions.togglePlayPause
import com.mochyy.mochymusic.ui.player.flagship.AnimatedPlayGlyph
import com.mochyy.mochymusic.ui.player.flagship.AnimatedSkipGlyph
import com.mochyy.mochymusic.ui.player.flagship.SkipCycleState
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

// current wall clock and date for the lock screen header and module lock screen placeholders
@Immutable
internal data class LockScreenTime(
    val time: String,
    val date: String,
    val shortDate: String,
    val day: String,
    val hours: String,
    val minutes: String,
    val period: String,
)

internal fun currentLockScreenTime(context: Context, millis: Long = System.currentTimeMillis()): LockScreenTime {
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    val is24 = DateFormat.is24HourFormat(context)
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    val minute = calendar.get(Calendar.MINUTE)
    val shownHour = if (is24) hour else (hour % 12).takeIf { it != 0 } ?: 12
    val hoursStr = if (is24) shownHour.toString().padStart(2, '0') else shownHour.toString()
    val minutesStr = minute.toString().padStart(2, '0')
    val period = if (is24) "" else DateFormat.format("a", calendar).toString()
    // "Sat, 7 dec" style matching the lock screen header design
    val weekday = DateFormat.format("EEE", calendar).toString()
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    val month = DateFormat.format("MMM", calendar).toString().lowercase(Locale.getDefault())
    val compactDate = "$weekday, $day $month"
    val fullDate = DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd"), calendar).toString()
    return LockScreenTime(
        time = "$hoursStr:$minutesStr",
        date = compactDate,
        shortDate = fullDate,
        day = "$weekday $day ${DateFormat.format("MMM", calendar)}",
        hours = hoursStr,
        minutes = minutesStr,
        period = period,
    )
}

@Composable
internal fun rememberLockScreenTime(live: Boolean): LockScreenTime {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    if (live) {
        DisposableEffect(context) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    now = System.currentTimeMillis()
                }
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            now = System.currentTimeMillis()
            onDispose { context.unregisterReceiver(receiver) }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { now = System.currentTimeMillis() }
    }
    return remember(now) { currentLockScreenTime(context, now) }
}

// single sleek centered row: "5:23   Sat, 7 dec"
@Composable
internal fun LockScreenClockHeader(
    time: LockScreenTime,
    modifier: Modifier = Modifier,
    alpha: Float = 0.88f,
) {
    val shadow = remember {
        Shadow(color = Color.Black.copy(alpha = 0.35f), offset = Offset(0f, 1.5f), blurRadius = 8f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier,
    ) {
        Text(
            text = time.time,
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = (-0.02).em,
                color = Color.White.copy(alpha = alpha),
                shadow = shadow,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = time.date,
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                letterSpacing = (-0.015).em,
                color = Color.White.copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f)),
                shadow = shadow,
            ),
        )
    }
}

// single-line inline song title (bold) + artist (smaller muted) matching both built-in lock screens
@Composable
internal fun LockScreenTitleInline(
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = modifier,
    ) {
        Text(
            text = title.ifBlank { "Mochy" },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 23.sp,
                letterSpacing = (-0.03).em,
                color = Color.White,
            ),
            modifier = Modifier.weight(1f, fill = false),
        )
        if (artist.isNotBlank()) {
            Spacer(Modifier.width(9.dp))
            Text(
                text = artist,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    letterSpacing = (-0.015).em,
                    color = Color.White.copy(alpha = 0.62f),
                ),
            )
        }
    }
}

// left-aligned flagship transport glyphs (prev, play/pause, next) for both Flagship and Turntable lock screens
@Composable
internal fun LockScreenTransportRow(
    isPlaying: Boolean,
    playbackState: Int,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    skipWidth: Dp = 27.dp,
    playHeight: Dp = 20.dp,
    spacing: Dp = 22.dp,
    onInteraction: () -> Unit = {},
) {
    val connection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val prevCycle = remember { SkipCycleState() }
    val nextCycle = remember { SkipCycleState() }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        modifier = modifier,
    ) {
        LockTransportButton(
            enabled = interactive && canSkipPrevious,
            alpha = if (canSkipPrevious || !interactive) 1f else 0.42f,
            onClick = {
                onInteraction()
                scope.launch { prevCycle.step() }
                connection?.seekToPrevious()
            },
        ) {
            AnimatedSkipGlyph(
                cycle = prevCycle,
                backwards = true,
                color = Color.White,
                width = skipWidth,
            )
        }

        LockTransportButton(
            enabled = interactive,
            alpha = 1f,
            onClick = {
                onInteraction()
                val c = connection ?: return@LockTransportButton
                if (playbackState == Player.STATE_ENDED) {
                    c.player.seekTo(0, 0)
                    c.player.playWhenReady = true
                } else {
                    c.togglePlayPause()
                }
            },
        ) {
            AnimatedPlayGlyph(
                playing = isPlaying,
                color = Color.White,
                height = playHeight,
            )
        }

        LockTransportButton(
            enabled = interactive && canSkipNext,
            alpha = if (canSkipNext || !interactive) 1f else 0.42f,
            onClick = {
                onInteraction()
                scope.launch { nextCycle.step() }
                connection?.seekToNext()
            },
        ) {
            AnimatedSkipGlyph(
                cycle = nextCycle,
                backwards = false,
                color = Color.White,
                width = skipWidth,
            )
        }
    }
}

@Composable
private fun LockTransportButton(
    enabled: Boolean,
    alpha: Float,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "lockTransportPress",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 36.dp, height = 34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .then(
                if (enabled) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ) else Modifier
            ),
    ) {
        content()
    }
}
