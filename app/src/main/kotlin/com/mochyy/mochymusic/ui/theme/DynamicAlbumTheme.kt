package com.mochyy.mochymusic.ui.theme

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AlbumThemeColors(
    val background: Color,
    val accent: Color,
    val onAccent: Color
)

@Composable
fun rememberDynamicAlbumColors(
    bitmap: Bitmap?,
    defaultBackground: Color = Color(0xFF121212),
    defaultAccent: Color = Color(0xFF1DB954)
): AlbumThemeColors {
    var targetBg by remember { mutableStateOf(defaultBackground) }
    var targetAccent by remember { mutableStateOf(defaultAccent) }

    LaunchedEffect(bitmap) {
        if (bitmap == null) {
            targetBg = defaultBackground
            targetAccent = defaultAccent
        } else {
            val extracted = withContext(Dispatchers.Default) {
                val palette = Palette.from(bitmap).generate()
                val bgInt = palette.getDarkMutedColor(palette.getDominantColor(0xFF121212.toInt()))
                val accentInt = palette.getVibrantColor(palette.getLightVibrantColor(0xFF1DB954.toInt()))
                Pair(Color(bgInt), Color(accentInt))
            }
            targetBg = extracted.first
            targetAccent = extracted.second
        }
    }

    val animatedBg by animateColorAsState(targetValue = targetBg, animationSpec = tween(600), label = "albumBg")
    val animatedAccent by animateColorAsState(targetValue = targetAccent, animationSpec = tween(600), label = "albumAccent")

    return AlbumThemeColors(
        background = animatedBg,
        accent = animatedAccent,
        onAccent = Color.White
    )
}
