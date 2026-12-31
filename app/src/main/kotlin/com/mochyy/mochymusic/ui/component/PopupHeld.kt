// the card over a held song's menu: its cover big with its name beside it, coming up out of what was held

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex

/** what a held thing's card says, kept up to date by the menu that would have drawn it as its header */
@Stable
internal class HeldItem {
    var title by mutableStateOf("")
    var subtitle by mutableStateOf<String?>(null)
    var tile by mutableStateOf<@Composable () -> Unit>({})
    var trailing by mutableStateOf<(@Composable () -> Unit)?>(null)
}

/** where the card is and how big, written by the panel's layout and read by the card's */
@Stable
internal class HeldGeometry {
    var size by mutableStateOf(Size.Zero)
    var place by mutableStateOf(Offset.Zero)

    /** how big it is while it still looks like the row or card it comes from, and how far from its own place that is */
    var fromScale by mutableFloatStateOf(ComesFrom)
    var away by mutableStateOf(Offset.Zero)

    /** lines its cover up with the held thing's own, at the start of a row or on top of a card */
    fun startFrom(item: Rect?, finger: Offset?) {
        val middle = place + Offset(size.width / 2f, size.height / 2f)
        if (item == null || size.width <= 0f || size.height <= 0f) {
            fromScale = ComesFrom
            away = (finger ?: middle) - middle
            return
        }
        fromScale = minOf(item.width / size.width, item.height / size.height).coerceIn(0.35f, 1f)
        away = Offset(item.left + size.width * fromScale / 2f, item.top + minOf(item.height, item.width) / 2f) - middle
    }

    /** true while the card is what's being dragged and the menu follows it, false the other way round */
    var leads by mutableStateOf(true)
}

/** keeps the finger that held it: without lifting, it goes on to drag the card and its menu */
@Composable
internal fun HeldFinger(touch: LiquidTouch, geometry: HeldGeometry, free: () -> Boolean) {
    val slop = LocalViewConfiguration.current.touchSlop
    val most = with(LocalDensity.current) { HeldPull.toPx() }
    DisposableEffect(touch) {
        touch.tows = true
        touch.give = HeldGive
        val speed = VelocityTracker()
        var started = false
        if (PopupSource.isDown) PopupSource.follower = { moved, at, done ->
            val far = moved.getDistance()
            if (!started && far > slop && free()) {
                started = true
                geometry.leads = true
                touch.hold()
            }
            if (started) {
                val past = moved * ((far - slop).coerceAtLeast(0f) / far.coerceAtLeast(1f))
                speed.addPosition(at, past)
                if (!done) touch.pullTo(past, most)
            }
            if (done) {
                PopupSource.follower = null
                if (started) touch.letGo(speed.calculateVelocity().let { Offset(it.x, it.y) } * LetGoSpeed)
            }
        }
        onDispose { PopupSource.follower = null }
    }
}

@Composable
internal fun PopupMenuScope.showsHeld(title: String, subtitle: String?, trailing: (@Composable () -> Unit)?, tile: @Composable () -> Unit) {
    val item = remember { HeldItem() }
    SideEffect {
        item.title = title
        item.subtitle = subtitle
        item.trailing = trailing
        item.tile = tile
        // only the first header is the menu's own, one further down belongs to a list in it
        if (held == null) held = item
    }
}

@Composable
internal fun PopupHeldCard(menu: PopupMenuScope, geometry: HeldGeometry, open: () -> Float, covered: () -> Float, touch: LiquidTouch?, free: () -> Boolean) {
    val look = menu.opening.held ?: return
    val item = menu.held ?: return
    val fill = look.fill.onChrome(MaterialTheme.colorScheme.primary, menu.opening.values)
    val ink = menu.ink()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(look.padding),
        modifier = Modifier
            // over the menu, which comes out from under it
            .zIndex(1f)
            .layout { measurable, constraints ->
                val width = menu.opening.look.width.roundToPx().coerceAtMost(constraints.maxWidth)
                val placeable = measurable.measure(Constraints(minWidth = width, maxWidth = width))
                geometry.size = Size(placeable.width.toFloat(), placeable.height.toFloat())
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(geometry.place.x.toInt(), geometry.place.y.toInt())
                }
            }
            .graphicsLayer {
                val now = open()
                val grown = now.coerceIn(0f, 1f)
                val pull = touch?.let { if (geometry.leads) it.pull else it.trail } ?: Offset.Zero
                translationX = geometry.away.x * (1f - grown) + pull.x
                translationY = geometry.away.y * (1f - grown) + pull.y
                scaleX = lerp(geometry.fromScale, 1f, now)
                scaleY = scaleX
                alpha = (grown / ShownBy).coerceAtMost(1f) * (1f - covered())
                shape = RoundedCornerShape(look.corner)
                clip = true
                shadowElevation = menu.opening.look.shadow.toPx() * grown
            }
            .background(fill)
            // a tap on the card isn't a tap beside the menu
            .pointerInput(Unit) {}
            .then(if (touch != null) Modifier.liquidDrag(touch, enabled = free, most = HeldPull, onStart = { geometry.leads = true }) {} else Modifier)
            .padding(look.padding),
    ) {
        item.tile()
        Column(Modifier.weight(1f)) {
            Text(item.title, color = ink, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            item.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = ink.copy(alpha = ink.alpha * 0.55f), fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        item.trailing?.invoke()
    }
}

/** the furthest a finger can drag it, held back harder the closer it gets */
internal val HeldPull = 420.dp
private const val HeldGive = 0.85f
private const val ComesFrom = 0.5f
private const val ShownBy = 0.35f
