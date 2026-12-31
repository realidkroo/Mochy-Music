// BottomSheet.kt

package com.mochyy.mochymusic.ui.component
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec

import androidx.compose.foundation.gestures.detectTapGestures

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.runtime.compositionLocalOf

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.mochyy.mochymusic.LocalPlayerConnection
import androidx.compose.ui.unit.IntOffset
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.spring
import androidx.compose.animation.core.spring as exactSpring
import com.mochyy.mochymusic.ui.theme.rounded
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.constants.NavigationBarAnimationSpec
import com.mochyy.mochymusic.ui.motion.MotionCurves
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.glitchJitterDp
import com.mochyy.mochymusic.ui.theme.lookFade
import com.mochyy.mochymusic.ui.theme.stepProgress
import com.mochyy.mochymusic.ui.theme.squarable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.pow

private val PlayerSheetAnimationSpec get() = com.mochyy.mochymusic.ui.utils.MochyMotion.PlayerSheetDp

// how far past the touch slop a drag has to go, summed over the whole drag, before the sheet opens or closes for it
private val SheetSwipeCommit = 8.dp

// a quick flick down that ended before the sheet was taken still closes it, past this speed and travel
private val SheetCloseFlick = 900.dp
private val SheetCloseFlickTravel = 12.dp

// let go of the held sheet faster than this and it goes the way the finger went, whatever the distance
private val SheetReleaseSpeed = 300.dp

// let go slower, and it closes once it was pulled this far down, as one swipe always has; less springs back open
private val SheetCloseTravel = 36.dp

// the mini player let go of slowly opens once it was pulled this far up; less drops back into the mini player
private val SheetOpenTravel = 36.dp

// how quickly a sheet let go of still settles, the player curve's own pace; a faster finger raises it
private val SettleOmega get() = kotlin.math.sqrt(MotionCurves[MotionGroup.PLAYER].stiffness)
private const val MaxSettleOmega = 42f

// how far the mini player has to be pulled down over the drag before it's dismissed, which stops playback and clears the queue
private val MiniPlayerDismissCommit = 48.dp

private val PlayerSheetHorizontalAnimationSpec by curved(MotionGroup.TAPS) {
    spring<Float>(
        dampingRatio = 0.90f,
        stiffness = 320f
    )
}

/** How far the mini player tilts and shrinks under a press. */
private const val PillMaxTilt = 6f
private const val PillPressedScale = 0.97f

/** A press only tilts the sheet this close to collapsed: the mini player itself. */
private const val PillPressMaxProgress = 0.02f

/** The progress the mini player's hairline outline and shadow are gone by. */
private const val PillEdgeFadeEnd = 0.08f

/** The collapsed sheet, the mini player: its corners; how tall it is and how far in from each side are the MiniPillFrame's. */
private val PillCornerRadius = 20.dp
/** the sheet's corner on its way from the pill to the open player */
internal fun sheetPillCorner(progress: Float): Dp =
    androidx.compose.ui.unit.lerp(PillCornerRadius.rounded(), 0.dp, progress.coerceIn(0f, 1f))

private val PillShape by squarable { RoundedCornerShape(PillCornerRadius) }

private val PillTiltSpring by curved(MotionGroup.TAPS) {
    spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 420f,
    )
}

/** The mini player's press: how far in (0 to 1), and where it landed, -1 to 1 across the sheet. */
@Stable
private class PillPress {
    val amount = Animatable(0f)

    // Plain fields: set before each press animates, and read in the layer that animation redraws.
    var normalizedX = 0f
    var normalizedY = 0f
}

// immutable clip shape so Compose graphicsLayer always invalidates its RenderNode outline whenever sheet progress changes
@androidx.compose.runtime.Immutable
private data class SheetClipShape(
    val left: Float,
    val right: Float,
    val visibleHeight: Float,
    val cr: Float,
) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline = androidx.compose.ui.graphics.Outline.Rounded(
        androidx.compose.ui.geometry.RoundRect(
            left = left,
            top = 0f,
            right = size.width - right,
            bottom = visibleHeight,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cr, cr),
        )
    )
}

private class SheetClipShapeCache {
    private var cached = SheetClipShape(0f, 0f, 0f, 0f)

    fun get(left: Float, right: Float, visibleHeight: Float, cr: Float): SheetClipShape {
        val cur = cached
        if (kotlin.math.abs(cur.left - left) < 0.01f &&
            kotlin.math.abs(cur.right - right) < 0.01f &&
            kotlin.math.abs(cur.visibleHeight - visibleHeight) < 0.01f &&
            kotlin.math.abs(cur.cr - cr) < 0.01f
        ) {
            return cur
        }
        return SheetClipShape(left, right, visibleHeight, cr).also { cached = it }
    }
}

/** Where the pill sheet sits, and its tilt under a press. The sheet and its shadow share this. */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.placeSheet(state: BottomSheetState, pillPress: PillPress, pillHeight: Dp) {
    translationY = (state.expandedBound - state.value).toPx()
    translationX = state.horizontalOffset

    val t = pillPress.amount.value
    if (t > 0f) {
        val s = 1f - (1f - PillPressedScale) * t
        scaleX = s
        scaleY = s
        rotationX = -pillPress.normalizedY * PillMaxTilt * t
        rotationY = pillPress.normalizedX * PillMaxTilt * t
        cameraDistance = size.width * 3f
        // about the pill's centre
        transformOrigin = TransformOrigin(
            0.5f,
            if (size.height > 0f) (pillHeight / 2).toPx() / size.height else 0f,
        )
    }
}

@Composable
fun BottomSheet(
    state: BottomSheetState,
    modifier: Modifier = Modifier,
    /** Added to [modifier] only while the sheet sits fully open (pill transition only). */
    expandedModifier: Modifier = Modifier,
    background: (@Composable BoxScope.() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    collapsedContent: @Composable BoxScope.() -> Unit,
    isExpandable: Boolean = true,
    isPillTransition: Boolean = false,
    pureBlack: Boolean = false,
    /** Offered vertical swipes on the fully expanded sheet first (pill transition only). */
    expandedSwipe: ExpandedSwipe? = null,
    // takes sideways swipes on the collapsed sheet instead of the sheet sliding them itself, pill transition only
    collapsedSwipe: CollapsedSwipe? = null,
    // told when a finger comes down anywhere on the sheet and wehn the last one lifts, whatever takes the touch, pill transition only
    onTouchActivity: ((touching: Boolean) -> Unit)? = null,
    // false while what's on the open sheet handles every swipe itself; the sheet then leaves them all alone
    dragsWhenOpen: () -> Boolean = { true },
    sharedContent: @Composable (BoxScope.() -> Unit)? = null,
    // where in the open the content starts showing and how long it takes; a player that rides up with the sheet shows almost at once
    contentRevealFrom: Float = 0.15f,
    contentRevealOver: Float = 0.25f,
    // for content that's only words and buttons over the background: each fades on its own, one buffer for the lot is a second full screen painted on every frame of the open
    contentFadesInPieces: Boolean = false,
    // what travels from the mini player to the open one, over both and outside the content's fade, pill transition only
    travellingContent: @Composable (BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val haptics = LocalMochyHaptics.current
    LaunchedEffect(state, haptics) {
        var prevExpanded = state.isExpandedOrExpanding
        var prevDismissed = state.isDismissed
        snapshotFlow { state.isExpandedOrExpanding to state.isDismissed }.collect { (exp, dis) ->
            if (exp && !prevExpanded) {
                haptics.play(HapticCue.SHEET_OPEN)
            } else if ((!exp && prevExpanded) || (dis && !prevDismissed)) {
                haptics.play(HapticCue.SHEET_CLOSE)
            }
            prevExpanded = exp
            prevDismissed = dis
        }
    }
    val currentDragsWhenOpen by androidx.compose.runtime.rememberUpdatedState(dragsWhenOpen)
    val currentSwipe by androidx.compose.runtime.rememberUpdatedState(expandedSwipe)
    val currentSideSwipe by androidx.compose.runtime.rememberUpdatedState(collapsedSwipe)
    val currentOnTouchActivity by androidx.compose.runtime.rememberUpdatedState(onTouchActivity)
    val (swipeUpFollows) = com.mochyy.mochymusic.utils.rememberPreference(
        com.mochyy.mochymusic.constants.PlayerSwipeUpFollowsKey,
        defaultValue = true,
    )
    val currentSwipeUpFollows by androidx.compose.runtime.rememberUpdatedState(swipeUpFollows)

    if (!isPillTransition && background != null) {
        Box(
            modifier = modifier
                .graphicsLayer {

                    alpha = (1.4f * (state.progress.coerceAtLeast(0.1f) - 0.1f).pow(0.5f)).coerceIn(0f, 1f)
                }
                .fillMaxSize(),
            content = background
        )
    }
        if (!isPillTransition) {
            val sheetCornerShape = remember(LookShapes.roundness) { RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) }
            // Latches once the sheet has been opened, so later drags reuse the composed content.
            var contentEverShown by remember { mutableStateOf(false) }

            Box(
                modifier = modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val y = (state.expandedBound - state.value).toPx().coerceAtLeast(0f)
                        if (LookTheme.flickerMotion && state.progress > 0.01f && state.progress < 0.99f) {
                            val q = stepProgress(state.progress, 300)
                            translationY = 0f
                            translationX = glitchJitterDp(q).dp.toPx()
                            scaleY = com.mochyy.mochymusic.ui.theme.glitchScaleY(q)
                            alpha = com.mochyy.mochymusic.ui.theme.flickerOf(q)
                        } else {
                            translationY = y
                        }
                        // pre built shapes because this block runs every frame of the drag and a new rounded shape each time is churn
                        shape = if (!state.isExpanded) sheetCornerShape else RectangleShape
                        clip = true
                    }
                    .pointerInput(state, isExpandable) {
                        if (!isExpandable) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onVerticalDrag = { change, dragAmount ->
                                velocityTracker.addPointerInputChange(change)
                                if (dragAmount < -3f && state.isCollapsed) {
                                    state.expandSoft()
                                    change.consume()
                                } else if (dragAmount > 3f && state.isExpanded) {
                                    state.collapseSoft()
                                    change.consume()
                                } else if (dragAmount > 3f && state.isCollapsed && onDismiss != null) {
                                    state.dismiss()
                                    onDismiss.invoke()
                                    change.consume()
                                }
                            },
                            onDragCancel = {
                                velocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                velocityTracker.resetTracking()
                            }
                        )
                    }
            ) {
                if (!state.isCollapsed && !state.isDismissed) {
                    BackHandler {
                        if (state.backInterceptor?.invoke() != true) state.collapseSoft()
                    }
                }

                // composing the sheet content is expensive and gating it on not collapsed built the whole player the instant a drag started, so once shown keep it composed and let alpha hide it
                if (!state.isCollapsed && !contentEverShown) {
                    SideEffect { contentEverShown = true }
                }
                if (contentEverShown || !state.isCollapsed) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = ((state.progress - contentRevealFrom) / contentRevealOver).coerceIn(0f, 1f)
                                alpha = lookFade(p)
                                if (LookTheme.glitchMotion && p > 0f && p < 1f) {
                                    translationX = glitchJitterDp(stepProgress(p, 260)).dp.toPx()
                                }
                            },
                        content = content
                    )
                }

                if (!state.isExpanded && (onDismiss == null || !state.isDismissed)) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = 1f - (state.progress * 4).coerceAtMost(1f)
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = RemoteFocus,
                                onClick = { if (isExpandable) state.expandSoft() },
                            )
                            .fillMaxWidth()
                            .height(state.collapsedBound),
                        content = collapsedContent,
                    )
                }

                if (sharedContent != null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        content = sharedContent
                    )
                }
            }
        } else {

            val playerConnection = LocalPlayerConnection.current

            val coroutineScope = rememberCoroutineScope()
            val animationSpec = remember {
                PlayerSheetHorizontalAnimationSpec
            }
            var dragStartTime by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
            var totalHorizontalDrag by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

            val sheetCoordinates = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }

            // where the mini player sits across the screen, and whether the wide bar's glass already lies under it
            val pillFrame = LocalMiniPillFrame.current
            // a look's glass that draws its own edge leaves mochy's hairline and shadow off the mini player
            val moduleGlass = rememberChromeModuleGlass()
            val currentPillFrame by androidx.compose.runtime.rememberUpdatedState(pillFrame)
            // in the wide bar the pill is a stadium like the bar round it, so it lifts out of it cleanly
            val pillCorner = if (pillFrame.merged) LookShapes.pill(pillFrame.height) else PillCornerRadius.rounded()

            val sheetClipCache = remember { SheetClipShapeCache() }

            // pressing the mini player tilts it toward the finger, in the sheet's own layer so the clip tilts with it and kept through the open so the tilt eases out instead of snapping flat
            val pillPress = remember { PillPress() }
            val pillLamp = rememberFingerLamp()

            SheetExpandedHost(
                state = state,
                modifier = modifier,
                expandedModifier = expandedModifier,
            ) {

                // the mini player's faint shadow, a layer of its own placed and tilted like the sheet because the sheet's clip would cut it off, it stays the pill's size
                if (!pillFrame.merged && moduleGlass?.shadow != false) PillShadow(state, pillPress, pillFrame)

                Box(
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(state.expandedBound)
                        .graphicsLayer {
                            val p = state.progress.coerceIn(0f, 1f)
                            shape = sheetClipCache.get(
                                left = androidx.compose.ui.unit.lerp(pillFrame.start, 0.dp, p).toPx(),
                                right = androidx.compose.ui.unit.lerp(pillFrame.end, 0.dp, p).toPx(),
                                visibleHeight = androidx.compose.ui.unit.lerp(currentPillFrame.height, state.expandedBound, p).toPx(),
                                cr = androidx.compose.ui.unit.lerp(pillCorner, 0.dp, p).toPx(),
                            )
                            clip = true
                            placeSheet(state, pillPress, currentPillFrame.height)
                        }
                        .pointerInput(state, isExpandable) {
                            if (!isExpandable) return@pointerInput
                            // a tap on the collapsed sheet opens it, when open a touch is left alone so the player's background hold can tell it from a button's
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                if (state.isExpandedOrExpanding || state.isDismissed || state.progress > 0.35f) return@awaitEachGesture
                                down.consume()
                                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                                up.consume()
                                if (!state.isExpandedOrExpanding && !state.isDismissed) coroutineScope.launch { state.expandSoft() }
                            }
                        }
                        // where the sheet's coordinates are so a drag's start can go to the swipe handler in root coordinates, stored not state since it's only read when a drag starts
                        .onPlaced { sheetCoordinates[0] = it }
                        // any touch on the sheet for whoever wants to know it's in use, watched like the press tilt so it takes nothing from anyone
                        .then(
                            if (onTouchActivity == null) Modifier else Modifier.pointerInput(Unit) {
                                awaitPointerEventScope {
                                    var touching = false
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val now = event.changes.any { it.pressed }
                                        if (now != touching) {
                                            touching = now
                                            currentOnTouchActivity?.invoke(now)
                                        }
                                    }
                                }
                            }
                        )
                        .carriesLamp(pillLamp) { isExpandable && state.progress < PillPressMaxProgress }
                        // the press tilt is watched in the initial pass and never consumed, so the tap and drags below still get every touch
                        .pointerInput(state, isExpandable) {
                            // A press cut off by this restarting must not leave the sheet tilted.
                            if (pillPress.amount.targetValue != 0f) {
                                coroutineScope.launch { pillPress.amount.animateTo(0f, PillTiltSpring) }
                            }
                            if (!isExpandable) return@pointerInput
                            awaitPointerEventScope {
                                while (true) {
                                    val down = awaitPointerEvent(PointerEventPass.Initial)
                                        .changes.firstOrNull { it.changedToDownIgnoreConsumed() } ?: continue
                                    // in the wide bar the glass round it holds still, so the mini player alone doesn't tilt
                                    if (state.progress >= PillPressMaxProgress || currentPillFrame.merged) continue
                                    if (size.width > 0 && size.height > 0) {
                                        pillPress.normalizedX = ((down.position.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                                        pillPress.normalizedY = ((down.position.y / size.height) * 2f - 1f).coerceIn(-1f, 1f)
                                    }
                                    coroutineScope.launch { pillPress.amount.animateTo(1f, PillTiltSpring) }
                                    // let go when the finger lifts or as soon as the sheet leaves the pill under a drag
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        if (event.changes.none { it.pressed } || state.progress >= PillPressMaxProgress) break
                                    }
                                    coroutineScope.launch { pillPress.amount.animateTo(0f, PillTiltSpring) }
                                }
                            }
                        }
                        .pointerInput(state, isExpandable) {
                            if (!isExpandable) return@pointerInput
                            val velocityTracker = VelocityTracker()
                            // set once a swipe on the expanded sheet has been handed over, from then on the whole drag in both directions goes to that handler
                            var swipe: ExpandedSwipe? = null
                            // Where the drag began, in root coordinates.
                            var swipeStart = Offset.Zero
                            // the whole drag so far, single moves used to have to pass 2px and a 120hz screen splits a steady swipe into moves too small, so the player wouldn't swipe closed
                            var dragSum = Offset.Zero
                            val commitPx = SheetSwipeCommit.toPx()
                            val flickPx = SheetCloseFlick.toPx()
                            val releaseSpeedPx = SheetReleaseSpeed.toPx()
                            val closeTravelPx = SheetCloseTravel.toPx()
                            val pxPerDp = 1.dp.toPx()
                            // whether a held sheet let go of now closes: quick enough down, or far enough down and not flicked back up
                            fun closes(velocityY: Float, travelled: Float): Boolean = when {
                                velocityY > releaseSpeedPx -> true
                                velocityY < -releaseSpeedPx -> false
                                else -> travelled > closeTravelPx
                            }
                            val openTravelPx = SheetOpenTravel.toPx()
                            // the same for a mini player pulled up: quick enough up, or far enough up and not flicked back down
                            fun opens(velocityY: Float, travelled: Float): Boolean = when {
                                velocityY < -releaseSpeedPx -> true
                                velocityY > releaseSpeedPx -> false
                                else -> -travelled > openTravelPx
                            }
                            // the held sheet came up from the mini player, so letting go decides whether it opens
                            var heldFromMini = false
                            fun closesOnRelease(velocityY: Float, travelled: Float): Boolean =
                                if (heldFromMini) !opens(velocityY, travelled) else closes(velocityY, travelled)
                            val flickTravelPx = SheetCloseFlickTravel.toPx()
                            val dismissPx = MiniPlayerDismissCommit.toPx()
                            // whether this drag began on the open player or one all but settled open, since the open spring's tail runs on for a second after it looks up
                            var startedOpen = false
                            // The sheet was sent on its way by this drag: once is enough.
                            var acted = false
                            // A sideways swipe on the mini player handed to [collapsedSwipe].
                            var sideSwipe: CollapsedSwipe? = null
                            // the open player is under the finger, following it down (and back up) until it lets go
                            var holding = false

                            detectSheetDrag(
                                // the sideways video mode reads to us turned a quarter: its scrolls look like swipes, so it gets them all
                                enabled = { state.progress <= 0.5f || currentDragsWhenOpen() },
                                // open, the lists and sliders inside get the first word: a slanted scroll is theirs
                                slopScale = { if (state.progress > 0.5f) OpenSheetSlopScale else 1f },
                                onDragStart = { start ->
                                    dragStartTime = System.currentTimeMillis()
                                    totalHorizontalDrag = 0f
                                    velocityTracker.resetTracking()
                                    swipe = null
                                    sideSwipe = null
                                    dragSum = Offset.Zero
                                    acted = false
                                    holding = false
                                    // by how open it looks, a sheet showing open whose anchor says otherwise after a cut short animation still swipes closed
                                    startedOpen = state.isExpanded || state.progress > 0.9f || state.isExpandedOrExpanding
                                    val coordinates = sheetCoordinates[0]
                                    swipeStart = if (coordinates != null && coordinates.isAttached) {
                                        coordinates.localToRoot(start)
                                    } else {
                                        start
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    velocityTracker.addPointerInputChange(change)
                                    dragSum += dragAmount
                                    if (holding) {
                                        state.dragHeld(dragAmount.y, pxPerDp)
                                        change.consume()
                                        return@detectSheetDrag
                                    }
                                    val vertical = abs(dragSum.y) > abs(dragSum.x)
                                    val pulledUp = vertical && dragSum.y < -commitPx
                                    val pulledDown = vertical && dragSum.y > commitPx

                                    val claimed = swipe ?: currentSwipe?.takeIf { handler ->
                                        state.isExpanded && handler.onStart(swipeStart, dragAmount)
                                    }?.also { swipe = it }

                                    if (claimed != null) {
                                        claimed.onDrag(dragAmount.y)
                                        change.consume()
                                    } else if (sideSwipe != null) {
                                        totalHorizontalDrag += dragAmount.x
                                        sideSwipe?.onDrag(totalHorizontalDrag, size.width.toFloat())
                                        change.consume()
                                    } else if (kotlin.math.abs(dragAmount.x) > kotlin.math.abs(dragAmount.y) && state.isCollapsed) {
                                        totalHorizontalDrag += dragAmount.x
                                        val handler = currentSideSwipe
                                        if (handler != null) {
                                            sideSwipe = handler
                                            handler.onStart()
                                            handler.onDrag(totalHorizontalDrag, size.width.toFloat())
                                            change.consume()
                                            return@detectSheetDrag
                                        }
                                        val resistance = 1f - (kotlin.math.abs(state.horizontalOffset) / (size.width / 2f)).coerceIn(0f, 0.8f)
                                        state.horizontalOffset += dragAmount.x * resistance
                                    } else {
                                        if ((dragAmount.y < -2f || pulledUp) && !state.isExpandedOrExpanding && !state.isDismissed && state.progress < 0.5f) {
                                            if (currentSwipeUpFollows) {
                                                // the player rides the finger up out of the mini player, as slow or as fast as it goes
                                                acted = true
                                                holding = true
                                                heldFromMini = true
                                                state.hold()
                                                state.dragHeld(dragAmount.y, pxPerDp)
                                            } else {
                                                state.expandSoft()
                                            }
                                            change.consume()
                                        } else if (
                                            !acted && startedOpen && pulledDown &&
                                            !state.isCollapsed &&
                                            currentSwipe?.canCollapseFrom(swipeStart) != false
                                        ) {
                                            // the player now rides the finger down into the mini player, as slow or as fast as it goes
                                            acted = true
                                            holding = true
                                            heldFromMini = false
                                            state.hold()
                                            state.dragHeld(dragAmount.y, pxPerDp)
                                            change.consume()
                                        } else if (
                                            !acted && state.isCollapsed && onDismiss != null &&
                                            dragSum.y > dismissPx && abs(dragSum.y) > abs(dragSum.x) * 2f
                                        ) {
                                            // dismissing stops playback and clears the queue so it takes a deliberate pull down that's summed and clearly vertical, a single 2px move once threw the queue away on a slanted skip swipe
                                            acted = true
                                            state.dismiss()
                                            onDismiss.invoke()
                                            change.consume()
                                        }
                                    }
                                },
                                onDragCancel = {
                                    // a lift that something under the finger took still ends the drag here, so it closes by the same rule
                                    if (holding) {
                                        holding = false
                                        val velocityY = velocityTracker.calculateVelocity().y
                                        state.release(velocityY, pxPerDp, collapse = closesOnRelease(velocityY, dragSum.y))
                                    }
                                    velocityTracker.resetTracking()
                                    swipe?.onEnd(0f)
                                    swipe = null
                                    sideSwipe?.onEnd(totalHorizontalDrag, 0f, size.width.toFloat(), cancelled = true)
                                    sideSwipe = null
                                    coroutineScope.launch {
                                        state.animateHorizontalOffsetTo(0f)
                                    }
                                },
                                onDragEnd = {
                                    if (holding) {
                                        holding = false
                                        val velocityY = velocityTracker.calculateVelocity().y
                                        velocityTracker.resetTracking()
                                        state.release(velocityY, pxPerDp, collapse = closesOnRelease(velocityY, dragSum.y))
                                        return@detectSheetDrag
                                    }
                                    swipe?.let { handler ->
                                        handler.onEnd(velocityTracker.calculateVelocity().y)
                                        velocityTracker.resetTracking()
                                        swipe = null
                                        return@detectSheetDrag
                                    }
                                    sideSwipe?.let { handler ->
                                        handler.onEnd(totalHorizontalDrag, velocityTracker.calculateVelocity().x, size.width.toFloat(), cancelled = false)
                                        velocityTracker.resetTracking()
                                        sideSwipe = null
                                        return@detectSheetDrag
                                    }
                                    val velocityY = velocityTracker.calculateVelocity().y
                                    velocityTracker.resetTracking()

                                    // a quick flick down that ended before it got far enough
                                    if (
                                        !acted && startedOpen && !state.isCollapsed &&
                                        abs(dragSum.y) > abs(dragSum.x) && dragSum.y > flickTravelPx &&
                                        velocityY > flickPx &&
                                        currentSwipe?.canCollapseFrom(swipeStart) != false
                                    ) {
                                        acted = true
                                        state.release(velocityY, pxPerDp, collapse = true)
                                        return@detectSheetDrag
                                    }

                                    if (state.isCollapsed || state.progress < 0.2f) {
                                        val dragDuration = System.currentTimeMillis() - dragStartTime
                                        val horizontalVelocity = if (dragDuration > 0) totalHorizontalDrag / dragDuration else 0f
                                        val currentOffset = state.horizontalOffset

                                        val shouldChangeSong = (kotlin.math.abs(currentOffset) > 50f && kotlin.math.abs(horizontalVelocity) > 2f) ||
                                                (kotlin.math.abs(currentOffset) > size.width / 3f)

                                        // through the connection, so the swipe fades or blends like the skip buttons
                                        if (shouldChangeSong && playerConnection != null) {
                                            if (currentOffset > 0) playerConnection.skipToPreviousSong()
                                            else playerConnection.seekToNext()
                                        }
                                    }

                                    coroutineScope.launch { state.animateHorizontalOffsetTo(0f) }
                                }
                            )
                        }
                ) {

                    val showBackground by remember { derivedStateOf { !state.isDismissed } }
                    val showControls by remember { derivedStateOf { !state.isDismissed } }

                    if (showBackground && background != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = state.progress.coerceIn(0f, 1f)
                                    if (LookTheme.flickerMotion) {
                                        scaleX = 1f
                                        scaleY = 1f
                                    } else {
                                        scaleX = 1.10f - (0.10f * p)
                                        scaleY = 1.10f - (0.10f * p)
                                    }
                                }
                        ) {
                            background()
                        }
                    }

                    if (sharedContent != null) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalPillLamp provides pillLamp) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                content = sharedContent
                            )
                        }
                    }

                    if (showControls) {
                        val revealSpan = contentRevealOver.coerceAtLeast(0.001f)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = ((state.progress.coerceIn(0f, 1f) - contentRevealFrom) / revealSpan).coerceIn(0f, 1f)
                                    alpha = lookFade(p)
                                    if (contentFadesInPieces) compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                                    if (LookTheme.glitchMotion && p > 0f && p < 1f) {
                                        val q = stepProgress(p, 260)
                                        translationX = glitchJitterDp(q).dp.toPx()
                                        scaleY = com.mochyy.mochymusic.ui.theme.glitchScaleY(q)
                                    }
                                }
                        ) {
                            content()
                        }
                    }

                    if (showControls && travellingContent != null) {
                        Box(modifier = Modifier.fillMaxSize(), content = travellingContent)
                    }

                    if (!pillFrame.merged && moduleGlass?.outline != false) {
                        PillHairlineOverlay(
                            state = state,
                            pillFrame = pillFrame,
                            pillCorner = pillCorner,
                        )
                    }
                }

                if (!isPillTransition && !state.isExpanded && (onDismiss == null || !state.isDismissed)) {
                    Box(
                        modifier = Modifier
                            .align(androidx.compose.ui.Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(state.collapsedBound)
                            .graphicsLayer {
                                val p = state.progress.coerceIn(0f, 1f)
                                alpha = (1f - (p / 0.3f)).coerceIn(0f, 1f)
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = RemoteFocus,
                                onClick = { if (isExpandable) state.expandSoft() },
                            ),
                        contentAlignment = androidx.compose.ui.Alignment.TopStart
                    ) {
                        collapsedContent()
                    }
                }

                SheetBackHandler(state)
            }
        }
    }

// isolates the expanded flag read so settling open or starting close never recomposes the whole sheet, and keeps expandedModifier attached across a pull-down drag so detaching it mid-drag doesn't cancel the gesture
@Composable
private fun SheetExpandedHost(
    state: BottomSheetState,
    modifier: Modifier,
    expandedModifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .then(if (state.isExpandedOrExpanding) expandedModifier else Modifier)
            .fillMaxSize()
            .nestedScroll(remember(state) { state.preUpPostDownNestedScrollConnection }),
        content = content,
    )
}

// draws the mini pill hairline only during the first eight percent of the open so progress reads stop past that mark
@Composable
private fun BoxScope.PillHairlineOverlay(
    state: BottomSheetState,
    pillFrame: MiniPillFrame,
    pillCorner: Dp,
) {
    val showHairline by remember(state) { derivedStateOf { state.progress < PillEdgeFadeEnd } }
    if (!showHairline) return
    val currentPillFrame by androidx.compose.runtime.rememberUpdatedState(pillFrame)
    androidx.compose.foundation.layout.Spacer(
        modifier = Modifier
            .matchParentSize()
            .drawBehind {
                val p = state.progress.coerceIn(0f, 1f)
                val edge = 1f - p / PillEdgeFadeEnd
                if (edge > 0f) {
                    val left = androidx.compose.ui.unit.lerp(currentPillFrame.start, 0.dp, p).toPx()
                    val right = androidx.compose.ui.unit.lerp(currentPillFrame.end, 0.dp, p).toPx()
                    drawChromeOutline(
                        topLeft = androidx.compose.ui.geometry.Offset(left, 0f),
                        size = androidx.compose.ui.geometry.Size(
                            size.width - left - right,
                            androidx.compose.ui.unit.lerp(currentPillFrame.height, state.expandedBound, p).toPx(),
                        ),
                        cornerRadius = androidx.compose.ui.unit.lerp(pillCorner, 0.dp, p).toPx(),
                        alpha = edge,
                    )
                }
            },
    )
}

// its own function, so showing or hiding when dismissed recomposes only this while keeping the shadow node mounted across drags
@Composable
private fun BoxScope.PillShadow(state: BottomSheetState, pillPress: PillPress, pillFrame: MiniPillFrame) {
    val showPillShadow by remember(state) {
        derivedStateOf { !state.isDismissed }
    }
    if (showPillShadow) {
        Box(
            modifier = Modifier
                .align(androidx.compose.ui.Alignment.BottomCenter)
                .fillMaxWidth()
                .height(state.expandedBound)
                .graphicsLayer {
                    val a = (1f - state.progress / PillEdgeFadeEnd).coerceIn(0f, 1f)
                    alpha = a
                    if (a > 0f) {
                        placeSheet(state, pillPress, pillFrame.height)
                    }
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                }
        ) {
            Box(
                modifier = Modifier
                    .padding(start = pillFrame.start, end = pillFrame.end)
                    .fillMaxWidth()
                    .height(pillFrame.height)
                    .dropShadow(PillShape, ChromeShadow)
            )
        }
    }
}

// how much further than the touch slop a finger must go before the open sheet takes a drag
private const val OpenSheetSlopScale = 2f

// like detectDragGestures, but it gives way: a drag a list or slider inside already took stays theirs, and it waits longer so a slanted scroll starts the list
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectSheetDrag(
    enabled: () -> Boolean,
    slopScale: () -> Float,
    onDragStart: (Offset) -> Unit,
    onDrag: (androidx.compose.ui.input.pointer.PointerInputChange, Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    if (!enabled()) return@awaitEachGesture
    val slop = viewConfiguration.touchSlop * slopScale()
    var total = Offset.Zero
    var started: androidx.compose.ui.input.pointer.PointerInputChange? = null
    while (started == null) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
        if (!change.pressed || change.isConsumed) return@awaitEachGesture
        total += change.positionChange()
        if (total.getDistance() >= slop) {
            change.consume()
            started = change
        } else {
            // something inside may still claim this same move after us; then it's theirs
            awaitPointerEvent(PointerEventPass.Final)
            if (change.isConsumed) return@awaitEachGesture
        }
    }
    val distance = total.getDistance()
    // Report the initial touch-down position (not the post-slop point) so region guards like the lyrics pill stay accurate even if the thumb rolled slightly
    onDragStart(down.position)
    var ended = false
    try {
        onDrag(started, if (distance > 0f) total * ((distance - slop) / distance) else Offset.Zero)
        val finished = drag(started.id) {
            onDrag(it, it.positionChange())
            it.consume()
        }
        ended = true
        if (finished) onDragEnd() else onDragCancel()
    } finally {
        // cut off mid-drag (the sheet's input restarted), the mini player's song row was left held part-way and its cover stayed cropped
        if (!ended) onDragCancel()
    }
}

// its own function, so the sheet leaving collapsed or dismissed doesn't recompose the whole sheet
@Composable
private fun SheetBackHandler(state: BottomSheetState) {
    if (!state.isCollapsed && !state.isDismissed) {
        BackHandler {
            if (state.backInterceptor?.invoke() != true) state.collapseSoft()
        }
    }
}

val LocalPlayerBottomSheetState = compositionLocalOf<BottomSheetState?> { null }

@Stable
class BottomSheetState(
    draggableState: DraggableState,
    private val coroutineScope: CoroutineScope,
    private val animatable: Animatable<Dp, AnimationVector1D>,
    private val onAnchorChanged: (Int) -> Unit,
    val dismissedBound: Dp,
    val collapsedBound: Dp,
    val expandedBound: Dp,
    /** How far a list pulled past its top drags the sheet closed, px (see the nested scroll). */
    private val collapsePullPx: Float = 24f,
    private val densityPx: Float = 3f,
    // where the sheet was last sent, kept across the new states made when the bounds change so it holds through a resize while the value catches up
    private val anchor: () -> Int = { -1 },
) : DraggableState by draggableState {
    /** Optional handler run before collapsing on Back (e.g. closing Lyrics or Queue first). */
    var backInterceptor: (() -> Boolean)? = null

    // the drag writes one position per input sample, the spring takes over only after lift
    private var heldAt by mutableStateOf(0.dp)
    var isHeld by mutableStateOf(false)
        private set

    val value: Dp get() = if (isHeld) heldAt else animatable.value

    val isDismissed by derivedStateOf {
        value == dismissedBound
    }

    val isCollapsed by derivedStateOf {
        value == collapsedBound
    }

    val isExpanded by derivedStateOf {
        value == expandedBound
    }

    // open or on its way there, is expanded only holds once the open spring settles and drops on a window height change, so the player's menus and swipe down go by this instead
    val isExpandedOrExpanding by derivedStateOf { anchor() == expandedAnchor }

    // dismissed or on its way there, so a song arriving mid-dismiss still brings the mini player back
    val isDismissedOrDismissing by derivedStateOf { anchor() == dismissedAnchor }

    val progress by derivedStateOf {
        val span = expandedBound - collapsedBound
        if (span <= 0.dp) {
            if (isExpandedOrExpanding) 1f else 0f
        } else {
            val raw = 1f - (expandedBound - value) / span
            if (raw.isFinite()) raw else 0f
        }
    }

    var horizontalOffset by androidx.compose.runtime.mutableFloatStateOf(0f)
        internal set

    suspend fun animateHorizontalOffsetTo(targetValue: Float, initialVelocity: Float = 0f) {
        androidx.compose.animation.core.animate(
            initialValue = horizontalOffset,
            targetValue = targetValue,
            initialVelocity = initialVelocity,
            animationSpec = PlayerSheetHorizontalAnimationSpec
        ) { value, _ ->
            horizontalOffset = value
        }
    }

    fun collapse(animationSpec: AnimationSpec<Dp>) {
        onAnchorChanged(collapsedAnchor)
        coroutineScope.launch {
            animatable.animateTo(collapsedBound, animationSpec)
        }
    }

    fun expand(animationSpec: AnimationSpec<Dp>) {
        onAnchorChanged(expandedAnchor)
        coroutineScope.launch {
            animatable.animateTo(expandedBound, animationSpec)
        }
    }

    private fun collapse() {
        collapse(PlayerSheetAnimationSpec)
    }

    private fun expand() {
        expand(PlayerSheetAnimationSpec)
    }

    fun collapseSoft() {
        collapse(PlayerSheetAnimationSpec)
    }

    fun expandSoft() {
        expand(PlayerSheetAnimationSpec)
    }

    fun dismiss() {
        onAnchorChanged(dismissedAnchor)
        coroutineScope.launch {
            animatable.animateTo(dismissedBound)
        }
    }

    suspend fun dismissAndWait() {
        onAnchorChanged(dismissedAnchor)
        animatable.animateTo(dismissedBound)
    }

    fun snapTo(value: Dp) {
        coroutineScope.launch {
            animatable.snapTo(value)
        }
    }

    // the finger takes the open sheet: whatever it was doing stops, and it follows from where it is
    fun hold() {
        heldAt = value
        isHeld = true
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) { animatable.stop() }
    }

    // moves the held sheet with the finger (px, down positive), never past open or the mini player
    fun dragHeld(deltaPx: Float, density: Float) {
        val low = minOf(collapsedBound, expandedBound)
        val high = maxOf(collapsedBound, expandedBound)
        heldAt = (heldAt - (deltaPx / density).dp).coerceIn(low, high)
    }

    // lets the sheet go at the finger's speed (px/s, down positive): a fast flick lands fast, a slow one eases in slowly, never past the end
    fun release(velocityPx: Float, density: Float, collapse: Boolean) {
        val target = if (collapse) collapsedBound else expandedBound
        onAnchorChanged(if (collapse) collapsedAnchor else expandedAnchor)
        // the sheet's value grows upward, the finger's speed is measured downward
        val velocity = -velocityPx / density
        val from = value
        val distance = abs((target - from).value)
        val toward = if (target < from) -velocity else velocity
        // critically damped: at least as quick as the finger was going, so it never overshoots and never stalls
        val omega = maxOf(SettleOmega, if (distance > 0.5f && toward > 0f) toward / distance else 0f)
            .coerceAtMost(maxOf(MaxSettleOmega, SettleOmega))
        val spec = exactSpring<Dp>(dampingRatio = 1f, stiffness = omega * omega, visibilityThreshold = 0.05.dp)
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (isHeld) {
                // transfer the final position before readers switch back to the spring
                try {
                    animatable.snapTo(from)
                } finally {
                    isHeld = false
                }
            }
            animatable.animateTo(target, spec, initialVelocity = velocity.dp)
        }
    }

    fun performFling(velocity: Float, onDismiss: (() -> Unit)?) {
        val velPx = -velocity
        if (velocity > 250) {
            release(velPx, densityPx, collapse = false)
        } else if (velocity < -250) {
            if (value < collapsedBound && onDismiss != null) {
                dismiss()
                onDismiss.invoke()
            } else {
                release(velPx, densityPx, collapse = true)
            }
        } else {
            val l0 = dismissedBound
            val l1 = dismissedBound + (collapsedBound - dismissedBound) / 2
            val l2 = expandedBound - (expandedBound - collapsedBound) / 6
            val l3 = expandedBound

            when (value) {
                in l0..l1 -> {
                    if (onDismiss != null) {
                        dismiss()
                        onDismiss.invoke()
                    } else {
                        release(velPx, densityPx, collapse = true)
                    }
                }

                in l1..l2 -> release(velPx, densityPx, collapse = true)
                in l2..l3 -> release(velPx, densityPx, collapse = false)
                else -> Unit
            }
        }
    }

    // whether a list scrolled past its top drags the sheet closed, the player turns it off while its queue is open so pulling down only stretches the list
    var collapseOnNestedOverscroll: Boolean = true

    val preUpPostDownNestedScrollConnection
        get() = object : NestedScrollConnection {
            var isTopReached = false
            // pulled past the list's top so far, summed because a fast screen hands the pull over in moves too small to pass the per move bar
            var pulled = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isExpanded && available.y < 0) {
                    isTopReached = false
                    pulled = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!isTopReached) {
                    isTopReached = consumed.y == 0f && available.y > 0
                }
                if (isTopReached && source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                }

                return if (
                    collapseOnNestedOverscroll && isTopReached &&
                    source == NestedScrollSource.UserInput &&
                    (available.y > 3f || (available.y > 0f && pulled > collapsePullPx))
                ) {
                    collapseSoft()
                    available
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                return if (collapseOnNestedOverscroll && isTopReached && available.y > 100f) {
                    release(available.y, densityPx, collapse = true)
                    available
                } else {
                    Velocity.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                isTopReached = false
                pulled = 0f
                return Velocity.Zero
            }
        }
}

const val expandedAnchor = 2
const val collapsedAnchor = 1
const val dismissedAnchor = 0

@Composable
fun rememberBottomSheetState(
    dismissedBound: Dp,
    expandedBound: Dp,
    collapsedBound: Dp = dismissedBound,
    initialAnchor: Int = dismissedAnchor,
): BottomSheetState {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()

    var previousAnchor by rememberSaveable {
        mutableIntStateOf(initialAnchor)
    }
    val animatable = remember {
        Animatable(0.dp, Dp.VectorConverter)
    }

    val safeExpanded = expandedBound.coerceAtLeast(0.dp)
    val safeDismissed = dismissedBound.coerceAtMost(safeExpanded)
    val safeCollapsed = collapsedBound.coerceIn(safeDismissed, safeExpanded)

    val state = remember(safeDismissed, safeExpanded, safeCollapsed, coroutineScope) {
        BottomSheetState(
            draggableState = DraggableState { delta ->
                coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    animatable.snapTo(animatable.value - with(density) { delta.toDp() })
                }
            },
            onAnchorChanged = { previousAnchor = it },
            coroutineScope = coroutineScope,
            animatable = animatable,
            dismissedBound = safeDismissed,
            collapsedBound = safeCollapsed,
            expandedBound = safeExpanded,
            collapsePullPx = with(density) { SheetSwipeCommit.toPx() },
            densityPx = density.density.coerceAtLeast(1f),
            anchor = { previousAnchor },
        )
    }

    LaunchedEffect(safeDismissed, safeExpanded, safeCollapsed) {
        val initialValue = when (previousAnchor) {
            expandedAnchor -> safeExpanded
            collapsedAnchor -> safeCollapsed
            dismissedAnchor -> safeDismissed
            else -> safeDismissed
        }
        animatable.updateBounds(safeDismissed, safeExpanded)
        if (animatable.value != initialValue) {
            animatable.animateTo(initialValue, NavigationBarAnimationSpec)
        }
    }

    // the sheet always ends where it was last sent, if an animation is cut short the anchor and drawn sheet disagree and the player looks open but reads as closing, so when nothing animates it is sent the rest of the way
    LaunchedEffect(state) {
        snapshotFlow {
            val target = when (previousAnchor) {
                expandedAnchor -> state.expandedBound
                collapsedAnchor -> state.collapsedBound
                else -> state.dismissedBound
            }
            // a finger holding the sheet keeps it where it is; sending it home then fought the drag and yanked the player back
            if (state.isHeld || animatable.isRunning || animatable.value == target) null else target
        }.collectLatest { target ->
            if (target == null) return@collectLatest
            // a beat first, an animation just launched starts within a frame and this then stands down
            delay(SheetSettleGraceMs)
            // launched on its own, so the next emission (the animation starting) can't cancel it
            coroutineScope.launch { animatable.animateTo(target, PlayerSheetAnimationSpec) }
        }
    }
    return state
}

/** How long the sheet may rest away from its anchor, with nothing animating it, before it's sent home. */
private const val SheetSettleGraceMs = 250L

// a sideways swipe on the collapsed sheet, the mini player, which the player hands to its row of songs so the cover and title slide under the finger
interface CollapsedSwipe {
    fun onStart()

    /** The finger is [travelledPx] from where it went down, on a sheet [widthPx] wide. */
    fun onDrag(travelledPx: Float, widthPx: Float)

    /** It lifted moving at [velocityPx] px/s, or was taken away ([cancelled]). */
    fun onEnd(travelledPx: Float, velocityPx: Float, widthPx: Float, cancelled: Boolean)
}

// offered every vertical swipe on the fully expanded sheet before the sheet acts, children with their own drags consume them first so only the free parts get here
interface ExpandedSwipe {
    // a swipe began at start and moved by drag so far, called on each move until it returns true and then the whole drag goes here
    fun onStart(start: Offset, drag: Offset): Boolean

    /** [dy] in px, negative going up. */
    fun onDrag(dy: Float)

    /** [velocityY] in px/s, negative going up; 0 when the gesture was cancelled. */
    fun onEnd(velocityY: Float)

    // false where a swipe down must not close the sheet even though onstart didn't take it, like a diagonal drag over controls with swipes of their own
    fun canCollapseFrom(start: Offset): Boolean = true
}
