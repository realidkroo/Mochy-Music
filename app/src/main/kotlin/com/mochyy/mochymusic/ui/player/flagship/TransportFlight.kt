// the flagship's back, play and next travelling out of the mini player into their big places as the player opens, and back again as it closes

package com.mochyy.mochymusic.ui.player.flagship

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.player.sheetBackdropAlpha
import com.mochyy.mochymusic.ui.player.styles.PlayerMorph
import com.mochyy.mochymusic.ui.player.styles.buttonDrop
import com.mochyy.mochymusic.ui.player.styles.smooth

internal enum class FlightPart { PREVIOUS, PLAY, NEXT }

/** the mini player's buttons: their centres on the sheet, how big their glyphs are there and their colour; [previous] is null on the pill without one */
@Immutable
internal data class MiniButtons(
    val previous: Offset?,
    val play: Offset,
    val next: Offset,
    val playHeight: Dp,
    val replaySize: Dp,
    val skipWidth: Dp,
    val tint: Color,
)

/** the open player's row: its shapes, one design unit of them, and the white circle round play, 0 when it has none */
@Immutable
internal data class OpenButtons(val shapes: TransportShapes, val unit: Dp, val circle: Dp)

/** [progress] is how far the sheet is open; while it moves one set of buttons is drawn over it and both ends hide their own */
@Stable
class TransportFlight(internal val progress: () -> Float) {
    internal var leaves: MiniButtons? by mutableStateOf(null)
    internal var lands: OpenButtons? by mutableStateOf(null)

    // the sheet itself, what the open row's spots are measured from, so its rising never moves them
    internal var root: LayoutCoordinates? by mutableStateOf(null)
    internal val spots = mutableStateMapOf<FlightPart, LayoutCoordinates>()

    // the skips' runs are shared by all three copies, one tapped just before opening keeps running on its way
    internal val previousCycle = SkipCycleState()
    internal val nextCycle = SkipCycleState()

    /** true from the first sliver of the open until the buttons are in place */
    internal val flying: Boolean by derivedStateOf {
        leaves != null && lands != null && root != null && spots.size == FlightPart.entries.size &&
            progress().let { it > PlayerMorph.MorphFrom && it < LandedAt }
    }
}

// a quarter of a dp from the end on any phone, so the real buttons take over without a step
private const val LandedAt = 0.9995f

// room for the biggest glyph or circle at its full size, a see-through layer cuts off what's past its edge
private val FlightBox = 96.dp

// the design's disabled skip
internal const val SkipDisabledAlpha = 0.36f

/** tells the flight what the open row looks like, and that it's gone once it leaves */
@Composable
internal fun FlightLanding(flight: TransportFlight, shapes: TransportShapes, unit: Dp, circle: Dp) {
    val row = OpenButtons(shapes, unit, circle)
    SideEffect { if (flight.lands != row) flight.lands = row }
    DisposableEffect(flight) {
        onDispose {
            flight.lands = null
            flight.spots.clear()
        }
    }
}

/** one of the open row's buttons: says where it sits and stays hidden until its travelling copy gets there */
internal fun Modifier.landingSpot(flight: TransportFlight?, part: FlightPart): Modifier = if (flight == null) this else this
    .onPlaced { flight.spots[part] = it }
    .graphicsLayer { alpha = if (flight.flying) 0f else 1f }

/** the travelling buttons, over the mini player and the open one; [shown] is how much of the open row is up, the lyrics page can hide it */
@Composable
internal fun FlyingTransport(flight: TransportFlight, shown: () -> Float) {
    val playerConnection = LocalPlayerConnection.current ?: return
    Box(Modifier.fillMaxSize().onPlaced { flight.root = it }) {
        val row = flight.lands ?: return@Box
        val transport by playerConnection.uiState.transportState.collectAsState()
        val ended = transport.playbackState == Player.STATE_ENDED
        val glyph = rememberPlayGlyph(transport.isPlaying)
        val replay = painterResource(R.drawable.replay)
        val shapes = row.shapes

        FlyingPart(
            flight, FlightPart.PREVIOUS, shown,
            miniUnit = { it.skipWidth / shapes.pairWidth },
            endAlpha = if (transport.canSkipPrevious) 1f else SkipDisabledAlpha,
        ) { color -> drawSkipGlyph(shapes, flight.previousCycle.phase(), row.unit.toPx(), color, backwards = true) }

        FlyingPart(
            flight, FlightPart.NEXT, shown,
            miniUnit = { it.skipWidth / shapes.pairWidth },
            endAlpha = if (transport.canSkipNext) 1f else SkipDisabledAlpha,
        ) { color -> drawSkipGlyph(shapes, flight.nextCycle.phase(), row.unit.toPx(), color, backwards = false) }

        val hole = remember { Path() }
        // a finished song shows replay at both ends, so that's what travels
        fun DrawScope.face(color: Color) {
            if (!ended) {
                drawPlayGlyph(shapes, glyph, row.unit.toPx(), color)
                return
            }
            val side = shapes.playSize.height * row.unit.toPx() * ReplayShare
            translate((size.width - side) / 2f, (size.height - side) / 2f) {
                with(replay) { draw(Size(side, side), colorFilter = ColorFilter.tint(color)) }
            }
        }
        FlyingPart(
            flight, FlightPart.PLAY, shown,
            miniUnit = { (if (ended) it.replaySize / ReplayShare else it.playHeight) / shapes.playSize.height },
            endAlpha = 1f,
        ) { color ->
            face(color)
            // the white circle opens up from the middle of the glyph, which turns black where it's covered
            val radius = row.circle.toPx() / 2f * smooth(flight.progress() / 0.45f)
            if (radius > 0f) {
                hole.rewind()
                hole.addOval(Rect(center, radius))
                clipPath(hole) {
                    drawRect(Color.White)
                    face(Color.Black)
                }
            }
        }
    }
}

// drawn once at its landing size and only scaled down from there, so it stays sharp all the way
@Composable
private fun FlyingPart(
    flight: TransportFlight,
    part: FlightPart,
    shown: () -> Float,
    miniUnit: (MiniButtons) -> Dp,
    endAlpha: Float,
    draw: DrawScope.(Color) -> Unit,
) {
    Spacer(
        Modifier
            .size(FlightBox)
            .graphicsLayer { fly(flight, part, shown, miniUnit, endAlpha) }
            .drawBehind {
                // the mini player's words are dark on a light theme, the open player's are always white
                val tint = flight.leaves?.tint ?: Color.White
                draw(lerp(tint, Color.White, sheetBackdropAlpha(flight.progress())))
            },
    )
}

private fun GraphicsLayerScope.fly(flight: TransportFlight, part: FlightPart, shown: () -> Float, miniUnit: (MiniButtons) -> Dp, endAlpha: Float) {
    val leaves = flight.leaves
    val lands = flight.lands
    val root = flight.root
    val spot = flight.spots[part]
    if (!flight.flying || leaves == null || lands == null || root == null || spot == null || !root.isAttached || !spot.isAttached) {
        alpha = 0f
        return
    }
    val p = flight.progress()
    val own = when (part) {
        FlightPart.PREVIOUS -> leaves.previous
        FlightPart.PLAY -> leaves.play
        FlightPart.NEXT -> leaves.next
    }
    // a back button the pill hasn't got comes out from under play
    val from = own ?: leaves.play
    val to = root.localPositionOf(spot, Offset(spot.size.width / 2f, spot.size.height / 2f))
    val scale = mix(miniUnit(leaves) / lands.unit, 1f, p)
    scaleX = scale
    scaleY = scale
    translationX = mix(from.x, to.x, p) - size.width / 2f
    translationY = mix(from.y, to.y, buttonDrop(p)) - size.height / 2f
    val out = if (own == null) smooth((p - 0.25f) / 0.5f) else 1f
    // with the open row hidden the travelling one goes too, but the pill always gets its buttons back
    val up = maxOf(shown(), 1f - p / 0.5f).coerceIn(0f, 1f)
    alpha = out * up * mix(1f, endAlpha, p)
}

private fun mix(from: Float, to: Float, by: Float): Float = from + (to - from) * by
