// a player's own page that the big cover shrinks into: its header stands still, the rest comes up from the bottom, and the shared controls never move

package com.mochyy.mochymusic.ui.player.styles

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.modules.skin.SkinBackground
import com.mochyy.mochymusic.modules.skin.SkinPlayer
import com.mochyy.mochymusic.ui.player.PageControls
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding

@Composable
internal fun CoverPlayerPage(
    open: Boolean,
    onClose: () -> Unit,
    page: SkinPlayer,
    name: String,
    style: ModuleStyle,
    actions: StyleActions,
    onCoveredChange: (Boolean) -> Unit,
    pages: PlayerPages,
) {
    val strip = page.controls
    val opaque = page.background != SkinBackground.Tones
    val motion = rememberPageMotions(pages, name, open) { pages.big != null }
    // composed only while the page is up, so its back comes before the sheet's own
    if (open) BackHandler(onBack = onClose)
    val currentOnCovered by rememberUpdatedState(onCoveredChange)
    LaunchedEffect(opaque) {
        snapshotFlow { opaque && motion.shown.value >= 0.999f && !motion.isFlying }.collect { currentOnCovered(it) }
    }
    val visible by remember(open, motion) { derivedStateOf { open || motion.shown.value >= 0.001f } }
    if (!visible) return

    val pageStyle = remember(style, page, name) { ModuleStyle("${style.key}#$name", style.skin, page, style.name, style.sub, style.values) }
    val pageActions = remember(actions, onClose) { actions.closingWith(onClose) }
    val controls = remember(strip, style.values) { strip?.let { PageControls(mayHide = it.hide?.holdsFor(style.values) == true) } }
    val state = remember(name, controls, motion) { SkinPageState(name, controls, motion) }
    val context = rememberSkinContext(pageStyle, pageActions, preview = false, carousel = null, values = style.values, openMenu = {}, openCustomise = {}, page = state)
    val insets = styleInsets(context.landscape)
    val top = if (style.player.handle) 40.dp else 12.dp
    val (header, rest) = remember(page) { splitAtCover(page.blocks) } ?: return
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = motion.shown.value.coerceIn(0f, 1f) }) { SkinBackdrop(context) }
        PlayerFont(style.skin.moduleId) {
            ScaledContent(context.scale) {
                val column: @Composable (Modifier) -> Unit = { room ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .stableStatusBarsPadding()
                            .then(room)
                            .padding(start = page.padding, end = page.padding + context.fixed(insets.end), top = top),
                        horizontalAlignment = page.align.horizontal,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().graphicsLayer {
                                // from the other page the very same header is already there, from the player its words wait for the cover
                                val p = motion.shown.value
                                alpha = if (motion.swaps) smooth(p * 3f) else smooth((p - 0.35f) / 0.5f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                            horizontalAlignment = page.align.horizontal,
                        ) { ColumnBlocks(header, context, grow = false) }
                        Column(
                            Modifier.fillMaxWidth().weight(1f).graphicsLayer {
                                val p = motion.content.value
                                alpha = smooth(p / 0.8f)
                                translationY = (1f - p) * (if (motion.swaps) SwapRise else ContentRise).toPx()
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            },
                            horizontalAlignment = page.align.horizontal,
                        ) { ColumnBlocks(rest, context) }
                    }
                }
                if (strip == null || controls == null) {
                    column(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
                } else {
                    PageOverControls(
                        controls = controls,
                        page = { column(Modifier) },
                        // the same buttons in the same place as under it, so they're simply there
                        strip = { Box(Modifier.graphicsLayer { alpha = if (motion.shown.value > 0.001f) 1f else 0f }) { SkinStrip(strip, context, insets) } },
                    )
                }
            }
        }
        FlyingCover(pages, motion)
    }
}

private val ContentRise = 150.dp
private val SwapRise = 90.dp
