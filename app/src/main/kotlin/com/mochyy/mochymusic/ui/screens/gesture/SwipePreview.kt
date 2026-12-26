// the demo on each song swipe card: the lists' own swipe row, slid a little so its buttons come out, then all the way so the outer one takes over, and it can be swiped by hand too

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.component.SlabInset
import com.mochyy.mochymusic.ui.component.SongSwipeAction
import com.mochyy.mochymusic.ui.component.SwipeAction
import com.mochyy.mochymusic.ui.component.SwipeRow
import com.mochyy.mochymusic.ui.component.SwipeRowState
import com.mochyy.mochymusic.ui.component.SwipeSizes
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.ui.component.rememberSwipeRowState
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.audiolab.rememberOnScreen
import com.mochyy.mochymusic.ui.screens.audiolab.rememberPicturesHeld
import com.mochyy.mochymusic.ui.screens.audiolab.trackOnScreen
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private val RowHeight = 60.dp

// how long each part of the demo stays put
private const val RestMillis = 1100L
private const val OpenMillis = 1150L
private const val FullMillis = 620L

// the demo's finger takes this long to pull the row the rest of the way
private const val PullMillis = 560

// after a real finger the demo leaves the row alone for a bit
private const val YoursMillis = 2600L

// how far past the line the demo pulls, a real finger overshoots too
private val PastTheLine = 18.dp

/** [actions] from the screen's edge inwards; it rests while it's off screen or the page is in the middle of a transition */
@Composable
fun SwipePreview(actions: List<SongSwipeAction>, toRight: Boolean, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val onScreen = rememberOnScreen()
    val paused = rememberPicturesHeld(onScreen)
    val state = rememberSwipeRowState()
    val buttons: @Composable () -> List<SwipeAction> = {
        actions.map { SwipeAction(it.icon, it.color, stringResource(it.pillLabel)) {} }
    }
    LaunchedEffect(state, actions, toRight, density) {
        snapshotFlow { (paused.value || state.held || state.rowSize.width == 0) to state.open }.collectLatest { (busy, open) ->
            if (busy) return@collectLatest
            // left open by hand, so it stays that way long enough to try a button
            if (open != 0) {
                delay(YoursMillis)
                return@collectLatest state.close()
            }
            state.rewind()
            delay(RestMillis)
            while (true) state.playSwipe(if (toRight) 1 else -1, actions.size, density)
        }
    }
    SwipeRow(
        state = state,
        start = buttons.takeIf { toRight },
        end = buttons.takeUnless { toRight },
        modifier = modifier
            .fillMaxWidth()
            .height(RowHeight)
            .trackOnScreen(onScreen)
            .damageBoundary(),
    ) { SampleRow() }
}

// one round of the demo: a short swipe, a full one, and home again
private suspend fun SwipeRowState.playSwipe(side: Int, count: Int, density: Density) {
    val sizes = SwipeSizes(density, rowSize, count)
    peek(side, sizes.openAt)
    delay(OpenMillis)
    val end = sizes.fullAt + with(density) { PastTheLine.toPx() }
    pull(side, end, sizes.fullAt, MotionGroup.TAPS.tween(PullMillis))
    delay(FullMillis)
    sweep(side)
    delay(RestMillis)
}

/** a stand-in song row: cover, two lines of text and the round button at the end */
@Composable
private fun SampleRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(RowHeight)
            .padding(horizontal = SlabInset + 10.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = 0.14f)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
            Box(Modifier.fillMaxWidth(0.32f).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.13f)))
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
    }
}
