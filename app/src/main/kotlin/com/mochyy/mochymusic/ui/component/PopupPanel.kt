// one sheet shown as a panel that grows out of the tap that opened it, for a look that asks for popups (docs/notes/popup-sheet.md)

package com.mochyy.mochymusic.ui.component

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.modules.skin.PopupGrow
import com.mochyy.mochymusic.modules.skin.SkinPopup
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.player.menu.resolvedSheetSurface
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.abs
import kotlinx.coroutines.flow.first

// where the panel rests and the little box it grows from, worked out in layout and read only by its layer
private class PopupGeometry {
    var start by mutableStateOf(Rect.Zero)
    var fromTap by mutableStateOf(Offset.Zero)
    var down: Boolean? = null
    // true from the moment it starts growing, from then on it stays on the side it opened to
    var opened = false

    fun boxAt(look: SkinPopup, open: Float, size: Size): Rect = lerp(start, Rect(0f, 0f, size.width, size.height), grownBy(look, open))

    fun cornerAt(look: SkinPopup, open: Float, corner: Float): Float = lerp(start.minDimension / 2f, corner, grownBy(look, open))

    // only a panel growing out of the tap changes its outline, the others are whole the whole time
    private fun grownBy(look: SkinPopup, open: Float) = if (look.grow == PopupGrow.Source) open.coerceIn(0f, 1f) else 1f
}

@Composable
internal fun PopupPanelFrame(
    state: PopupSheetState,
    frame: PopupSheetState.Frame,
    popup: PopupOpening,
    hostOrigin: Offset,
    glass: GlassState?,
) {
    val look = popup.look
    val scope = rememberCoroutineScope()
    val haptics = LocalMochyHaptics.current
    val motion = remember(frame) { FrameMotion(frame, scope, coming = { look.openSpring() }, leaving = { look.closeSpring() }) }
    val menu = remember(frame) { PopupMenuScope(popup) }
    val geometry = remember(frame) { PopupGeometry() }
    val isFront = state.frames.lastOrNull { !it.closing } === frame
    val reachPx = with(LocalDensity.current) { TapReach.toPx() }
    val spot = remember(frame, hostOrigin) { popup.spot?.minus(hostOrigin) }

    fun close() {
        if (!frame.closed) {
            frame.closed = true
            haptics.play(HapticCue.SHEET_CLOSE)
        }
        motion.exit { state.remove(frame) }
    }

    val remote = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val currentRemote by rememberUpdatedState(remote)
    val currentIsFront by rememberUpdatedState(isFront)
    val focus = remember(frame) { FocusRequester() }

    LaunchedEffect(frame) {
        snapshotFlow { frame.heightPx }.first { it > 0f }
        // one frame for the content to say it's a menu and take a menu's width, one to draw it at that width
        repeat(2) { withFrameNanos { } }
        if (currentRemote && !frame.closing) runCatching { focus.requestFocus() }
        if (!frame.closing) {
            haptics.play(HapticCue.SHEET_OPEN)
            geometry.opened = true
            motion.animateTo(0f)
        }
    }
    LaunchedEffect(frame) {
        snapshotFlow { frame.closing }.first { it }
        close()
    }
    BackHandler(enabled = isFront) { if (!frame.locked) close() }

    val statusBars = WindowInsets.stableStatusBars
    val foot = WindowInsets.navigationBars.union(WindowInsets.ime)
    val covered = { state.coveredByPopups(frame) }
    val touch = if (look.liquid > 0f) rememberLiquidTouch() else null

    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val margin = look.margin.toPx()
                val room = Rect(
                    left = margin,
                    top = statusBars.getTop(this) + TopGap.toPx(),
                    right = constraints.maxWidth - margin,
                    bottom = constraints.maxHeight - foot.getBottom(this) - margin,
                )
                val width = (if (menu.isMenu) look.width else look.pageWidth).toPx().coerceAtMost(room.width).toInt().coerceAtLeast(1)
                val tallest = constraints.maxHeight * if (menu.isMenu) look.maxHeight else maxOf(look.maxHeight, PageHeight)
                val placeable = measurable.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = tallest.coerceAtMost(room.height).toInt().coerceAtLeast(1)))
                val panel = Size(placeable.width.toFloat(), placeable.height.toFloat())
                val place = placePopup(spot, reachPx, panel, room, look.cover, look.gap.toPx(), geometry.down.takeIf { geometry.opened })
                geometry.down = place.down
                val start = popupStart(spot, reachPx, place, panel)
                geometry.start = start
                geometry.fromTap = if (spot == null) Offset.Zero else spot - Offset(place.left, place.top) - start.center
                frame.layoutLeftPx = place.left
                frame.layoutTopPx = place.top
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(place.left.toInt(), place.top.toInt()) }
            }
            .onSizeChanged {
                frame.widthPx = it.width.toFloat()
                frame.heightPx = it.height.toFloat()
                frame.hostOrigin = hostOrigin
            }
            .graphicsLayer {
                val open = 1f - frame.offset
                val grown = open.coerceIn(0f, 1f)
                val under = covered()
                val start = geometry.start
                val full = Rect(0f, 0f, size.width, size.height)
                val corner = look.corner.toPx()
                val scale: Float
                when (look.grow) {
                    PopupGrow.Source -> {
                        // past the end of the spring the whole panel gives a little, its outline is already full
                        scale = 1f + (open - grown) * SourceBounce
                        shape = GrowShape(lerp(start, full, grown), lerp(start.minDimension / 2f, corner, grown))
                        translationX = geometry.fromTap.x * (1f - grown)
                        translationY = geometry.fromTap.y * (1f - grown)
                        alpha = (grown / ShowsBy).coerceAtMost(1f)
                    }
                    PopupGrow.Scale -> {
                        scale = lerp(ScaleFrom, 1f, open)
                        shape = GrowShape(full, corner)
                        alpha = (grown * 2f).coerceAtMost(1f)
                    }
                    PopupGrow.Fade -> {
                        scale = lerp(FadeFrom, 1f, grown)
                        shape = GrowShape(full, corner)
                        alpha = grown
                    }
                }
                alpha *= 1f - under
                scaleX = scale * (1f - UnderShrink * under)
                scaleY = scaleX
                if (touch != null && size.width > 0f && size.height > 0f) {
                    val pull = touch.pull * look.liquid
                    val across = abs(pull.x) / size.width
                    val along = abs(pull.y) / size.height
                    // it stays held where it grew from and gets longer towards the finger, thinner the other way
                    scaleX *= 1f + across * PullLonger - along * PullThinner
                    scaleY *= 1f + along * PullLonger - across * PullThinner
                    translationX += pull.x * PullFollow
                    translationY += pull.y * PullFollow
                }
                if (size.width > 0f && size.height > 0f) {
                    transformOrigin = TransformOrigin(start.center.x / size.width, start.center.y / size.height)
                }
                shadowElevation = look.shadow.toPx() * grown
                clip = true
            }
            // a covered panel isn't drawn at all, or its glass would keep blurring under the one on top
            .drawWithContent { if (covered() < 1f) drawContent() }
            .pointerInput(Unit) {}
            .then(if (touch != null) Modifier.liquidDrag(touch, enabled = { currentIsFront && !frame.closing }) { if (!frame.locked) state.dismissFromOutside() } else Modifier)
            .then(if (isFront) Modifier else Modifier.clearAndSetSemantics {})
            .focusRequester(focus)
            .focusProperties { onExit = { if (currentIsFront && currentRemote) cancelFocusChange() } }
            .focusGroup(),
    ) {
        PopupSurface(popup, frame.surface, glass, geometry, { 1f - frame.offset }, touch, { covered() >= 1f }, Modifier.matchParentSize())
        PopupBody(frame, menu) { contentAlpha(1f - frame.offset) }
        PopupRim(popup, geometry, { 1f - frame.offset }, Modifier.matchParentSize())
        if (!isFront) Box(Modifier.matchParentSize().backdropClick { if (!frame.closing) state.dismissFromOutside() })
    }
}

// the panel's fill: the app behind it, blurred, under the look's colour, or that colour solid when there's no blur to be had
@Composable
private fun PopupSurface(
    popup: PopupOpening,
    own: Color?,
    glass: GlassState?,
    geometry: PopupGeometry,
    open: () -> Float,
    touch: LiquidTouch?,
    obscured: () -> Boolean,
    modifier: Modifier,
) {
    val look = popup.look
    val accent = MaterialTheme.colorScheme.primary
    val fill = own ?: look.fill?.onChrome(accent, popup.values) ?: resolvedSheetSurface()
    val (blurOff) = rememberPreference(DisableBlurKey, defaultValue = false)
    val corner = with(LocalDensity.current) { look.corner.toPx() }
    val sees = glass != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    if (!sees || own != null || look.glass <= 0f || blurOff || LookTheme.noBlur) {
        Spacer(modifier.background(fill.copy(alpha = 1f)))
        return
    }
    val lookGlass = rememberSurfaceGlass(ChromeSurface.Popup)
    if (lookGlass != null) {
        LiquidSurface(
            state = glass ?: return,
            glass = lookGlass,
            surface = ChromeSurface.Popup,
            // as big as the panel is right now, so its lit rim is on the edge from the first frame
            modifier = modifier.layout { measurable, constraints ->
                val box = geometry.boxAt(look, open(), Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()))
                val placeable = measurable.measure(Constraints.fixed(box.width.toInt().coerceAtLeast(1), box.height.toInt().coerceAtLeast(1)))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(box.left.toInt(), box.top.toInt()) }
            },
            corner = { geometry.cornerAt(look, open(), corner) },
            touch = touch,
            blurDp = look.glass,
            obscured = obscured,
        )
        return
    }
    val radius = with(LocalDensity.current) { look.glass.dp.toPx() }
    GlassPillBackground(
        state = glass ?: return,
        blurRadius = { radius },
        tint = fill,
        bleed = true,
        modifier = modifier,
    )
}

// what the sheet holds, coming up to full size and sight a little after the panel starts to grow
@Composable
private fun PopupBody(frame: PopupSheetState.Frame, menu: PopupMenuScope, visible: () -> Float) {
    val side = if (menu.isMenu) MenuEdge else PageEdge
    val top = if (menu.isMenu) MenuEdge else PageEdge
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val shown = visible()
                alpha = shown
                scaleX = lerp(BodyFrom, 1f, shown)
                scaleY = scaleX
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            // the panel already stands clear of the bars and the keyboard, so nothing in it makes room for them again
            .consumeWindowInsets(WindowInsets.systemBars.union(WindowInsets.ime)),
    ) {
        CompositionLocalProvider(LocalPopupMenu provides menu, LocalSheetHandleRoom provides null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(start = side, end = side, top = top, bottom = if (frame.buttonBar == null) top else 0.dp),
                content = frame.content,
            )
            frame.buttonBar?.let { bar -> Box(Modifier.fillMaxWidth().padding(PageEdge)) { bar() } }
        }
    }
}

// the thin light line round the panel's edge, following it as it grows
@Composable
private fun PopupRim(popup: PopupOpening, geometry: PopupGeometry, open: () -> Float, modifier: Modifier) {
    val color = popup.look.rim?.onChrome(MaterialTheme.colorScheme.primary, popup.values) ?: return
    Spacer(
        modifier.drawBehind {
            val line = RimWidth.toPx()
            val box = geometry.boxAt(popup.look, open(), size).deflate(line / 2f)
            val corner = geometry.cornerAt(popup.look, open(), popup.look.corner.toPx()).coerceAtMost(box.minDimension / 2f)
            drawRoundRect(color, box.topLeft, box.size, CornerRadius(corner), Stroke(line))
        },
    )
}

private fun contentAlpha(open: Float): Float = ((open - BodyAfter) / (BodyBy - BodyAfter)).coerceIn(0f, 1f)

private fun SkinPopup.openSpring(): AnimationSpec<Float> = MotionGroup.SHEETS.spring(damping, stiffness, Settled)

// closing never bounces, or the panel would flash back out of the button it folded into
private fun SkinPopup.closeSpring(): AnimationSpec<Float> = MotionGroup.SHEETS.spring(1f, stiffness * CloseFaster, Settled)

/** how much of this panel the popups over it have covered, 0 to 1 */
private fun PopupSheetState.coveredByPopups(frame: PopupSheetState.Frame): Float {
    val index = frames.indexOf(frame)
    if (index < 0) return 0f
    var most = 0f
    for (i in index + 1 until frames.size) most = maxOf(most, frames[i].presence)
    return most
}

private val TapReach = 20.dp
private val TopGap = 6.dp
private val MenuEdge = 6.dp
private val PageEdge = 16.dp
private val RimWidth = 0.7.dp
// a spring stopping any earlier leaves the last pixels as a visible snap
private const val Settled = 0.0005f
private const val PageHeight = 0.8f
private const val ShowsBy = 0.14f
private const val SourceBounce = 0.35f
private const val ScaleFrom = 0.3f
private const val FadeFrom = 0.95f
private const val UnderShrink = 0.05f
private const val BodyFrom = 0.86f
private const val BodyAfter = 0.18f
private const val BodyBy = 0.72f
private const val CloseFaster = 1.25f
private const val PullLonger = 0.7f
private const val PullThinner = 0.3f
private const val PullFollow = 0.35f
