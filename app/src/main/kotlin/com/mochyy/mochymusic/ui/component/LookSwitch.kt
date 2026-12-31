// the switch a look draws: any size and colours, a thumb that swells and turns clear while it moves, and one you can drag

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.modules.skin.SkinSwitch
import com.mochyy.mochymusic.modules.skin.SwitchMark
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.drawLookThumb
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin
import com.mochyy.mochymusic.ui.utils.animateFloatOnChange

@Composable
internal fun LookSwitch(
    look: SkinSwitch,
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier,
    enabled: Boolean,
) {
    val haptics = LocalMochyHaptics.current
    val scope = rememberCoroutineScope()
    val place = remember { Animatable(if (checked) 1f else 0f) }
    val lastChecked = remember { booleanArrayOf(checked) }
    val currentChecked by rememberUpdatedState(checked)
    val slide = remember(look) { MotionGroup.TABS.spring<Float>(look.damping, look.stiffness) }

    // nothing runs until it's first flipped, so a page of thirty switches mounts without thirty animations
    SideEffect {
        if (lastChecked[0] != checked) {
            lastChecked[0] = checked
            scope.launch { place.animateTo(if (checked) 1f else 0f, slide) }
        }
    }

    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    var dragging by remember { mutableStateOf(false) }
    // the finger's own count, several moves can land before the first one is drawn
    val dragged = remember { floatArrayOf(0f) }
    val held = animateFloatOnChange(if (pressed || dragging) 1f else 0f, MotionGroup.TABS.tween(140))
    val travel = with(LocalDensity.current) { (look.width - look.thumbWidth - look.inset * 2).toPx() }.coerceAtLeast(1f)
    val usable = enabled && onCheckedChange != null

    fun flip(next: Boolean) {
        haptics.play(if (next) HapticCue.TOGGLE_ON else HapticCue.TOGGLE_OFF)
        onCheckedChange?.invoke(next)
    }

    val colors = SwitchColors(
        on = LookControls.color(look.on),
        off = LookControls.color(look.off),
        thumb = LookControls.color(look.thumb),
        thumbOn = LookControls.color(look.thumbOn),
        border = look.borderColor?.let { LookControls.color(it) },
        borderOn = look.borderOn?.let { LookControls.color(it) },
    )
    Spacer(
        modifier
            .size(look.width, look.height)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .draggable(
                state = rememberDraggableState { delta ->
                    dragged[0] = (dragged[0] + delta / travel).coerceIn(0f, 1f)
                    val next = dragged[0]
                    scope.launch { place.snapTo(next) }
                },
                orientation = Orientation.Horizontal,
                enabled = usable,
                onDragStarted = {
                    dragged[0] = place.value
                    dragging = true
                },
                onDragStopped = {
                    dragging = false
                    val next = dragged[0] > 0.5f
                    if (next != currentChecked) flip(next)
                    // a page that says no to the change gets its thumb back where it was
                    scope.launch {
                        place.animateTo(if (next) 1f else 0f, slide)
                        if (currentChecked != next) place.animateTo(if (currentChecked) 1f else 0f, slide)
                    }
                },
            )
            .toggleable(value = checked, interactionSource = touch, indication = RemoteFocus, enabled = usable, role = Role.Switch, onValueChange = ::flip)
            .drawWithContent {
                drawContent()
                drawSwitchThumb(look, colors, place.value, held.value)
            }
            .heldLens { if (look.lens) switchLens(look, place.value, held.value) else null }
            .drawBehind { drawSwitchTrack(look, colors, place.value, if (look.lens) switchGlass(look, switchLift(place.value, held.value)) else 0f) },
    )
}

private val LensOver = 4.5.dp

private class SwitchColors(val on: Color, val off: Color, val thumb: Color, val thumbOn: Color, val border: Color?, val borderOn: Color?)

private fun DrawScope.drawSwitchTrack(look: SkinSwitch, colors: SwitchColors, place: Float, glass: Float) {
    val t = place.coerceIn(0f, 1f)
    val radius = (look.corner?.toPx() ?: (size.height / 2f)).coerceAtMost(size.height / 2f)
    drawRoundRect(lerp(colors.off, colors.on, t), cornerRadius = CornerRadius(radius))
    val edge = colors.border ?: colors.borderOn
    if (edge != null && look.border > 0.dp) {
        val line = look.border.toPx()
        drawRoundRect(
            color = lerp(colors.border ?: Color.Transparent, colors.borderOn ?: edge, t),
            topLeft = Offset(line / 2f, line / 2f),
            size = Size(size.width - line, size.height - line),
            cornerRadius = CornerRadius((radius - line / 2f).coerceAtLeast(0f)),
            style = Stroke(line),
        )
    }
    // the marks step aside for the glass, or it would drag them along its rim
    if (look.mark != SwitchMark.None && glass < 1f) drawMarks(look, t, 1f - glass)
}

private fun switchLift(place: Float, held: Float) = maxOf(held, sin(place.coerceIn(0f, 1f) * PI.toFloat()))

// how much of the thumb is glass by now, it's all the way there before it has finished growing
private fun switchGlass(look: SkinSwitch, lift: Float) = (look.clear * lift * 1.4f).coerceIn(0f, 1f)

private fun DrawScope.switchBox(look: SkinSwitch, place: Float, lift: Float): Rect {
    val width = look.thumbWidth.toPx()
    val inset = look.inset.toPx()
    val left = lerp(inset, size.width - width - inset, place.coerceIn(-0.08f, 1.08f))
    val grown = 1f + (look.swell - 1f) * lift
    // the glass keeps its place over the track, so at the very end it doesn't hang half off it
    return lensBox(left + width / 2f, width * grown, look.thumbHeight.toPx() * grown, LensOver.toPx() * lift)
}

private fun DrawScope.switchLens(look: SkinSwitch, place: Float, held: Float): Lens? {
    val lift = switchLift(place, held)
    if (lift < 0.01f) return null
    return Lens(switchBox(look, place, lift), switchGlass(look, lift), bend = 0.57f, ends = 0.3f, shade = 0.2f, body = 0.1f)
}

private fun DrawScope.drawSwitchThumb(look: SkinSwitch, colors: SwitchColors, place: Float, held: Float) {
    val t = place.coerceIn(0f, 1f)
    // biggest and clearest halfway across, or for as long as a finger holds it
    val lift = switchLift(place, held)
    val width = look.thumbWidth.toPx()
    val height = look.thumbHeight.toPx()
    val inset = look.inset.toPx()
    // a bouncy spring runs a little past the end, which reads as the thumb giving against the track's edge
    val left = lerp(inset, size.width - width - inset, place.coerceIn(-0.08f, 1.08f))
    val grown = 1f + (look.swell - 1f) * lift
    if (look.lens && lift > 0.01f) {
        val box = switchBox(look, place, lift)
        val glass = switchGlass(look, lift)
        if (!realLens) drawLens(box, Rect(Offset.Zero, size), lerp(colors.off, colors.on, t), glass)
        val white = 1f - glass
        if (white > 0.01f) drawLookThumb(box.center, box.width, box.height, look.thumbCorner, lerp(colors.thumb, colors.thumbOn, t).copy(alpha = white), look.shadow * white, 0f)
        return
    }
    drawLookThumb(
        center = Offset(left + width / 2f, size.height / 2f),
        width = width * grown,
        height = height * grown,
        corner = look.thumbCorner?.let { it * grown },
        color = lerp(colors.thumb, colors.thumbOn, t),
        shadow = look.shadow,
        clear = look.clear * lift,
    )
}

// a line on the side the thumb leaves when it's on, a ring on the side it leaves when it's off
private fun DrawScope.drawMarks(look: SkinSwitch, t: Float, shown: Float) {
    val y = size.height / 2f
    val mark = size.height * 0.16f
    val onX = (size.width - look.thumbWidth.toPx()) / 2f
    val offX = size.width - onX
    val stroke = 1.5.dp.toPx()
    if (look.mark == SwitchMark.Dots) {
        drawCircle(Color.White.copy(alpha = 0.8f * t * shown), mark * 0.6f, Offset(onX, y))
        drawCircle(Color.White.copy(alpha = 0.5f * (1f - t) * shown), mark * 0.6f, Offset(offX, y))
        return
    }
    drawLine(Color.White.copy(alpha = 0.9f * t * shown), Offset(onX, y - mark), Offset(onX, y + mark), stroke, StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = 0.5f * (1f - t) * shown), mark, Offset(offX, y), style = Stroke(stroke))
}
