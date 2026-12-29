package com.mochyy.mochymusic.ui.player.flagship

import android.content.Context
import android.util.LruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.mochyy.mochymusic.ui.utils.resize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

// how long the colours take to drift to a new set
private const val FadeMs = 1_400

// a new set that's barely different is let go, so a video's small changes never make it flicker
private const val MinChange = 0.035f

// how often a fade hands out new colours: soft colours stepping 30 times a second look as smooth as 120
private const val PublishMs = 33L

// the picture is read this small: plenty for four soft colours
private const val PicturePx = 32

// where the four colours come from on the picture, and where the backdrop puts them
internal const val ToneSeamLeft = 0
internal const val ToneSeamRight = 1
internal const val ToneDeep = 2
internal const val ToneAccent = 3

// not a colour you see: a grey whose level says how much of the picture under the text is near white
internal const val ToneGlare = 4

// what the cover's lower end melts into under the title
internal const val ToneMelt = 5

// the cover cut into a grid, each cell's own colour kept where it sits, so the backdrop has the picture's layout and not just its average
internal const val GridSide = 4
internal const val ToneGrid = 6
private const val ToneCount = ToneGrid + GridSide * GridSide

// a pixel this bright (rec. 709 luma out of 255) is one white text gets lost on
private const val GlareLuma = 194

// under this share of bright pixels the text reads fine, from the top one on it's fully glaring
private const val GlareFrom = 0.35f
private const val GlareTo = 0.75f

// the melt is this far down the picture and on, its last fifth, so it goes on from what's right above it
private const val MeltFrom = 0.8f

// calmer than the picture and never brighter than white text and see-through buttons can stand
private const val MeltSaturation = 0.95f
private const val MeltMostSaturation = 0.45f
private const val MeltMostLight = 0.4f

// the brightest one of the backdrop's own colours may look, a yellow or cyan is far brighter to the eye than its lightness says
private const val BrightestTone = 0.6f

private val Start = Color(0xFF2B2A2D)

// the four colours the flagship's backdrop drifts between (the cover's bottom edge left and right, a deep one and an accent), plus how glaring the picture is under the text
@Stable
class AmbientColors internal constructor(private val scope: CoroutineScope) {
    // what everything draws with, handed out at most 30 times a second while it fades, so a fade never redraws the player every frame
    private var shownTones by mutableStateOf(List(ToneCount) { if (it == ToneGlare) Color.Black else Start })
    private var target: List<Color>? = null
    private var picture: List<Color>? = null

    // a video or animated cover is feeding the colours right now, not the still picture
    var isLive by mutableStateOf(false)
        private set
    private var fade: Job? = null

    fun tone(index: Int): Color = shownTones[index]

    // the grid's colours as red, green, blue, alpha for each cell, row by row, ready for the shader
    fun gridInto(out: FloatArray) {
        for (cell in 0 until GridSide * GridSide) {
            val c = shownTones[ToneGrid + cell]
            out[cell * 4] = c.red
            out[cell * 4 + 1] = c.green
            out[cell * 4 + 2] = c.blue
            out[cell * 4 + 3] = 1f
        }
    }

    // 0 on dark and mid covers, up to 1 when the picture under the title is mostly white; read it while drawing
    fun glare(): Float = shownTones[ToneGlare].red

    // where the cover meets what's beside it, both halves mixed, for the sideways player's colour fade
    fun seam(): Color {
        val a = shownTones[ToneSeamLeft]
        val b = shownTones[ToneSeamRight]
        return Color((a.red + b.red) / 2f, (a.green + b.green) / 2f, (a.blue + b.blue) / 2f)
    }

    // update picture tones, snapping immediately when offscreen so hidden pages skip fade coroutines
    fun picture(colors: List<Color>, animate: Boolean = true) {
        picture = colors
        if (!isLive) {
            if (animate) ease(colors) else snap(colors)
        }
    }

    private fun snap(next: List<Color>) {
        if (next.size < ToneCount) return
        fade?.cancel()
        target = next
        shownTones = next
    }

    // a frame of the playing video or animated cover
    fun live(colors: List<Color>) {
        isLive = true
        ease(colors)
    }

    // a new song: whatever was feeding live colours belonged to the last one
    fun forgetLive() {
        isLive = false
    }

    // the video or animated cover stopped, so the picture's colours come back
    fun endLive() {
        if (!isLive) return
        isLive = false
        picture?.let(::ease)
    }

    private fun ease(next: List<Color>) {
        if (next.size < ToneCount) return
        val last = target
        if (last != null && last.indices.all { distance(last[it], next[it]) < MinChange }) return
        target = next
        val from = shownTones
        fade?.cancel()
        fade = scope.launch {
            val start = withFrameMillis { it }
            var handedOut = start
            while (true) {
                val now = withFrameMillis { it }
                val t = ((now - start).toFloat() / FadeMs).coerceIn(0f, 1f)
                if (t >= 1f) break
                if (now - handedOut >= PublishMs) {
                    handedOut = now
                    val k = FastOutSlowInEasing.transform(t)
                    shownTones = List(ToneCount) { lerp(from[it], next[it], k) }
                }
            }
            shownTones = next
        }
    }

    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))
}

@Composable
fun rememberAmbientColors(): AmbientColors {
    val scope = rememberCoroutineScope()
    return remember(scope) { AmbientColors(scope) }
}

// feeds picture tones when artwork changes, snapping when the surface is not visible
@Composable
fun FollowPicture(
    colors: AmbientColors,
    url: String?,
    animateWhenVisible: () -> Boolean = { true },
) {
    val context = LocalContext.current
    val currentAnimate by androidx.compose.runtime.rememberUpdatedState(animateWhenVisible)
    LaunchedEffect(colors, url) {
        colors.forgetLive()
        val tones = pictureTones(context, url ?: return@LaunchedEffect) ?: return@LaunchedEffect
        colors.picture(tones, animate = currentAnimate())
    }
}

// reuse shared artwork palette repository so ambient tones never trigger a duplicate cover fetch or decode
suspend fun pictureTones(context: Context, url: String): List<Color>? =
    com.mochyy.mochymusic.ui.theme.ArtworkPaletteRepository.load(context, url)?.ambientTones

// four tones, the glare and the melt from a frame's pixels, inside any black bars ([insetX] and [insetY] are the share cut off each side)
internal fun ambientTones(pixels: IntArray, width: Int, height: Int, insetX: Float = 0f, insetY: Float = 0f): List<Color> {
    val left = (insetX * width).toInt().coerceIn(0, width / 2 - 1)
    val right = width - left
    val top = (insetY * height).toInt().coerceIn(0, height / 2 - 1)
    val bottom = height - top
    val span = bottom - top
    val midX = (left + right) / 2
    val seamTop = top + (span * 0.6f).toInt()
    val accentBottom = top + (span * 0.4f).toInt()
    // sparse on big frames, every pixel on small ones
    val step = if (width * height > 4_000) 3 else 1

    fun average(x0: Int, x1: Int, y0: Int, y1: Int): Color {
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        var y = y0
        while (y < y1) {
            val row = y * width
            var x = x0
            while (x < x1) {
                val c = pixels[row + x]
                r += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
                n++
                x += step
            }
            y += step
        }
        if (n == 0) return Color.Black
        return Color(red = (r / n).toInt(), green = (g / n).toInt(), blue = (b / n).toInt())
    }

    // the share of near-white pixels, not the average, so white snow beside a black coat still counts as glaring
    fun glare(x0: Int, x1: Int, y0: Int, y1: Int): Color {
        var bright = 0
        var n = 0
        var y = y0
        while (y < y1) {
            val row = y * width
            var x = x0
            while (x < x1) {
                val c = pixels[row + x]
                val luma = (54 * ((c shr 16) and 0xFF) + 183 * ((c shr 8) and 0xFF) + 19 * (c and 0xFF)) shr 8
                if (luma >= GlareLuma) bright++
                n++
                x += step
            }
            y += step
        }
        if (n == 0) return Color.Black
        val level = ((bright.toFloat() / n - GlareFrom) / (GlareTo - GlareFrom)).coerceIn(0f, 1f)
        return Color(level, level, level)
    }

    val grid = List(GridSide * GridSide) { cell ->
        val col = cell % GridSide
        val row = cell / GridSide
        val x0 = left + (right - left) * col / GridSide
        val x1 = left + (right - left) * (col + 1) / GridSide
        val y0 = top + span * row / GridSide
        val y1 = top + span * (row + 1) / GridSide
        vividTone(average(x0, maxOf(x1, x0 + 1), y0, maxOf(y1, y0 + 1)))
    }

    return listOf(
        tone(average(left, midX, seamTop, bottom), minLight = 0.14f, maxLight = 0.44f, saturation = 1.05f),
        tone(average(midX, right, seamTop, bottom), minLight = 0.14f, maxLight = 0.44f, saturation = 1.05f),
        tone(average(left, right, top, bottom), minLight = 0.08f, maxLight = 0.26f, saturation = 0.9f),
        tone(average(left, right, top, accentBottom), minLight = 0.16f, maxLight = 0.42f, saturation = 1.25f),
        glare(left, right, seamTop, bottom),
        meltTone(average(left, right, top + (span * MeltFrom).toInt(), bottom)),
    ) + grid
}

// how bright a colour looks (rec. 709 luma), 0 to 1
private fun Color.light(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

private fun Color.noBrighterThan(most: Float): Color {
    val now = light()
    if (now <= most) return this
    val k = most / now
    return Color(red * k, green * k, blue * k)
}

// the picture's own colour a little calmer and capped in brightness, black stays black
private fun meltTone(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = (hsl[1] * MeltSaturation).coerceAtMost(MeltMostSaturation)
    return Color(ColorUtils.HSLToColor(hsl)).noBrighterThan(MeltMostLight)
}

// a grid cell's colour with more life than the picture, the way apple music lifts its backdrop, but never so bright that white text gets lost on it
private fun vividTone(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    // a grey stays grey, only a real colour gets pushed further
    val colourful = ((hsl[1] - 0.06f) / 0.2f).coerceIn(0f, 1f)
    hsl[1] = (hsl[1] * (1f + 0.45f * colourful) + 0.08f * colourful).coerceAtMost(0.9f)
    hsl[2] = 0.1f + 0.42f * hsl[2]
    return Color(ColorUtils.HSLToColor(hsl)).noBrighterThan(BrightestTone)
}

// calmer and darker than the picture, so it stays rich without ever fighting the white text over it
private fun tone(color: Color, minLight: Float, maxLight: Float, saturation: Float): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = (hsl[1] * saturation).coerceAtMost(0.62f)
    hsl[2] = hsl[2].coerceIn(minLight, maxLight)
    return Color(ColorUtils.HSLToColor(hsl)).noBrighterThan(BrightestTone)
}
