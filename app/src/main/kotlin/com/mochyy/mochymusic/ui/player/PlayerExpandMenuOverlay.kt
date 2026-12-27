package com.mochyy.mochymusic.ui.player

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.PlayerHorizontalPadding
import com.mochyy.mochymusic.ui.component.BlurEffectCache
import com.mochyy.mochymusic.ui.component.ShuffleHoldMenu
import com.mochyy.mochymusic.ui.component.LocalBackdropTint
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.models.TransportState
import com.mochyy.mochymusic.ui.player.studio.PlayerMenuAction
import com.mochyy.mochymusic.ui.player.studio.PlayerMenuLayout
import com.mochyy.mochymusic.ui.player.styles.ChevronMenuDim
import com.mochyy.mochymusic.ui.utils.MochyMotion
import com.mochyy.mochymusic.ui.utils.OwnScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val MenuItemBlurRoom = 20.dp

// expand each item layer slightly so blur edges fade naturally without clamping lines
private fun Modifier.blurBleedRoom(room: Dp): Modifier =
    layout { measurable, constraints ->
        val pad = room.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = 2 * pad, vertical = 2 * pad))
        val width = constraints.constrainWidth(placeable.width - 2 * pad)
        val height = constraints.constrainHeight(placeable.height - 2 * pad)
        layout(width, height) { placeable.place(-pad, -pad) }
    }

// standalone chevron menu overlay so opening or toggling items never recomposes the player sheet
@Composable
internal fun ExpandMenuOverlay(
    visible: () -> Boolean,
    onDismiss: () -> Unit,
    menuLayout: PlayerMenuLayout,
    isTurntable: Boolean,
    styleCanTurn: Boolean,
    videoShowing: () -> Boolean,
    isActive: (PlayerMenuAction) -> Boolean,
    onAction: (PlayerMenuAction) -> Unit,
    transportState: State<TransportState>,
    getChevronRect: () -> Rect?,
    screenWidth: Dp,
    screenHeight: Dp,
    controlsDrawShift: Dp,
    modifier: Modifier = Modifier,
    // the row's own tint, so the chevron looks the same as it changes hands
    chevronTint: (() -> Float)? = null,
) {
    val isVisible = visible()
    var isRendered by remember { mutableStateOf(false) }

    if (!isVisible && !isRendered) return

    val showingVideo = videoShowing()
    val slots = remember(menuLayout.slots, isTurntable, styleCanTurn, showingVideo) {
        val base = if (isTurntable) {
            listOf(PlayerMenuAction.SHUFFLE, PlayerMenuAction.REPEAT)
                .filterNot { it in menuLayout.slots } + menuLayout.slots
        } else {
            menuLayout.slots
        }
        val fullVideo = PlayerMenuAction.FULL_VIDEO
        val withVideo = if (showingVideo && fullVideo !in base) listOf(fullVideo) + base else base
        if (isTurntable && styleCanTurn) withVideo + PlayerMenuAction.ROTATE else withVideo
    }
    val menuLabels = slots.map { stringResource(it.labelRes) }
    val menuItems = remember(slots, menuLabels) {
        slots.mapIndexed { i, action -> menuLabels[i] to action.icon }
    }

    val density = LocalDensity.current
    val itemProgress = remember(menuItems.size) { List(menuItems.size) { Animatable(0f) } }
    val bgAlpha = remember { Animatable(0f) }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            isRendered = true
            launch {
                bgAlpha.animateTo(
                    targetValue = ChevronMenuDim,
                    animationSpec = MotionGroup.SHEETS.tween(durationMillis = 350, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
                )
            }
            itemProgress.forEachIndexed { index, anim ->
                launch {
                    delay((menuItems.size - 1 - index) * 40L)
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = MotionGroup.SHEETS.spring(dampingRatio = 0.76f, stiffness = 260f),
                    )
                }
            }
        } else if (isRendered) {
            val bgJob = launch {
                bgAlpha.animateTo(targetValue = 0f, animationSpec = MochyMotion.NavFade)
            }
            val itemsJob = launch {
                val exitJobs = itemProgress.mapIndexed { index, anim ->
                    launch {
                        delay(index * 20L)
                        anim.animateTo(
                            targetValue = 0f,
                            animationSpec = MotionGroup.SHEETS.spring(dampingRatio = 1f, stiffness = 380f),
                        )
                    }
                }
                exitJobs.forEach { it.join() }
            }
            bgJob.join()
            itemsJob.join()
            isRendered = false
        }
    }

    if (!isRendered) return

    val repeatMode = transportState.value.repeatMode
    val chevronRect = getChevronRect()
    val chevronBottomDp = if (chevronRect != null) {
        val screenHeightPx = with(density) { screenHeight.toPx() }
        val bottomPx = (screenHeightPx - chevronRect.bottom).coerceAtLeast(0f)
        with(density) { bottomPx.toDp() }
    } else {
        ((screenHeight * 0.19f) + 93.dp - controlsDrawShift).coerceAtLeast(0.dp)
    }

    val menuBottomDp = if (chevronRect != null) {
        val screenHeightPx = with(density) { screenHeight.toPx() }
        val topPx = (screenHeightPx - chevronRect.top).coerceAtLeast(0f)
        with(density) { (topPx + 14.dp.toPx()).toDp() }
    } else {
        chevronBottomDp + 48.dp
    }

    val fromLeft = chevronRect != null && chevronRect.center.x < with(density) { screenWidth.toPx() } / 2f
    val chevronStartDp = with(density) { (chevronRect?.left ?: 0f).coerceAtLeast(0f).toDp() }
    val chevronSizeDp = with(density) { (chevronRect?.width ?: 0f).toDp() }.coerceAtLeast(34.dp)

    val chevronEndDp = if (chevronRect != null) {
        val screenWidthPx = with(density) { screenWidth.toPx() }
        with(density) { (screenWidthPx - chevronRect.right).coerceAtLeast(0f).toDp() }
    } else {
        PlayerHorizontalPadding
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = bgAlpha.value) }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDismiss() })
            },
    ) {
        Column(
            modifier = modifier
                .then(
                    if (fromLeft) {
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = chevronStartDp + (chevronSizeDp - 34.dp) / 2, bottom = menuBottomDp)
                    } else {
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = chevronEndDp, bottom = menuBottomDp)
                    },
                )
                .then(
                    if ((34.dp + MenuItemBlurRoom * 2 + 16.dp) * menuItems.size > screenHeight - menuBottomDp) {
                        Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true)
                    } else {
                        Modifier
                    },
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = if (fromLeft) Alignment.Start else Alignment.End,
        ) {
            menuItems.forEachIndexed { index, item ->
                val itemAnim = itemProgress[index]
                OwnScope {
                    val itemShown by remember(itemAnim) { derivedStateOf { itemAnim.value > 0.005f } }
                    if (itemShown) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .blurBleedRoom(MenuItemBlurRoom)
                                .graphicsLayer {
                                    val progress = itemAnim.value.coerceIn(0f, 1.25f)
                                    alpha = progress.coerceIn(0f, 1f)
                                    translationY = (1f - progress) * 55f
                                    val scale = (0.7f + 0.3f * progress).coerceAtLeast(0.01f)
                                    scaleX = scale
                                    scaleY = scale
                                    val blurPx = (1f - progress.coerceIn(0f, 1f)) * 20f
                                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        BlurEffectCache.element(blurPx, android.graphics.Shader.TileMode.DECAL)
                                    } else {
                                        null
                                    }
                                }
                                .padding(MenuItemBlurRoom),
                        ) {
                            val action = slots[index]
                            val isToggled = isActive(action)
                            val labelText = when {
                                action == PlayerMenuAction.DOWNLOAD && isToggled ->
                                    stringResource(R.string.player_menu_delete_download)
                                action == PlayerMenuAction.ROTATE && isToggled ->
                                    stringResource(R.string.player_turn_upright)
                                else -> item.first
                            }
                            val label: @Composable () -> Unit = {
                                Text(
                                    text = labelText,
                                    style = chevronMenuLabelStyle(Color.White, 14.sp),
                                    modifier = Modifier.padding(
                                        start = if (fromLeft) 4.dp else 0.dp,
                                        end = if (fromLeft) 0.dp else 4.dp,
                                    ),
                                )
                            }

                            val iconTint = if (isToggled) Color.White else Color.White.copy(alpha = 0.85f)
                            val containerColor = if (isToggled) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.16f)

                            if (!fromLeft) label()
                            ShuffleHoldMenu(enabled = action == PlayerMenuAction.SHUFFLE) {
                                PressScaleActionButton(
                                    icon = item.second,
                                    tint = iconTint,
                                    containerColor = containerColor,
                                    hasShadow = false,
                                    badgeText = if (action == PlayerMenuAction.REPEAT && repeatMode == Player.REPEAT_MODE_ONE) "1" else null,
                                    onClick = {
                                        when (action) {
                                            PlayerMenuAction.REPEAT,
                                            PlayerMenuAction.SHUFFLE,
                                            PlayerMenuAction.LIKE -> onAction(action)
                                            else -> {
                                                onDismiss()
                                                onAction(action)
                                            }
                                        }
                                    },
                                )
                            }
                            if (fromLeft) label()
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier.then(
                if (fromLeft) {
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = chevronStartDp, bottom = chevronBottomDp)
                } else {
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = chevronEndDp, bottom = chevronBottomDp)
                },
            ),
        ) {
            CompositionLocalProvider(LocalBackdropTint provides chevronTint) {
                OverlayChevron(
                    open = isVisible,
                    onClick = onDismiss,
                    size = if (fromLeft) chevronSizeDp else 34.dp,
                )
            }
        }
    }
}

@Composable
private fun OverlayChevron(open: Boolean, onClick: () -> Unit, size: Dp) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        label = "overlayChevronRot",
        animationSpec = MotionGroup.SHEETS.spring(dampingRatio = 0.78f, stiffness = 320f),
    )
    val chevronScale by animateFloatAsState(
        targetValue = if (open) 0.86f else 1f,
        label = "overlayChevronScale",
        animationSpec = MotionGroup.SHEETS.spring(dampingRatio = 0.78f, stiffness = 320f),
    )
    val overlayChevronBgColor by animateColorAsState(
        targetValue = if (open) Color.White.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.15f),
        label = "overlayChevronBgColor",
        animationSpec = MotionGroup.SHEETS.tween(durationMillis = 280, easing = FastOutSlowInEasing),
    )
    val overlayChevronTint by animateColorAsState(
        targetValue = if (open) Color.White else Color.White.copy(alpha = 0.90f),
        label = "overlayChevronTint",
        animationSpec = MotionGroup.SHEETS.tween(durationMillis = 280, easing = FastOutSlowInEasing),
    )
    PressScaleActionButton(
        icon = R.drawable.expand_less,
        tint = overlayChevronTint,
        containerColor = overlayChevronBgColor,
        onClick = onClick,
        hasShadow = false,
        size = size,
        modifier = Modifier.graphicsLayer {
            rotationZ = chevronRotation
            scaleX = chevronScale
            scaleY = chevronScale
        },
    )
}
