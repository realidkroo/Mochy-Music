// AppSwitch.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.utils.animateFloatOnChange

private val TrackWidth = 52.dp
private val TrackHeight = 32.dp
private val ThumbSize = 24.dp
private val ThumbInset = (TrackHeight - ThumbSize) / 2
private val Grey = Color(0xFF8E8E93)
private val SwitchSpec by curved(MotionGroup.TABS) { MotionGroup.TABS.tween<Float>(150) }

@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    thumbContent: (@Composable () -> Unit)? = null,
) {
    LookControls.switch?.let { look ->
        LookSwitch(look, checked, onCheckedChange, modifier, enabled)
        return
    }
    val haptics = LocalMochyHaptics.current
    val alpha = if (enabled) 1f else 0.38f
    // a theme that draws things as lines gets an outlined track, and a thumb that lights up in its colour when on
    val line = LookTheme.line?.takeIf { LookTheme.outline > 0.dp }
    val borderWidth = if (line != null) LookTheme.outline else 1.dp
    val square = LookShapes.square

    // one lazy float animation read only in draw and layer blocks, so mounting 30 switches spawns zero coroutines and toggling never recomposes
    val progress = animateFloatOnChange(if (checked) 1f else 0f, SwitchSpec)

    val trackOff = if (line != null) line.copy(alpha = 0f) else Grey.copy(alpha = 0f)
    val trackOn = if (line != null) line.copy(alpha = 0.18f * alpha) else Grey.copy(alpha = alpha)
    val borderOff = if (line != null) line.copy(alpha = alpha) else Grey.copy(alpha = 0.45f * alpha)
    val borderOn = when {
        line != null -> line.copy(alpha = alpha)
        !enabled -> Grey.copy(alpha = 0f)
        else -> Grey.copy(alpha = 0.45f * alpha)
    }
    val thumbOff = if (line != null) line.copy(alpha = 0.4f * alpha) else Grey.copy(alpha = alpha)
    val thumbOn = if (line != null) line.copy(alpha = alpha) else Color.White.copy(alpha = alpha)

    Box(
        modifier = modifier
            .size(TrackWidth, TrackHeight)
            .drawBehind {
                val t = progress.value.coerceIn(0f, 1f)
                val trackRadius = if (square) 0f else size.height / 2f
                val corner = CornerRadius(trackRadius, trackRadius)
                val trackColor = lerpColor(trackOff, trackOn, t)
                if (trackColor.alpha > 0.002f) {
                    drawRoundRect(color = trackColor, cornerRadius = corner)
                }
                val borderColor = lerpColor(borderOff, borderOn, t)
                if (borderColor.alpha > 0.002f) {
                    val strokePx = borderWidth.toPx()
                    val half = strokePx / 2f
                    drawRoundRect(
                        color = borderColor,
                        topLeft = Offset(half, half),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius((trackRadius - half).coerceAtLeast(0f)),
                        style = Stroke(strokePx),
                    )
                }
                val insetPx = ThumbInset.toPx()
                val thumbPx = ThumbSize.toPx()
                val thumbLeft = lerp(insetPx, size.width - thumbPx - insetPx, t)
                val thumbColor = lerpColor(thumbOff, thumbOn, t)
                drawCircle(
                    color = thumbColor,
                    radius = thumbPx / 2f,
                    center = Offset(thumbLeft + thumbPx / 2f, size.height / 2f),
                )
            }
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = RemoteFocus,
                enabled = enabled && onCheckedChange != null,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.play(if (next) HapticCue.TOGGLE_ON else HapticCue.TOGGLE_OFF)
                    onCheckedChange?.invoke(next)
                },
            ),
    ) {
        if (thumbContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(ThumbSize)
                    .graphicsLayer {
                        val insetPx = ThumbInset.toPx()
                        val travelPx = (TrackWidth - ThumbSize - ThumbInset * 2).toPx()
                        translationX = insetPx + travelPx * progress.value.coerceIn(0f, 1f)
                    },
                contentAlignment = Alignment.Center,
            ) {
                thumbContent()
            }
        }
    }
}
