// the one row in the app whose swipe buttons are out, so a touch or a scroll anywhere else can put it away

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.abs

// a list that moved this far is being scrolled, less is just the row settling
private val ScrolledAway = 6.dp

/** only touched on the main thread; it lets go of a row as soon as that closes or leaves the screen */
internal object OpenSwipeRow {
    private var row: SwipeRowState? = null

    fun opened(next: SwipeRowState) {
        if (row !== next) row?.close()
        row = next
    }

    fun gone(which: SwipeRowState) {
        if (row === which) row = null
    }

    /** a finger came down at [spot] in the window */
    fun touchedAt(spot: Offset) {
        val open = row ?: return
        if (!open.place.contains(spot)) open.close()
    }
}

/** only composed while [state]'s buttons are out, so the other rows of a list pay nothing for it */
@Composable
internal fun BoxScope.WatchOpenRow(state: SwipeRowState) {
    DisposableEffect(state) {
        OpenSwipeRow.opened(state)
        onDispose { OpenSwipeRow.gone(state) }
    }
    val scrolledAway = with(LocalDensity.current) { ScrolledAway.toPx() }
    Spacer(
        Modifier.matchParentSize().onGloballyPositioned { coords ->
            val place = Rect(coords.positionInWindow(), coords.size.toSize())
            val before = state.place
            // the first place it reports is where it was opened, moving away from that is the list scrolling under it
            if (before == Rect.Zero) state.place = place else if (abs(place.top - before.top) > scrolledAway) state.close()
        },
    )
}
