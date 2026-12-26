// a look's ways to pick one of a few: a sliding segment, a chip, and a field whose choices open as a popup

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SkinChips
import com.mochyy.mochymusic.modules.skin.SkinSegments
import com.mochyy.mochymusic.modules.skin.SkinSelect
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.drawLookThumb
import com.mochyy.mochymusic.ui.theme.lookLine
import com.mochyy.mochymusic.ui.utils.animateFloatOnChange

@Composable
internal fun LookSegments(look: SkinSegments, options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val shape = ExactCornerShape(look.corner ?: (look.height / 2))
    val pill = LookControls.color(look.pill)
    val ink = LookControls.color(look.ink)
    val inkOn = LookControls.color(look.inkOn)
    val place = animateFloatAsState(selectedIndex.toFloat(), MotionGroup.TABS.spring(0.84f, 480f), label = "segment")
    Row(
        modifier
            .fillMaxWidth()
            .height(look.height)
            .clip(shape)
            .background(LookControls.color(look.fill))
            .lookLine(look.border, look.borderColor?.let { LookControls.color(it) }, shape)
            .padding(look.inset)
            .drawBehind {
                val width = size.width / options.size.coerceAtLeast(1)
                val inner = look.corner?.let { (it - look.inset).coerceAtLeast(0.dp) }
                drawLookThumb(Offset(width * (place.value + 0.5f), size.height / 2f), width, size.height, inner, pill, look.shadow, 0f)
            },
    ) {
        options.forEachIndexed { index, label ->
            val picked = index == selectedIndex
            Box(
                Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, RemoteFocus, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, color = if (picked) inkOn else ink, fontSize = look.size.sp, fontWeight = if (picked) look.weightOn else look.weight,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LookChip(look: SkinChips, label: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)? = null, dot: Color? = null) {
    val shape = ExactCornerShape(look.corner ?: (look.height / 2))
    val picked = animateFloatOnChange(if (selected) 1f else 0f, MotionGroup.TABS.spring(1f, 500f))
    val fill = LookControls.color(look.fill)
    val fillOn = LookControls.color(look.fillOn)
    Row(
        Modifier
            .height(look.height)
            .clip(shape)
            .drawBehind { drawRect(androidx.compose.ui.graphics.lerp(fill, fillOn, picked.value.coerceIn(0f, 1f))) }
            .lookLine(look.border, look.borderColor?.let { LookControls.color(it) }, shape)
            .combinedClickable(remember { MutableInteractionSource() }, RemoteFocus, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = look.height * 0.42f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Spacer(Modifier.size(8.dp).drawBehind { drawCircle(dot) })
            Spacer(Modifier.width(8.dp))
        }
        Text(label, color = LookControls.color(if (selected) look.inkOn else look.ink), fontSize = look.size.sp, fontWeight = look.weight, maxLines = 1)
    }
}

/** a field that opens its choices as a popup right where it was tapped */
@Composable
internal fun LookSelect(
    look: SkinSelect,
    popups: PopupSheetState,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    contentDescription: String,
    modifier: Modifier,
    leading: (@Composable (Int) -> Unit)?,
) {
    val shape = ExactCornerShape(look.corner ?: 12.dp)
    val ink = look.ink?.let { LookControls.color(it) } ?: LookTheme.ink ?: Color.White
    val fill = look.fill?.let { LookControls.color(it) } ?: Color.White.copy(alpha = 0.08f)
    val locals = currentCompositionLocalContext
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(shape)
            .background(fill)
            .clickable {
                val opening = PopupOpening.forChoices() ?: return@clickable
                popups.showPopup(opening, locked = false, onClosed = {}) {
                    ChoiceRows(options, selectedIndex, leading?.let { picture -> { index -> CompositionLocalProvider(locals) { picture(index) } } }) { index ->
                        onSelect(index)
                        popups.dismiss()
                    }
                }
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading(selectedIndex)
            Spacer(Modifier.width(10.dp))
        }
        Text(options.getOrNull(selectedIndex).orEmpty(), color = ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(painterResource(R.drawable.unfold), contentDescription, tint = ink.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
    }
}

// the choices as menu rows, the picked one checked
@Composable
internal fun ChoiceRows(options: List<String>, selectedIndex: Int, leading: (@Composable (Int) -> Unit)?, onPick: (Int) -> Unit) {
    val menu = popupMenu() ?: return
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        options.forEachIndexed { index, label ->
            PopupMenuRow(
                menu = menu,
                icon = leading?.let { picture -> { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { picture(index) } } },
                enabled = true,
                onClick = { onPick(index) },
                trailing = if (index == selectedIndex) {
                    { Icon(painterResource(R.drawable.check), null, tint = LocalContentColor.current, modifier = Modifier.size(18.dp)) }
                } else null,
            ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
