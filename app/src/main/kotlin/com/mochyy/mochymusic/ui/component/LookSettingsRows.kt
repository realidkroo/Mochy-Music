// settings pages the way a look lays them out: inset cards of rows with thin lines between them, its own headers, icons and arrows

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SettingsIcon
import com.mochyy.mochymusic.modules.skin.SkinSettings
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.lookLine

/** the card a group of rows sits on */
@Composable
internal fun LookSettingsCard(look: SkinSettings, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = ExactCornerShape(look.corner)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(look.card?.let { LookControls.color(it) } ?: LookTheme.cardFill(Color(0xFF1C1C1E)))
            .lookLine(look.border, look.borderColor?.let { LookControls.color(it) }, shape),
        content = content,
    )
}

/** the small title over a group */
@Composable
internal fun LookSettingsHeader(look: SkinSettings, title: String, modifier: Modifier = Modifier) {
    Text(
        text = if (look.headerUpper) title.uppercase() else title,
        color = LookControls.color(look.headerInk),
        fontSize = look.headerSize.sp,
        fontWeight = look.headerWeight,
        modifier = modifier.padding(start = look.headerInset, end = look.headerInset, bottom = 7.dp),
    )
}

/** one row; [place] is the page's own row picking its tile colour, [line] draws the divider over it */
@Composable
internal fun LookSettingsRow(look: SkinSettings, item: SettingsItem, line: Boolean, modifier: Modifier = Modifier, place: Int? = null) {
    val haptics = LocalMochyHaptics.current
    val shown = if (item.enabled) 1f else 0.38f
    val ink = (look.titleInk?.let { LookControls.color(it) } ?: LookTheme.ink ?: Color.White).let { it.copy(alpha = it.alpha * shown) }
    val valueInk = LookControls.color(look.valueInk).let { it.copy(alpha = it.alpha * shown) }
    val hasIcon = item.icon != null && look.icon != SettingsIcon.None
    val value = item.descriptionText?.takeIf { it.isNotBlank() }
    // a long value (a folder, an address) goes under the title, beside it would squeeze both
    val valueAtEnd = value != null && look.valueAtEnd && value.length <= LongValue
    val subInset = if (item.isSubOption && look.flatSubs && !hasIcon) 14.dp else 0.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .settingsDivider(look, line, if (hasIcon) look.rowPadding + look.iconSlot + IconGap else look.rowPadding)
            .then(modifier)
            .clickable(enabled = item.enabled && item.onClick != null) {
                item.onClick?.invoke()
                haptics.play(HapticCue.TAP)
            }
            .heightIn(min = look.rowHeight)
            .padding(horizontal = look.rowPadding, vertical = 9.dp)
            .padding(start = subInset),
    ) {
        if (hasIcon) {
            LookSettingsIcon(look, item.icon!!, item.tintIcon, shown, place ?: (item.highlightKey ?: item.searchText).hashCode())
            Spacer(Modifier.width(IconGap))
        }
        Column(Modifier.weight(1f)) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge.merge(TextStyle(color = ink, fontSize = look.titleSize.sp, fontWeight = look.titleWeight))) {
                CompositionLocalProvider(LocalContentColor provides ink) { item.title() }
            }
            if (value != null && !valueAtEnd) {
                Text(value, color = valueInk, fontSize = (look.valueSize - 2f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else if (value == null) {
                item.description?.let { under -> ProvideTextStyle(TextStyle(color = valueInk, fontSize = (look.valueSize - 2f).sp), under) }
            }
        }
        if (valueAtEnd) {
            Spacer(Modifier.width(10.dp))
            Text(value.orEmpty(), color = valueInk, fontSize = look.valueSize.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
        }
        item.trailingContent?.let { trailing ->
            Spacer(Modifier.width(if (valueAtEnd) 4.dp else 10.dp))
            trailing()
        }
    }
}

/** the arrow at the end of a row that opens a page, in the look's colour or gone where it wants none */
@Composable
internal fun LookSettingsArrow(look: SkinSettings) {
    if (!look.chevron) return
    Icon(painterResource(R.drawable.navigate_next), contentDescription = null, tint = LookControls.color(look.chevronInk), modifier = Modifier.size(20.dp))
}

@Composable
private fun LookSettingsIcon(look: SkinSettings, icon: Painter, tinted: Boolean, shown: Float, place: Int) {
    val slot = look.iconSlot
    val fill = when (look.icon) {
        SettingsIcon.Tile -> look.tileColors.takeIf { it.isNotEmpty() }?.let { LookControls.color(it[place.mod(it.size)]) } ?: Color(0xFF636366)
        SettingsIcon.Disc -> Color(0xFFE5E5EA)
        else -> Color.Transparent
    }
    val ink = if (look.icon == SettingsIcon.Disc) Color(0xFF1C1C1E) else LookControls.color(look.iconInk)
    val shape = if (look.icon == SettingsIcon.Tile) ExactCornerShape(look.tileCorner) else com.mochyy.mochymusic.ui.theme.CircleShape
    Box(Modifier.size(slot).clip(shape).background(fill), contentAlignment = Alignment.Center) {
        if (tinted) Icon(icon, contentDescription = null, tint = ink.copy(alpha = ink.alpha * shown), modifier = Modifier.size(look.iconSize.coerceAtMost(slot)))
        else Image(icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(slot))
    }
}

/** how wide the icon's column is, so rows with and without a tile line up */
private val SkinSettings.iconSlot: Dp get() = if (icon == SettingsIcon.Plain) iconSize + 4.dp else tile

// the line over a row, starting where its title does unless the look says where
@Composable
internal fun Modifier.settingsDivider(look: SkinSettings, line: Boolean, titleStart: Dp): Modifier {
    val color = look.divider?.takeIf { line }?.let { LookControls.color(it) } ?: return this
    val start = look.dividerInset ?: titleStart
    return drawBehind { drawLine(color, Offset(start.toPx(), 0f), Offset(size.width, 0f), 0.6.dp.toPx()) }
}

private val IconGap = 13.dp
private const val LongValue = 26
