// ShuffleHoldMenu.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.playback.queues.ShuffleStyle
import com.mochyy.mochymusic.ui.player.styles.LocalStyleInteractive
import com.mochyy.mochymusic.ui.theme.LookTheme

/**
 * Press and hold the shuffle [button] for a small menu of the ways to shuffle. The hold is read here, around the
 * button, so any button works as it is and its tap stays its own. [play] starts a page's own shuffled queue; without
 * it the menu shuffles what's playing.
 */
@Composable
fun ShuffleHoldMenu(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    play: (() -> Unit)? = null,
    button: @Composable () -> Unit,
) {
    val connection = LocalPlayerConnection.current
    if (!enabled || connection == null) {
        Box(modifier) { button() }
        return
    }
    var open by remember { mutableStateOf(false) }
    val haptics = LocalMochyHaptics.current
    // a player skin stays laid out while the player is closed, and takes no touches then
    val interactive by rememberUpdatedState(LocalStyleInteractive.current)

    Box(
        modifier.pointerInput(connection) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!interactive() || !connection.canPickShuffle) return@awaitEachGesture
                try {
                    withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation(PointerEventPass.Initial) }
                } catch (_: PointerEventTimeoutCancellationException) {
                    haptics.play(HapticCue.LONG_PRESS)
                    open = true
                    // the rest of this touch is the hold's, so letting go isn't a tap on the button too
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
        },
    ) {
        button()
        if (open) {
            val shuffleOn by connection.shuffleModeEnabled.collectAsState()
            val style by connection.shuffleStyle.collectAsState()
            LookDropdownMenu(expanded = true, onDismissRequest = { open = false }) {
                ShuffleStyle.entries.forEach { entry ->
                    ShuffleMenuRow(entry, picked = play == null && shuffleOn && style == entry) {
                        open = false
                        when {
                            play == null -> connection.shuffleAs(entry)
                            else -> {
                                if (entry != ShuffleStyle.NORMAL) connection.shuffleNextQueueAs(entry)
                                play()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShuffleMenuRow(style: ShuffleStyle, picked: Boolean, onClick: () -> Unit) {
    val ink = LookTheme.ink ?: Color.White
    val (icon, title, hint) = when (style) {
        ShuffleStyle.NORMAL -> Triple(R.drawable.shuffle, R.string.shuffle, null)
        ShuffleStyle.SPREAD -> Triple(R.drawable.artist, R.string.shuffle_spread, R.string.shuffle_spread_hint)
        ShuffleStyle.SMART -> Triple(R.drawable.sparks, R.string.shuffle_smart, R.string.shuffle_smart_hint)
    }
    LookDropdownMenuItem(
        text = {
            Column {
                Text(text = stringResource(title), color = ink)
                if (hint != null) Text(text = stringResource(hint), color = LookTheme.muted ?: ink.copy(alpha = 0.6f), fontSize = 12.sp, lineHeight = 15.sp)
            }
        },
        leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null, tint = ink, modifier = Modifier.size(20.dp)) },
        trailingIcon = if (picked) {
            { Icon(painter = painterResource(R.drawable.check), contentDescription = stringResource(R.string.shuffle_picked), tint = ink, modifier = Modifier.size(18.dp)) }
        } else {
            null
        },
        onClick = onClick,
    )
}
