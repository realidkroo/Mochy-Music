// the player's lyrics and queue pages as one place: the big cover shrinks into a page's small one, and from page to page only what's under the header changes ("pageOpen": "cover")

package com.mochyy.mochymusic.ui.player.styles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.modules.skin.SkinBlock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** set around a player whose cover flies into its pages, null everywhere else */
internal val LocalPlayerPages = staticCompositionLocalOf<PlayerPages?> { null }

/** the player's big cover: its live picture, where it is, and where it melts away at the foot */
internal class CoverEnd(val layer: GraphicsLayer, val corner: Float, val melts: ClosedFloatingPointRange<Float>?) {
    var place: LayoutCoordinates? = null
}

/** what the player and its pages know about each other */
@Stable
internal class PlayerPages {
    var big: CoverEnd? by mutableStateOf(null)
    private val motions = mutableStateMapOf<String, PageMotions>()

    fun join(name: String, motion: PageMotions) {
        motions[name] = motion
    }

    fun other(than: String): PageMotions? = motions.entries.firstOrNull { it.key != than }?.value

    /** how far the cover is on its way into a page, 0 when it never left */
    fun flown(): Float = motions.values.maxOfOrNull { if (it.flies) it.shown.value else 0f }?.coerceIn(0f, 1f) ?: 0f

    /** the player's own cover is out while a page has it in the air */
    fun hidesCover(): Boolean = motions.values.any { it.isFlying }
}

/** how far one page is in: the page itself, and what's under its header a little behind */
@Stable
internal class PageMotions {
    val shown = Animatable(0f)
    val content = Animatable(0f)
    var isOpen by mutableStateOf(false)

    /** the cover's way is part of this opening or closing */
    var flies by mutableStateOf(false)
    val isFlying: Boolean get() = flies && (shown.isRunning || shown.value in 0.001f..0.999f)

    /** the page took over from the other one, so its header is already there */
    var swaps by mutableStateOf(false)

    var small: LayoutCoordinates? by mutableStateOf(null)
    var smallCorner = 0f

    suspend fun open(other: PageMotions?, isOnTop: Boolean, canFly: () -> Boolean) = coroutineScope {
        swaps = other != null && other.shown.value > 0.5f && shown.value < 0.5f
        // the page is laid out and drawn once before it moves, its first frame is the heavy one
        repeat(2) { withFrameNanos { } }
        flies = !swaps && canFly()
        // under the other page it's simply there, and that one fades away over it
        if (swaps && !isOnTop) shown.snapTo(1f) else launch { shown.animateTo(1f, if (swaps) Crossfade else Lands) }
        if (!swaps) delay(ContentLag)
        content.animateTo(1f, Rises)
    }

    suspend fun close(other: PageMotions?, isOnTop: Boolean, canFly: () -> Boolean) = coroutineScope {
        launch { content.animateTo(0f, Sinks) }
        if (other?.isOpen == true) {
            flies = false
            if (isOnTop) {
                shown.animateTo(0f, Crossfade)
                return@coroutineScope
            }
            // it stays under the other until that one covers it, unless that one goes away too
            snapshotFlow { other.shown.value >= 0.999f || !other.isOpen }.first { it }
            if (other.isOpen) {
                shown.snapTo(0f)
                return@coroutineScope
            }
        }
        swaps = false
        flies = canFly()
        shown.animateTo(0f, Returns)
    }
}

@Composable
internal fun rememberPageMotions(pages: PlayerPages, name: String, open: Boolean, canFly: () -> Boolean): PageMotions {
    val motion = remember(pages, name) { PageMotions() }
    SideEffect {
        pages.join(name, motion)
        motion.isOpen = open
    }
    LaunchedEffect(motion, open) {
        // the queue is drawn over the lyrics
        val isOnTop = name == QueuePageName
        val other = pages.other(name)
        if (open) motion.open(other, isOnTop, canFly) else if (motion.shown.value > 0f) motion.close(other, isOnTop, canFly)
    }
    return motion
}

/** the player's cover tells the pages where it is and stays out while its picture is on the way */
@Composable
internal fun Modifier.playerCoverEnd(pages: PlayerPages?, layer: GraphicsLayer?, corner: Float, melts: ClosedFloatingPointRange<Float>?): Modifier {
    if (pages == null || layer == null) return this
    val end = remember(layer, corner, melts) { CoverEnd(layer, corner, melts) }
    DisposableEffect(pages, end) {
        pages.big = end
        onDispose { if (pages.big === end) pages.big = null }
    }
    return graphicsLayer { alpha = if (pages.hidesCover()) 0f else 1f }.onPlaced { end.place = it }
}

/** a page's small cover, empty until the big one has landed in it */
internal fun Modifier.pageCoverEnd(motion: PageMotions?, corner: Float): Modifier {
    if (motion == null) return this
    return graphicsLayer { alpha = if (motion.isFlying) 0f else 1f }.onPlaced {
        motion.smallCorner = corner
        motion.small = it
    }
}

/** the cover on its way, over the player and the page alike */
@Composable
internal fun FlyingCover(pages: PlayerPages, motion: PageMotions) {
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun boxes(): Pair<Rect, Rect>? {
        val ground = root[0]?.takeIf { it.isAttached } ?: return null
        val from = pages.big?.place?.takeIf { it.isAttached } ?: return null
        val to = motion.small?.takeIf { it.isAttached } ?: return null
        return ground.localBoundingBoxOf(from, clipBounds = false) to ground.localBoundingBoxOf(to, clipBounds = false)
    }
    Spacer(
        Modifier
            .fillMaxSize()
            .onPlaced { root[0] = it }
            .graphicsLayer {
                if (!motion.isFlying) return@graphicsLayer
                val (from, to) = boxes() ?: return@graphicsLayer
                val big = pages.big ?: return@graphicsLayer
                val p = motion.shown.value
                val box = lerp(from, to, p)
                shape = TravelClip(box, lerp(big.corner, motion.smallCorner, p.coerceIn(0f, 1f)).coerceIn(0f, box.minDimension / 2f))
                clip = true
                // only the foot needs a buffer of its own, and only until it's a whole picture
                if (big.melts != null && p < WholeBy) compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawBehind {
                if (!motion.isFlying) return@drawBehind
                val (from, to) = boxes() ?: return@drawBehind
                val big = pages.big ?: return@drawBehind
                val own = big.layer.size
                if (own.width <= 0 || own.height <= 0) return@drawBehind
                val p = motion.shown.value
                val box = lerp(from, to, p)
                withTransform({
                    translate(box.left, box.top)
                    scale(box.width / own.width, box.height / own.height, Offset.Zero)
                }) { drawLayer(big.layer) }
                val melts = big.melts ?: return@drawBehind
                if (p >= WholeBy) return@drawBehind
                val foot = Color.Black.copy(alpha = smooth(p / WholeBy))
                drawRect(
                    Brush.verticalGradient(melts.start to Color.Black, melts.endInclusive to foot, startY = box.top, endY = box.bottom),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

/** splits a page after the block its cover is in: the header, and what comes up from the bottom */
internal fun splitAtCover(blocks: List<SkinBlock>): Pair<List<SkinBlock>, List<SkinBlock>>? {
    val at = blocks.indexOfFirst { it.holdsCover() }
    return if (at < 0) null else blocks.take(at + 1) to blocks.drop(at + 1)
}

private fun SkinBlock.holdsCover(): Boolean = when (this) {
    is SkinBlock.Styled -> inner.holdsCover()
    is SkinBlock.Row -> blocks.any { it.holdsCover() }
    is SkinBlock.Column -> blocks.any { it.holdsCover() }
    is SkinBlock.Box -> blocks.any { it.holdsCover() }
    else -> this is SkinBlock.Cover
}

private const val WholeBy = 0.45f
private const val ContentLag = 50L
private val Lands = spring<Float>(dampingRatio = 0.82f, stiffness = 215f, visibilityThreshold = 0.0005f)
private val Returns = spring<Float>(dampingRatio = 0.88f, stiffness = 260f, visibilityThreshold = 0.0005f)
private val Rises = spring<Float>(dampingRatio = 0.86f, stiffness = 210f, visibilityThreshold = 0.0005f)
private val Sinks = spring<Float>(dampingRatio = 1f, stiffness = 900f)
private val Crossfade = spring<Float>(dampingRatio = 1f, stiffness = 420f)
