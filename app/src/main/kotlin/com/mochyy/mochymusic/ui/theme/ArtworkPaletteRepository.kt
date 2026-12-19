package com.mochyy.mochymusic.ui.theme

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.mochyy.mochymusic.ui.player.flagship.ambientTones
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.utils.AppMemory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class ArtworkColorBundle(
    val themeColor: Color,
    val dominantColor: Color,
    val appleMusicColors: List<Color>,
    val ambientTones: List<Color>,
    val coverBottomThemeColor: Color?,
    val homeGlowColor: Color?,
) {
    fun gradientColors(fallback: Color = Color.Black): List<Color> {
        val primary = if (dominantColor == Color.Unspecified) fallback else dominantColor
        return listOf(
            primary,
            primary.copy(
                red = (primary.red * 0.6f).coerceAtLeast(0f),
                green = (primary.green * 0.6f).coerceAtLeast(0f),
                blue = (primary.blue * 0.6f).coerceAtLeast(0f),
            ),
            Color.Black,
        )
    }
}

// single shared sampler so each cover url decodes once and feeds every palette consumer across the app
object ArtworkPaletteRepository {
    private const val DecodeSizePx = 112
    private const val FetchResizePx = 256

    private val cache = LruCache<String, ArtworkColorBundle>(96)
    private val inFlight = ConcurrentHashMap<String, Deferred<ArtworkColorBundle?>>()
    private val loadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        AppMemory.register { level ->
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                cache.trimToSize(32)
            }
        }
    }

    fun cached(url: String?): ArtworkColorBundle? =
        url?.takeIf { it.isNotBlank() }?.let { cache.get(it) }

    suspend fun load(context: Context, url: String?): ArtworkColorBundle? {
        if (url.isNullOrBlank()) return null
        cache.get(url)?.let { return it }

        val appContext = context.applicationContext
        val deferred = inFlight.computeIfAbsent(url) {
            // launch on a shared scope so cancelling one screen never aborts extraction for other waiters
            loadScope.async {
                try {
                    decodeAndExtract(appContext, url)?.also { cache.put(url, it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } finally {
                    inFlight.remove(url)
                }
            }
        }
        return deferred.await()
    }

    private suspend fun decodeAndExtract(context: Context, url: String): ArtworkColorBundle? {
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url.resize(FetchResizePx, FetchResizePx))
                    .size(DecodeSizePx, DecodeSizePx)
                    .allowHardware(false)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build()
                context.imageLoader.execute(request).image?.toBitmap()
            }.getOrNull()
        } ?: return null

        return withContext(Dispatchers.Default) {
            extractBundle(bitmap)
        }
    }

    private fun extractBundle(bitmap: Bitmap): ArtworkColorBundle? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null

        val fullPalette = Palette.from(bitmap)
            .maximumColorCount(12)
            .resizeBitmapArea(DecodeSizePx * DecodeSizePx)
            .generate()

        val themeColor = bitmap.extractThemeColor()
        val dominant = fullPalette.dominantSwatch?.rgb?.let { Color(it) }
            ?: Color(fullPalette.getDominantColor(android.graphics.Color.BLACK))

        val appleColors = extractAppleMusicSync(fullPalette, android.graphics.Color.BLACK)

        val bottomPalette = Palette.from(bitmap)
            .setRegion(0, (h * 0.62f).toInt(), w, h)
            .maximumColorCount(12)
            .generate()
        val bottomDominant = bottomPalette.swatches.maxByOrNull { it.population }?.rgb
        val coverBottomColor = bottomDominant?.let { Color(CoverThemeColor.darken(it)) }

        val homeGlowColor = extractGlowTone(fullPalette)?.let { Color(it) }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val tones = ambientTones(pixels, w, h)

        return ArtworkColorBundle(
            themeColor = themeColor,
            dominantColor = dominant,
            appleMusicColors = appleColors,
            ambientTones = tones,
            coverBottomThemeColor = coverBottomColor,
            homeGlowColor = homeGlowColor,
        )
    }

    private fun extractGlowTone(palette: Palette): Int? {
        val swatches = palette.swatches
        val dominant = swatches.maxByOrNull { it.population } ?: return null
        val pick = swatches
            .filter { it.hsl[1] >= 0.2f && it.hsl[2] in 0.08f..0.9f && it.population >= dominant.population / 6 }
            .maxByOrNull { it.population }
            ?: dominant
        val hsl = pick.hsl.copyOf()
        hsl[1] = hsl[1].coerceAtMost(0.6f)
        hsl[2] = hsl[2].coerceIn(0.2f, 0.32f)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun extractAppleMusicSync(palette: Palette, fallbackColor: Int): List<Color> {
        val hsv = FloatArray(3)
        fun soften(color: Color): Color {
            android.graphics.Color.colorToHSV(color.toArgb(), hsv)
            hsv[1] = (hsv[1] * 0.52f).coerceIn(0.04f, 0.42f)
            hsv[2] = hsv[2].coerceIn(0.20f, 0.70f)
            return Color(android.graphics.Color.HSVToColor(hsv))
        }
        fun saturation(rgb: Int): Float {
            android.graphics.Color.colorToHSV(rgb, hsv)
            return hsv[1]
        }

        val ranked = palette.swatches
            .sortedWith(
                compareByDescending<Palette.Swatch> { it.population }
                    .thenBy { saturation(it.rgb) },
            )
            .map { soften(Color(it.rgb)) }
            .distinctBy { it.toArgb() }

        val dominant = palette.dominantSwatch?.rgb?.let { Color(it) }
            ?: Color(palette.getDominantColor(fallbackColor))
        val base = listOfNotNull(
            dominant,
            palette.mutedSwatch?.rgb?.let { Color(it) },
            palette.darkMutedSwatch?.rgb?.let { Color(it) },
            palette.lightMutedSwatch?.rgb?.let { Color(it) },
        ).map(::soften)

        return (base + ranked)
            .ifEmpty { listOf(Color(fallbackColor)) }
            .let { colors ->
                if (colors.size >= 6) colors.take(6) else List(6) { index -> colors[index % colors.size] }
            }
    }
}
