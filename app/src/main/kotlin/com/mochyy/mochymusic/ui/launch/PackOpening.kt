// a pack's own scene after mochy's launch animation: the pictures build up around the mark, hold for a moment, then fade as the mark flies on into home (docs/notes/overlays.md)

package com.mochyy.mochymusic.ui.launch

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.mochyy.mochymusic.modules.skin.ActiveOpening
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.OpeningEase
import com.mochyy.mochymusic.modules.skin.OpeningKey
import com.mochyy.mochymusic.modules.skin.OpeningLayer
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.overlay.decodeSkinArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min

object PackOpening {
    private const val Prefs = "pack_opening"
    private const val PlaysKey = "plays"
    private const val LastDayKey = "last_day"

    /** whether this launch has a scene to wait for; the packs load after the first frame, so last time's answer is kept */
    fun due(context: Context): Boolean {
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        return when (prefs.getString(PlaysKey, null)) {
            "always" -> true
            "daily" -> prefs.getString(LastDayKey, null) != today()
            else -> false
        }
    }

    internal fun keep(context: Context, plays: String?) =
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit { putString(PlaysKey, plays) }

    internal fun played(context: Context) =
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit { putString(LastDayKey, today()) }

    private fun today() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
}

/** remembers how often the scene should play for the next cold start */
@Composable
fun KeepPackOpening() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        snapshotFlow { if (ActiveSkin.ready) ActiveSkin.opening?.plays ?: "off" else null }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { plays -> withContext(Dispatchers.IO) { PackOpening.keep(context, plays) } }
    }
}

/** the scene as it plays, and its pictures once they're decoded */
@Stable
internal class PackOpeningState {
    internal val time = Animatable(0f)
    internal var scene by mutableStateOf<Scene?>(null)
    private var ready: Scene? = null
    private var skipped by mutableStateOf(false)

    /** the scene is up, so an overlay can start in front of it */
    val showing: Boolean get() = scene != null

    internal class Scene(val opening: ActiveOpening, val pictures: Map<OpeningLayer, ImageBitmap>)

    fun skip() {
        if (showing && time.value > 0.12f) skipped = true
    }

    /** gets the pictures ready while the mark is still standing, nothing shows yet */
    suspend fun load(context: Context, screenWidthPx: Int): Boolean {
        // the packs load a moment after the first frame, one switched off since last time never comes and the mark just flies
        withTimeoutOrNull(PackWaitMillis) { snapshotFlow { ActiveSkin.opening != null }.first { it } }
        val opening = ActiveSkin.opening?.takeIf { it.plays != "off" } ?: return false
        val pictures = withContext(Dispatchers.IO) {
            opening.opening.layers.mapNotNull { layer ->
                decodeSkinArt(opening.skin, layer.art, (layer.width * screenWidthPx).toInt().coerceIn(64, MaxArtPx))?.asImageBitmap()?.let { layer to it }
            }.toMap()
        }
        if (pictures.isEmpty()) return false
        ready = Scene(opening, pictures)
        return true
    }

    suspend fun play(context: Context) {
        val loaded = ready ?: return
        scene = loaded
        PackOpening.played(context)
        coroutineScope {
            val run = launch { time.animateTo(1f, tween((loaded.opening.opening.seconds * 1_000f).toInt(), easing = LinearEasing)) }
            val skipper = launch {
                snapshotFlow { skipped }.first { it }
                run.cancel()
            }
            run.join()
            skipper.cancel()
        }
    }

    private companion object {
        const val PackWaitMillis = 1_600L
        const val MaxArtPx = 1_600
    }
}

/** the scene's half behind the mark or in front of it; [flight] is the mark's way to home, which takes the scene off with it */
@Composable
internal fun PackOpeningLayers(state: PackOpeningState, front: Boolean, flight: () -> Float) {
    if (state.scene == null) return
    Spacer(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val scene = state.scene ?: return@drawBehind
                val away = flight()
                val alpha = 1f - smooth(if (front) away / 0.42f else (away - 0.12f) / 0.55f)
                if (alpha <= 0.002f) return@drawBehind
                val time = state.time.value
                val opening = scene.opening.opening
                if (!front && opening.sky.isNotEmpty()) {
                    val dawn = smooth(time / 0.16f) * alpha
                    if (opening.sky.size == 1) drawRect(opening.sky[0], alpha = dawn) else drawRect(Brush.verticalGradient(opening.sky), alpha = dawn)
                }
                for (layer in opening.layers) if (layer.front == front) scene.pictures[layer]?.let { picture(layer, it, time, alpha, away) }
            },
    )
}

private fun DrawScope.picture(layer: OpeningLayer, image: ImageBitmap, time: Float, shown: Float, away: Float) {
    val now = layer.at(time)
    val alpha = now.alpha * shown
    if (alpha <= 0.004f || now.scale <= 0f) return
    // on the mark, one unit is the mark's own size on the splash; on the screen it's the screen
    val mark = MarkSize.toPx()
    val width = if (layer.onMark) layer.width * mark else min(layer.width * size.width, layer.widest.dp.toPx())
    val middle = if (layer.onMark) Offset(center.x + (now.x - 0.5f) * mark, center.y + (now.y - 0.5f) * mark) else Offset(now.x * size.width, now.y * size.height)
    val w = width * now.scale
    val h = w * image.height / image.width
    val topLeft = Offset(middle.x - w / 2f, middle.y - h * layer.anchorY)
    withTransform({
        // a breath closer as it leaves, so it reads as flying through the scene instead of a cut
        scale(1f + 0.08f * away, 1f + 0.08f * away, center)
        rotate(now.turn, middle)
    }) {
        drawImage(
            image,
            dstOffset = IntOffset(topLeft.x.toInt(), topLeft.y.toInt()),
            dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
            alpha = alpha,
            filterQuality = FilterQuality.Medium,
        )
    }
}

/** where the picture is at [time], between the two keys around it */
internal fun OpeningLayer.at(time: Float): OpeningKey {
    val next = keys.indexOfFirst { it.at > time }
    if (next == -1) return keys.last()
    if (next == 0) return keys.first()
    val from = keys[next - 1]
    val to = keys[next]
    val span = (to.at - from.at).coerceAtLeast(0.0001f)
    val t = eased(to.ease, ((time - from.at) / span).coerceIn(0f, 1f))
    // a bounce or a spring goes past its end on purpose, but never past fully visible
    fun mix(a: Float, b: Float) = a + (b - a) * t
    return OpeningKey(
        at = time,
        x = mix(from.x, to.x),
        y = mix(from.y, to.y),
        scale = mix(from.scale, to.scale).coerceAtLeast(0f),
        turn = mix(from.turn, to.turn),
        alpha = mix(from.alpha, to.alpha).coerceIn(0f, 1f),
        ease = to.ease,
    )
}

private fun eased(ease: OpeningEase, t: Float): Float = when (ease) {
    OpeningEase.Linear -> t
    OpeningEase.In -> t * t * t
    OpeningEase.Out -> 1f - (1f - t) * (1f - t) * (1f - t)
    OpeningEase.InOut -> smooth(t)
    OpeningEase.Spring -> if (t >= 1f) 1f else 1f - exp(-6f * t) * cos(11f * t)
    OpeningEase.Bounce -> {
        val n = 7.5625f
        when {
            t < 1f / 2.75f -> n * t * t
            t < 2f / 2.75f -> (t - 1.5f / 2.75f).let { n * it * it + 0.75f }
            t < 2.5f / 2.75f -> (t - 2.25f / 2.75f).let { n * it * it + 0.9375f }
            else -> (t - 2.625f / 2.75f).let { n * it * it + 0.984375f }
        }
    }
}

private fun smooth(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// the filled mark on the splash is about this tall and wide
private val MarkSize = 160.dp
