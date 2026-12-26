// SubSettingsScaffold.kt

package com.mochyy.mochymusic.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.lerp as lerpDp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.search.rememberScrollCollapseProgress
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.lookLine
import kotlin.math.PI
import kotlin.math.sin
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.lookFill
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.stableStatusBars

private val SearchPillShape by squarable { RoundedCornerShape(50) }

private val PagePadding = 20.dp
private val BackButtonSize = 40.dp

private val HeaderTopPadding = 16.dp

private val BackButtonCenterY = HeaderTopPadding + BackButtonSize / 2

private val ExpandedTitleTop = HeaderTopPadding + BackButtonSize + 12.dp

private val ExpandedHeaderHeight = 118.dp

private const val CollapsedTitleScale = 0.62f

private const val TitleMorphMaxBlurPx = 26f

private val OverlayEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private val SearchBarHeight = 52.dp

@Composable
fun SubSettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    searchBar: (@Composable () -> Unit)? = null,
    /** the page this one sits under, written beside the back button ("‹ Audio Lab") */
    backLabel: String? = null,
    /** a small mark beside the title, like a beta tag; it fades as the title shrinks into the bar */
    titleBadge: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollState = rememberScrollState()
    val glassState = remember { GlassState() }
    val obscured = com.mochyy.mochymusic.LocalAppContentObscured.current

    val collapse = rememberScrollCollapseProgress(scrollState)
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val statusBarTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val totalHeaderHeight = statusBarTop + ExpandedHeaderHeight
    // a highlighted row lands a little under the collapsed header, where it's in plain view
    val settingsScroll = remember(scrollState, statusBarTop) {
        SettingsScroll(state = scrollState, clearTop = statusBarTop + HeaderTopPadding + BackButtonSize + 20.dp)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // keep capturing live while collapsed instead of freezing during scroll, and skip completely while uncollapsed at rest
                .glassRoot(glassState, isActive = { !obscured.value && collapse.value > 0.01f })
                .verticalScroll(scrollState)
                .padding(horizontal = PagePadding)
        ) {
            Spacer(modifier = Modifier.height(totalHeaderHeight))

            if (searchBar != null) {
                // reserves the pill's resting space in the normal flow, the pill itself is drawn as an overlay below so it can slide out over the header instead of being clipped by the scrolling column
                Spacer(modifier = Modifier.height(SearchBarHeight + 16.dp))
            }

            CompositionLocalProvider(LocalSettingsScroll provides settingsScroll) { content() }

            Spacer(modifier = Modifier.height(bottomInset.calculateBottomPadding() + 24.dp))
        }

        SubSettingsHeaderChrome(
            title = title,
            onBack = onBack,
            glassState = glassState,
            collapse = collapse,
            statusBarTop = statusBarTop,
            totalHeaderHeight = totalHeaderHeight,
            searchBar = searchBar,
            backLabel = backLabel,
            titleBadge = titleBadge,
        )
    }
}

// same collapsing header and glass chrome backed by LazyColumn so heavy settings pages only compose rows on screen
@Composable
fun LazySubSettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    searchBar: (@Composable () -> Unit)? = null,
    backLabel: String? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    val glassState = remember { GlassState() }
    val obscured = com.mochyy.mochymusic.LocalAppContentObscured.current
    val collapse = com.mochyy.mochymusic.ui.screens.search.rememberCollapseProgress(listState)
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val statusBarTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val totalHeaderHeight = statusBarTop + ExpandedHeaderHeight
    val settingsScroll = remember(listState, statusBarTop) {
        SettingsScroll(lazyState = listState, clearTop = statusBarTop + HeaderTopPadding + BackButtonSize + 20.dp)
    }

    Box(modifier = modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalSettingsScroll provides settingsScroll) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .glassRoot(glassState, isActive = { !obscured.value && collapse.value > 0.01f })
                    .padding(horizontal = PagePadding),
            ) {
                item(key = "__header_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(totalHeaderHeight))
                }
                if (searchBar != null) {
                    item(key = "__search_spacer", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(SearchBarHeight + 16.dp))
                    }
                }
                content()
                item(key = "__bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(bottomInset.calculateBottomPadding() + 24.dp))
                }
            }
        }

        SubSettingsHeaderChrome(
            title = title,
            onBack = onBack,
            glassState = glassState,
            collapse = collapse,
            statusBarTop = statusBarTop,
            totalHeaderHeight = totalHeaderHeight,
            searchBar = searchBar,
            backLabel = backLabel,
            titleBadge = titleBadge,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SubSettingsHeaderChrome(
    title: String,
    onBack: () -> Unit,
    glassState: GlassState,
    collapse: State<Float>,
    statusBarTop: Dp,
    totalHeaderHeight: Dp,
    searchBar: (@Composable () -> Unit)?,
    backLabel: String?,
    titleBadge: (@Composable () -> Unit)?,
) {
    val headerFoundationColor = Color.Black
    val bar = LookControls.settings?.bar
    val backSize = bar?.button ?: BackButtonSize
    // the look's small title size as a share of its big one, the way mochy's shrinks
    val collapsedScale = bar?.let { it.titleSize / it.largeSize } ?: CollapsedTitleScale
    var headerWidthPx by remember { mutableIntStateOf(0) }
    val obscured = com.mochyy.mochymusic.LocalAppContentObscured.current
    // only ever read in layout, draw or a snapshot flow, so the 900 ms morph doesn't recompose the scaffold every frame
    val collapseProgress by collapse
    var titleHeightPx by remember { mutableIntStateOf(0) }
    var searchOverlayVisible by remember { mutableStateOf(false) }

    val expandedBarX = PagePadding
    val expandedBarY = totalHeaderHeight
    val collapsedBarY = statusBarTop + HeaderTopPadding

    LaunchedEffect(collapse) {
        snapshotFlow { collapse.value < 0.5f }.collect { opened -> if (opened) searchOverlayVisible = false }
    }

        com.mochyy.mochymusic.ui.utils.OwnScope {
            val headerBlurVisible by remember { derivedStateOf { collapse.value > 0.01f } }
            if (headerBlurVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(totalHeaderHeight)
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = collapseProgress }
                ) {
                    ProgressiveGlassBackground(
                        state = glassState,
                        maxBlurRadius = { 40f },
                        foundationColor = headerFoundationColor.copy(alpha = 0.55f),
                        direction = BlurDirection.BottomToTop,
                        steps = 2,
                        obscured = { obscured.value },
                        modifier = Modifier.fillMaxSize()
                    )

                    val progressive = rememberProgressiveBlur()
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawWithCache {
                                val gradient = if (progressive) {
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.90f),
                                        0.20f to Color.Black.copy(alpha = 0.50f),
                                        0.45f to Color.Black.copy(alpha = 0.18f),
                                        0.75f to Color.Transparent,
                                    )
                                } else {
                                    SolidColor(Color.Black.copy(alpha = FlatBarScrimAlpha))
                                }
                                onDrawBehind { drawRect(brush = gradient) }
                            }
                    )
                }
            }
        }

        val haptics = LocalMochyHaptics.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeaderHeight)
                .align(Alignment.TopCenter)
                .padding(top = statusBarTop, start = PagePadding, end = PagePadding)
                .onSizeChanged { headerWidthPx = it.width }
        ) {
            Box(
                modifier = Modifier
                    .padding(top = BackButtonCenterY - backSize / 2)
                    .size(backSize)
                    .clip(CircleShape)
                    .then(
                        if (bar == null) Modifier.lookFill(Color(0xFF2C2C2E), CircleShape)
                        else Modifier.background(LookControls.color(bar.buttonFill)).lookLine(1.dp, bar.buttonBorder?.let { LookControls.color(it) }, CircleShape)
                    )
                    .clickable {
                        haptics.play(HapticCue.TAP)
                        onBack()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back_ios),
                    contentDescription = stringResource(R.string.back_content_desc),
                    tint = bar?.let { LookControls.color(it.buttonInk) } ?: LookTheme.ink ?: Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (backLabel != null) {
                // gives way to the title, which slides into this spot as the page collapses
                Text(
                    text = backLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(top = HeaderTopPadding, start = BackButtonSize + 10.dp)
                        .height(BackButtonSize)
                        .wrapContentHeight(Alignment.CenterVertically)
                        .graphicsLayer { alpha = (1f - collapseProgress * 2.5f).coerceIn(0f, 1f) }
                        .clickable {
                            haptics.play(HapticCue.TAP)
                            onBack()
                        }
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .onSizeChanged { titleHeightPx = it.height }
                    .graphicsLayer {

                        val p = collapseProgress

                        transformOrigin = TransformOrigin(0f, 0f)
                        val scale = lerp(1f, collapsedScale, p)
                        scaleX = scale
                        scaleY = scale

                        val collapsedTop =
                            BackButtonCenterY.toPx() - (titleHeightPx * collapsedScale) / 2f
                        val besideBack = (backSize + 14.dp).toPx()
                        // a long name still starts clear of the back button
                        val collapsedLeft = if (bar?.centred == true) maxOf(besideBack, (headerWidthPx - size.width * collapsedScale) / 2f) else besideBack
                        translationX = lerp(0f, collapsedLeft, p)
                        translationY = lerp(ExpandedTitleTop.toPx(), collapsedTop, p)

                        val blurPx = sin(p.coerceIn(0f, 1f) * PI.toFloat()) * TitleMorphMaxBlurPx
                        // decal is api 31 and the argument is read befor the blur cache can return early, so naming it outside this check threw nosuchfielderror on android 11 and older and every settings page crashed on opening, below 31 there's no blur either way
                        renderEffect = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                            BlurEffectCache.element(blurPx, android.graphics.Shader.TileMode.DECAL)
                        } else {
                            null
                        }
                    },
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge.let { if (bar == null) it else it.copy(fontSize = bar.largeSize.sp, lineHeight = (bar.largeSize * 1.2f).sp) },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (titleBadge != null) {
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.graphicsLayer { alpha = (1f - collapseProgress * 2.5f).coerceIn(0f, 1f) }) { titleBadge() }
                }
            }
        }

        if (searchBar != null) {
            com.mochyy.mochymusic.ui.utils.OwnScope {
            val iconTappable by remember { derivedStateOf { collapse.value > 0.6f } }

            // one element whose real layout size and position are animated, a true warp and not a scaled copy, the search field fades out as it shrinks and an icon fades in on top so they read as one shape deforming into a circle
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        // the page's own width, not the screen's: beside the settings list the screen-wide pill spilt over the list and the icon slot sat off the page
                        val pageWidth = constraints.maxWidth.toDp()
                        val expandedBarWidth = (pageWidth - PagePadding * 2).coerceAtLeast(BackButtonSize)
                        val collapsedBarX = (pageWidth - PagePadding - BackButtonSize).coerceAtLeast(0.dp)
                        val p = collapse.value
                        val width = lerpDp(expandedBarWidth, BackButtonSize, p).roundToPx().coerceAtLeast(0)
                        val height = lerpDp(SearchBarHeight, BackButtonSize, p).roundToPx().coerceAtLeast(0)
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(width, height) {
                            placeable.place(
                                lerpDp(expandedBarX, collapsedBarX, p).roundToPx(),
                                lerpDp(expandedBarY, collapsedBarY, p).roundToPx(),
                            )
                        }
                    }
                    .graphicsLayer {
                        // as round as the search field while open and a circle once folded, both are halves of their own height
                        shape = if (iconTappable) CircleShape else SearchPillShape
                        clip = true
                    }
                    .background(bar?.let { LookControls.color(it.buttonFill) } ?: LookTheme.cardFill(Color(0xFF2C2C2E)))
                    .then(LookTheme.border?.let { Modifier.border(it) } ?: Modifier)
            ) {
                if (!iconTappable && !searchOverlayVisible) {
                    // keep the inner text field at its full expanded width while the outer pill clips and warps so BasicTextField never re-measures text every frame
                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val expandedPx = if (constraints.maxWidth > 0) {
                                    val p = collapse.value
                                    val backPx = BackButtonSize.roundToPx()
                                    if (p < 0.95f) ((constraints.maxWidth - backPx * p) / (1f - p)).toInt().coerceAtLeast(constraints.maxWidth) else constraints.maxWidth
                                } else constraints.maxWidth
                                val placeable = measurable.measure(Constraints.fixed(expandedPx, SearchBarHeight.roundToPx()))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(0, (constraints.maxHeight - placeable.height) / 2)
                                }
                            }
                            .graphicsLayer { alpha = (1f - collapse.value / 0.6f).coerceIn(0f, 1f) }
                    ) {
                        searchBar()
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = ((collapse.value - 0.45f) / 0.55f).coerceIn(0f, 1f) }
                        .clip(CircleShape)
                        // only attach clickable once collapsed so the invisible circle doesn't swallow taps on the open search field
                        .then(
                            if (iconTappable) {
                                Modifier.clickable { searchOverlayVisible = !searchOverlayVisible }
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(if (searchOverlayVisible) R.drawable.close else R.drawable.search_outline),
                        contentDescription = stringResource(if (searchOverlayVisible) R.string.pc_hide_search else R.string.search),
                        tint = Color.White,
                        modifier = Modifier.size(if (searchOverlayVisible) 18.dp else 16.dp)
                    )
                }
            }
            }

            BackHandler(enabled = searchOverlayVisible) { searchOverlayVisible = false }

            AnimatedVisibility(
                visible = searchOverlayVisible,
                enter = fadeIn(MotionGroup.BARS.tween(260, easing = OverlayEasing)) +
                    slideInVertically(MotionGroup.BARS.tween(260, easing = OverlayEasing)) { -it / 2 },
                exit = fadeOut(MotionGroup.BARS.tween(180)) + slideOutVertically(MotionGroup.BARS.tween(180)) { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(
                        top = statusBarTop + HeaderTopPadding + BackButtonSize + 10.dp,
                        start = PagePadding,
                        end = PagePadding,
                    ),
            ) {
                searchBar()
            }
        }
}

@Composable
fun SubSettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(SearchPillShape)
                .then(LookControls.card?.let { Modifier.background(it) } ?: Modifier.lookFill(Color(0xFF1C1C1E), SearchPillShape))
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = com.mochyy.mochymusic.ui.theme.InterFontFamily,
                    fontSize = 16.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                modifier = Modifier.weight(1f),
                decorationBox = { innerTextField ->
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_search_placeholder),
                            fontFamily = com.mochyy.mochymusic.ui.theme.InterFontFamily,
                            fontSize = 16.sp,
                            color = Color.White.copy(alpha = 0.5f)
                        )
                    }
                    innerTextField()
                }
            )

            if (query.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { onQueryChange("") }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.settings_clear_search),
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
