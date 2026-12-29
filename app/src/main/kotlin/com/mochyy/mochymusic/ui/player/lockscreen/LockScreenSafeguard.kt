package com.mochyy.mochymusic.ui.player.lockscreen

import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.ModuleStyle
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.player.styles.LocalModuleStyle
import com.mochyy.mochymusic.ui.player.styles.ModulePlayerStyle
import com.mochyy.mochymusic.ui.player.styles.StyleActions
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import kotlinx.coroutines.launch
import kotlin.math.abs

// host-owned safeguard layer around every lock screen player (especially custom modules):
// - intercepts Back immediately to exit
// - intercepts bottom-edge swipe-up on PointerEventPass.Initial so no module can swallow or trap exit gestures
// - draws an always-on-top subtle unlock/exit handle (and a top-end exit pill for custom modules) that modules can never cover or hide
@Composable
internal fun LockScreenSafeguardHost(
    isCustomModule: Boolean,
    onDismiss: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // hardware/gesture Back always escapes the lock screen immediately
    BackHandler(enabled = true, onBack = onDismiss)

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val dragOffsetY = remember { Animatable(0f) }
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val edgeZonePx = with(density) { (navBottom + 64.dp).toPx() }
    val dismissThresholdPx = with(density) { 84.dp.toPx() }
    // a module's exit button rests once nobody touches anything, and the next touch anywhere brings it back
    var touches by remember { mutableIntStateOf(0) }
    var exitShows by remember { mutableStateOf(true) }
    LaunchedEffect(touches) {
        exitShows = true
        delay(ExitRestsAfter)
        exitShows = false
    }
    val exitAlpha = animateFloatAsState(if (exitShows) 1f else 0f, tween(420), label = "lockExit")

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(edgeZonePx, dismissThresholdPx) {
                awaitEachGesture {
                    // Initial pass runs BEFORE any custom module child can consume touches
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touches++
                    val inBottomEdge = down.position.y >= (size.height - edgeZonePx)
                    if (!inBottomEdge) return@awaitEachGesture

                    var totalDx = 0f
                    var totalDy = 0f
                    var claiming = false

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break

                        val delta = change.positionChangeIgnoreConsumed()
                        totalDx += delta.x
                        totalDy += delta.y

                        if (!claiming && (-totalDy > touchSlop && abs(totalDy) > abs(totalDx))) {
                            claiming = true
                        }
                        if (claiming) {
                            change.consume()
                            val clamped = totalDy.coerceAtMost(0f)
                            scope.launch { dragOffsetY.snapTo(clamped) }
                        }
                    }

                    if (claiming) {
                        if (-dragOffsetY.value >= dismissThresholdPx) {
                            onUnlock()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 420f))
                            }
                        }
                    }
                }
            },
    ) {
        // the lock screen player content lifts and fades gently as the user swipes up from the bottom edge
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val lift = dragOffsetY.value.coerceAtMost(0f)
                    translationY = lift
                    val progress = (-lift / (dismissThresholdPx * 2.2f)).coerceIn(0f, 1f)
                    alpha = 1f - progress * 0.65f
                },
        ) {
            content()
        }

        // always-on-top subtle bottom chevron: tapping or swiping up always gets the user out
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(999f)
                .fillMaxWidth()
                .padding(bottom = navBottom + 6.dp)
                .height(32.dp)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onUnlock,
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.flagship_card_chevron),
                contentDescription = stringResource(R.string.ps_lock_exit),
                tint = Color.White.copy(alpha = 0.54f),
                modifier = Modifier
                    .width(22.dp)
                    .height(12.dp)
                    .graphicsLayer {
                        val lift = dragOffsetY.value.coerceAtMost(0f)
                        translationY = lift * 0.35f
                        val progress = (-lift / (dismissThresholdPx * 1.5f)).coerceIn(0f, 1f)
                        alpha = 1f - progress * 0.8f
                    },
            )
        }

        // a module can't cover this one, it's always on top in the corner
        if (isCustomModule) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .zIndex(1000f)
                    .padding(top = statusTop + 12.dp, end = 16.dp)
                    .graphicsLayer { alpha = exitAlpha.value }
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.46f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(50))
                    .clickable(enabled = exitShows, onClick = onDismiss)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.lock_open),
                    contentDescription = stringResource(R.string.ps_lock_exit),
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(R.string.ps_lock_exit),
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.9f),
                    ),
                )
            }
        }
    }
}

private const val ExitRestsAfter = 3_500L

// renders a custom module's lock screen player with lockScreen = true (menus, routes, links and settings disabled)
@Composable
internal fun ModuleLockScreenContent(
    style: ModuleStyle? = ActiveSkin.lockStyle,
    preview: Boolean = false,
    onExit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val resolved = style ?: ActiveSkin.lockStyle
    if (resolved == null) {
        // graceful safeguard fallback if the module was disabled or removed while locked
        FlagshipLockScreen(preview = preview, modifier = modifier)
        return
    }
    val safeActions = remember(onExit) {
        StyleActions(
            onOtherMenu = {},
            onEditPlayer = {},
            onClose = onExit,
        )
    }
    CompositionLocalProvider(LocalModuleStyle provides resolved) {
        ModulePlayerStyle(
            actions = safeActions,
            modifier = modifier.fillMaxSize(),
            preview = preview,
            lockScreen = true,
        )
    }
}
