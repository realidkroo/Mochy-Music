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
import androidx.compose.runtime.LaunchedEffect
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.LookShapes
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.Layout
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
import com.mochyy.mochymusic.ui.overlay.overlayEdge
import com.mochyy.mochymusic.ui.player.styles.PoseSum
import com.mochyy.mochymusic.ui.player.styles.ScaledContent
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.screens.settings.modules.modulePageRoute
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Shape
import com.mochyy.mochymusic.modules.skin.BarEvent
import com.mochyy.mochymusic.modules.skin.ButtonKind
import com.mochyy.mochymusic.modules.skin.SkinAlign
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.player.styles.iconForButton
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape as TopCorners

/** one tab as the bar draws it: what it opens, and the mochy tab behind it when it's one of those */
private class BarSlot(val tab: SkinBarTab, val screen: Screens?) {
    /** what "@tab=" calls it: home, search, library, settings, a module page's id or a route */
    val name: String get() = when (val target = tab.target) {
        is BarTarget.Tab -> target.route.removeSuffix("_input")
        is BarTarget.Page -> target.id
        is BarTarget.Route -> target.route
        is BarTarget.Action -> target.kind.name
    }
}

@Composable
internal fun ModuleNavBar(
    active: ActiveBar,
    navigationItems: List<Screens>,
    selectedTabRoute: String,
    currentRoute: String?,
    currentPage: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    onBack: () -> Unit,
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
                is BarTarget.Page, is BarTarget.Route, is BarTarget.Action -> BarSlot(tab, null)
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
    val height = bar.drawnHeight(factor)
    // at the screen's edge it carries on under the gesture bar, with only its top corners round
    val under = if (bar.edge) WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding() else 0.dp
    val shape: Shape = when {
        bar.edge -> (bar.corner ?: 0.dp).let { TopCorners(topStart = it * factor, topEnd = it * factor) }
        else -> bar.corner?.let { ExactCornerShape(it * factor) } ?: NavBarShape
    }
    val topGap = bar.topGap(factor)
    val glassState = LocalGlassState.current ?: remember { GlassState() }
    val accentWash = rememberChromeAccentWash()
    val accent = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current

    val collapseCfg = bar.collapse?.takeIf { bar.folds && it.condition?.holdsFor(active.values) != false }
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
    val glassPill = remember(pill, mainSlots.size, density, under) {
        // the pill belongs to the tabs' part of the bar, not to what runs on under the gesture bar
        { size: Size -> pill.forGlass(Size(size.width, size.height - with(density) { under.toPx() }), with(density) { NavRowPadding.toPx() }, mainSlots.size, density) }
    }
    val connection = LocalPlayerConnection.current
    val playerSheet = LocalPlayerBottomSheetState.current
    val stageRef = remember { arrayOfNulls<BarStage>(1) }
    val onSlot: (BarSlot, Boolean) -> Unit = { slot, alreadySelected ->
        scrollCollapse?.expand()
        scrollCollapse?.page?.touch()
        stageRef[0]?.send(BarEvent.Tap)
        when {
            slot.screen != null -> onItemClick(slot.screen, alreadySelected)
            else -> when (val target = slot.tab.target) {
                is BarTarget.Page -> onOpenRoute(modulePageRoute(moduleId, target.id))
                is BarTarget.Route -> onOpenRoute(target.route)
                is BarTarget.Action -> runBarAction(target.kind, connection, onBack) { playerSheet?.expandSoft() }
                is BarTarget.Tab -> Unit
            }
        }
    }
    val onMainTab: (Int) -> Unit = { index ->
        mainSlots.getOrNull(index)?.let { onSlot(it, index == mainSelectedIndex) }
    }

    // one spring folds the bar into its current tab's orb, buds the standalone tab off its right end and reshapes the mini player into the gap; it's the scroll state's own, so the real mini player folds on the same frames
    val foldState = scrollCollapse?.fold
    LaunchedEffect(foldState, isCollapsed) {
        foldState?.animateTo(if (isCollapsed) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 300f))
    }
    val foldProgress: () -> Float = remember(foldState) { { foldState?.value ?: 0f } }
    val stage = rememberBarStage(
        bar = bar,
        scroll = scrollCollapse?.page,
        fold = foldProgress,
        tab = slots.getOrNull(selectedIndex)?.name.orEmpty(),
        page = currentRoute.orEmpty(),
        obscured = obscured,
        watchesPage = active.program?.declared?.any { it.startsWith("page") } == true,
    )
    stageRef[0] = stage
    val mover = rememberBarMover(bar.motion, stage, obscured)
    val firstTab = remember { booleanArrayOf(true) }
    LaunchedEffect(selectedIndex) {
        if (!firstTab[0]) stage.send(BarEvent.Tab)
        firstTab[0] = false
    }
    // the mini player over the bar can ride along with it, so a bar that hides doesn't leave it hanging
    val carry = bar.motion?.carryMini?.takeIf { it > 0f }
    DisposableEffect(scrollCollapse, mover, carry, density) {
        if (mover != null && carry != null) scrollCollapse?.carryMini = { with(density) { mover.down().dp.toPx() } * carry }
        onDispose { scrollCollapse?.carryMini = null }
    }
    if (bar.hidden) {
        val menu = LocalMenuState.current
        val names = slots.map { slot -> slot.tab.label ?: slot.screen?.let { stringResource(it.titleId) } ?: slot.name.replaceFirstChar { it.uppercase() } }
        val line = bar.handle.color?.onChrome(accent, active.values) ?: Color.White.copy(alpha = 0.5f)
        Box(modifier) {
            BarHandleLine(
                handle = bar.handle,
                color = line,
                onOpen = {
                    menu.show {
                        BarTabsMenu(names, icon = { at -> TabPicture(slots[at], bar, active, { 1f }, Color.White, Color.White, null) }) { at ->
                            menu.dismiss()
                            onSlot(slots[at], at == selectedIndex)
                        }
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter).barMotion(mover),
            )
        }
        return
    }
    // both rows are there only while it moves, read through derived flags so the spring's frames don't recompose the bar
    val showFull by remember(foldState) { derivedStateOf { foldProgress() < 0.999f } }
    val showFolded by remember(foldState) { derivedStateOf { foldProgress() > 0.001f } }
    val foldedHeightPx = with(density) { (collapseCfg?.collapsedHeight ?: height).toPx() }
    // the bar's width before it folds, so the tabs inside keep their places while it narrows round them
    val fullBarWidth = remember { IntArray(1) }
    val rowPaddingPx = with(density) { NavRowPadding.toPx() }
    // the lens has no place on a bar that's folding, so the glass draws it only while open
    val foldingPill = remember(glassPill, foldState) { { size: Size -> if (foldProgress() > 0.01f) null else glassPill(size) } }
    // where mochy's own mini player pill sits, in this row's pixels, so the folded capsule grows out of exactly that
    val miniFrame = LocalMiniPillFrame.current
    val miniFrom = with(density) {
        MiniFrom(
            left = (miniFrame.start - bar.side).toPx(),
            right = (miniFrame.end - bar.side).toPx(),
            top = -(topGap + miniFrame.height).toPx(),
            height = miniFrame.height.toPx(),
        )
    }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = bar.side)
                .padding(top = topGap)
                .align(Alignment.TopCenter)
                .barMotion(mover, guardsTaps = true)
                // a scroll heading for the fold squeezes the bar a little first, and the squeeze gives way as it folds
                .graphicsLayer {
                    val squeeze = (scrollCollapse?.squeeze ?: 0f) * (1f - foldProgress())
                    val s = 1f - ChromeSqueezeAmount * squeeze
                    scaleX = s
                    scaleY = s
                },
        ) {
            if (showFolded && collapseCfg != null) {
                CollapsedInlineBar(
                    progress = foldProgress,
                    rowHeight = height,
                    miniFrom = miniFrom,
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
                    // held at the bar's height so the glass narrows and shortens round its own middle while it folds
                    modifier = Modifier
                        .then(bar.ownWidth(mainSlots.size, factor)?.let { Modifier.widthIn(max = it).fillMaxWidth().align(bar.align.across()) } ?: Modifier.fillMaxWidth())
                        .height(height + under),
                    horizontalArrangement = Arrangement.spacedBy(collapseCfg?.gap ?: 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val moduleGlass = rememberChromeModuleGlass()
                    val overflowGlass = bar.overflow || (bar.glass && bar.pillOverflow && moduleGlass?.drawsPill == true)
                    val hideFlatIndicator = bar.glass && moduleGlass?.drawsPill == true
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(height + under)
                            .foldInto(foldProgress, foldedHeightPx, fullBarWidth)
                            .press3D(maxTilt = 4f, pressedScale = 0.985f)
                            .then(if (bar.shadow) Modifier.dropShadow(shape, ChromeShadow) else Modifier)
                            // tabs on nothing at all have no edge to land on
                            .then(if (bar.glass || bar.fill.isNotEmpty() || bar.image != null || active.program != null) Modifier.overlayEdge(shape, deepest = 6.dp, isTabBar = true) else Modifier)
                            // a lens may bulge past the bar while it's open, but a folding bar keeps its tabs inside
                            .then(
                                if (overflowGlass) {
                                    Modifier.graphicsLayer {
                                        clip = foldProgress() > 0f
                                        this.shape = shape
                                    }
                                } else {
                                    Modifier.clip(shape)
                                },
                            )
                            .drawWithContent {
                                drawContent()
                                if (bar.outline && (!overflowGlass || bar.overflow)) drawChromeOutline(Offset.Zero, size, cornerRadius = bar.corner?.toPx()?.times(factor) ?: LookShapes.pill(size.height))
                            },
                    ) {
                        // a bar whose tabs stick out can't be clipped as a whole, so its glass is on its own
                        val glassShape = if (bar.overflow) Modifier.fillMaxSize().clip(shape) else Modifier.fillMaxSize()
                        if (bar.glass) FrostedChromeGlass(state = glassState, pureBlack = pureBlack, accentWash = accentWash, modifier = glassShape, pill = foldingPill, fallbackBlur = true, obscured = obscured)
                        BarGround(active, shape, accent)
                        if (active.program != null) {
                            Box(Modifier.fillMaxSize().clip(shape)) {
                                BarShader(active, pill, mainSlots.size, accent, pureBlack, obscured, stage)
                            }
                        }
                        if (bar.border > 0.dp) Box(Modifier.fillMaxSize().border(bar.border, bar.borderColor?.onChrome(accent, active.values) ?: Color.White.copy(alpha = 0.16f), shape))
                        val layout = bar.layout
                        Box(Modifier.fillMaxWidth().height(height)) {
                            if (layout != null) BarBlocks(active, layout, factor, obscured) { route ->
                                val tab = navigationItems.firstOrNull { it.route == route }
                                if (tab != null) onItemClick(tab, tab.route == selectedTabRoute && currentPage == null) else onOpenRoute(route)
                            } else ScaledContent(factor) {
                                Row(
                                    modifier = Modifier
                                        .keepTabsWhileFolding(foldProgress, fullBarWidth, mainSelectedIndex, mainSlots.size, rowPaddingPx)
                                        .fillMaxSize()
                                        .padding(horizontal = NavRowPadding)
                                        .then(if (hideFlatIndicator) Modifier else Modifier.barIndicator(bar, pill, mainSlots.size, accent, active.values))
                                        .then(if (bar.drag) Modifier.navPillDrag(pill, mainSlots.size, mainSelectedIndex) { onMainTab(it) } else Modifier),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    mainSlots.forEachIndexed { index, slot ->
                                        BarTabView(
                                            mover = rememberBarMover(slot.tab.motion ?: bar.tabMotion, stage, obscured, lit = index == mainSelectedIndex, own = false, place = index),
                                            slot = slot,
                                            bar = bar,
                                            active = active,
                                            lit = index == mainSelectedIndex,
                                            // the tab under the lifted lens lights up live as the lens slides over it
                                            hover = { pill.hoverOver(index) },
                                            fold = foldProgress,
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

/** compact scroll-collapsed row: the current tab's orb, the mini player as a capsule and the standalone tab's orb, each placed by the fold's progress */
@Composable
private fun CollapsedInlineBar(
    // 0 open to 1 folded, read only while laying out and drawing
    progress: () -> Float,
    // the open bar's height, so this row's middle is the bar's middle
    rowHeight: Dp,
    // where mochy's own mini player pill sits, the capsule grows out of it
    miniFrom: MiniFrom,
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
    val density = LocalDensity.current
    val capsuleFinalWidth = remember { IntArray(1) }

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight),
        content = {
            // the folding bar becomes this orb on its last frame, so it only shows once the fold has landed
            Box(Modifier.graphicsLayer { alpha = if (progress() >= 0.999f) 1f else 0f }) {
                if (activeSlot != null) {
                    StandaloneGlassOrb(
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
            }
            Box {
                if (showInlineMini && media != null) {
                    val current = media!!
                    val shape = RoundedCornerShape(50)
                    val ink = bar.active?.onChrome(accent, active.values) ?: Color.White
                    val muted = bar.color?.onChrome(accent, active.values) ?: Color.White.copy(alpha = 0.65f)
                    Box(
                        modifier = Modifier
                            .press3D(maxTilt = 3f, pressedScale = 0.985f)
                            .then(if (bar.shadow) Modifier.dropShadow(shape, ChromeShadow) else Modifier)
                            .clip(shape)
                            .drawWithContent {
                                drawContent()
                                if (bar.outline) drawChromeOutline(Offset.Zero, size, cornerRadius = LookShapes.pill(size.height))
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
                                // laid out at the capsule's final width and pinned to its left, so the words don't squeeze while it reshapes
                                .atLeastWidth(capsuleFinalWidth)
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
                }
            }
            Box {
                if (standaloneSlot != null) {
                    StandaloneGlassOrb(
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
        },
    ) { measurables, constraints ->
        val c = progress()
        val e = c * c * (3f - 2f * c)
        val width = constraints.maxWidth
        val height = rowHeight.roundToPx()
        val orb = pillHeight.toPx()
        val gap = cfg.gap.toPx()
        val middle = (height - orb) / 2f
        // the standalone tab buds off the bar's right end, a sliver at first, a full circle once the bar has pulled away
        val bud = ((c - 0.05f) / 0.7f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        val budWidth = orb * bud
        val rightOrbWidth = if (standaloneSlot != null) budWidth else 0f
        val rightEdgeAfterOrb = if (standaloneSlot != null) width - orb - gap else width.toFloat()
        // the capsule reshapes from the mini player's own pill above the bar into the gap between the orbs
        val capLeft = lerpPx(miniFrom.left, orb + gap, e)
        val capRight = lerpPx(width - miniFrom.right, rightEdgeAfterOrb, e)
        val capTop = lerpPx(miniFrom.top, middle, e)
        val capHeight = lerpPx(miniFrom.height, orb, e)
        capsuleFinalWidth[0] = (rightEdgeAfterOrb - orb - gap).roundToInt()

        val left = measurables[0].measure(Constraints.fixed(orb.roundToInt(), orb.roundToInt()))
        val capW = (capRight - capLeft).roundToInt().coerceAtLeast(0)
        val capsule = if (showInlineMini && capW > 0) {
            measurables[1].measure(Constraints.fixed(capW, capHeight.roundToInt().coerceAtLeast(1)))
        } else null
        val right = if (rightOrbWidth >= 1f) {
            measurables[2].measure(Constraints.fixed(rightOrbWidth.roundToInt(), orb.roundToInt()))
        } else null
        layout(width, height) {
            left.place(0, middle.roundToInt())
            capsule?.place(capLeft.roundToInt(), capTop.roundToInt())
            right?.place((width - rightOrbWidth).roundToInt(), middle.roundToInt())
        }
    }
}

/** where mochy's own mini player pill sits, in the bar row's pixels: its gap to each end of the row, its top (above the row, so negative) and its height */
private class MiniFrom(val left: Float, val right: Float, val top: Float, val height: Float)

private fun lerpPx(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

// folding, the bar's own box narrows toward its left end into the orb, so the glass reshapes instead of fading
private fun Modifier.foldInto(progress: () -> Float, foldedPx: Float, fullWidth: IntArray): Modifier = layout { measurable, constraints ->
    val c = progress()
    if (constraints.hasBoundedWidth) fullWidth[0] = constraints.maxWidth
    if (c <= 0f || !constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val e = c * c * (3f - 2f * c)
    val w = lerpPx(constraints.maxWidth.toFloat(), foldedPx, e).roundToInt().coerceAtLeast(1)
    val h = lerpPx(constraints.maxHeight.toFloat(), foldedPx, e).roundToInt().coerceAtLeast(1)
    val placeable = measurable.measure(Constraints.fixed(w, h))
    layout(w, h) { placeable.place(0, 0) }
}

// while the bar folds, its tabs keep their full width and slide so the lit one stays in the middle of the narrowing glass
private fun Modifier.keepTabsWhileFolding(progress: () -> Float, fullWidth: IntArray, litIndex: Int, tabCount: Int, rowPaddingPx: Float): Modifier =
    layout { measurable, constraints ->
        val full = fullWidth[0]
        if (progress() <= 0f || full <= constraints.maxWidth || tabCount == 0 || litIndex < 0) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val placeable = measurable.measure(Constraints.fixed(full, constraints.maxHeight))
        val slot = (full - rowPaddingPx * 2f) / tabCount
        val litMiddle = rowPaddingPx + (litIndex + 0.5f) * slot
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place((constraints.maxWidth / 2f - litMiddle).roundToInt(), 0)
        }
    }

// the capsule's row is laid out at least this wide and pinned left, so its words keep their size while the capsule grows
private fun Modifier.atLeastWidth(width: IntArray): Modifier = layout { measurable, constraints ->
    val wanted = width[0]
    if (wanted <= constraints.maxWidth || !constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val placeable = measurable.measure(Constraints.fixed(wanted, constraints.maxHeight))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
}

// how far a tab's picture drops as its word fades on a folding bar, so it lands in the middle like the orb's
private val FoldLabelShift = 6.dp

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
    val haptics = LocalMochyHaptics.current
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
                tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onDoubleTap, haptics, onTap)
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
    mover: BarMover?,
    slot: BarSlot,
    bar: SkinBar,
    active: ActiveBar,
    lit: Boolean,
    accent: Color,
    obscured: () -> Boolean,
    onTap: () -> Unit,
    onDoubleTap: (() -> Unit)?,
    onLongPress: (() -> Unit)? = null,
    hover: () -> Float = { 0f },
    fold: () -> Float = { 0f },
) {
    val viewConfiguration = LocalViewConfiguration.current
    val haptics = LocalMochyHaptics.current
    val interaction = remember { MutableInteractionSource() }
    val lastTap = remember { longArrayOf(0L) }
    val litness = animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "module_tab_lit")
    // lit or under the lens, whichever is more, read only while drawing
    val glow = { maxOf(litness.value, hover()) }
    val press = rememberOneShot(bar.press, trigger = null)
    val select = rememberOneShot(bar.select, trigger = lit.takeIf { it })
    val idle = rememberLoop(bar.idle, running = lit, obscured = obscured)
    val pose = remember { PoseSum() }
    val unlit = (slot.tab.color ?: bar.color)?.onChrome(accent, active.values) ?: Color.White.copy(alpha = UnlitAlpha)
    val shown = (slot.tab.active ?: bar.active)?.onChrome(accent, active.values) ?: Color.White
    val label = slot.tab.label ?: slot.screen?.let { stringResource(it.titleId) }
    val scope = rememberCoroutineScope()
    val firstLit = remember { booleanArrayOf(true) }
    LaunchedEffect(lit, mover) {
        if (lit && !firstLit[0]) mover?.play(BarEvent.Tab)
        firstLit[0] = false
    }
    val showLabel = label != null && (bar.labels == BarLabels.Always || (bar.labels == BarLabels.Selected && lit))
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .then(if (bar.idle != null && lit && !bar.overflow) Modifier.damageBoundary() else Modifier)
            .pressBounce(interaction, pressedScale = 0.88f)
            .combinedClickable(
                interactionSource = interaction,
                indication = RemoteFocus,
                onClick = {
                    press.play()
                    if (mover != null) scope.launch { mover.play(BarEvent.Tap) }
                    tabTapped(lastTap, viewConfiguration.doubleTapTimeoutMillis, onDoubleTap, haptics, onTap)
                },
                onLongClick = onLongPress?.let { longPress ->
                    {
                        haptics.play(HapticCue.LONG_PRESS)
                        longPress()
                    }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.offset(y = -slot.tab.raise).barMotion(mover).graphicsLayer {
                pose.reset()
                press.addTo(pose)
                select.addTo(pose)
                idle.addTo(pose)
                translationX = pose.x.dp.toPx()
                // folding, the picture drops into the middle where the orb shows it alone
                translationY = pose.y.dp.toPx() + (if (showLabel) fold() * FoldLabelShift.toPx() else 0f)
                scaleX = pose.scaleX
                scaleY = pose.scaleY
                rotationZ = pose.rotate
                alpha = pose.alpha.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin.Center
            },
        ) {
            val ground = slot.tab.fill
            if (ground == null) TabPicture(slot, bar, active, glow, unlit, shown, label) else {
                // a tab with a ground of its own reads as a button among the rest
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(slot.tab.corner?.let { ExactCornerShape(it) } ?: CircleShape)
                        .background(ground.onChrome(accent, active.values))
                        .padding(9.dp),
                ) { TabPicture(slot, bar, active, glow, unlit, shown, label) }
            }
            if (showLabel) {
                Spacer(Modifier.height(1.dp))
                // the word in both colours, the lit one fading over the other, so it can follow the lens without recomposing
                Box(contentAlignment = Alignment.Center, modifier = Modifier.graphicsLayer { alpha = (1f - fold() / 0.5f).coerceIn(0f, 1f) }) {
                    Text(
                        label,
                        color = unlit,
                        fontSize = bar.labelSize.sp,
                        lineHeight = (bar.labelSize + 1f).sp,
                        fontWeight = bar.labelWeight,
                        maxLines = 1,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.fading { 1f - glow() },
                    )
                    Text(
                        label,
                        color = shown,
                        fontSize = bar.labelSize.sp,
                        lineHeight = (bar.labelSize + 1f).sp,
                        fontWeight = bar.labelWeight,
                        maxLines = 1,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        modifier = Modifier.fading(glow),
                    )
                }
            }
        }
    }
}

// the unlit picture with the lit one fading in over it; mochy's own icons are always tinted, a module's only when the bar names colours
@Composable
private fun TabPicture(slot: BarSlot, bar: SkinBar, active: ActiveBar, lit: () -> Float, unlit: Color, shown: Color, label: String?) {
    val size = slot.tab.size ?: bar.iconSize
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
internal fun barBrush(bar: SkinBar, accent: Color, values: Map<String, String>): Brush {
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
    is BarTarget.Action -> iconForButton(target.kind)
    is BarTarget.Tab -> R.drawable.home_filled
}

// a tab that does something to the music where it stands
private fun runBarAction(kind: ButtonKind, connection: PlayerConnection?, back: () -> Unit, openPlayer: () -> Unit) {
    when (kind) {
        ButtonKind.PlayPause -> connection?.togglePlayPause()
        ButtonKind.Previous -> connection?.seekToPrevious()
        ButtonKind.Next -> connection?.seekToNext()
        ButtonKind.Like -> connection?.toggleLike()
        ButtonKind.Shuffle -> connection?.toggleShuffle()
        ButtonKind.Repeat -> connection?.toggleRepeat()
        ButtonKind.OpenPlayer -> openPlayer()
        ButtonKind.Back -> back()
        else -> Unit
    }
}

// a bar as wide as it asks, or as its tabs are; null fills the screen between its sides
private fun SkinBar.ownWidth(tabCount: Int, factor: Float): Dp? =
    (width ?: tabWidth?.let { it * tabCount + NavRowPadding * 2 })?.let { it * factor }

private fun SkinAlign.across(): Alignment = when (this) {
    SkinAlign.Start -> Alignment.TopStart
    SkinAlign.Center -> Alignment.TopCenter
    SkinAlign.End -> Alignment.TopEnd
}

// the tallest a bar can be and still fit the room mochy keeps for it
private const val UnlitAlpha = 0.7f
private val EmptyNavMetaFlow = kotlinx.coroutines.flow.MutableStateFlow<com.mochyy.mochymusic.models.MediaMetadata?>(null)
private val EmptyNavBoolFlow = kotlinx.coroutines.flow.MutableStateFlow(false)
