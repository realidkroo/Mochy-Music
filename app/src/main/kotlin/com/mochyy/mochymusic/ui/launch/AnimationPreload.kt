package com.mochyy.mochymusic.ui.launch

import android.content.Context
import android.graphics.Shader
import android.os.Build
import android.os.Trace
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.BlurQualityKey
import com.mochyy.mochymusic.constants.BlurStrengthPxKey
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.constants.ElementBlurKey
import com.mochyy.mochymusic.constants.EnableElementBlurAnimatorKey
import com.mochyy.mochymusic.constants.EnableProgressiveBlurKey
import com.mochyy.mochymusic.constants.PreloadAnimationsKey
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.component.CardCloseSpec
import com.mochyy.mochymusic.ui.component.CardOpenSpec
import com.mochyy.mochymusic.ui.component.DefaultBlurQuality
import com.mochyy.mochymusic.ui.component.GlassChromeBlurRadius
import com.mochyy.mochymusic.ui.component.glassDownscale
import com.mochyy.mochymusic.ui.component.variableBlurShader
import com.mochyy.mochymusic.ui.player.PlayerPageCloseSpring
import com.mochyy.mochymusic.ui.player.PlayerPageOpenSpring
import com.mochyy.mochymusic.ui.utils.MochyMotion
import com.mochyy.mochymusic.ui.player.customize.sharedWarpShader
import com.mochyy.mochymusic.ui.player.flagship.sharedAmbientShader
import com.mochyy.mochymusic.ui.player.sharedBloomShader
import com.mochyy.mochymusic.ui.player.sharedLegacyShader
import com.mochyy.mochymusic.utils.dataStore
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

private val prepared = AtomicBoolean()

// the first card normally pays for loading the spring solver and the rectangle converter
private fun prepareCardMotion() {
    val card = Rect(0f, 0f, 160f, 104f)
    val page = Rect(0f, 0f, 400f, 880f)
    TargetBasedAnimation(CardOpenSpec, Rect.VectorConverter, card, page).getValueFromNanos(16_000_000L)
    TargetBasedAnimation(CardCloseSpec, Rect.VectorConverter, page, card).getValueFromNanos(16_000_000L)
    TargetBasedAnimation(MochyMotion.NavSlide, IntOffset.VectorConverter, IntOffset(400, 0), IntOffset.Zero).getValueFromNanos(16_000_000L)
    TargetBasedAnimation(MochyMotion.PlayerSheetDp, Dp.VectorConverter, 64.dp, 880.dp).getValueFromNanos(16_000_000L)
    for (spec in listOf(MochyMotion.NavFade, MochyMotion.Morph, PlayerPageOpenSpring, PlayerPageCloseSpring)) {
        TargetBasedAnimation(spec, Float.VectorConverter, 0f, 1f).getValueFromNanos(16_000_000L)
    }
}

// only create the shared programs here, each draw still supplies its own shader uniforms
internal suspend fun preloadAnimations(context: Context) = withContext(Dispatchers.Default) {
    if (prepared.get()) return@withContext
    try {
        val prefs = context.dataStore.data.first()
        if (prefs[PreloadAnimationsKey] == false || prefs[EnableElementBlurAnimatorKey] == false) return@withContext
        if (!prepared.compareAndSet(false, true)) return@withContext
        Trace.beginSection("Mochy.preloadAnimations")
        try {
            prepareCardMotion()
            val glass = prefs[DisableBlurKey] != true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (glass) {
                    val quality = BlurQuality.entries.find { it.name == prefs[BlurQualityKey] } ?: DefaultBlurQuality
                    val strength = (prefs[BlurStrengthPxKey] ?: 25f) / 25f
                    val chrome = BlurEffectCache.effectiveRadius(GlassChromeBlurRadius * strength)
                    BlurEffectCache.get(chrome / glassDownscale(chrome, quality))
                    // warm the radii the smaller page layer actually uses on this phone
                    val peak = 16f * context.resources.displayMetrics.density * strength
                    val scaled = peak / glassDownscale(peak, quality)
                    for (step in 1..16) BlurEffectCache.get(scaled * step / 16f)
                }
                if (prefs[ElementBlurKey] != false) {
                    for (step in 1..8) BlurEffectCache.get(step * 2f, Shader.TileMode.DECAL)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (glass && prefs[EnableProgressiveBlurKey] != false) variableBlurShader
                sharedWarpShader
                sharedAmbientShader
                sharedBloomShader
                sharedLegacyShader
            }
        } finally {
            Trace.endSection()
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Timber.w(failure, "ou shiiii, could not preload this things")
    }
}
