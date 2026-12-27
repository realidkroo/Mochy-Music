// the ports on every card: the spine's flat ones, the side ports cables plug into, and the dock of outputs with labels that fade in

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.modules.graph.GraphRules
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SplitNodes
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

/** a horizontal rectangular spine port connecting user -> mode -> modulepack/mochy */
@Composable
internal fun SpinePort(key: String, holder: NodeCoords, state: GraphEditorState, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width = 24.dp, height = 6.dp)
            .onPlaced { coords ->
                val node = holder.coords ?: return@onPlaced
                val center = node.localPositionOf(coords, Offset(coords.size.width / 2f, coords.size.height / 2f))
                if (state.sockets[key] != center) state.sockets[key] = center
            }
            .clip(RoundedCornerShape(3.dp))
            .background(GraphColors.Flow),
    )
}

/** a vertical rectangular node port; grows and lights up when a compatible cable is being dragged */
@Composable
internal fun RectPort(
    key: String,
    holder: NodeCoords,
    state: GraphEditorState,
    color: Color,
    compatible: Boolean = false,
    modifier: Modifier = Modifier,
    width: Dp = 8.dp,
    height: Dp = 18.dp,
    touchWidth: Dp = 28.dp,
    touchHeight: Dp = 28.dp,
    contentAlignment: Alignment = Alignment.Center,
    drag: Modifier = Modifier,
) {
    val scale by animateFloatAsState(if (compatible) 1.28f else 1f, spring(dampingRatio = 0.7f, stiffness = 500f), label = "portScale")
    Box(
        modifier
            .size(width = touchWidth, height = touchHeight)
            .then(drag),
        contentAlignment = contentAlignment,
    ) {
        Box(
            Modifier
                .onPlaced { coords ->
                    val node = holder.coords ?: return@onPlaced
                    val center = node.localPositionOf(coords, Offset(coords.size.width / 2f, coords.size.height / 2f))
                    if (state.sockets[key] != center) state.sockets[key] = center
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .size(width = width, height = height)
                .clip(RoundedCornerShape(3.dp))
                .background(color),
        )
    }
}

// the input port every sub-node has on its left, lit while a cable that fits it is being dragged
@Composable
internal fun SubInputPort(nodeId: String, color: Color, on: Boolean, drag: Modifier, holder: NodeCoords, state: GraphEditorState) {
    val compatible = state.wireDrag?.fitsInput(nodeId) == true
    RectPort(
        key = state.inKey(nodeId),
        holder = holder,
        state = state,
        color = if (compatible || on) color else GraphColors.PortIdle,
        compatible = compatible,
        width = 8.dp,
        height = 20.dp,
        touchWidth = 30.dp,
        touchHeight = 44.dp,
        contentAlignment = Alignment.CenterEnd,
        drag = drag,
    )
}

/** one output port on a node's dock: the socket it sends down, the word beside it, and the slot its cable belongs to, null for one of the dac's */
internal class DockPort(val socket: String, val label: String, val slot: Slot?)

// tidy rectangular port dock: labels stay hidden at rest and smoothly fade in on hold, focus or a cable that fits
@Composable
internal fun PortDock(
    owner: String,
    ports: List<DockPort>,
    offline: Boolean,
    plugged: Set<String>,
    socketDrag: (String) -> Modifier,
    holder: NodeCoords,
    state: GraphEditorState,
    labelGap: Dp = 6.dp,
) {
    val activeFocus = state.activeFocusSlot()
    val ownerSlot = SplitNodes.slotOf(owner)
    val wireDrag = state.wireDrag
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(GraphColors.PortDock)
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ports.forEach { port ->
                val target = GraphRules.targetOf(owner, port.socket)
                val compatible = wireDrag?.fitsOutput(owner, port.socket) == true
                val color = port.slot?.let { GraphColors.of(it) } ?: GraphColors.Signal
                RectPort(
                    key = state.outKey(owner, port.socket),
                    holder = holder,
                    state = state,
                    color = when {
                        compatible -> color
                        offline && port.slot?.online == true -> GraphColors.PortIdle.copy(alpha = 0.35f)
                        target in plugged -> color
                        else -> color.copy(alpha = 0.35f)
                    },
                    compatible = compatible,
                    width = 8.dp,
                    height = 14.dp,
                    touchWidth = 28.dp,
                    touchHeight = 26.dp,
                    drag = socketDrag(port.socket),
                )
            }
        }
        Box(Modifier.width(0.dp).wrapContentWidth(Alignment.Start, unbounded = true)) {
            Column(Modifier.padding(start = labelGap)) {
                ports.forEach { port ->
                    val focused = activeFocus != null && (activeFocus == port.slot || activeFocus == ownerSlot)
                    val showText = state.holdingPortDock || focused || (wireDrag != null && wireDrag.slot == port.slot)
                    PortFadeLabel(port.label, visible = showText, height = 26.dp)
                }
            }
        }
    }
}

// clean fade-only label beside a rectangular port; alpha is read in graphicsLayer so it stays smooth
@Composable
private fun PortFadeLabel(text: String, visible: Boolean, height: Dp) {
    val labelAlpha by animateFloatAsState(if (visible) 1f else 0f, tween(180), label = "portText")
    Box(
        Modifier
            .height(height)
            .graphicsLayer { alpha = labelAlpha },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(GraphColors.PortDock.copy(alpha = 0.92f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
