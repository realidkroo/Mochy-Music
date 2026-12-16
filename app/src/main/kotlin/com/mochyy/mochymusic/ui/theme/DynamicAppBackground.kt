package com.mochyy.mochymusic.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class TrackAuraPalette(
    val primaryGlow: Color = Color(0xFF1A2639),
    val secondaryAura: Color = Color(0xFF0F172A),
    val deepBase: Color = Color(0xFF06080E)
)

object GlobalTrackAuraState {
    private val _palette = MutableStateFlow(TrackAuraPalette())
    val palette: StateFlow<TrackAuraPalette> = _palette
    private var lastTrackSignature: String = ""

    fun updateColors(primary: Color, secondary: Color = primary.copy(alpha = 0.45f)) {
        val safePrimary = if (primary.luminance() > 0.6f) primary.copy(alpha = 0.45f) else primary.copy(alpha = 0.72f)
        val safeSecondary = secondary.copy(alpha = 0.38f)
        _palette.value = TrackAuraPalette(
            primaryGlow = safePrimary,
            secondaryAura = safeSecondary,
            deepBase = Color(0xFF06080E)
        )
    }

    suspend fun updateFromUri(context: Context, artworkUri: Uri?, trackId: String) {
        if (trackId == lastTrackSignature && trackId.isNotEmpty()) return
        lastTrackSignature = trackId
        if (artworkUri == null) {
            _palette.value = TrackAuraPalette()
            return
        }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(artworkUri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
        }
        updateFromBitmap(bmp)
    }

    suspend fun updateFromBitmap(bitmap: Bitmap?) {
        val extracted = withContext(Dispatchers.Default) {
            if (bitmap == null || bitmap.width == 0 || bitmap.height == 0) {
                return@withContext TrackAuraPalette()
            }
            val scaled = Bitmap.createScaledBitmap(bitmap, 28, 28, true)
            var bestPrimary = Color(0xFF00F5D4)
            var bestPrimaryScore = -1f
            var bestSecondary = Color(0xFF3B82F6)
            var bestSecondaryScore = -1f
            val hsv = FloatArray(3)

            for (x in 0 until scaled.width) {
                for (y in 0 until scaled.height) {
                    val px = scaled.getPixel(x, y)
                    if (((px ushr 24) and 0xFF) < 128) continue
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    android.graphics.Color.RGBToHSV(r, g, b, hsv)
                    val sat = hsv[1]
                    val valBrightness = hsv[2]
                    if (valBrightness < 0.18f) continue

                    val vibrancy = sat * (1f - abs(valBrightness - 0.58f))
                    val c = Color(r, g, b)
                    if (vibrancy > bestPrimaryScore) {
                        bestSecondary = bestPrimary
                        bestSecondaryScore = bestPrimaryScore
                        bestPrimary = c
                        bestPrimaryScore = vibrancy
                    } else if (vibrancy > bestSecondaryScore && abs(hsv[0] - 180f) > 25f) {
                        bestSecondary = c
                        bestSecondaryScore = vibrancy
                    }
                }
            }
            val top = if (bestPrimary.luminance() > 0.55f) bestPrimary.copy(alpha = 0.45f) else bestPrimary.copy(alpha = 0.72f)
            val mid = bestSecondary.copy(alpha = 0.36f)
            TrackAuraPalette(primaryGlow = top, secondaryAura = mid, deepBase = Color(0xFF06080E))
        }
        _palette.value = extracted
    }
}

@Composable
fun DynamicMusicAppBackground(
    modifier: Modifier = Modifier.fillMaxSize(),
    content: @Composable () -> Unit
) {
    val currentPalette by GlobalTrackAuraState.palette.collectAsState()

    val animTop by animateColorAsState(
        targetValue = currentPalette.primaryGlow,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "auraTop"
    )
    val animMid by animateColorAsState(
        targetValue = currentPalette.secondaryAura,
        animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing),
        label = "auraMid"
    )
    val animBase by animateColorAsState(
        targetValue = currentPalette.deepBase,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "auraBase"
    )

    Box(
        modifier = modifier.background(
            brush = Brush.radialGradient(
                colors = listOf(animTop, animMid, animBase),
                center = Offset(300f, 180f),
                radius = 1400f
            )
        )
    ) {
        content()
    }
}
