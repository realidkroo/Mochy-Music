// where the page under the nav bar is and how it's moving, kept only while a module's bar animates with it

package com.mochyy.mochymusic.ui.component

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.exp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** offsets are px; read them while drawing, they change on every scroll frame */
@Stable
class BarScrollState {
    /** nothing is worked out until a bar asks for it, so a plain bar costs a scroll nothing */
    var watched: Boolean = false

    /** how far down the page is, counted from where it was when it opened */
    var offset by mutableFloatStateOf(0f)
        private set

    /** how far it has gone down since it last came back up, falling again on the way up */
    var pull by mutableFloatStateOf(0f)
        private set

    /** px a second, whichever way */
    var speed by mutableFloatStateOf(0f)
        private set

    /** 1 going down, -1 going up, 0 before anything has moved */
    var heading by mutableIntStateOf(0)
        private set
    var atTop by mutableStateOf(true)
        private set
    var atEnd by mutableStateOf(false)
        private set
    var moving by mutableStateOf(false)
        private set

    /** goes up whenever the page is scrolled or the bar is tapped, which is what wakes an idle bar */
    var touches by mutableIntStateOf(0)
        private set

    /** set by a bar that can move out of sight, called when someone taps where it was */
    var recall: (() -> Unit)? = null

    private var turning = 0f
    private var sinceFrame = 0f
    private var touchedAt = 0L

    fun onScrolled(consumedY: Float, leftY: Float) {
        if (!watched) return
        if (consumedY != 0f) {
            val down = -consumedY
            offset = (offset + down).coerceAtLeast(0f)
            pull = (pull + down).coerceIn(0f, MaxPull)
            // a wobble of the finger isn't a change of mind, so it takes a few px the other way to turn round
            turning = if (turning * down < 0f) down else turning + down
            if (abs(turning) > TurnAfter) heading = if (turning > 0f) 1 else -1
            sinceFrame += abs(down)
            moving = true
            touch()
        }
        // what a page couldn't use says it has hit one of its ends
        when {
            leftY > 0.5f -> offset = 0f
            leftY < -0.5f && consumedY == 0f && offset > 0f -> atEnd = true
        }
        if (consumedY > 0.5f) atEnd = false
        if (atTop != offset < TopSlack) atTop = offset < TopSlack
    }

    fun touch() {
        if (!watched) return
        // a scroll touches every frame, and waking the bar a few times a second is plenty
        val now = System.nanoTime()
        if (now - touchedAt < 200_000_000L) return
        touchedAt = now
        touches++
    }

    /** a new page starts at its top */
    fun reset() {
        offset = 0f
        pull = 0f
        heading = 0
        turning = 0f
        atTop = true
        atEnd = false
    }

    /** eases the speed toward what the page did since the last frame, and rests once it's still */
    suspend fun followSpeed() = snapshotFlow { moving }.collectLatest { going ->
        if (!going) return@collectLatest
        var last = 0L
        do {
            withFrameNanos { now ->
                val seconds = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.1f)
                last = now
                speed += (sinceFrame / seconds - speed) * (1f - exp(-seconds * 12f))
                sinceFrame = 0f
            }
        } while (speed > StillBelow)
        speed = 0f
        moving = false
    }

    private companion object {
        const val MaxPull = 4000f
        const val TurnAfter = 24f
        const val TopSlack = 6f
        const val StillBelow = 24f
    }
}

/** sits at the app's root and only listens, taking nothing: any touch wakes an idle bar, and a tap in the bottom [strip] px brings back one that has slipped away */
internal fun Modifier.listensForBar(page: BarScrollState, strip: () -> Float): Modifier = pointerInput(page) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var moved = false
        page.touch()
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            page.touch()
            if (event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) moved = true
        } while (event.changes.any { it.pressed })
        if (!moved && down.position.y > size.height - strip()) page.recall?.invoke()
    }
}
