// DetailCoverBackground.kt

package com.mochyy.mochymusic.ui.component.detail

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.mochyy.mochymusic.ui.theme.PlayerColorExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// caches extracted detail header colors so reopening an album or playlist skips bitmap decode and palette work
private val DetailBgColorCache = android.util.LruCache<String, Int>(64)

private class DetailGradientCache {
    var top = Color.Unspecified
    var bottom = Color.Unspecified
    var brush: Brush? = null

    fun get(topColor: Color, bottomColor: Color): Brush {
        val prev = brush
        if (prev != null && top == topColor && bottom == bottomColor) return prev
        top = topColor
        bottom = bottomColor
        return Brush.verticalGradient(
            0f to topColor,
            0.35f to topColor.copy(alpha = 0.55f),
            0.65f to topColor.copy(alpha = 0.18f),
            1f to bottomColor,
        ).also { brush = it }
    }
}

@Composable
fun DetailCoverBackground(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    onColorExtracted: (Color) -> Unit = {},
) {
    val context = LocalContext.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val fallbackColorInt = MaterialTheme.colorScheme.primaryContainer.toArgb()
    val isDarkTheme = backgroundColor.luminance() < 0.5f
    val cacheKey = remember(thumbnailUrl, isDarkTheme) {
        if (thumbnailUrl == null) null else "$isDarkTheme|$thumbnailUrl"
    }

    var extractedColor by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { DetailBgColorCache.get(it)?.let { argb -> Color(argb) } })
    }

    LaunchedEffect(cacheKey) {
        if (thumbnailUrl == null || cacheKey == null) {
            extractedColor = null
            return@LaunchedEffect
        }
        DetailBgColorCache.get(cacheKey)?.let { cached ->
            val color = Color(cached)
            extractedColor = color
            onColorExtracted(color)
            return@LaunchedEffect
        }
        extractedColor = null
        withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(thumbnailUrl)
                    .size(100, 100)
                    .allowHardware(false)
                    .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
                    .build()
                val bitmap = context.imageLoader.execute(request).image?.toBitmap()
                if (bitmap != null) {
                    val palette = withContext(Dispatchers.Default) {
                        Palette.from(bitmap)
                            .maximumColorCount(8)
                            .resizeBitmapArea(100 * 100)
                            .generate()
                    }
                    val colors = PlayerColorExtractor.extractGradientColors(
                        palette = palette,
                        fallbackColor = fallbackColorInt,
                    )
                    val color = colors.firstOrNull()?.let {
                        PlayerColorExtractor.darkenIfTooLight(it, isDarkTheme = isDarkTheme)
                    }
                    if (color != null) {
                        DetailBgColorCache.put(cacheKey, color.toArgb())
                        extractedColor = color
                        onColorExtracted(color)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    // hold as state so fading the header color only redraws instead of recomposing
    val animatedColor = animateColorAsState(
        targetValue = extractedColor ?: backgroundColor,
        animationSpec = tween(durationMillis = 600),
        label = "DetailCoverBackgroundColor",
    )
    val gradientCache = remember { DetailGradientCache() }

    Box(
        modifier = modifier.drawBehind {
            drawRect(gradientCache.get(animatedColor.value, backgroundColor))
        }
    )
}
