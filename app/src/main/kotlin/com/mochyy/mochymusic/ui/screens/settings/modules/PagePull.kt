// pulling a module page down past its top: the room that opens up is filled by the art or the title growing into it

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring as exactSpring
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Velocity
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Stable
internal class PagePull(private val list: LazyListState, private val scope: CoroutineScope) {
    private val given = Animatable(0f)
    // where the finger really is, before the page starts holding back
    private var finger = 0f

    /** how far the page has given, in px; read it while laying out or drawing */
    val px: Float get() = given.value

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            // going back up closes the gap before the list scrolls
            if (finger <= 0f || available.y >= 0f) return Offset.Zero
            val back = available.y.coerceAtLeast(-finger)
            follow(finger + back)
            return Offset(0f, back)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f || list.canScrollBackward) return Offset.Zero
            follow(finger + available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (finger <= 0f) return Velocity.Zero
            finger = 0f
            scope.launch { given.animateTo(0f, exactSpring(dampingRatio = 0.86f, stiffness = 210f, visibilityThreshold = 0.5f)) }
            return available
        }
    }

    private fun follow(to: Float) {
        finger = to.coerceAtLeast(0f)
        val room = list.layoutInfo.viewportSize.height.coerceAtLeast(1) * MostRoom
        // free at first, then less and less, never past the most it gives
        val held = room * (1f - 1f / (finger / room * 0.6f + 1f))
        scope.launch { given.snapTo(held) }
    }
}

@Composable
internal fun rememberPagePull(list: LazyListState): PagePull {
    val scope = rememberCoroutineScope()
    return remember(list, scope) { PagePull(list, scope) }
}

/** opens the pulled room above this, pushing everything under it down */
internal fun Modifier.pullRoom(pull: PagePull?): Modifier = if (pull == null) this else layout { measurable, constraints ->
    val room = pull.px.roundToInt()
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height + room) { placeable.place(0, room) }
}

/** grows art upward from its own foot until it covers the pulled room */
internal fun Modifier.pullZoom(pull: PagePull?): Modifier = if (pull == null) this else graphicsLayer {
    if (size.height <= 0f) return@graphicsLayer
    val grown = 1f + pull.px / size.height
    scaleX = grown
    scaleY = grown
    transformOrigin = TransformOrigin(0.5f, 1f)
}

/** a big title leaning into the pull, held at its start so it stays lined up with what's under it */
internal fun Modifier.pullTitle(pull: PagePull?): Modifier = if (pull == null) this else graphicsLayer {
    val grown = 1f + (pull.px / density / TitleRoom).coerceAtMost(0.16f)
    scaleX = grown
    scaleY = grown
    transformOrigin = TransformOrigin(0f, 1f)
}

private const val MostRoom = 0.42f
// dp of pull for the title to double, it stops long before that
private const val TitleRoom = 900f
