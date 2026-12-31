package com.mochyy.mochymusic.ui.player.studio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.player.CoverDrop
import kotlin.math.roundToInt

// room for a finger round the small capsule
private val TouchWidth = 120.dp
private val TouchHeight = 64.dp

private val CapsuleWidth = 58.dp
private val CapsuleHeight = 40.dp
private val GrabberWidth = 26.dp
private val GrabberHeight = 4.dp

// from the capsule's middle to each chevron
private val ChevronAt = 11.dp
private val SmallChevron = 11.dp

// a dimmed chevron says the cover can't go any further that way
private const val NoFurther = 0.3f

// the grip on the full cover's top: it stays under the finger and the cover comes along
@Composable
internal fun CoverPullHandle(
    drop: CoverDrop,
    // where it hangs with nothing pulled
    top: Dp,
    // 0 while the editor is somewhere else, read while drawing
    shown: () -> Float,
    enabled: Boolean,
    label: String,
    modifier: Modifier = Modifier,
) {
    val haptics by rememberUpdatedState(LocalMochyHaptics.current)
    val press by animateFloatAsState(if (drop.held) 1f else 0f, spring(dampingRatio = 1f, stiffness = 700f), label = "coverPullPress")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset { IntOffset(0, (top.toPx() - TouchHeight.toPx() / 2f + drop.now()).roundToInt()) }
            .size(TouchWidth, TouchHeight)
            .graphicsLayer { alpha = shown().coerceIn(0f, 1f) }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(drop.share(), 0f..1f)
                setProgress { drop.moveTo(it); true }
            }
            .then(if (enabled) Modifier.pulls(drop) { haptics.play(HapticCue.TICK) } else Modifier),
    ) {
        Canvas(Modifier.size(CapsuleWidth, CapsuleHeight).graphicsLayer { scaleX = 1f + 0.08f * press; scaleY = scaleX }) {
            drawRoundRect(Color.Black.copy(alpha = 0.45f + 0.12f * press), cornerRadius = CornerRadius(size.height / 2f))
            val grabber = Size(GrabberWidth.toPx(), GrabberHeight.toPx())
            drawRoundRect(
                Color.White.copy(alpha = 0.95f),
                topLeft = Offset((size.width - grabber.width) / 2f, (size.height - grabber.height) / 2f),
                size = grabber,
                cornerRadius = CornerRadius(grabber.height / 2f),
            )
            for (up in listOf(true, false)) {
                val y = center.y + ChevronAt.toPx() * (if (up) -1f else 1f)
                drawChevron(Offset(center.x, y), up = up, alpha = if (drop.canMove(up)) 0.8f else NoFurther, width = SmallChevron)
            }
        }
    }
}

// one to one with the finger from the moment it lands, measured on the screen since the handle moves along under it
private fun Modifier.pulls(drop: CoverDrop, onStop: () -> Unit): Modifier {
    val place = arrayOfNulls<LayoutCoordinates>(1)
    return this
        .onPlaced { place[0] = it }
        .pointerInput(drop) {
            fun onScreen(at: Offset): Float = place[0]?.takeIf { it.isAttached }?.localToRoot(at)?.y ?: at.y
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                drop.grab()
                var last = onScreen(down.position)
                try {
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val moved = change.positionChange() != Offset.Zero
                        val now = onScreen(change.position)
                        if (moved || now != last) {
                            if (drop.drag(now - last)) onStop()
                            last = now
                        }
                        change.consume()
                    }
                } finally {
                    drop.release()
                }
            }
        }
}
