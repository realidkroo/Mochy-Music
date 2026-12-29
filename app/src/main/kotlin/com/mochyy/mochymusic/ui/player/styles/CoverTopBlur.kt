// the top of a module's cover frosted for the words that stand on it: blurred most at the edge, sharp again further down, and shaded only as much as the picture there is bright

package com.mochyy.mochymusic.ui.player.styles

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.modules.skin.SkinCoverTop
import com.mochyy.mochymusic.ui.component.DownscaledBlur
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable
import com.mochyy.mochymusic.ui.player.flagship.FollowPicture
import com.mochyy.mochymusic.ui.player.flagship.rememberAmbientColors

// at its widest over the first part of the way, so the clock never stands on a hard edge
private const val FullUntil = 0.62f

// what a dark cover still gets of the shade, enough to lift the words off a busy picture
private const val LeastShade = 0.24f

private val GrowingMask = Brush.verticalGradient(0.94f to Color.Black, 1f to Color.Transparent)

// one even blur can only fade in, so it lets go much earlier and slower
private val EvenMask = Brush.verticalGradient(
    0.36f to Color.Black,
    0.56f to Color.Black.copy(alpha = 0.78f),
    0.8f to Color.Black.copy(alpha = 0.22f),
    1f to Color.Transparent,
)

private val WordShade = Brush.verticalGradient(
    0f to Color.Black,
    0.66f to Color.Black,
    0.77f to Color.Black.copy(alpha = 0.72f),
    0.89f to Color.Black.copy(alpha = 0.22f),
    1f to Color.Transparent,
)

@Composable
internal fun BoxScope.CoverTopBlur(look: SkinCoverTop, layer: GraphicsLayer, context: SkinContext) {
    val colors = rememberAmbientColors()
    FollowPicture(colors, context.track.artwork)
    val morph = LocalPlayerMorph.current.takeIf { !context.preview }
    // still a whole picture on its way up from the mini player
    val shown = { morph?.let { smooth((it.progress() - 0.6f) / 0.4f) } ?: 1f }
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(look.to)) {
        if (rememberGlassBlurAvailable()) {
            val calm = if (LocalBlurQuality.current == BlurQuality.HIGH) 1f else 0.75f
            val blurPx = with(LocalDensity.current) { (look.blur * calm).dp.toPx() }
            val grows = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            DownscaledBlur(
                radius = { blurPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (grows) GrowingMask else EvenMask,
                growDown = if (grows) false else null,
                growRamp = FullUntil,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = shown()
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                },
            ) { drawLayer(layer) }
        }
        Spacer(
            Modifier.fillMaxSize().drawBehind {
                val need = LeastShade + (1f - LeastShade) * colors.topLight()
                drawRect(WordShade, alpha = (look.shade * need * shown()).coerceIn(0f, 1f))
            },
        )
    }
}
