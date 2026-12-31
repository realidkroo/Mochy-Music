// what a module's bar is made of past its glass (colours, a picture, a line round it), its own row of blocks, and the little handle a bar that's gone leaves behind

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.ActiveBar
import com.mochyy.mochymusic.modules.skin.BarHandle
import com.mochyy.mochymusic.modules.skin.BarImage
import com.mochyy.mochymusic.modules.skin.BarImageFit
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.modules.skin.SkinPlayer
import com.mochyy.mochymusic.ui.player.styles.LocalStyleShowing
import com.mochyy.mochymusic.ui.player.styles.PlayerFont
import com.mochyy.mochymusic.ui.player.styles.RowBlocks
import com.mochyy.mochymusic.ui.player.styles.StyleActions
import com.mochyy.mochymusic.ui.player.styles.ScaledContent
import com.mochyy.mochymusic.ui.player.styles.rememberSkinContext
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Size

/** the bar's colours and picture, over the glass and under its shader and tabs */
@Composable
internal fun BarGround(active: ActiveBar, shape: Shape, accent: Color) {
    val bar = active.bar
    if (bar.fill.isNotEmpty()) Box(Modifier.fillMaxSize().clip(shape).background(barBrush(bar, accent, active.values)))
    bar.image?.let { BarPicture(active, it, shape) }
}

@Composable
private fun BarPicture(active: ActiveBar, image: BarImage, shape: Shape) {
    val model = active.skin.resolve(image.path) ?: return
    if (image.fit == BarImageFit.Tile) {
        val tile = rememberAsyncImagePainter(model)
        Spacer(Modifier.fillMaxSize().clip(shape).drawBehind { drawTiles(tile, image.opacity) })
        return
    }
    AsyncImage(
        model = model, contentDescription = null, alpha = image.opacity,
        contentScale = if (image.fit == BarImageFit.Stretch) ContentScale.FillBounds else ContentScale.Crop,
        modifier = Modifier.fillMaxSize().clip(shape),
    )
}

// the picture as tall as the bar, side by side to its end
private fun DrawScope.drawTiles(tile: Painter, opacity: Float) {
    val own = tile.intrinsicSize
    if (!own.isSpecified || own.height <= 0f || own.width <= 0f) return
    val width = (own.width * size.height / own.height).coerceAtLeast(size.width / MaxTiles)
    var x = 0f
    while (x < size.width) {
        translate(left = x) { with(tile) { draw(Size(width, this@drawTiles.size.height), alpha = opacity) } }
        x += width
    }
}

/** the module's own blocks in a row where the tabs would be, their buttons opening pages the way tabs do */
@Composable
internal fun BarBlocks(active: ActiveBar, layout: SkinPlayer, scale: Float, obscured: () -> Boolean, onRoute: (String) -> Unit) {
    val style = remember(active, layout) { ModuleStyle("${active.skin.moduleId}/bar", active.skin, layout, layout.name, null, active.values) }
    val open by rememberUpdatedState(onRoute)
    val actions = remember { StyleActions(onOtherMenu = {}, onEditPlayer = {}, onOpenRoute = { open(it) }) }
    val showing = remember(obscured) { { !obscured() } }
    CompositionLocalProvider(LocalStyleShowing provides showing) {
        val context = rememberSkinContext(style, actions, preview = false, carousel = null, values = active.values, openMenu = {}, openCustomise = {})
        PlayerFont(active.skin.moduleId) {
            ScaledContent(scale) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp + layout.padding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { RowBlocks(layout.blocks, context) }
            }
        }
    }
}

/** all that's left of a bar the module took away; a tap or a swipe up brings the tabs, so nobody gets stuck on a page */
@Composable
internal fun BarHandleLine(handle: BarHandle, color: Color, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.module_bar_handle)
    val haptics = LocalMochyHaptics.current
    Box(modifier.fillMaxWidth().height(26.dp), contentAlignment = Alignment.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = (handle.width + 40f).dp, height = 26.dp)
                .semantics { contentDescription = label }
                .pointerInput(onOpen) {
                    var up = 0f
                    detectVerticalDragGestures(onDragStart = { up = 0f }) { change, amount ->
                        up -= amount
                        if (up > 18.dp.toPx()) {
                            up = Float.NEGATIVE_INFINITY
                            haptics.play(HapticCue.TAP)
                            onOpen()
                        }
                        change.consume()
                    }
                }
                .clickable(remember { MutableInteractionSource() }, RemoteFocus, role = Role.Button) {
                    haptics.play(HapticCue.TAP)
                    onOpen()
                },
        ) {
            // never fainter than this, or there'd be no finding it
            Box(Modifier.width(handle.width.dp).height(handle.height.dp).clip(RoundedCornerShape(50)).background(color.copy(alpha = color.alpha.coerceAtLeast(0.3f))))
        }
    }
}

/** the tabs as menu rows, for a bar that's gone; [icon] draws one's picture by its place */
@Composable
internal fun BarTabsMenu(labels: List<String>, icon: @Composable (Int) -> Unit, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = menuSidePadding(20.dp))) {
        labels.forEachIndexed { index, label ->
            if (index > 0) MenuRowGap()
            MenuItemRow(icon = { icon(index) }, enabled = true, onClick = { onPick(index) }) { Text(label, maxLines = 1) }
        }
        Spacer(Modifier.height(menuFootRoom()))
    }
}

private const val MaxTiles = 60
