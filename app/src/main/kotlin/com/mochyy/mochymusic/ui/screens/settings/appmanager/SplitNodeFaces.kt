// the nodes a split slot folds out into: one card per source, the quality card behind it, and the fork button that splits or folds the slot

package com.mochyy.mochymusic.ui.screens.settings.appmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.graph.QualityPick
import com.mochyy.mochymusic.modules.graph.QualityView
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SplitNodes
import com.mochyy.mochymusic.modules.graph.StackRow
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

private val SourceCardWidth = 204.dp
private val QualityCardWidth = 212.dp

/** one source of a split slot: plugged in it's asked, unplugged it's paused in the slot */
@Composable
internal fun SourceNodeFace(
    nodeId: String,
    slot: Slot,
    row: StackRow,
    live: Boolean,
    offline: Boolean,
    plugged: Set<String>,
    quality: QualityView?,
    /** whether its songs go through audio lab */
    routed: Boolean,
    drags: CableDrags,
    header: Modifier,
    holder: NodeCoords,
    state: GraphEditorState,
) {
    val on = nodeId in plugged
    val color = GraphColors.of(slot)
    val status = when {
        !on -> stringResource(R.string.graph_unplugged)
        row.needsSignIn -> stringResource(R.string.flair_sign_in)
        !row.usable -> stringResource(R.string.stack_off)
        else -> stringResource(R.string.graph_on)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SubInputPort(nodeId, color, on && live, drags.input(nodeId), holder, state)
        Spacer(Modifier.width(4.dp))
        NodeCard(SourceCardWidth, modifier = header, dim = !on || !live || offline) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StackIconView(row.icon, row.name, 28)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.name, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(status, fontFamily = InterFontFamily, fontSize = 10.sp, color = GraphColors.Soft, maxLines = 1)
                }
            }
        }
        // the sound leaves by the quality card while that's plugged in, else from here
        val sound = slot == Slot.Stream && quality?.plugged != true
        if (sound || quality != null) {
            Spacer(Modifier.width(6.dp))
            Column(Modifier.clip(RoundedCornerShape(10.dp)).background(GraphColors.PortDock).padding(vertical = 4.dp)) {
                if (sound) AudioPort(nodeId, routed, color, drags, holder, state)
                if (quality != null) {
                    SourcePort(
                        nodeId, SplitNodes.QualitySocket, quality.plugged,
                        stringResource(R.string.graph_port_quality), stringResource(R.string.graph_quality), color, drags, holder, state,
                    )
                }
            }
        }
    }
}

// where a stream source's sound leaves for audio lab
@Composable
private fun AudioPort(nodeId: String, on: Boolean, color: Color, drags: CableDrags, holder: NodeCoords, state: GraphEditorState) =
    SourcePort(nodeId, SplitNodes.AudioSocket, on, stringResource(R.string.graph_port_fx), stringResource(R.string.settings_audio_lab_category), color, drags, holder, state)

@Composable
private fun SourcePort(
    nodeId: String, socket: String, on: Boolean, short: String, label: String, color: Color,
    drags: CableDrags, holder: NodeCoords, state: GraphEditorState,
) {
    val compatible = state.wireDrag?.fitsOutput(nodeId, socket) == true
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(short, color = GraphColors.Soft, fontFamily = InterFontFamily, fontSize = 10.sp, modifier = Modifier.padding(start = 6.dp))
        RectPort(
            key = state.outKey(nodeId, socket), holder = holder, state = state,
            color = if (compatible || on) color else color.copy(alpha = 0.35f),
            compatible = compatible, width = 8.dp, height = 14.dp, touchWidth = 28.dp, touchHeight = 30.dp,
            drag = drags.output(nodeId, socket).semantics { contentDescription = label },
        )
    }
}

/** a source's quality: tap a row to pick it; unplugged, the source plays or saves at its own default */
@Composable
internal fun QualityNodeFace(
    nodeId: String,
    slot: Slot,
    sourceName: String,
    quality: QualityView,
    live: Boolean,
    routed: Boolean,
    onPick: (String) -> Unit,
    drags: CableDrags,
    header: Modifier,
    holder: NodeCoords,
    state: GraphEditorState,
) {
    val color = GraphColors.of(slot)
    Row(verticalAlignment = Alignment.CenterVertically) {
        SubInputPort(nodeId, color, quality.plugged && live, drags.input(nodeId), holder, state)
        Spacer(Modifier.width(4.dp))
        NodeCard(QualityCardWidth, modifier = header, dim = !quality.plugged || !live) {
            NodeTitle(stringResource(R.string.graph_quality), if (quality.plugged) sourceName else stringResource(R.string.graph_quality_default))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                quality.options.forEach { option ->
                    QualityOptionRow(option, selected = option.id == quality.picked, tint = color) { onPick(option.id) }
                }
            }
        }
        if (slot == Slot.Stream && quality.plugged) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(GraphColors.PortDock).padding(vertical = 4.dp)) {
                AudioPort(nodeId, routed, color, drags, holder, state)
            }
        }
    }
}

@Composable
private fun QualityOptionRow(option: QualityPick, selected: Boolean, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) GraphColors.Row else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(option.label, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = if (selected) Color.White else GraphColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (option.description.isNotBlank()) {
                Text(option.description, fontFamily = InterFontFamily, fontSize = 10.sp, color = GraphColors.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
        }
    }
}

/** the fork on a slot's card: folds it out into a node per source, or back into one card */
@Composable
internal fun SplitToggle(split: Boolean, tint: Color, onToggle: () -> Unit) {
    val description = stringResource(if (split) R.string.graph_fold else R.string.graph_split)
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (split) tint.copy(alpha = 0.22f) else GraphColors.Row)
            .clickable(onClick = onToggle)
            .semantics { contentDescription = description }
            .drawBehind { drawFork(if (split) tint else GraphColors.Soft, 1.6.dp.toPx()) },
    )
}

/** one line forking into two, the mark for splitting a card */
internal fun DrawScope.drawFork(ink: Color, stroke: Float) {
    val fork = Offset(size.width * 0.48f, size.height / 2f)
    drawLine(ink, Offset(size.width * 0.28f, size.height / 2f), fork, stroke, StrokeCap.Round)
    drawLine(ink, fork, Offset(size.width * 0.72f, size.height * 0.32f), stroke, StrokeCap.Round)
    drawLine(ink, fork, Offset(size.width * 0.72f, size.height * 0.68f), stroke, StrokeCap.Round)
}
