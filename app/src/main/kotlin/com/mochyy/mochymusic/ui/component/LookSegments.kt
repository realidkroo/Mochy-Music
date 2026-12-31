// a look's row of a few choices with a pill on the picked one, which a finger can take along to another as a drop of glass

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.modules.skin.SkinSegments
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.drawLookThumb
import com.mochyy.mochymusic.ui.theme.lookLine
import com.mochyy.mochymusic.ui.utils.animateFloatOnChange
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun LookSegments(look: SkinSegments, options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val shape = ExactCornerShape(look.corner ?: (look.height / 2))
    val fill = LookControls.color(look.fill)
    val pill = LookControls.color(look.pill)
    val ink = LookControls.color(look.ink)
    val inkOn = LookControls.color(look.inkOn)
    val scope = rememberCoroutineScope()
    val haptics = LocalMochyHaptics.current
    val slide = remember { MotionGroup.TABS.spring<Float>(0.84f, 480f) }
    val place = remember { Animatable(selectedIndex.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val finger = remember { floatArrayOf(0f) }
    val width = remember { floatArrayOf(1f) }
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val held = animateFloatOnChange(if (look.lens && (pressed || dragging)) 1f else 0f, MotionGroup.TABS.spring(0.7f, 420f))
    val last = options.lastIndex.coerceAtLeast(0)
    val pick by rememberUpdatedState(onSelect)
    val now by rememberUpdatedState(selectedIndex)

    LaunchedEffect(selectedIndex) {
        if (!dragging && place.value != selectedIndex.toFloat()) place.animateTo(selectedIndex.toFloat(), slide)
    }
    // glass while it's held and while it's on its way to another choice
    val lift = { maxOf(held.value, (abs(place.value - place.value.roundToInt()) * 2.4f).coerceAtMost(1f)).takeIf { look.lens } ?: 0f }
    // where it lies, seen from the whole bar or, with [edge] at zero, from inside its margin
    val glassAt: DrawScope.(Dp, Float) -> Rect = { edge, amount ->
        val each = (size.width - edge.toPx() * 2f) / options.size.coerceAtLeast(1)
        val tall = look.height.toPx() - look.inset.toPx() * 2f
        lensBox(edge.toPx() + each * (place.value + 0.5f), each + 26.dp.toPx() * amount, tall + 13.dp.toPx() * amount, (6.dp + look.inset - edge).toPx() * amount)
    }
    Box(
        modifier.fillMaxWidth().height(look.height).heldLens {
            lift().takeIf { it > 0.01f }?.let { Lens(glassAt(look.inset, it), it, bend = 0.26f, ends = -0.17f) }
        },
    ) {
        // the track is clipped, the glass over it isn't, since it's taller than the track while it's held
        Spacer(Modifier.fillMaxSize().clip(shape).background(fill).drawBehind { drawRect(Color.White, alpha = 0.075f * lift()) }.lookLine(look.border, look.borderColor?.let { LookControls.color(it) }, shape))
        Row(
            Modifier
                .fillMaxSize()
                .padding(look.inset)
                .drawBehind {
                    val each = size.width / options.size.coerceAtLeast(1)
                    width[0] = each
                    val middle = each * (place.value + 0.5f)
                    val amount = lift()
                    val inner = look.corner?.let { (it - look.inset).coerceAtLeast(0.dp) }
                    if (amount > 0.01f) {
                        val box = glassAt(0.dp, amount)
                        if (!realLens) drawLens(box, Rect(Offset.Zero, size).inflate(look.inset.toPx()), fill, amount)
                        drawLookThumb(box.center, box.width, box.height.coerceAtMost(size.height), inner, pill.copy(alpha = pill.alpha * (1f - amount).coerceAtLeast(0f)), 0f, 0f)
                    } else {
                        drawLookThumb(Offset(middle, size.height / 2f), each, size.height, inner, pill, look.shadow, 0f)
                    }
                }
                .draggable(
                    state = rememberDraggableState { delta ->
                        val before = finger[0].roundToInt()
                        finger[0] = (finger[0] + delta / width[0]).coerceIn(0f, last.toFloat())
                        if (finger[0].roundToInt() != before) haptics.play(HapticCue.TICK)
                        scope.launch { place.snapTo(finger[0]) }
                    },
                    orientation = Orientation.Horizontal,
                    enabled = look.lens && options.size > 1,
                    onDragStarted = {
                        finger[0] = place.value
                        dragging = true
                    },
                    onDragStopped = {
                        dragging = false
                        val next = finger[0].roundToInt()
                        if (next != now) pick(next)
                        scope.launch { place.animateTo(next.toFloat(), slide) }
                    },
                ),
        ) {
            options.forEachIndexed { index, label ->
                val picked = index == selectedIndex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = picked, interactionSource = if (picked) touch else remember { MutableInteractionSource() }, indication = RemoteFocus, role = Role.Tab) { onSelect(index) },
                ) {
                    Text(
                        label, color = if (picked) inkOn else ink, fontSize = look.size.sp, fontWeight = if (picked) look.weightOn else look.weight,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}
