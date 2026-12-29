// the controls a module's player and its pages share, held at the foot in the same place on each and able to slide away while someone reads

package com.mochyy.mochymusic.ui.player.styles

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.SkinControlStrip
import com.mochyy.mochymusic.ui.player.PageControls

internal const val LyricsPageName = "lyrics"
internal const val QueuePageName = "queue"

/** the page a layout's blocks are on, and its controls */
@Stable
internal class SkinPageState(val name: String, val controls: PageControls?, val motion: PageMotions? = null)

@Composable
internal fun SkinStrip(strip: SkinControlStrip, context: SkinContext, insets: StyleInsets, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = strip.padding + context.fixed(insets.start),
                end = strip.padding + context.fixed(insets.end),
                bottom = context.fixed(insets.bottom + 24.dp),
            ),
        horizontalAlignment = context.layout.align.horizontal,
    ) {
        ColumnBlocks(strip.blocks, context, grow = false)
    }
}

// the page over its whole height with the controls on top of its foot; they're measured first, so the lyrics know how much to leave them on the very first frame
@Composable
internal fun PageOverControls(controls: PageControls, page: @Composable () -> Unit, strip: @Composable () -> Unit) {
    val away = animateFloatAsState(
        targetValue = if (controls.hidden) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)),
        label = "pageControls",
    )
    Layout(
        contents = listOf(page, strip),
        modifier = Modifier.pointerInput(controls) {
            awaitEachGesture {
                // only watched, never taken, so the tap still lands on the line under it
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val wasHidden = controls.hidden
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return@awaitEachGesture
                    if (!change.pressed) break
                }
                if (wasHidden) controls.wake()
            }
        },
    ) { (pages, strips), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val foot = strips.map { it.measure(loose) }
        val tall = foot.maxOfOrNull { it.height } ?: 0
        controls.measured = tall.toDp()
        val body = pages.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            body.forEach { it.place(0, 0) }
            val gone = away.value
            // once gone it isn't placed at all, or its buttons would still take taps
            if (gone < 1f) foot.forEach {
                it.placeWithLayer(0, constraints.maxHeight - tall) {
                    alpha = 1f - gone
                    translationY = gone * tall * SlideAway
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            }
        }
    }
}

// part of its own height, the rest of the way is the fade
private const val SlideAway = 0.3f
