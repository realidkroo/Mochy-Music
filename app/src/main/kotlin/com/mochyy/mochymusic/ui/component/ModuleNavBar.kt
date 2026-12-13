// a look module's own nav bar: its tabs and pictures, its marker for the lit tab, its colours and shader over mochy's glass, and its tabs' animations, sized to the screen it was made for (docs/wiki, your own nav bar)

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalGlassState
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.ActiveBar
import com.mochyy.mochymusic.modules.skin.BarCollapseConfig
import com.mochyy.mochymusic.modules.skin.BarLabels
import com.mochyy.mochymusic.modules.skin.BarTarget
import com.mochyy.mochymusic.modules.skin.GradientKind
import com.mochyy.mochymusic.modules.skin.IndicatorKind
import com.mochyy.mochymusic.modules.skin.SkinBar
import com.mochyy.mochymusic.modules.skin.SkinBarTab
import com.mochyy.mochymusic.modules.skin.SkinColor
import com.mochyy.mochymusic.modules.skin.skinColor
import com.mochyy.mochymusic.ui.player.styles.PoseSum
import com.mochyy.mochymusic.ui.player.styles.ScaledContent
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.screens.settings.modules.modulePageRoute
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape

/** one tab as the bar draws it: what it opens, and the mochy tab behind it when it's one of those */
private class BarSlot(val tab: SkinBarTab, val screen: Screens?)

@Composable
internal fun ModuleNavBar(
    active: ActiveBar,
    navigationItems: List<Screens>,
    selectedTabRoute: String,
    currentPage: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    onSearchDoubleTap: (() -> Unit)?,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    modifier: Modifier,
) {
    val bar = active.bar
    val moduleId = active.skin.moduleId
    val slots = remember(bar, navigationItems) {
        val tabs = bar.tabs.ifEmpty { navigationItems.map { SkinBarTab(BarTarget.Tab(it.route), null, null, null) } }
        tabs.mapNotNull { tab ->
            when (val target = tab.target) {
                is BarTarget.Tab -> navigationItems.firstOrNull { it.route == target.route }?.let { BarSlot(tab, it) }
                is BarTarget.Page, is BarTarget.Route -> BarSlot(tab, null)
            }
        }
    }
    // a module page that's one of the tabs lights it; anywhere else the mochy tab or route it belongs to does
    val selectedIndex = slots.indexOfFirst { (it.tab.target as? BarTarget.Page)?.let { p -> "$moduleId/${p.id}" == currentPage } == true }
        .takeIf { it >= 0 }
        ?: slots.indexOfFirst { (it.tab.target as? BarTarget.Route)?.route == selectedTabRoute && currentPage == null }
            .takeIf { it >= 0 }
        ?: slots.indexOfFirst { it.screen?.route == selectedTabRoute && currentPage == null }
    val factor = bar.size.factor(LocalConfiguration.current.screenWidthDp.toFloat(), active.values)
    val height = min(bar.height * factor, MaxBarHeight)
    val shape = bar.corner?.let { RoundedCornerShape(it * factor) } ?: NavBarShape
    val glassState = LocalGlassState.current ?: remember { GlassState() }
    val accentWash = rememberChromeAccentWash()
    val accent = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current

    val collapseCfg = bar.collapse?.takeIf { it.condition?.holdsFor(active.values) != false }
    val scrollCollapse = LocalChromeScrollCollapse.current
    val isCollapsed = collapseCfg != null && collapseCfg.onScroll && scrollCollapse?.collapsed == true

    val standaloneIdx = remember(slots, collapseCfg) {
        val target = collapseCfg?.standalone ?: return@remember -1
        slots.indexOfFirst { it.tab.target == target }
    }
    val detachWhileExpanded = collapseCfg != null && !collapseCfg.mergeWhenExpanded && standaloneIdx >= 0 && slots.size > 1
    val mainSlots = remember(slots, standaloneIdx, detachWhileExpanded) {
        if (detachWhileExpanded) slots.filterIndexed { i, _ -> i != standaloneIdx } else slots
    }
    val mainSelectedIndex = remember(mainSlots, selectedIndex, slots) {
        val selSlot = slots.getOrNull(selectedIndex) ?: return@remember -1
        mainSlots.indexOf(selSlot)
    }

    val pill = rememberNavPill(mainSelectedIndex)
    val glassPill = remember(pill, mainSlots.size, density) {
        { size: Size -> pill.forGlass(size, with(density) { NavRowPadding.toPx() }, mainSlots.size, density) }
    }
    val onSlot: (BarSlot, Boolean) -> Unit = { slot, alreadySelected ->
        scrollCollapse?.expand()
        when {
            slot.screen != null -> onItemClick(slot.screen, alreadySelected)
            else -> when (val target = slot.tab.target) {
                is BarTarget.Page -> onOpenRoute(modulePageRoute(moduleId, target.id))
                is BarTarget.Route -> onOpenRoute(target.route)
                is BarTarget.Tab -> Unit
            }
        }
    }
    val onMainTab: (Int) -> Unit = { index ->
        mainSlots.getOrNull(index)?.let { onSlot(it, index == mainSelectedIndex) }
    }

    // one spring folds the bar into its current tab's orb, lets the standalone tab pinch off to the right and drops the mini player in between
    val collapse = animateFloatAsState(
        targetValue = if (isCollapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 340f),
        label = "moduleNavBarCollapse",
    )
    // both rows are there only while it moves, read through derived flags so the spring's frames don't recompose the bar
    val showFull by remember { derivedStateOf { collapse.value < 0.999f } }
    val showFolded by remember { derivedStateOf { collapse.value > 0.001f } }
    val foldedHeightPx = with(density) { (collapseCfg?.collapsedHeight ?: height).toPx() }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = bar.side, vertical = 8.dp)
                .align(Alignment.TopCenter),
        ) {
            if (showFolded && collapseCfg != null) {
                CollapsedInlineBar(
                    progress = { collapse.value },
                    active = active,
                    bar = bar,
                    cfg = collapseCfg,
                    activeSlot = slots.getOrNull(selectedIndex) ?: slots.firstOrNull(),
                    // on the standalone tab itself the left orb already shows it, so a second one would only repeat it
                    standaloneSlot = slots.getOrNull(standaloneIdx)?.takeIf { selectedIndex != standaloneIdx },
                    standaloneSelected = standaloneIdx >= 0 && selectedIndex == standaloneIdx,
                    glassState = glassState,
                    accentWash = accentWash,
                    accent = accent,
                    pureBlack = pureBlack,
                    obscured = obscured,
                    onExpand = { scrollCollapse?.expand() },
                    onStandaloneTap = { slot -> onSlot(slot, standaloneIdx == selectedIndex) },
                    onSearchDoubleTap = onSearchDoubleTap,
                )
            }
            if (showFull) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // folding: the whole bar shrinks into the orb at its left end and fades as the orb takes over
                        .graphicsLayer {
                            val c = collapse.value
                            if (c <= 0f) return@graphicsLayer
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            val fold = c * c * (3f - 2f * c)
                            scaleX = 1f + (foldedHeightPx / size.width.coerceAtLeast(1f) - 1f) * fold
                            scaleY = 1f + (foldedHeightPx / size.height.coerceAtLeast(1f) - 1f) * fold
                            alpha = (1f - c / 0.55f).coerceIn(0f, 1f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                    horizontalArrangement = Arrangement.spacedBy(collapseCfg?.gap ?: 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val moduleGlass = rememberChromeModuleGlass()
                    val overflowGlass = bar.glass && bar.pillOverflow && moduleGlass?.drawsPill == true
                    val hideFlatIndicator = bar.glass && moduleGlass?.drawsPill == true
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height)
                            .press3D(maxTilt = 4f, pressedScale = 0.985f)
                            .then(if (bar.shadow) Modifier.dropShadow(shape, ChromeShadow) else Modifier)
                            .then(if (overflowGlass) Modifier else Modifier.clip(shape))
                            .drawWithContent {
                                drawContent()
                                if (bar.outline && !overflowGlass) drawChromeOutline(Offset.Zero, size, cornerRadius = bar.corner?.toPx()?.times(factor) ?: (size.height / 2f))
                            },
                    ) {
                        if (bar.glass) FrostedChromeGlass(state = glassState, pureBlack = pureBlack, accentWash = accentWash, modifier = Modifier.fillMaxSize(), pill = glassPill, fallbackBlur = true, obscured = obscured)
                        if (bar.fill.isNotEmpty()) Box(Modifier.fillMaxSize().clip(shape).background(barBrush(bar, accent, active.values)))
                        if (active.program != null) {
                            Box(Modifier.fillMaxSize().clip(shape)) {
                                BarShader(active, pill, mainSlots.size, accent, pureBlack, obscured)
                            }
                        }
                        ScaledContent(factor) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = NavRowPadding)
                                    .then(if (hideFlatIndicator) Modifier else Modifier.barIndicator(bar, pill, mainSlots.size, accent, active.values))
                                    .then(if (bar.drag) Modifier.navPillDrag(pill, mainSlots.size, mainSelectedIndex) { onMainTab(it) } else Modifier),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                mainSlots.forEachIndexed { index, slot ->
                                    BarTabView(
                                        slot = slot,
                                        bar = bar,
                                        active = active,
                                        lit = index == mainSelectedIndex,
                                        accent = accent,
                                        obscured = obscured,
                                        onTap = { onMainTab(index) },
                                        onDoubleTap = onSearchDoubleTap.takeIf { slot.screen == Screens.Search },
                                        onLongPress = if (bar.settingsInHeader && slot.screen == Screens.Home) {
                                            { onOpenRoute("mochy_settings") }
                                        } else null,
                                    )
                                }
                            }
                        }
                    }
                    if (detachWhileExpanded) {
                        val detachedSlot = slots[standaloneIdx]
                        StandaloneGlassOrb(
                            slot = detachedSlot,
                            bar = bar,
                            active = active,
                            size = height,
                            lit = selectedIndex == standaloneIdx,
                            glassState = glassState,
                            accentWash = accentWash,
                            accent = accent,
                            pureBlack = pureBlack,
                            obscured = obscured,
                            onTap = { onSlot(detachedSlot, selectedIndex == standaloneIdx) },
                            onDoubleTap = onSearchDoubleTap.takeIf { detachedSlot.screen == Screens.Search },
                        )
                    }
                }
            }
        }
    }
}

/** compact scroll-collapsed row: active-tab orb + inline mini-player glass pill + optional detached standalone tab orb */
@Composable
private fun CollapsedInlineBar(
    // 0 open to 1 folded, read only in layers
    progress: () -> Float,
    active: ActiveBar,
    bar: SkinBar,
    cfg: BarCollapseConfig,
    activeSlot: BarSlot?,
    standaloneSlot: BarSlot?,
    standaloneSelected: Boolean,
    glassState: GlassState,
    accentWash: (() -> Color)?,
    accent: Color,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    onExpand: () -> Unit,
    onStandaloneTap: (BarSlot) -> Unit,
    onSearchDoubleTap: (() -> Unit)?,
) {
    val pillHeight = cfg.collapsedHeight
    val connection = LocalPlayerConnection.current
    val sheetState = LocalPlayerBottomSheetState.current
    val media by (connection?.mediaMetadata ?: EmptyNavMetaFlow).collectAsState()
    val playing by (connection?.isPlaying ?: EmptyNavBoolFlow).collectAsState()
    val showInlineMini = cfg.mergeMini && media != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(cfg.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (activeSlot != null) {
            StandaloneGlassOrb(
                // the current tab's orb is where the bar folds into, it settles out of a slightly bigger blob
                modifier = Modifier.graphicsLayer {
                    val c = progress()
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    alpha = ((c - 0.2f) / 0.45f).coerceIn(0f, 1f)
                    val s = 1f + 0.22f * (1f - c)
                    scaleX = s
                    scaleY = s
                },
                slot = activeSlot,
                bar = bar,
                active = active,
                size = pillHeight,
                lit = true,
                glassState = glassState,
                accentWash = accentWash,
                accent = accent,
                pureBlack = pureBlack,
                obscured = obscured,
                onTap = onExpand,
                onDoubleTap = null,
            )
        }
        if (showInlineMini && media != null) {
            val current = media!!
            val shape = RoundedCornerShape(50)
            val ink = bar.active?.onChrome(accent, active.values) ?: Color.White
            val muted = bar.color?.onChrome(accent, active.values) ?: Color.White.copy(alpha = 0.65f)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(pillHeight)
                    // the mini player drops down out of its own pill into the gap the fold leaves
                    .graphicsLayer {
                        val c = progress()
                        alpha = ((c - 0.3f) / 0.5f).coerceIn(0f, 1f)
                        translationY = -(1f - c) * (pillHeight + cfg.gap).toPx()
                        val s = 1f + 0.08f * (1f - c)
                        scaleX = s
                    }
                    .press3D(maxTilt = 3f, pressedScale = 0.985f)
                    .then(if (bar.shadow) Modifier.dropShadow(shape, ChromeShadow) else Modifier)
                    .clip(shape)
                    .drawWithContent {
                        drawContent()
                        if (bar.outline) drawChromeOutline(Offset.Zero, size, cornerRadius = size.height / 2f)
                    }
                    .pointerInput(connection) {
                        var totalDx = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDx = 0f },
                            onHorizontalDrag = { _, dragAmount -> totalDx += dragAmount },
                            onDragEnd = {
                                if (totalDx < -56.dp.toPx()) connection?.seekToNext()
                                else if (totalDx > 56.dp.toPx()) connection?.seekToPrevious()
                                totalDx = 0f
                            },
                        )
                    }
                    .clickable {
                        onExpand()
                        sheetState?.expandSoft()
                    },
            ) {
                if (bar.glass) {
                    FrostedChromeGlass(
                        state = glassState,
                        pureBlack = pureBlack,
                        accentWash = accentWash,
                        surface = ChromeSurface.MiniPlayer,
                        modifier = Modifier.fillMaxSize(),
                        fallbackBlur = true,
                        obscured = obscured,
                    )
                }
                if (bar.fill.isNotEmpty()) Box(Modifier.fillMaxSize().background(barBrush(bar, accent, active.values)))
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 8.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    AsyncImage(
                        model = current.thumbnailUrl,
                        contentDescription = current.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = current.title,
                            color = ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val artistLine = current.artists.joinToString(", ") { it.name }
                        if (artistLine.isNotBlank()) {
                            Text(
                                text = artistLine,
                                color = muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable { connection?.togglePlayPause() },
                    ) {
                        Icon(
                            painter = painterResource(if (playing) R.drawable.pause else R.drawable.play),
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (standaloneSlot != null) {
            StandaloneGlassOrb(
                // the standalone tab pinches off the bar's right end like a drop: stretched toward the bar, then round
                modifier = Modifier.graphicsLayer {
                    val c = progress()
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    alpha = (c / 0.3f).coerceIn(0f, 1f)
                    val pinch = (1f - c) * (1f - c)
                    scaleX = 1f + 0.45f * pinch
                    scaleY = 1f - 0.18f * pinch
                },
                slot = standaloneSlot,
                bar = bar,
                active = active,
                size = pillHeight,
                lit = standaloneSelected,
                glassState = glassState,
                accentWash = accentWash,
                accent = accent,
                pureBlack = pureBlack,
                obscured = obscured,
                onTap = { onStandaloneTap(standaloneSlot) },
                onDoubleTap = onSearchDoubleTap.takeIf { standaloneSlot.screen == Screens.Search },
            )
        }
    }
}

/** circular floating glass button for a standalone tab (e.g. Search) or collapsed active tab */
@Composable
private fun StandaloneGlassOrb(
    slot: BarSlot,
    bar: SkinBar,
    active: ActiveBar,
    size: Dp,
    lit: Boolean,
    glassState: GlassState,
    accentWash: (() -> Color)?,
    accent: Color,
    pureBlack: Boolean,
    obscured: () -> Boolean,
    onTap: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val viewConfiguration = LocalViewConfiguration.current
    val interaction = remember { MutableInteractionSource() }
    val lastTap = remember { longArrayOf(0L) }
    val litness = animateFloatAsState(if (lit) 1f else 0f, tween(200), label = "orb_lit")
    val unlit = bar.color?.onChrome(accent, active.values) ?: Color.White.copy(alpha = UnlitAlpha)
    val shown = bar.active?.onChrome(accent, active.values) ?: Color.White
    val label = slot.tab.label ?: slot.screen?.let { stringResource(it.titleId) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .press3D(maxTilt = 4f, pressedScale = 0.94f)
            .then(if (bar.shadow) Modifier.dropShadow(CircleShape, ChromeShadow) else Modifier)
            .clip(CircleShape)
            .drawWithContent {
                drawContent()
                if (bar.outline) drawChromeOutline(Offset.Zero, this.size, cornerRadius = this.size.height / 2f)
            }
            .clickable(interactionSource = interaction, indication = RemoteFocus) {
                tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onDoubleTap, onTap)
            },
    ) {
        if (bar.glass) {
            FrostedChromeGlass(
                state = glassState,
                pureBlack = pureBlack,
                accentWash = accentWash,
                modifier = Modifier.fillMaxSize(),
                fallbackBlur = true,
                obscured = obscured,
            )
        }
        if (bar.fill.isNotEmpty()) Box(Modifier.fillMaxSize().background(barBrush(bar, accent, active.values)))
        TabPicture(slot, bar, active, { litness.value }, unlit, shown, label)
    }
}

/** one tab: its picture (the module's, or mochy's own), its words, and the keyframes it plays when pressed, lit and while lit */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowScope.BarTabView(
    slot: BarSlot,
    bar: SkinBar,
    active: ActiveBar,
    lit: Boolean,
    accent: Color,
    obscured: () -> Boolean,
    onTap: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    onLongPress: (() -> Unit)? = null,
) {
    val viewConfiguration = LocalViewConfiguration.current
    val interaction = remember { MutableInteractionSource() }
    val lastTap = remember { longArrayOf(0L) }
    val litness = animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "module_tab_lit")
    val press = rememberOneShot(bar.press, trigger = null)
    val select = rememberOneShot(bar.select, trigger = lit.takeIf { it })
    val idle = rememberLoop(bar.idle, running = lit, obscured = obscured)
    val pose = remember { PoseSum() }
    val unlit = bar.color?.onChrome(accent, active.values) ?: Color.White.copy(alpha = UnlitAlpha)
    val shown = bar.active?.onChrome(accent, active.values) ?: Color.White
    val label = slot.tab.label ?: slot.screen?.let { stringResource(it.titleId) }
    val showLabel = label != null && (bar.labels == BarLabels.Always || (bar.labels == BarLabels.Selected && lit))
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .then(if (bar.idle != null && lit) Modifier.damageBoundary() else Modifier)
            .pressBounce(interaction, pressedScale = 0.88f)
            .combinedClickable(
                interactionSource = interaction,
                indication = RemoteFocus,
                onClick = {
                    press.play()
                    tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onDoubleTap, onTap)
                },
                onLongClick = onLongPress,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                pose.reset()
                press.addTo(pose)
                select.addTo(pose)
                idle.addTo(pose)
                translationX = pose.x.dp.toPx()
                translationY = pose.y.dp.toPx()
                scaleX = pose.scaleX
                scaleY = pose.scaleY
                rotationZ = pose.rotate
                alpha = pose.alpha.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin.Center
            },
        ) {
            TabPicture(slot, bar, active, { litness.value }, unlit, shown, label)
            if (showLabel) {
                Spacer(Modifier.height(1.dp))
                Text(
                    label,
                    color = if (lit) shown else unlit,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }
    }
}

// the unlit picture with the lit one fading in over it; mochy's own icons are always tinted, a module's only when the bar names colours
@Composable
private fun TabPicture(slot: BarSlot, bar: SkinBar, active: ActiveBar, lit: () -> Float, unlit: Color, shown: Color, label: String?) {
    val size = bar.iconSize
    val off = slot.tab.icon
    val on = slot.tab.iconOn ?: off
    Box(contentAlignment = Alignment.Center) {
        if (off == null) {
            val screen = slot.screen
            if (screen != null) {
                val unlitIcon = coil3.compose.rememberAsyncImagePainter(model = screen.iconIdInactive)
                val litIcon = coil3.compose.rememberAsyncImagePainter(model = screen.iconIdActive)
                val icons: @Composable () -> Unit = {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(unlitIcon, contentDescription = label, tint = unlit, modifier = Modifier.size(size).fading { 1f - lit() })
                        Icon(litIcon, contentDescription = null, tint = shown, modifier = Modifier.size(size).fading(lit))
                    }
                }
                if (screen == Screens.Library) LibraryDownloadIcon(icons) else icons()
            } else {
                val fallbackRes = routeFallbackIcon(slot.tab.target)
                val painter = androidx.compose.ui.res.painterResource(fallbackRes)
                Icon(painter, contentDescription = label, tint = unlit, modifier = Modifier.size(size).fading { 1f - lit() })
                Icon(painter, contentDescription = null, tint = shown, modifier = Modifier.size(size).fading(lit))
            }
            return@Box
        }
        val tinted = bar.color != null || bar.active != null
        AsyncImage(
            model = active.skin.resolve(off), contentDescription = label, contentScale = ContentScale.Fit,
            colorFilter = if (tinted) ColorFilter.tint(unlit) else null,
            modifier = Modifier.size(size).fading { 1f - lit() },
        )
        AsyncImage(
            model = active.skin.resolve(on), contentDescription = null, contentScale = ContentScale.Fit,
            colorFilter = if (tinted) ColorFilter.tint(shown) else null,
            modifier = Modifier.size(size).fading(lit),
        )
    }
}

// see-through set in the layer, one draw each, so the fade never needs an offscreen pass
private fun Modifier.fading(alpha: () -> Float): Modifier = graphicsLayer {
    this.alpha = alpha().coerceIn(0f, 1f)
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** the module's mark under the lit tab, drawn behind the tabs from the pill's springs so it never recomposes them */
private fun Modifier.barIndicator(bar: SkinBar, pill: NavPillState, tabCount: Int, accent: Color, values: Map<String, String>): Modifier = drawBehind {
    val indicator = bar.indicator
    if (indicator.kind == IndicatorKind.None) return@drawBehind
    val rect = pill.rect(size, tabCount, this) ?: return@drawBehind
    val color = indicator.color?.onChrome(accent, values) ?: if (indicator.kind == IndicatorKind.Pill) ChromeHighlightColor else Color.White
    val shown = pill.shown.value
    val lift = pill.lift.value
    when (indicator.kind) {
        IndicatorKind.Pill -> {
            val grow = lift * 3.dp.toPx()
            val corner = indicator.corner?.toPx() ?: (rect.height / 2f + grow)
            val stroke = indicator.stroke?.toPx()
            if (stroke != null) {
                // an outline kept inside its box, so the bar's clip can't shave half the line off
                drawRoundRect(
                    color = color,
                    topLeft = Offset(rect.left - grow + stroke / 2f, rect.top - grow + stroke / 2f),
                    size = Size(rect.width + grow * 2f - stroke, rect.height + grow * 2f - stroke),
                    cornerRadius = CornerRadius(corner),
                    style = Stroke(stroke),
                    alpha = shown,
                )
            } else {
                drawRoundRect(
                    color = color.copy(alpha = (color.alpha * (1f + 0.7f * lift)).coerceAtMost(1f)),
                    topLeft = Offset(rect.left - grow, rect.top - grow),
                    size = Size(rect.width + grow * 2f, rect.height + grow * 2f),
                    cornerRadius = CornerRadius(corner),
                    alpha = shown,
                )
            }
        }
        IndicatorKind.Dot -> drawCircle(color, radius = 2.5.dp.toPx() * (1f + 0.4f * lift), center = Offset(rect.center.x, rect.bottom - 2.dp.toPx()), alpha = shown)
        IndicatorKind.Line -> {
            val width = rect.width * (0.38f + 0.12f * lift)
            val thick = 3.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(rect.center.x - width / 2f, rect.bottom - thick),
                size = Size(width, thick),
                cornerRadius = CornerRadius(indicator.corner?.toPx() ?: (thick / 2f)),
                alpha = shown,
            )
        }
        IndicatorKind.Glow -> drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), center = rect.center, radius = rect.height * (0.9f + 0.2f * lift)),
            radius = rect.height * (0.9f + 0.2f * lift),
            center = rect.center,
            alpha = shown,
        )
        IndicatorKind.None -> Unit
    }
}

// the bar's own colours behind the tabs, running the way it asks
private fun barBrush(bar: SkinBar, accent: Color, values: Map<String, String>): Brush {
    val colors = bar.fill.map { it.onChrome(accent, values) }
    if (colors.size == 1) return SolidColor(colors[0])
    return when (bar.gradient) {
        GradientKind.Vertical -> Brush.verticalGradient(colors)
        GradientKind.Horizontal -> Brush.horizontalGradient(colors)
        GradientKind.Diagonal -> Brush.linearGradient(colors)
        GradientKind.Radial -> Brush.radialGradient(colors)
    }
}

/** a skin colour away from the player, where there's no song to take tones from: the player's tones read as white shades and the cover as the accent */
internal fun SkinColor.onChrome(accent: Color, values: Map<String, String>): Color = when (this) {
    is SkinColor.Fixed -> color
    SkinColor.Accent, SkinColor.Cover, SkinColor.Played -> accent
    SkinColor.Remaining -> accent.copy(alpha = 0.6f)
    SkinColor.InkSoft -> Color.White.copy(alpha = 0.6f)
    SkinColor.Chip -> Color.White.copy(alpha = 0.12f)
    SkinColor.Ink -> Color.White
    // a setting can't point at another setting, so this never loops
    is SkinColor.Setting -> skinColor(values[key])?.takeIf { it !is SkinColor.Setting }?.onChrome(accent, values) ?: fallback.onChrome(accent, values)
}

private fun routeFallbackIcon(target: BarTarget): Int = when (target) {
    is BarTarget.Page -> R.drawable.puzzle
    is BarTarget.Route -> when {
        target.route.startsWith("mochy_settings") || target.route.endsWith("_settings") -> R.drawable.settings
        target.route == "audio_lab" || target.route == "equalizer" -> R.drawable.equalizer
        target.route == "history" -> R.drawable.music_history
        target.route == "stats" -> R.drawable.trending_up
        target.route == "explore" || target.route == "mood_and_genres" -> R.drawable.explore_outlined
        target.route.startsWith("auto_playlist/liked") -> R.drawable.ic_untitled_heart
        target.route.startsWith("auto_playlist/downloaded") -> R.drawable.offline
        target.route.contains("playlist") -> R.drawable.queue_music
        target.route == "modules" || target.route == "module_browser" -> R.drawable.library_add
        else -> R.drawable.library_music
    }
    is BarTarget.Tab -> R.drawable.home_filled
}

// the tallest a bar can be and still fit the room mochy keeps for it
private val MaxBarHeight: Dp = 64.dp
private const val UnlitAlpha = 0.7f
private val EmptyNavMetaFlow = kotlinx.coroutines.flow.MutableStateFlow<com.mochyy.mochymusic.models.MediaMetadata?>(null)
private val EmptyNavBoolFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
