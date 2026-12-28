// the mini player turning into a module's open player: the cover, the words and the buttons they share travel from one to the other, everything else comes in around them ("open": "morph")

package com.mochyy.mochymusic.ui.player.styles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.ButtonKind
import com.mochyy.mochymusic.modules.skin.CoverShape
import com.mochyy.mochymusic.modules.skin.SkinAlign
import com.mochyy.mochymusic.modules.skin.SkinBlock
import com.mochyy.mochymusic.modules.skin.SkinTarget
import com.mochyy.mochymusic.modules.skin.SkinText
import com.mochyy.mochymusic.ui.player.sheetBackdropAlpha

/** set around a module player and its mini player while the look asks for the morph, null everywhere else */
val LocalPlayerMorph = staticCompositionLocalOf<PlayerMorph?> { null }

/** [progress] is how far the sheet is open; both ends are measured from the sheet's own top left, so its rising never moves them */
@Stable
class PlayerMorph(val progress: () -> Float) {
    /** where a part sits in the closed mini player; [size] is its words' or its button's own size, [lean] where the words start in the box */
    @Immutable
    internal data class Place(val box: Rect, val size: Float, val lean: Float = 0f)

    private val from = mutableStateMapOf<String, Place>()
    private val flights = mutableStateMapOf<String, Flight>()

    /** the open player's corner */
    internal var root: LayoutCoordinates? by mutableStateOf(null)

    /** the mini player's row, only what its own parts are measured against */
    internal var mini: LayoutCoordinates? = null

    /** how much of the open player's own background is in */
    fun ground(): Float = sheetBackdropAlpha(progress().coerceIn(0f, 1f))

    /** the mini player's own copy of a part goes the moment the travelling one covers it */
    fun takes(key: String): Boolean = progress() > MorphFrom && from[key] != null && flights[key]?.placed == true

    internal fun start(key: String, flight: Flight): Place? = if (flights[key] === flight) from[key] else null

    // a skip button the mini player hasn't got comes out from under its play button
    internal fun hiddenStart(key: String): Place? = if (key == "next" || key == "previous") from["play"] else null

    internal fun leavesFrom(key: String, place: Place) {
        if (from[key] != place) from[key] = place
    }

    fun coverLeavesFrom(left: Float, top: Float, width: Float, height: Float, corner: Float) =
        leavesFrom(CoverKey, Place(Rect(left, top, left + width, top + height), corner))

    // a layout showing the title twice sends only the first one, the other comes in with the rest
    internal fun claim(key: String, flight: Flight) {
        if (flights[key] == null) flights[key] = flight
    }

    internal fun leave(key: String, flight: Flight) {
        if (flights[key] === flight) flights.remove(key)
    }

    companion object {
        const val CoverKey = "cover"
        /** the open player shows from here on, the first sliver of the drag */
        const val MorphFrom = 0.001f
    }
}

/** one part of the open player on its way: its box before and after its own styling, and what's drawn in it */
@Stable
internal class Flight(val size: Float, val lean: Float, val corner: Float) {
    var outer: LayoutCoordinates? by mutableStateOf(null)
    var layer: LayoutCoordinates? by mutableStateOf(null)
    var inner: LayoutCoordinates? by mutableStateOf(null)
    // how wide the playing song's words really are, a title's box is usually wider
    var words = 0f
    val placed: Boolean get() = outer != null && layer != null && inner != null
}

/** what a block travels as, null for one that only comes in */
internal val SkinBlock.morphKey: String?
    get() = when (this) {
        is SkinBlock.Cover -> PlayerMorph.CoverKey
        is SkinBlock.Title -> "title"
        is SkinBlock.Artist -> "artist"
        is SkinBlock.Album -> "album"
        is SkinBlock.Button -> when ((target as? SkinTarget.Control)?.kind) {
            ButtonKind.PlayPause, ButtonKind.Play -> "play"
            ButtonKind.Next -> "next"
            ButtonKind.Previous -> "previous"
            else -> null
        }
        else -> null
    }

// a group with a travelling part in it stays out of the way, one that draws a card of its own comes in as one piece instead
internal fun SkinBlock.carriesTravellers(): Boolean = when (this) {
    is SkinBlock.Styled -> inner.carriesTravellers()
    is SkinBlock.Row -> blocks.any { it.carriesTravellers() }
    is SkinBlock.Column -> blocks.any { it.carriesTravellers() }
    is SkinBlock.Stack -> blocks.any { it.carriesTravellers() }
    is SkinBlock.Box -> fill.isEmpty() && stroke == null && glass == null && glassConfig == null && blocks.any { it.carriesTravellers() }
    else -> morphKey != null
}

/** draws a block of the open player or its mini player, travelling or coming in with the sheet; [draw] gets the modifier the block goes under, and what goes on its innermost box */
@Composable
internal fun MorphBlock(
    block: SkinBlock,
    context: SkinContext,
    morph: PlayerMorph,
    modifier: Modifier,
    draw: @Composable (outer: Modifier, inner: Modifier, flight: Flight?) -> Unit,
) {
    val plain = block.plain
    val key = plain.morphKey
    val mini = context.layout.id == "mini"
    if (key == null) {
        when {
            // the mini player's leftovers fade with its row
            mini || remember(block) { block.carriesTravellers() } -> draw(modifier, Modifier, null)
            else -> CompositionLocalProvider(LocalPlayerMorph provides null) {
                draw(modifier.graphicsLayer { comeIn(morph.progress()) }, Modifier, null)
            }
        }
        return
    }
    val density = LocalDensity.current
    val flight = remember(plain, density, context.layout.align) { density.flightOf(plain, context.layout.align) }
    if (mini) {
        draw(
            modifier.graphicsLayer { alpha = if (morph.takes(key)) 0f else 1f },
            Modifier.onPlaced { place ->
                val row = morph.mini ?: return@onPlaced
                if (row.isAttached) morph.leavesFrom(key, PlayerMorph.Place(row.localBoundingBoxOf(place, clipBounds = false), flight.size, flight.lean))
            },
            null,
        )
        return
    }
    DisposableEffect(morph, key, flight) {
        morph.claim(key, flight)
        onDispose { morph.leave(key, flight) }
    }
    draw(
        modifier
            .onPlaced { flight.outer = it }
            .graphicsLayer { travel(morph, key, flight) }
            // just inside the layer, measured from outside it the part's size would already have the travel in it and chase itself
            .onPlaced { flight.layer = it },
        Modifier.onPlaced { flight.inner = it },
        flight,
    )
}

private fun Density.flightOf(block: SkinBlock, align: SkinAlign): Flight {
    fun words(text: SkinText) = Flight(text.size.toPx(), lean = (text.align ?: align).lean, corner = 0f)
    return when (block) {
        is SkinBlock.Title -> words(block.text)
        is SkinBlock.Artist -> words(block.text)
        is SkinBlock.Album -> words(block.text)
        is SkinBlock.Button -> Flight(block.size.toPx(), lean = 0.5f, corner = 0f)
        is SkinBlock.Cover -> Flight(
            size = 0f,
            lean = 0.5f,
            corner = when (block.shape) {
                CoverShape.Circle -> 1000.dp.toPx()
                CoverShape.Square -> 0f
                CoverShape.Rounded -> block.corner.toPx()
            },
        )
        else -> Flight(1f, 0.5f, 0f)
    }
}

private val SkinAlign.lean: Float
    get() = when (this) {
        SkinAlign.Start -> 0f
        SkinAlign.Center -> 0.5f
        SkinAlign.End -> 1f
    }

// from its place in the mini player to its own, in a straight line on the sheet's progress, so it moves exactly as the finger does
private fun GraphicsLayerScope.travel(morph: PlayerMorph, key: String, flight: Flight) {
    val p = morph.progress()
    if (p >= 1f) return
    val own = morph.start(key, flight)
    val start = own ?: morph.hiddenStart(key)
    if (start == null) {
        comeIn(p)
        return
    }
    val root = morph.root
    val outer = flight.outer
    val layer = flight.layer
    val inner = flight.inner
    if (root == null || outer == null || layer == null || inner == null || !root.isAttached || !outer.isAttached || !layer.isAttached || !inner.isAttached) {
        alpha = 0f
        return
    }
    val at = root.localPositionOf(outer, Offset.Zero)
    val end = layer.localBoundingBoxOf(inner, clipBounds = false)
    if (end.width <= 0f || end.height <= 0f) return
    if (own == null) alpha = smooth((p - 0.25f) / 0.5f)
    transformOrigin = TransformOrigin(0f, 0f)
    val box = start.box
    if (key == PlayerMorph.CoverKey) {
        val width = mix(box.width, end.width, p)
        val height = mix(box.height, end.height, p)
        val scale = maxOf(width / end.width, height / end.height)
        scaleX = scale
        scaleY = scale
        translationX = mix(box.center.x, at.x + end.center.x, p) - at.x - end.center.x * scale
        translationY = mix(box.center.y, at.y + end.center.y, p) - at.y - end.center.y * scale
        val half = Size(width / scale / 2f, height / scale / 2f)
        val corner = mix(start.size, flight.corner.coerceAtMost(minOf(end.width, end.height) / 2f), p)
        shape = TravelClip(Rect(end.center.x - half.width, end.center.y - half.height, end.center.x + half.width, end.center.y + half.height), corner / scale)
        clip = true
        return
    }
    val scale = mix(start.size / flight.size, 1f, p)
    scaleX = scale
    scaleY = scale
    // words drop ahead of the cover growing above them
    val down = if (flight.words > 0f) p + 1.2f * p * power(1f - p, 5) else buttonDrop(p)
    translationY = mix(box.center.y, at.y + end.center.y, down) - at.y - end.center.y * scale
    // words line up by where they start, the boxes round them are different widths
    val words = flight.words.coerceIn(0f, end.width).takeIf { it > 0f } ?: end.width
    val small = (words * start.size / flight.size).coerceAtMost(box.width)
    val leaves = box.left + (box.width - small) * start.lean
    val lands = end.left + (end.width - words) * flight.lean
    translationX = mix(leaves, at.x + lands, p) - at.x - lands * scale
    // a long title opens up as it goes, it can't lie over the buttons beside it before there's room
    val room = mix(box.width, end.width, p) / scale
    if (flight.words > room) {
        shape = TravelClip(Rect(lands, end.top - end.height, lands + room, end.bottom + end.height), 0f)
        clip = true
    }
}

/** what the mini player hasn't got rises into place once the travelling parts are well on their way */
private fun GraphicsLayerScope.comeIn(progress: Float) {
    if (progress >= 1f) return
    val shown = smooth((progress - ComeInFrom) / (0.97f - ComeInFrom))
    alpha = shown
    translationY = (1f - shown) * 26.dp.toPx()
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** fades in with the parts that aren't in the mini player, for what isn't a block */
internal fun Modifier.comesIn(morph: PlayerMorph?): Modifier = if (morph == null) this else graphicsLayer {
    val p = morph.progress()
    if (p < 1f) alpha = smooth((p - ComeInFrom) / (0.97f - ComeInFrom))
}

// the travelling parts are past where the rest of the player goes by now
private const val ComeInFrom = 0.52f

/** how far down a travelling button is, ahead of the rows it would otherwise cross as those come in */
internal fun buttonDrop(p: Float): Float = p + 0.35f * p * (1f - p)

private fun power(of: Float, times: Int): Float {
    var out = 1f
    repeat(times) { out *= of }
    return out
}

private fun mix(from: Float, to: Float, by: Float): Float = from + (to - from) * by

// a new one each frame on purpose, a layer only looks at its shape again when it isn't equal to the last
@Immutable
internal data class TravelClip(val box: Rect, val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        if (corner <= 0f) Outline.Rectangle(box) else Outline.Rounded(RoundRect(box, CornerRadius(corner)))
}
