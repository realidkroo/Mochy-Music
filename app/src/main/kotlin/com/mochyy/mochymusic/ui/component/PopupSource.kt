// where a popup opens from: the last tap, where its panel lands around it, and the shape it grows through (docs/notes/popup-sheet.md)

package com.mochyy.mochymusic.ui.component

import android.os.SystemClock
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.PopupShow
import com.mochyy.mochymusic.modules.skin.SkinPopup
import com.mochyy.mochymusic.ui.theme.LookTheme

/** the last place a finger came down, so a menu can grow from what opened it without every button having to say where it is */
internal object PopupSource {
    private var spot = Offset.Unspecified
    private var touchedAt = 0L

    fun mark(positionInRoot: Offset) {
        spot = positionInRoot
        touchedAt = SystemClock.uptimeMillis()
    }

    /** null when nothing was touched just now: a tv remote, a notification, something that opened by itself */
    fun recent(): Offset? = spot.takeIf { it.isSpecified && SystemClock.uptimeMillis() - touchedAt < FreshMs }

    // long enough for a long press and a menu that looks a song up first
    private const val FreshMs = 2_500L
}

/** remembers every tap that lands anywhere inside, taking nothing away from what was tapped */
internal fun Modifier.marksPopupSource(): Modifier = composed {
    val placed = androidx.compose.runtime.remember { arrayOfNulls<LayoutCoordinates>(1) }
    onPlaced { placed[0] = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.changedToDown() } ?: continue
                val origin = placed[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
                PopupSource.mark(origin + down.position)
            }
        }
    }
}

/** the look's popup as it was when this one opened, and the tap it came from */
@Immutable
internal class PopupOpening(val look: SkinPopup, val values: Map<String, String>, val spot: Offset?) {
    companion object {
        /** null while the look leaves this kind of sheet a sheet */
        fun now(pages: Boolean): PopupOpening? {
            val sheet = ActiveSkin.sheet ?: return null
            val look = sheet.popup ?: return null
            // a look that flickers things in has a motion of its own for sheets
            if ((if (pages) look.pages else look.menus) != PopupShow.Popup || LookTheme.flickerMotion) return null
            return PopupOpening(look, sheet.values, PopupSource.recent())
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

// the panel lands over the tap (cover) or beside it, on the side with room, always whole inside [room]; [keepDown] holds the side once it's open
internal fun placePopup(
    spot: Offset?,
    reach: Float,
    panel: Size,
    room: Rect,
    cover: Boolean,
    gap: Float,
    keepDown: Boolean? = null,
): PopupPlace {
    val lowestTop = (room.bottom - panel.height).coerceAtLeast(room.top)
    val farthestLeft = (room.right - panel.width).coerceAtLeast(room.left)
    if (spot == null) {
        return PopupPlace((room.left + farthestLeft) / 2f, (room.top + lowestTop) / 2f, down = true)
    }
    val away = if (cover) -reach else reach + gap
    val hangsFrom = spot.y + away
    val standsOn = spot.y - away
    val below = room.bottom - hangsFrom
    val above = standsOn - room.top
    val down = keepDown ?: (panel.height <= below || below >= above)
    val across = (spot.x - room.left) / room.width.coerceAtLeast(1f)
    val left = when {
        across < 0.4f -> spot.x - reach
        across > 0.6f -> spot.x + reach - panel.width
        else -> spot.x - panel.width / 2f
    }
    return PopupPlace(
        left = left.coerceIn(room.left, farthestLeft),
        top = (if (down) hangsFrom else standsOn - panel.height).coerceIn(room.top, lowestTop),
        down = down,
    )
}

/** the little box the panel starts as, in the panel's own space: round the tap, or the nearest bit of the panel to it */
internal fun popupStart(spot: Offset?, reach: Float, place: PopupPlace, panel: Size): Rect {
    val half = minOf(reach, panel.width / 2f, panel.height / 2f)
    val x = (spot?.let { it.x - place.left } ?: (panel.width / 2f)).coerceIn(half, panel.width - half)
    val y = (spot?.let { it.y - place.top } ?: (panel.height / 2f)).coerceIn(half, panel.height - half)
    return Rect(x - half, y - half, x + half, y + half)
}

/** one frame of a growing panel */
internal class GrowShape(private val bounds: Rect, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(bounds, CornerRadius(corner.coerceAtMost(bounds.minDimension / 2f))))
}
