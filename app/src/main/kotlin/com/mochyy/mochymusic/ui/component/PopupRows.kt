// a menu's rows, tiles and gaps the way a look's popup draws them; every menu asks here first and keeps mochy's own inside a sheet

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.modules.skin.PopupHeader
import com.mochyy.mochymusic.modules.skin.PopupTiles
import com.mochyy.mochymusic.modules.skin.SkinColor
import com.mochyy.mochymusic.modules.skin.SkinPopupRows
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.LookTheme
import kotlinx.coroutines.CoroutineScope

/** the popup a menu is drawn in */
@Stable
internal class PopupMenuScope(val opening: PopupOpening, scope: CoroutineScope) {
    /** true once it held a menu's rows, so the panel takes a menu's width instead of a page's */
    var isMenu by mutableStateOf(false)
    val rows: SkinPopupRows get() = opening.look.rows

    /** the light that follows a finger over the rows, for a look that has one */
    val slide: MenuSlide? = if (opening.look.rows.slide) MenuSlide(scope) else null

    /** what the held thing's card shows, handed over by the menu's own header */
    var held by mutableStateOf<HeldItem?>(null)
    val takesHeader: Boolean get() = opening.held != null

    @Composable
    fun color(color: SkinColor?): Color? = color?.onChrome(MaterialTheme.colorScheme.primary, opening.values)

    @Composable
    fun ink(): Color = color(rows.ink) ?: LookTheme.ink ?: Color.White
}

internal val LocalPopupMenu = staticCompositionLocalOf<PopupMenuScope?> { null }

/** the popup these rows sit in, or null inside a sheet; asking also tells the panel it's holding a menu */
@Composable
internal fun popupMenu(): PopupMenuScope? {
    val menu = LocalPopupMenu.current ?: return null
    SideEffect { if (!menu.isMenu) menu.isMenu = true }
    return menu
}

/** one row of a popup menu: the title with its icon before or after it, lit while it's pressed */
@Composable
internal fun PopupMenuRow(
    menu: PopupMenuScope,
    icon: (@Composable () -> Unit)?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
) {
    val rows = menu.rows
    val ink = menu.ink().let { if (enabled) it else it.copy(alpha = it.alpha * 0.35f) }
    val touch = remember { MutableInteractionSource() }
    val pressed = touch.collectIsPressedAsState()
    val press = menu.color(rows.press) ?: Color.Transparent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = rows.height)
            .clip(ExactCornerShape(rows.corner))
            .slideStop(menu.slide, enabled, onClick)
            .drawBehind { if (menu.slide == null && pressed.value) drawRect(press) }
            .clickable(enabled = enabled, interactionSource = touch, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = rows.padding, vertical = 8.dp),
    ) {
        if (icon != null && !rows.iconAtEnd) {
            PopupIcon(rows.iconSize, ink, icon)
            Spacer(Modifier.width(rows.gap))
        }
        Box(Modifier.weight(1f)) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge.merge(TextStyle(fontSize = rows.size.sp, lineHeight = (rows.size * 1.3f).sp, fontWeight = rows.weight, color = ink)), title)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (icon != null && rows.iconAtEnd) {
            Spacer(Modifier.width(rows.gap))
            PopupIcon(rows.iconSize, ink, icon)
        }
    }
}

/** the same row for a plain title */
@Composable
internal fun PopupMenuRow(
    menu: PopupMenuScope,
    icon: Int,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    PopupMenuRow(
        menu = menu,
        icon = { SheetIcon(icon, size = menu.rows.iconSize, tint = LocalContentColor.current) },
        enabled = enabled,
        onClick = onClick,
        modifier = modifier,
        trailing = trailing,
    ) {
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PopupIcon(size: Dp, ink: Color, icon: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalContentColor provides ink, content = icon)
    }
}

/** a menu's headline action in a popup: a small tile, or one more row */
@Composable
internal fun PopupActionTile(menu: PopupMenuScope, icon: @Composable () -> Unit, title: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    if (menu.rows.tiles == PopupTiles.Rows) {
        PopupMenuRow(menu, icon, enabled, onClick, modifier) { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        return
    }
    val ink = menu.ink().let { if (enabled) it else it.copy(alpha = it.alpha * 0.35f) }
    val touch = remember { MutableInteractionSource() }
    val pressed = touch.collectIsPressedAsState()
    val press = menu.color(menu.rows.press) ?: Color.Transparent
    val tall = menu.rows.tileHeight
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(tall * 0.08f, Alignment.CenterVertically),
        modifier = modifier
            .heightIn(min = tall)
            .clip(ExactCornerShape(menu.rows.round))
            .slideStop(menu.slide, enabled, onClick)
            .drawBehind { if (menu.slide == null && pressed.value) drawRect(press) }
            .clickable(enabled = enabled, interactionSource = touch, indication = RemoteFocus, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = tall / 8),
    ) {
        PopupIcon(tall * TileIcon, ink, icon)
        Text(title, color = ink, fontSize = 12.sp, lineHeight = 14.5.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** the cards' row when the look turns them into rows: one under the other, whatever share of the row they asked for */
@Composable
internal fun PopupStackedActions(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) { LooseRowScope.content() }
}

/** a row's scope that ignores shares and alignment, for laying a row's children out some other way */
internal object LooseRowScope : RowScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this
    override fun Modifier.align(alignment: Alignment.Vertical): Modifier = this
    override fun Modifier.alignBy(alignmentLine: androidx.compose.ui.layout.HorizontalAlignmentLine): Modifier = this
    override fun Modifier.alignByBaseline(): Modifier = this
    override fun Modifier.alignBy(alignmentLineBlock: (androidx.compose.ui.layout.Measured) -> Int): Modifier = this
}

/** the gap between two rows of a menu, which a popup's rows don't need */
@Composable
internal fun MenuRowGap(height: Dp = 8.dp) {
    if (LocalPopupMenu.current == null) Spacer(Modifier.height(height))
}

/** the gap between two groups of a menu, a thin line in a popup that has one */
@Composable
internal fun MenuGroupGap(height: Dp = 12.dp) {
    val menu = LocalPopupMenu.current
    if (menu == null) Spacer(Modifier.height(height)) else PopupLine(menu)
}

/** the gap under a menu's header, gone along with a header the look hides */
@Composable
internal fun MenuHeaderGap(height: Dp = SheetHeaderGap) {
    val menu = LocalPopupMenu.current
    when {
        menu == null -> Spacer(Modifier.height(height))
        // the header is up in a card of its own
        menu.takesHeader -> Unit
        menu.rows.header != PopupHeader.Hidden -> PopupLine(menu)
    }
}

@Composable
private fun PopupLine(menu: PopupMenuScope) {
    val line = menu.color(menu.rows.line)
    val inset = menu.rows.padding
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(if (line != null) menu.rows.lineRoom else 6.dp)
            .drawBehind {
                if (line == null) return@drawBehind
                val y = size.height / 2f
                drawLine(line, androidx.compose.ui.geometry.Offset(inset.toPx(), y), androidx.compose.ui.geometry.Offset(size.width - inset.toPx(), y), 1.dp.toPx())
            },
    )
}

/** the room a menu's list leaves at its foot: clear of the nav bar in a sheet, nothing in a popup that already floats above it */
@Composable
internal fun menuFootRoom(): Dp =
    if (LocalPopupMenu.current != null) 0.dp else 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

/** a menu page's own side padding, or what's left of it in a popup whose rows bring theirs */
@Composable
internal fun menuSidePadding(inSheet: Dp): Dp = if (LocalPopupMenu.current != null) 0.dp else inSheet

/** the fill behind a menu's own little cards, nothing in a popup where everything lies on the one panel */
@Composable
internal fun menuCardFill(): Color =
    if (LocalPopupMenu.current?.isMenu == true) Color.Transparent else com.mochyy.mochymusic.ui.player.menu.MenuRowSurface

// how much of a tile its icon takes
private const val TileIcon = 0.345f
