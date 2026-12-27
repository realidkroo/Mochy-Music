// where a popup opens from: the last tap, where its panel lands around it, and the shape it grows through (docs/notes/popup-sheet.md)

package com.mochyy.mochymusic.ui.component

import android.os.SystemClock
import android.view.ViewConfiguration
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.PopupShow
import com.mochyy.mochymusic.modules.skin.SkinHeldCard
import com.mochyy.mochymusic.modules.skin.SkinPopup
import com.mochyy.mochymusic.ui.theme.LookTheme

/** the last place a finger came down, so a menu can grow from what opened it without every button having to say where it is */
internal object PopupSource {
    private var spot = Offset.Unspecified
    private var button: PopupButton? = null
    private var touchedAt = 0L
    private var liftedAt = 0L
    private var item: LayoutCoordinates? = null

    // every tap comes through here first, a round button under it says so right after
    fun mark(positionInRoot: Offset) {
        spot = positionInRoot
        button = null
        touchedAt = SystemClock.uptimeMillis()
        liftedAt = 0L
        item = null
    }

    /** the row or card under the finger, said by its press highlight */
    fun pressing(coords: LayoutCoordinates) {
        item = coords
    }

    /** where that row or card is, what a scroll hides of it left out */
    fun itemBox(): Rect? = item?.takeIf { it.isAttached && recent() != null }?.boundsInRoot()?.takeIf { it.width > 0f && it.height > 0f }

    fun lift() {
        if (liftedAt == 0L) liftedAt = SystemClock.uptimeMillis()
    }

    /** takes over the finger that opened a popup and never let go: how far it went, when, and whether it's gone now */
    var follower: ((moved: Offset, at: Long, done: Boolean) -> Unit)? = null

    /** from where the finger came down, null once it has been lifted */
    fun movedBy(positionInRoot: Offset): Offset? = if (isDown) positionInRoot - spot else null

    val isDown: Boolean get() = spot.isSpecified && touchedAt > 0L && liftedAt == 0L

    /** true when the finger stayed down long enough to be holding what's under it, still there or not */
    fun held(): Boolean = recent() != null &&
        (if (liftedAt == 0L) SystemClock.uptimeMillis() else liftedAt) - touchedAt >= ViewConfiguration.getLongPressTimeout() - HeldSlackMs

    /** null when nothing was touched just now: a tv remote, a notification, something that opened by itself */
    fun recent(): Offset? = spot.takeIf { it.isSpecified && SystemClock.uptimeMillis() - touchedAt < FreshMs }

    fun press(button: PopupButton) {
        this.button = button
    }

    /** the round button that tap was on, if it was on one */
    fun recentButton(): PopupButton? = button.takeIf { recent() != null }

    // the row's own clock starts a moment after this one
    private const val HeldSlackMs = 30L

    // long enough for a long press and a menu that looks a song up first
    private const val FreshMs = 2_500L
}

/** remembers every tap that lands anywhere inside, taking nothing away from what was tapped */
internal fun Modifier.marksPopupSource(): Modifier = composed {
    val placed = androidx.compose.runtime.remember { arrayOfNulls<LayoutCoordinates>(1) }
    onPlaced { placed[0] = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                PopupSource.follower?.let { follow ->
                    val finger = changes.first()
                    val origin = placed[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                    PopupSource.movedBy(origin + finger.position)?.let { follow(it, finger.uptimeMillis, !finger.pressed) }
                    // the list it was in would scroll along behind the menu
                    changes.forEach { it.consume() }
                }
                if (changes.none { it.pressed }) PopupSource.lift()
                val down = changes.firstOrNull { it.changedToDown() } ?: continue
                val origin = placed[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                PopupSource.mark(origin + down.position)
            }
        }
    }
}

/** the look's popup as it was when this one opened, the tap it came from, and the round button that was tapped */
@Immutable
internal class PopupOpening(val look: SkinPopup, val values: Map<String, String>, val spot: Offset?, val button: PopupButton? = null, held: Boolean = false) {
    // where the button was then, it may be gone by the time the menu closes
    val buttonBox: Rect? = button?.box()

    /** set when a song or a card was held down, its menu then has a card of its own over it */
    val held: SkinHeldCard? = look.held.takeIf { held && button == null }
    val dim: Float get() = this.held?.dim ?: look.dim
    val item: Rect? = if (this.held != null) PopupSource.itemBox() else null

    companion object {
        /** null while the look leaves this kind of sheet a sheet */
        fun now(pages: Boolean): PopupOpening? {
            val sheet = ActiveSkin.sheet ?: return null
            val look = sheet.popup ?: return null
            // a look that flickers things in has a motion of its own for sheets
            if ((if (pages) look.pages else look.menus) != PopupShow.Popup || LookTheme.flickerMotion) return null
            return PopupOpening(look, sheet.values, PopupSource.recent(), PopupSource.recentButton(), held = !pages && PopupSource.held())
        }

        /** for a field's list of choices, which is a popup even in a look whose menus stay sheets */
        fun forChoices(): PopupOpening? {
            val sheet = ActiveSkin.sheet ?: return null
            return sheet.popup?.let { PopupOpening(it, sheet.values, PopupSource.recent()) }
        }
    }
}

/** a panel's resting corner, and whether it hangs down from the tap or stands up from it */
@Immutable
internal data class PopupPlace(val left: Float, val top: Float, val down: Boolean)

// the panel lands over what it came from (cover) or beside it, on the side with room, always whole inside [room]; [keepDown] holds the side once it's open
internal fun placePopup(
    from: Rect?,
    panel: Size,
    room: Rect,
    cover: Boolean,
    gap: Float,
    keepDown: Boolean? = null,
): PopupPlace {
    val lowestTop = (room.bottom - panel.height).coerceAtLeast(room.top)
    val farthestLeft = (room.right - panel.width).coerceAtLeast(room.left)
    if (from == null) {
        return PopupPlace((room.left + farthestLeft) / 2f, (room.top + lowestTop) / 2f, down = true)
    }
    val hangsFrom = if (cover) from.top else from.bottom + gap
    val standsOn = if (cover) from.bottom else from.top - gap
    val below = room.bottom - hangsFrom
    val above = standsOn - room.top
    val down = keepDown ?: (panel.height <= below || below >= above)
    val across = (from.center.x - room.left) / room.width.coerceAtLeast(1f)
    val left = when {
        across < 0.4f -> from.left
        across > 0.6f -> from.right - panel.width
        else -> from.center.x - panel.width / 2f
    }
    return PopupPlace(
        left = left.coerceIn(room.left, farthestLeft),
        top = (if (down) hangsFrom else standsOn - panel.height).coerceIn(room.top, lowestTop),
        down = down,
    )
}

/** a held thing's card and the menu under it, or beside it on a screen too low for both; over the middle of what's held, or as close as they fit */
internal fun placeHeld(middle: Offset?, card: Size, gap: Float, panel: Size, room: Rect): Pair<Offset, PopupPlace> {
    val beside = heldBeside(card, gap, panel.width, room)
    val whole = if (beside) Size(card.width + gap + panel.width, maxOf(card.height, panel.height)) else Size(maxOf(card.width, panel.width), card.height + gap + panel.height)
    val at = middle ?: room.center
    val left = (at.x - whole.width / 2f).coerceIn(room.left, (room.right - whole.width).coerceAtLeast(room.left))
    val top = (at.y - card.height / 2f).coerceIn(room.top, (room.bottom - whole.height).coerceAtLeast(room.top))
    val menu = if (beside) Offset(left + card.width + gap, top) else Offset(left, top + card.height + gap)
    return Offset(left, top) to PopupPlace(menu.x, menu.y, down = true)
}

/** true when there's no room for a menu under the card but there is next to it */
internal fun heldBeside(card: Size, gap: Float, panelWidth: Float, room: Rect): Boolean =
    room.height < card.height * 3.2f && room.width >= card.width + gap + panelWidth

/** the little box the panel starts as, in the panel's own space: right where it came from, or the nearest bit of the panel to it; [reach] is its half size when it came from nowhere */
internal fun popupStart(from: Rect?, reach: Float, place: PopupPlace, panel: Size): Rect {
    val wide = minOf((from?.width ?: (reach * 2f)) / 2f, panel.width / 2f)
    val high = minOf((from?.height ?: (reach * 2f)) / 2f, panel.height / 2f)
    val x = (from?.let { it.center.x - place.left } ?: (panel.width / 2f)).coerceIn(wide, panel.width - wide)
    val y = (from?.let { it.center.y - place.top } ?: (panel.height / 2f)).coerceIn(high, panel.height - high)
    return Rect(x - wide, y - high, x + wide, y + high)
}

/** one frame of a growing panel */
internal class GrowShape(private val bounds: Rect, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(bounds, CornerRadius(corner.coerceAtMost(bounds.minDimension / 2f))))
}
