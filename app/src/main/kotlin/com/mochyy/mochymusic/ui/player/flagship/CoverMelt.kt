package com.mochyy.mochymusic.ui.player.flagship

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.ui.player.CarouselPictures
import com.mochyy.mochymusic.ui.player.SongCarousel
import kotlin.math.roundToInt

// shares of the screen: the colour starts rising well above the title and is all there by the title's top
private const val MeltTop = 0.38f
private const val MeltFull = 0.535f

// held past the seek bar's times, then eased off so the blurred cover shows through again further down
private const val MeltHold = 0.62f
private const val MeltEased = 0.8f

// nearly solid under a flat frost, so the title, the buttons and the seek bar lie on one calm colour whatever the picture has there
private const val MeltStrength = 0.88f
private const val MeltLow = 0.6f

// under the growing frost the picture stays alive and only gets tinted, more of it the more white the cover has there
private const val TintStrength = 0.36f
private const val TintGlaring = 0.74f
private const val TintLow = 0.18f
private const val TintLowGlaring = 0.5f

// steps of the rise, an s-curve so there's no line where it starts
private const val RiseSteps = 12

private fun meltStops(colour: Color, strength: Float, eased: Float): Array<Pair<Float, Color>> {
    fun at(screen: Float) = (screen - MeltTop) / (1f - MeltTop)
    val rise = Array(RiseSteps + 1) { i ->
        val t = i / RiseSteps.toFloat()
        at(MeltTop + (MeltFull - MeltTop) * t) to colour.copy(alpha = strength * t * t * (3f - 2f * t))
    }
    val low = colour.copy(alpha = eased)
    return rise + arrayOf(at(MeltHold) to colour.copy(alpha = strength), at(MeltEased) to low, 1f to low)
}

// the cover's lower end melting into its own colour, on its cover's page so a swipe slides it in and out with the cover; lies under the frost, which smooths it further
@Composable
fun CoverMelt(
    carousel: SongCarousel?,
    // the playing song's picture, and the colours that follow its video or animated cover while one plays
    playingUrl: String?,
    live: AmbientColors,
    maxHeight: Dp,
    alpha: () -> Float,
    // how far the controls (and with them the cover's bottom) were moved, px down; read while placing only
    offsetProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val tintsOnly = rememberLiveFrost()
    CarouselPictures(
        carousel = carousel,
        fallbackUrl = playingUrl,
        modifier = modifier
            .fillMaxWidth()
            .height(maxHeight * (1f - MeltTop))
            .offset { IntOffset(0, (maxHeight.toPx() * MeltTop + offsetProvider()).roundToInt()) },
    ) { url, _ ->
        // a flat colour has nothing to shift for depth, so it keeps the page's own place
        MeltPage(url = url, live = if (url == playingUrl) live else null, tintsOnly = tintsOnly, alpha = alpha)
    }
}

@Composable
private fun MeltPage(url: String?, live: AmbientColors?, tintsOnly: Boolean, alpha: () -> Float) {
    // the playing song's colours are already followed, only a neighbour needs its own
    val colors = if (live != null) {
        live
    } else {
        val own = rememberAmbientColors()
        FollowPicture(own, url, animateWhenVisible = { alpha() > 0.004f })
        own
    }
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val glare = colors.glare().coerceIn(0f, 1f)
                val strength = if (tintsOnly) lerp(TintStrength, TintGlaring, glare) else MeltStrength
                val eased = if (tintsOnly) lerp(TintLow, TintLowGlaring, glare) else MeltLow
                val melt = Brush.verticalGradient(*meltStops(colors.tone(ToneMelt), strength, eased))
                onDrawBehind {
                    val a = alpha().coerceIn(0f, 1f)
                    if (a > 0.004f) drawRect(melt, alpha = a)
                }
            },
    )
}
