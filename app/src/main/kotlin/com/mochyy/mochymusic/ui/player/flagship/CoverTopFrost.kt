package com.mochyy.mochymusic.ui.player.flagship

import android.os.Build
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable
import kotlin.math.roundToInt

private val TopFrostRadius = 44.dp

// the blur starts a little into the picture itself, so the line where it turns over is already soft
private val TopFrostLead = 64.dp

// a short pull gets a shorter start too, or the frost would reach far into a cover that hardly moved
private const val LeadPerDrop = 0.75f

// all of the blur is there by this much of the way up
private const val TopFullAt = 0.55f

private val GrowingMask = Brush.verticalGradient(0f to Color.Black, 0.96f to Color.Black, 1f to Color.Transparent)

// one even blur can only fade in: it's whole down to the line where the picture turns over, then goes on an s-curve
private class EvenMask(
    // the line's place as a share of the height, the blur measures itself in a layer scaled down
    private val line: () -> Float,
) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val from = line().coerceIn(0f, 0.99f)
        val steps = List(9) { it / 8f }
        return LinearGradientShader(
            from = Offset.Zero,
            to = Offset(0f, size.height),
            colors = listOf(Color.Black) + steps.map { Color.Black.copy(alpha = 1f - it * it * (3f - 2f * it)) },
            colorStops = listOf(0f) + steps.map { from + (1f - from) * it },
        )
    }
}

private fun frostLead(drop: Float, leadPx: Float): Float = minOf(leadPx, drop * LeadPerDrop)

// the frost over the part of the full cover that's turned over, sharp where the picture starts and softest at the screen's top
@Composable
fun CoverTopFrost(
    glassState: GlassState,
    progressProvider: () -> Float,
    // how far the cover's top is pulled down on the screen right now, px; read while placing only
    dropProvider: () -> Float,
    // gone while a page is up
    fadeProvider: () -> Float = { 1f },
) {
    val currentProgress by rememberUpdatedState(progressProvider)
    val currentFade by rememberUpdatedState(fadeProvider)
    val currentDrop by rememberUpdatedState(dropProvider)
    val drawn by remember { derivedStateOf { currentProgress() > 0.5f && currentFade() > 0f && currentDrop() > 0.5f } }
    if (!drawn || !rememberGlassBlurAvailable()) return
    // one pass on low too, there it's drawn in a single coarse band
    val growing = Build.VERSION.SDK_INT >= 33
    val preApi31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val density = LocalDensity.current
    val radiusPx = with(density) { TopFrostRadius.toPx() }
    val leadPx = with(density) { TopFrostLead.toPx() }
    val evenMask = remember(leadPx) {
        EvenMask {
            val drop = currentDrop().coerceAtLeast(1f)
            drop / (drop + frostLead(drop, leadPx))
        }
    }
    GlassPillBackground(
        state = glassState,
        blurRadius = { radiusPx },
        tileMode = android.graphics.Shader.TileMode.CLAMP,
        mask = if (growing) GrowingMask else evenMask,
        progressive = if (growing || preApi31) BlurDirection.BottomToTop else null,
        progressiveRamp = TopFullAt,
        fallbackMaskMode = 2,
        fallbackMaskParam = 0.9f,
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val drop = currentDrop().coerceAtLeast(0f)
                val height = (drop + frostLead(drop, leadPx)).roundToInt().coerceIn(1, constraints.maxHeight.coerceAtLeast(1))
                val frost = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
                layout(constraints.maxWidth, height) { frost.place(0, 0) }
            }
            // the blur is one draw, so its fade-in is laid on that draw instead of a second offscreen pass
            .graphicsLayer {
                alpha = ((currentProgress() - 0.5f) / 0.45f).coerceIn(0f, 1f) * currentFade().coerceIn(0f, 1f)
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    )
}
