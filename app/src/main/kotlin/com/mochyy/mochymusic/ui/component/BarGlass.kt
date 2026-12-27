// the blur behind a top bar, coming in as its page scrolls under it

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.ui.theme.LookTheme

// the glass is whole after this much of the way, while its blur is still too weak to tell from the sharp page
private const val WholeBy = 0.15f

// what it blurs by at the very start, under half a pixel the glass leaves the page out and is only its own colour
private const val FirstBlur = 0.06f

// how much of the bar's sharp end fades into the page: the blur is under a couple of pixels there, a longer fade laid it over sharp text
private const val SharpEnd = 0.25f

// how much of the page's colour lies under glass that can't cover the page, a phone without blur or a module's picture behind it
private const val ThinPage = 0.55f

// a top bar's glass that grows its blur with the scroll instead of fading a finished one in, so no sharp letter ever sits inside its own glow
@Composable
fun BarGlass(
    state: GlassState,
    // how far the bar has come in, 0 to 1 and read while drawing
    progress: () -> Float,
    maxBlurRadius: Float,
    modifier: Modifier = Modifier,
    // a page colour of its own, laid under the glass as it is
    page: Color? = null,
    steps: Int = 3,
    obscured: () -> Boolean = { false },
) {
    val currentProgress by rememberUpdatedState(progress)
    val blurs = rememberGlassBlurAvailable() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val paper = LookTheme.background ?: Color.Black
    // the page's colour goes under the glass whole, or the sharp page shows through wherever its blurred copy is see-through
    val covers = blurs && ActiveSkin.appBackground == null
    ProgressiveGlassBackground(
        state = state,
        maxBlurRadius = {
            val share = if (blurs) FirstBlur + (1f - FirstBlur) * currentProgress().coerceIn(0f, 1f) else 1f
            maxBlurRadius * share
        },
        foundationColor = page ?: if (covers) paper else paper.copy(alpha = paper.alpha * ThinPage),
        direction = BlurDirection.BottomToTop,
        steps = steps,
        sharpEnd = SharpEnd,
        obscured = obscured,
        modifier = modifier.graphicsLayer {
            val shown = currentProgress().coerceIn(0f, 1f)
            alpha = if (blurs) (shown / WholeBy).coerceAtMost(1f) else shown
        },
    )
}
