// a module player's own lyrics page and queue page, opened in place of mochy's and made of player blocks like the player itself (docs/wiki, your own pages)

package com.mochyy.mochymusic.ui.player.styles

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.PlayerStyle
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.modules.skin.SkinBackground
import com.mochyy.mochymusic.modules.skin.SkinPlayer
import com.mochyy.mochymusic.ui.player.PageControls
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.applyLookTransition
import com.mochyy.mochymusic.ui.utils.stableStatusBarsPadding

/** whether the module player on now asks for the white bar at the top of the player to go */
internal fun moduleHidesHandle(playerStyle: PlayerStyle): Boolean =
    playerStyle == PlayerStyle.MODULE && ActiveSkin.style?.player?.handle == false

/** the lyrics page over a style: the module player's own when it brings one, mochy's otherwise */
@Composable
internal fun StyleOrModuleLyricsPage(
    open: Boolean,
    onClose: () -> Unit,
    screenHeight: Dp,
    playerStyle: PlayerStyle,
    actions: StyleActions,
    onCoveredChange: (Boolean) -> Unit,
    onSwitchSource: () -> Unit,
    pages: PlayerPages,
) {
    val module = ActiveSkin.style?.takeIf { playerStyle == PlayerStyle.MODULE }?.facingWindow()
    val page = module?.player?.lyricsPage
    if (module != null && page != null) {
        if (page.takesCover(module)) {
            CoverPlayerPage(open, onClose, page, LyricsPageName, module, actions, onCoveredChange, pages)
        } else {
            ModulePlayerPage(open, onClose, page, LyricsPageName, module, actions, onCoveredChange)
        }
    } else {
        StyleLyricsPage(open = open, onClose = onClose, screenHeight = screenHeight, onCoveredChange = onCoveredChange, onSwitchSource = onSwitchSource)
    }
}

/** the queue page over a style: the module player's own when it brings one, mochy's otherwise */
@Composable
internal fun StyleOrModuleQueuePage(
    open: Boolean,
    onClose: () -> Unit,
    playerStyle: PlayerStyle,
    actions: StyleActions,
    onCoveredChange: (Boolean) -> Unit,
    pages: PlayerPages,
) {
    val module = ActiveSkin.style?.takeIf { playerStyle == PlayerStyle.MODULE }?.facingWindow()
    val page = module?.player?.queuePage
    if (module != null && page != null) {
        if (page.takesCover(module)) {
            CoverPlayerPage(open, onClose, page, QueuePageName, module, actions, onCoveredChange, pages)
        } else {
            ModulePlayerPage(open, onClose, page, QueuePageName, module, actions, onCoveredChange)
        }
    } else {
        StyleQueuePage(open = open, onClose = onClose, onCoveredChange = onCoveredChange)
    }
}

// a page the big cover flies into needs a small cover of its own, and room that holds still while its content comes up
private fun SkinPlayer.takesCover(from: ModuleStyle) = from.player.coverToPages && side == null && !scroll && splitAtCover(blocks) != null

// rises over the player on its own backdrop; back or a close button in it goes back to the player
@Composable
private fun ModulePlayerPage(
    open: Boolean,
    onClose: () -> Unit,
    page: SkinPlayer,
    name: String,
    style: ModuleStyle,
    actions: StyleActions,
    onCoveredChange: (Boolean) -> Unit,
) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (LookTheme.flickerMotion) {
            shown.animateTo(if (open) 1f else 0f, tween(if (open) 320 else 200, easing = LinearEasing))
        } else {
            shown.animateTo(if (open) 1f else 0f, spring(dampingRatio = 0.86f, stiffness = if (open) 260f else 420f))
        }
    }
    // composed only while the page is up so it registers after the sheet's own back handler and wins over it and back closes the page to the cover first, always composed with enabled set to open it kept the place it took when the player first composed and once the sheet had been collapsed and opened again the sheet's handler came later and collapsed the player instead
    if (open) BackHandler(onBack = onClose)
    // a page that lets the player show through (a tones background) never covers it, so the player keeps drawing
    val opaque = page.background != SkinBackground.Tones
    val currentOnCovered by rememberUpdatedState(onCoveredChange)
    LaunchedEffect(opaque) {
        snapshotFlow { opaque && shown.value >= 0.999f }.collect { currentOnCovered(it) }
    }
    // derived visibility flag stops close animations from recomposing the whole module page at 120 hz
    val visible by remember(open) { androidx.compose.runtime.derivedStateOf { open || shown.value >= 0.001f } }
    if (!visible) return

    val pageStyle = remember(style, page, name) { ModuleStyle("${style.key}#$name", style.skin, page, style.name, style.sub, style.values) }
    val pageActions = remember(actions, onClose) { actions.closingWith(onClose) }
    val strip = page.controls
    // whether they hide is a setting's to say, so it's asked again whenever the settings change
    val controls = remember(strip, style.values) { strip?.let { PageControls(mayHide = it.hide?.holdsFor(style.values) == true) } }
    val state = remember(name, controls) { SkinPageState(name, controls) }
    val context = rememberSkinContext(pageStyle, pageActions, preview = false, carousel = null, values = style.values, openMenu = {}, openCustomise = {}, page = state)
    // asked for out here, in mochy's own dp, the same way the player measures its edges
    val insets = styleInsets(context.landscape)
    // room under the status bar for the player's white bar, unless the module took it away
    val top = if (style.player.handle) 40.dp else 12.dp
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = shown.value.coerceIn(0f, 1f)
                if (LookTheme.flickerMotion) {
                    applyLookTransition(p)
                } else {
                    alpha = p
                    // with shared controls only what's over them rises, the controls themselves stay exactly where the player has them
                    if (strip == null) translationY = (1f - p) * PageRise.toPx()
                }
                // each draw fades on its own instead of the whole page going through one buffer
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    ) {
        SkinBackdrop(context)
        PlayerFont(style.skin.moduleId) {
            ScaledContent(context.scale) {
                val column: @Composable (Modifier) -> Unit = { room ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (page.scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                            .then(if (page.side == null) Modifier.stableStatusBarsPadding() else Modifier)
                            .then(room)
                            .padding(
                                start = page.padding,
                                end = page.padding + if (page.side == null) 0.dp else context.fixed(insets.end),
                                top = if (page.side == null) top else 0.dp,
                            ),
                        horizontalAlignment = page.align.horizontal,
                    ) {
                        ColumnBlocks(page.blocks, context, grow = !page.scroll)
                    }
                }
                // what stands beside the page is the player's own, so it holds still and only the rest rises
                SkinBeside(context, insets) { room ->
                    if (strip == null || controls == null) {
                        column(Modifier.navigationBarsPadding().padding(bottom = 16.dp))
                    } else {
                        PageOverControls(
                            controls = controls,
                            page = { Box(Modifier.graphicsLayer { translationY = (1f - shown.value.coerceIn(0f, 1f)) * PageRise.toPx() }) { column(Modifier) } },
                            strip = { SkinStrip(strip, context, room) },
                        )
                    }
                }
                SkinHeader(context, insets)
            }
        }
    }
}

private val PageRise = 48.dp
