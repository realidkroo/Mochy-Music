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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.flow.first

// where the panel rests and the little box it grows from, worked out in layout and read only by its layer
private class PopupGeometry(
    /** the button this one is made of, null when it only grows out of a tap */
    val button: PopupButton?,
) {
    var start by mutableStateOf(Rect.Zero)
    var fromTap by mutableStateOf(Offset.Zero)
    /** the whole panel's size */
    var size by mutableStateOf(Size.Zero)
    var down: Boolean? = null
    // true from the moment it starts growing, from then on it stays on the side it opened to
    var opened = false
    // true when the menu is as tall as it may get, so there's a list in it that scrolls
    var isFull = false

    fun boxAt(look: SkinPopup, open: Float, size: Size): Rect {
        val grown = grownBy(look, open)
        if (button == null && !look.melts) return lerp(start, Rect(0f, 0f, size.width, size.height), grown)
        // it widens ahead of getting taller, so a circle stretches like a drop on its way to a panel
        val across = 1f - (1f - grown) * (1f - grown)
        return Rect(lerp(start.left, 0f, across), lerp(start.top, 0f, grown), lerp(start.right, size.width, across), lerp(start.bottom, size.height, grown))
    }

    fun cornerAt(look: SkinPopup, open: Float, size: Size, corner: Float): Float {
        val grown = grownBy(look, open)
        if (button == null && !look.melts) return lerp(start.minDimension / 2f, corner, grown)
        // as round as it can be until it's nearly there
        return lerp(boxAt(look, open, size).minDimension / 2f, corner, eased((grown - 0.35f) / 0.65f))
    }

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
    val menu = remember(frame) { PopupMenuScope(popup, scope) }
    val isFront = state.frames.lastOrNull { !it.closing } === frame
    val melts = look.melts
    val reachPx = with(LocalDensity.current) { TapReach.toPx() }
    val mostPx = with(LocalDensity.current) { Size(look.width.toPx(), MostButton.toPx()) }
    // a big card or a wide row can be tapped too, only something the size of a button turns into the menu
    val button = remember(frame) { popup.button?.takeIf { look.grow == PopupGrow.Source && popup.buttonBox?.let { it.width <= mostPx.width && it.height <= mostPx.height } == true } }
    val geometry = remember(frame) { PopupGeometry(button) }
    val from = remember(frame, hostOrigin) { (popup.buttonBox.takeIf { button != null } ?: popup.spot?.let { Rect(it, reachPx) })?.translate(-hostOrigin) }
    if (button != null) {
        DisposableEffect(button) {
            button.stepAside()
            onDispose { button.stepBack() }
        }
    }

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
    // a menu a finger slides over comes back calmly, it was never thrown
    if (touch != null && menu.slide != null) touch.settle = SlideSettle
    val held = popup.held
    val card = remember(frame) { HeldGeometry() }
    val free = { currentIsFront && !frame.closing }
    // measured before the panel, which makes room for it
    if (held != null) {
        if (touch != null) HeldFinger(touch, card, free)
        PopupHeldCard(menu, card, { 1f - frame.offset }, covered, touch, free)
    }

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
                val cardSize = if (held != null) card.size else Size.Zero
                val cardGap = held?.gap?.toPx() ?: 0f
                val hasCard = held != null && cardSize.height > 0f
                val left = if (hasCard && !heldBeside(cardSize, cardGap, width.toFloat(), room)) room.height - cardSize.height - cardGap else room.height
                val placeable = measurable.measure(Constraints(minWidth = width, maxWidth = width, maxHeight = tallest.coerceAtMost(left).toInt().coerceAtLeast(1)))
                val panel = Size(placeable.width.toFloat(), placeable.height.toFloat())
                // as tall as it may get means there's more in it than fits
                geometry.isFull = panel.height >= tallest.coerceAtMost(left) - 1f
                val place = if (hasCard) {
                    val item = popup.item?.translate(-hostOrigin)
                    val (corner, under) = placeHeld(item?.center ?: from?.center, cardSize, cardGap, panel, room)
                    card.place = corner
                    card.startFrom(item, from?.center)
                    under
                } else {
                    placePopup(from, panel, room, look.cover, look.gap.toPx(), geometry.down.takeIf { geometry.opened })
                }
                geometry.down = place.down
                // a held thing's menu comes out from under the card, not from wherever the finger was
                val start = if (hasCard) {
                    popupStart(Rect(Offset(place.left + panel.width / 2f, place.top + reachPx), reachPx), reachPx, place, panel)
                } else {
                    popupStart(from, reachPx, place, panel)
                }
                geometry.start = start
                geometry.size = panel
                geometry.fromTap = if (hasCard) card.away else if (from == null) Offset.Zero else from.center - Offset(place.left, place.top) - start.center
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
                var scale: Float
                var taller = 1f
                when (look.grow) {
                    PopupGrow.Source -> {
                        // past the end of the spring the whole panel gives a little, its outline is already full; a liquid one gives more, and more in its height
                        scale = 1f + (open - grown) * if (melts) MeltBounce else SourceBounce
                        if (melts) taller = 1f + (open - grown) * MeltTaller
                        shape = GrowShape(geometry.boxAt(look, open, size), geometry.cornerAt(look, open, size, corner))
                        translationX = geometry.fromTap.x * (1f - grown)
                        translationY = geometry.fromTap.y * (1f - grown)
                        // out of a button it's the button at first, so it's there from the start
                        alpha = if (button != null) 1f else (grown / ShowsBy).coerceAtMost(1f)
                        button?.touch?.let { scale *= 1f + pressSwell() * it.press * (1f - grown) }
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
                scaleY = scaleX * taller
                if (touch != null && held != null) {
                    // the card and its menu go anywhere together, the one in the finger a little ahead
                    val pull = if (card.leads) touch.trail else touch.pull
                    translationX += pull.x
                    translationY += pull.y
                } else if (touch != null && size.width > 0f && size.height > 0f) {
                    val pull = touch.pull * look.liquid
                    val across = abs(pull.x) / size.width
                    val along = abs(pull.y) / size.height
                    // it stays held where it grew from and gets longer towards the finger, thinner the other way
                    scaleX *= 1f + across * PullLonger - along * PullThinner
                    scaleY *= 1f + along * PullLonger - across * PullThinner
                    translationX += pull.x * PullFollow
                    translationY += pull.y * PullFollow
                }
                menu.slide?.lean(size)?.let {
                    translationX += it.x
                    translationY += it.y
                }
                if (size.width > 0f && size.height > 0f) {
                    transformOrigin = TransformOrigin(start.center.x / size.width, start.center.y / size.height)
                }
                // a shadow shows through glass that isn't there yet, so a bare icon's menu gets its own a little later
                shadowElevation = look.shadow.toPx() * if (button?.bare == true) eased((grown - BareBy) / (1f - BareBy)) else grown
                clip = true
            }
            // a covered panel isn't drawn at all, or its glass would keep blurring under the one on top
            .drawWithContent { if (covered() < 1f) drawContent() }
            .pointerInput(Unit) {}
            .then(
                when {
                    menu.slide != null -> Modifier.menuSlide(menu.slide, touch, enabled = free, scrolls = { geometry.isFull }) { haptics.play(HapticCue.TICK) }
                    touch == null -> Modifier
                    held != null -> Modifier.liquidDrag(touch, enabled = free, most = HeldPull, onStart = { card.leads = false }) {}
                    else -> Modifier.liquidDrag(touch, enabled = free) { if (!frame.locked) state.dismissFromOutside() }
                },
            )
            .then(if (isFront) Modifier else Modifier.clearAndSetSemantics {})
            .focusRequester(focus)
            .focusProperties { onExit = { if (currentIsFront && currentRemote) cancelFocusChange() } }
            .focusGroup(),
    ) {
        val surface = if (button?.bare == true) Modifier.matchParentSize().graphicsLayer { alpha = eased((1f - frame.offset) / BareBy) } else Modifier.matchParentSize()
        PopupSurface(popup, frame.surface, glass, geometry, { 1f - frame.offset }, touch, { covered() >= 1f }, surface)
        menu.slide?.let { MenuSlideLight(it, menu.color(look.rows.press) ?: Color.Transparent, with(LocalDensity.current) { look.rows.round.toPx() }, Modifier.matchParentSize()) }
        PopupBody(frame, menu, geometry, look, { 1f - frame.offset })
        if (button != null) PopupIcon(button, look, geometry, { 1f - frame.offset }, Modifier.matchParentSize())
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
        val buttonBlur = (lookGlass.blurDp / look.glass).coerceIn(0f, 1f)
        LiquidSurface(
            state = glass ?: return,
            glass = lookGlass,
            surface = ChromeSurface.Popup,
            // as big as the panel is right now, so its lit rim is on the edge from the first frame
            modifier = modifier.layout { measurable, constraints ->
                val full = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                val box = geometry.boxAt(look, open(), full)
                val placeable = measurable.measure(Constraints.fixed(box.width.toInt().coerceAtLeast(1), box.height.toInt().coerceAtLeast(1)))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    // asked again here: the panel only knows where it starts once everything in it is measured
                    val spot = geometry.boxAt(look, open(), full)
                    placeable.place(spot.left.toInt(), spot.top.toInt())
                }
            },
            corner = { geometry.cornerAt(look, open(), geometry.size, corner) },
            touch = touch,
            blurDp = look.glass,
            obscured = obscured,
            // a button's glass that thickens into a menu's as it grows
            kind = if (geometry.button == null) null else ({ lerp(ChromeSurface.Button.kind, ChromeSurface.Popup.kind, eased(open() / 0.6f)) }),
            // liquid glass stays clear while it moves and only frosts over as it comes to rest
            blurShare = when {
                look.melts -> ({ lerp(if (geometry.button == null) ClearBlur else buttonBlur, 1f, open().coerceIn(0f, 1f).let { it * it }) })
                geometry.button == null -> null
                else -> ({ lerp(buttonBlur, 1f, open().coerceIn(0f, 1f)) })
            },
            morph = if (look.melts) ({ morphAt(open()) }) else null,
        )
        geometry.button?.fill?.let { tint ->
            Spacer(modifier.drawBehind { drawRect(tint, alpha = 1f - eased(open() / IconGoneBy)) })
        }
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
private fun PopupBody(frame: PopupSheetState.Frame, menu: PopupMenuScope, geometry: PopupGeometry, look: SkinPopup, open: () -> Float) {
    val side = if (menu.isMenu) MenuEdge else PageEdge
    val top = if (menu.isMenu) MenuEdge else PageEdge
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val now = open()
                val shown = contentAlpha(now)
                alpha = shown
                scaleX = lerp(BodyFrom, 1f, shown)
                scaleY = scaleX
                compositingStrategy = CompositingStrategy.ModulateAlpha
                if (size.width <= 0f || size.height <= 0f) return@graphicsLayer
                if (look.melts) {
                    // the rows are in the glass: as small as it is, in the middle of it, and out of focus until it settles
                    val box = geometry.boxAt(look, now, geometry.size)
                    val fit = minOf(box.width / size.width, box.height / size.height).coerceIn(0f, 1f)
                    scaleX = lerp(fit, 1f, fit * fit * fit * fit)
                    scaleY = scaleX
                    translationX = box.center.x - size.width / 2f
                    translationY = box.center.y - size.height / 2f
                    renderEffect = if (shown > 0f && shown < 1f) BlurEffectCache.element((1f - shown) * MeltBlur.toPx()) else null
                } else if (geometry.button != null) {
                    // the rows come into focus out of the button
                    transformOrigin = TransformOrigin(geometry.start.center.x / size.width, geometry.start.center.y / size.height)
                    renderEffect = if (shown > 0f && shown < 1f) BlurEffectCache.element((1f - shown) * BodyBlur.toPx()) else null
                }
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

// the button's icon, swelling out of focus as the button gives way to the menu, and back into it on the way home
@Composable
private fun PopupIcon(button: PopupButton, look: SkinPopup, geometry: PopupGeometry, open: () -> Float, modifier: Modifier) {
    Spacer(
        modifier
            .layout { measurable, constraints ->
                // the button's own room twice over, so the blur has somewhere to go
                val start = geometry.start
                val placeable = measurable.measure(Constraints.fixed((start.width * 2f).toInt().coerceAtLeast(1), (start.height * 2f).toInt().coerceAtLeast(1)))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                val gone = eased(open() / IconGoneBy)
                // it rides in the middle of the circle on its way out
                val middle = geometry.boxAt(look, open(), geometry.size).center
                translationX = middle.x - size.width / 2f
                translationY = middle.y - size.height / 2f
                alpha = 1f - gone
                scaleX = 1f + IconSwell * gone
                scaleY = scaleX
                renderEffect = if (gone > 0f && gone < 1f) BlurEffectCache.element(gone * IconBlur.toPx()) else null
            }
            .drawBehind {
                if (open() >= IconGoneBy) return@drawBehind
                val picture = button.picture
                translate((size.width - picture.size.width) / 2f, (size.height - picture.size.height) / 2f) { drawLayer(picture) }
            },
    )
}

// the thin light line round the panel's edge, following it as it grows
@Composable
private fun PopupRim(popup: PopupOpening, geometry: PopupGeometry, open: () -> Float, modifier: Modifier) {
    val color = popup.look.rim?.onChrome(MaterialTheme.colorScheme.primary, popup.values) ?: return
    // the look's own glass lights its edge itself, a line on top of that only makes it look drawn on
    if (popup.look.glass > 0f && rememberSurfaceGlass(ChromeSurface.Popup) != null) return
    Spacer(
        modifier.drawBehind {
            val line = RimWidth.toPx()
            val box = geometry.boxAt(popup.look, open(), size).deflate(line / 2f)
            val corner = geometry.cornerAt(popup.look, open(), size, popup.look.corner.toPx()).coerceAtMost(box.minDimension / 2f)
            drawRoundRect(color, box.topLeft, box.size, CornerRadius(corner), Stroke(line))
        },
    )
}

// a panel of liquid glass growing out of what was tapped
private val SkinPopup.melts: Boolean get() = liquid > 0f && grow == PopupGrow.Source

// nothing at either end and the most a third of the way in, where the glass has the furthest to go
private fun morphAt(open: Float): Float = sin(PI.toFloat() * open.coerceIn(0f, 1f).pow(MorphEarly))

private fun eased(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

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
private val MostButton = 72.dp
private val IconBlur = 9.dp
private val BodyBlur = 9.dp
private val MeltBlur = 13.dp
private val TopGap = 6.dp
private val MenuEdge = 6.dp
private val PageEdge = 16.dp
private val RimWidth = 0.7.dp
// a spring stopping any earlier leaves the last pixels as a visible snap
private const val Settled = 0.0005f
private const val PageHeight = 0.8f
private const val ShowsBy = 0.14f
private const val IconGoneBy = 0.45f
private const val BareBy = 0.3f
private const val IconSwell = 0.5f
private const val SourceBounce = 0.35f
private const val MeltBounce = 0.45f
private const val MeltTaller = 0.5f
private const val MorphEarly = 0.65f
// share of a menu's blur its glass starts with when there was no button to take it over from
private const val ClearBlur = 0.25f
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
private const val SlideSettle = 0.86f
