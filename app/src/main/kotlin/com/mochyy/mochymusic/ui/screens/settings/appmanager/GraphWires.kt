// the cables between node ports: a straight conduit down the core spine, a curve in its slot's colour to every slot and source, and the sound's green line to the player

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.mochyy.mochymusic.modules.graph.GraphRules
import com.mochyy.mochymusic.modules.graph.GraphWire
import com.mochyy.mochymusic.modules.graph.SignalNodes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SplitNodes

internal object GraphColors {
    val Canvas = Color(0xFF0C0C0E)
    val Dot = Color(0xFF202024)
    val Card = Color(0xFF161618)
    val Row = Color(0xFF222226)
    val PortDock = Color(0xFF19191C)
    val PortIdle = Color(0xFF34343A)
    val PillThumb = Color(0xFF5A5A60)
    val Flow = Color(0xFF43434A)
    val Soft = Color(0xFF8A8A8E)
    val Manage = Color(0xFFF2D14B)
    val Complete = Color(0xFF69F0AE)
    val Partial = Color(0xFFFFB340)
    val Delete = Color(0xFF3B1A1D)
    val DeleteHot = Color(0xFFE53935)
    val DeleteInk = Color(0xFFFF8A80)

    // the same green audio lab lights an effect's dot with
    val Signal = Color(0xFF8BE07A)

    fun of(slot: Slot): Color = when (slot) {
        Slot.Search -> Color(0xFFC9B458)
        Slot.Home -> Color(0xFF6FBF73)
        Slot.Queue -> Color(0xFF4FB3A9)
        Slot.Stream -> Color(0xFF9B7BDB)
        Slot.Download -> Color(0xFF7E6BC9)
        Slot.Lyrics -> Color(0xFFE6739F)
        Slot.Info -> Color(0xFF6FA8DC)
        Slot.Covers -> Color(0xFFE0A15E)
        Slot.Canvas -> Color(0xFFD96C6C)
        Slot.Accounts -> Color(0xFFB5523B)
        Slot.Sync -> Color(0xFFC1664F)
        Slot.Import -> Color(0xFFA8574A)
        Slot.Share -> Color(0xFF8FA0B5)
        Slot.Looks -> Color(0xFFE7C35A)
        Slot.Fx -> Color(0xFF5FC1E0)
        Slot.Picks -> Color(0xFF93D196)
        Slot.Artist -> Color(0xFFD98BC4)
        Slot.ArtistPhoto -> Color(0xFFE3A6D2)
        Slot.ArtistBanner -> Color(0xFFCB80B8)
        Slot.ArtistMotion -> Color(0xFFBA74AA)
        Slot.ArtistBadge -> Color(0xFFD798C2)
        Slot.ArtistBio -> Color(0xFFC48AB6)
        Slot.AlbumInfo -> Color(0xFFAE80B2)
    }

    /** a cable takes the colour of the slot it ends in, or comes from on its way into audio lab; the rest of the way is the sound's own */
    fun of(wire: GraphWire): Color = wire.slot?.let { of(it) } ?: Signal

    /** a node small on the minimap */
    fun ofNode(nodeId: String): Color? = SplitNodes.slotOf(nodeId)?.let { of(it) } ?: Signal.takeIf { SignalNodes.contains(nodeId) }
}

internal val GraphWire.slot: Slot? get() = SplitNodes.slotOf(to) ?: SplitNodes.slotOf(from)

// looks, audio fx and your picks run on this phone, everything else dims while offline
internal val Slot.online: Boolean get() = this != Slot.Looks && this != Slot.Fx && this != Slot.Picks

internal fun Modifier.graphWires(
    state: GraphEditorState,
    wires: () -> List<GraphWire>,
    live: () -> Set<Slot>,
    /** sources that are unplugged, whose way on to audio lab stays there but rests */
    resting: () -> Set<String>,
    offline: () -> Boolean,
): Modifier = drawWithCache {
    val d = density
    val scratch = Path()
    val strokeSelected = Stroke(width = 3.4f * d, cap = StrokeCap.Round)
    val strokeFocused = Stroke(width = 2.5f * d, cap = StrokeCap.Round)
    val strokeIdle = Stroke(width = 1.8f * d, cap = StrokeCap.Round)
    val strokeSignal = Stroke(width = 2.6f * d, cap = StrokeCap.Round)
    val strokeDragSnapped = Stroke(width = 2.4f * d, cap = StrokeCap.Round)
    val strokeDragDashed = Stroke(
        width = 2.4f * d,
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f * d, 7f * d)),
    )
    val glowW = 18f * d
    val glowH = 30f * d
    val glowCorner = CornerRadius(6f * d)
    onDrawBehind {
        val dim = offline()
        val liveSlots = live()
        val rests = resting()
        val activeSlot = state.activeFocusSlot()
        val dragging = state.wireDrag
        for (wire in wires()) {
            val from = state.outSocket(wire.from, wire.socket) ?: continue
            val to = state.inSocket(wire.to) ?: continue
            if (wire.socket == GraphRules.Out) {
                drawLine(GraphColors.Flow, from, to, 3.5f * d, StrokeCap.Round)
                continue
            }
            val slot = wire.slot
            val selected = wire == state.selectedWire
            val focused = slot != null && slot == activeSlot
            val alpha = when {
                selected -> 1f
                dragging != null -> 0.16f
                dim && slot?.online == true -> 0.18f
                slot != null && slot !in liveSlots -> 0.22f
                wire.from in rests -> 0.22f
                slot == null -> 0.8f
                focused -> 0.96f
                activeSlot != null -> 0.28f
                else -> 0.55f
            }
            val color = GraphColors.of(wire).copy(alpha = alpha)
            val stroke = when {
                selected -> strokeSelected
                focused -> strokeFocused
                wire.socket == SignalNodes.Signal -> strokeSignal
                else -> strokeIdle
            }
            drawPath(fillCable(scratch, wire, from, to, d), color, style = stroke)
        }
        dragging?.let { drag ->
            val snapPos = drag.snap?.let { target ->
                if (drag.fromInput) state.outSocket(target, drag.socket) else state.inSocket(target)
            }
            val loose = snapPos ?: state.wireFinger
            val a = if (drag.fromInput) loose else drag.start
            val b = if (drag.fromInput) drag.start else loose
            val color = drag.slot?.let(GraphColors::of) ?: GraphColors.Signal
            drawPath(
                if (drag.socket == SignalNodes.Signal) fillChainPath(scratch, a, b, d) else fillWirePath(scratch, a, b, d),
                color,
                style = if (snapPos == null) strokeDragDashed else strokeDragSnapped,
            )
            //yayujj majuj kalo gk glow salahin prabowo kontol
            if (snapPos != null) {
                drawRoundRect(
                    color.copy(alpha = 0.28f),
                    topLeft = Offset(snapPos.x - glowW / 2f, snapPos.y - glowH / 2f),
                    size = Size(glowW, glowH),
                    cornerRadius = glowCorner,
                )
            }
        }
    }
}
