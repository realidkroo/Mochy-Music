// the blur along a page's top edge, so what scrolls up there melts away under the status bar instead of running into the clock

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.ProgressiveGlassBackground
import com.mochyy.mochymusic.ui.utils.stableStatusBars

/** nothing is up there until the page has scrolled, so the blur only exists from then on and grows in over the first bit */
@Composable
internal fun BoxScope.PageTopBlur(page: GlassState, list: LazyListState, strength: Float, past: Dp = 0.dp) {
    val scrolled by remember(list) { derivedStateOf { list.canScrollBackward } }
    if (!scrolled) return
    val density = LocalDensity.current
    val obscured = LocalAppContentObscured.current
    val bar = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val full = with(density) { strength.dp.toPx() }
    val ramp = with(density) { GrowsOver.toPx() }
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(bar + PastTheBar + past)) {
        ProgressiveGlassBackground(
            state = page,
            maxBlurRadius = { full * if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / ramp).coerceIn(0f, 1f) },
            tint = TopShade,
            direction = BlurDirection.BottomToTop,
            sharpEnd = if (past > 0.dp) 0.12f else 0.45f,
            obscured = { obscured.value },
            modifier = Modifier.matchParentSize(),
        )
    }
}

private val PastTheBar = 18.dp
private val GrowsOver = 28.dp
private val TopShade = Color.Black.copy(alpha = 0.34f)
