// the buttons a swiped row uncovers: they unfurl with the finger, and past the line the outer one springs over the rest

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookShapes
import kotlin.math.roundToInt

// the space between two buttons, and between the last one and the row
private val ButtonGap = 10.dp
private val ButtonInset = 4.dp
private val ButtonMaxHeight = 50.dp
private val ButtonIconSize = 24.dp

// a button is this much wider than it is tall
private const val ButtonAspect = 1.25f

// letting go past this share of the row does the outer button's action, but never so far that a wide screen needs an arm
private const val FullSwipeShare = 0.52f
private val FullSwipeMost = 300.dp

// the line is always at least this far past where the buttons rest open
private val FullSwipeRoom = 48.dp

// how much later each button starts to grow than the one outside it
private const val RevealLag = 0.22f

private val TakeOverSpring by curved(MotionGroup.TAPS) {
    MotionGroup.TAPS.spring(dampingRatio = 0.78f, stiffness = 460f, visibilityThreshold = 0.001f)
}

/** the sizes of one side of a swiped row in px: its buttons, how far the row moves to rest beside them, and the line of a full swipe */
@Immutable
internal class SwipeSizes(density: Density, row: IntSize, count: Int) {
    val gap: Float = with(density) { ButtonGap.toPx() }
    val height: Float = with(density) { (row.height - ButtonInset.toPx() * 2f).coerceIn(0f, ButtonMaxHeight.toPx()) }
    val width: Float = height * ButtonAspect

    /** the gap all of them fit in at their full size */
    val openRoom: Float = (width * count + gap * (count - 1)).coerceAtLeast(1f)
    val openAt: Float = openRoom + gap
    val fullAt: Float = with(density) { maxOf(openAt + FullSwipeRoom.toPx(), minOf(row.width * FullSwipeShare, FullSwipeMost.toPx())) }
}

/** where one button is: its middle measured in from the screen's edge, its size, and how much of it has grown and still shows */
@Immutable
internal class SwipeSpot(val middle: Float, val width: Float, val height: Float, val grown: Float, val alpha: Float)

/** button [index] while the gap is [room] px wide and the outer one has [taken] over, 0 to 1 */
internal fun swipeSpot(index: Int, room: Float, taken: Float, sizes: SwipeSizes): SwipeSpot {
    val opened = (room / sizes.openRoom).coerceIn(0f, 1f)
    val outer = outerSpot(room, opened, taken, sizes)
    return if (index == 0) outer else innerSpot(index, room, opened, taken, outer, sizes)
}

// past fully open only this one stretches, which hints at who's about to win, and when it does it fills the whole gap
private fun outerSpot(room: Float, opened: Float, taken: Float, sizes: SwipeSizes): SwipeSpot {
    val stretch = (room - sizes.openRoom).coerceAtLeast(0f)
    val width = lerp(sizes.width * opened + stretch, room, taken).coerceIn(0f, room)
    return SwipeSpot(
        middle = width / 2f,
        width = width,
        height = lerp(sizes.height * tallEarly(opened), minOf(sizes.height, room), taken).coerceIn(0f, sizes.height),
        grown = lerp(opened, (room / sizes.height).coerceIn(0f, 1f), taken),
        alpha = 1f,
    )
}

// the outer one pushes it along, and against the row it's squeezed thinner and melts instead of being run over
private fun innerSpot(index: Int, room: Float, opened: Float, taken: Float, outer: SwipeSpot, sizes: SwipeSizes): SwipeSpot {
    val grown = ((opened - index * RevealLag) / (1f - index * RevealLag)).coerceIn(0f, 1f)
    val slot = sizes.width * opened
    val from = outer.width + sizes.gap * opened + (slot + sizes.gap * opened) * (index - 1)
    val left = (room - from).coerceIn(0f, slot)
    val squeezed = if (slot > 0f) left / slot else 0f
    return SwipeSpot(
        middle = from + left / 2f,
        width = sizes.width * grown * squeezed,
        height = sizes.height * tallEarly(grown) * lerp(0.7f, 1f, squeezed),
        grown = grown * squeezed,
        alpha = (grown * 1.6f).coerceAtMost(1f) * (1f - taken.coerceIn(0f, 1f)),
    )
}

// a button gets tall before it gets wide, so it starts as a drop and not as a speck
private fun tallEarly(grown: Float): Float = 1f - (1f - grown) * (1f - grown)

/** [actions] from the screen's edge inwards in a gap of [room] px; the outer one has [taken] over or was even [done] by a full swipe, [tapped] is the one just tapped, and [onTap] is null while they can't be */
@Composable
internal fun BoxScope.SwipeButtons(
    actions: List<SwipeAction>,
    atStart: Boolean,
    sizes: SwipeSizes,
    room: () -> Float,
    taken: Boolean,
    done: Boolean,
    tapped: Int,
    slab: Boolean,
    onTap: ((Int) -> Unit)?,
) {
    val takeOver = animateFloatAsState(if (taken) 1f else 0f, TakeOverSpring, label = "swipeTakeOver")
    val edge = if (slab) SlabInset else 0.dp
    Layout(
        modifier = Modifier
            .matchParentSize()
            .absolutePadding(left = if (atStart) edge else 0.dp, right = if (atStart) 0.dp else edge),
        content = {
            actions.forEachIndexed { index, action ->
                SwipeButton(
                    action = action,
                    pops = if (tapped == index || (done && index == 0)) 2 else if (taken && index == 0) 1 else 0,
                    grown = { swipeSpot(index, room(), takeOver.value, sizes).grown },
                    onTap = onTap?.let { tap -> { tap(index) } },
                )
            }
        },
    ) { measurables, constraints ->
        val roomNow = room()
        val takenNow = takeOver.value
        val spots = measurables.indices.map { swipeSpot(it, roomNow, takenNow, sizes) }
        val buttons = measurables.mapIndexed { index, button ->
            button.measure(Constraints.fixed(spots[index].width.roundToInt(), spots[index].height.roundToInt()))
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            // the outer one goes down first, so the others melt away on top of it as it slides under them
            buttons.forEachIndexed { index, button ->
                val middle = spots[index].middle
                val x = (if (atStart) middle else constraints.maxWidth - middle) - button.width / 2f
                button.placeWithLayer(x.roundToInt(), (constraints.maxHeight - button.height) / 2) {
                    alpha = spots[index].alpha
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            }
        }
    }
}

// [pops] goes to 1 when it takes over and to 2 when it is used, the icon jumps each time it goes up
@Composable
private fun SwipeButton(action: SwipeAction, pops: Int, grown: () -> Float, onTap: (() -> Unit)?) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val press = animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.6f, stiffness = 700f), label = "swipeButtonPress")
    val pop = remember { Animatable(1f) }
    LaunchedEffect(pops) {
        // back to 0 halfway through a jump still has to land, or the icon stays big
        if (pops > 0) pop.animateTo(1.24f, tween(85))
        pop.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 560f))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .drawBehind { drawRoundRect(action.color, cornerRadius = CornerRadius(LookShapes.pill(size.minDimension))) }
            .clickable(touches, indication = null, enabled = onTap != null, role = Role.Button) { onTap?.invoke() },
    ) {
        Icon(
            painter = painterResource(action.icon),
            contentDescription = action.label,
            tint = Color.White,
            modifier = Modifier
                // keeps its own size while the button around it is still smaller, the layer does the growing
                .wrapContentSize(unbounded = true)
                .size(ButtonIconSize)
                .graphicsLayer {
                    val now = grown()
                    val scale = now * pop.value
                    scaleX = scale
                    scaleY = scale
                    alpha = now
                },
        )
    }
}
