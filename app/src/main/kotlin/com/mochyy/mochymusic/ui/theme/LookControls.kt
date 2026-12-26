// the current look's own switches, sliders, dialogs and settings pages, each null while it leaves that part to mochy (docs/notes/look-controls.md)

package com.mochyy.mochymusic.ui.theme

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import com.mochyy.mochymusic.modules.skin.SkinChips
import com.mochyy.mochymusic.modules.skin.SkinColor
import com.mochyy.mochymusic.modules.skin.SkinDialog
import com.mochyy.mochymusic.modules.skin.SkinSegments
import com.mochyy.mochymusic.modules.skin.SkinSelect
import com.mochyy.mochymusic.modules.skin.SkinSettings
import com.mochyy.mochymusic.modules.skin.SkinSlider
import com.mochyy.mochymusic.modules.skin.SkinSwitch
import com.mochyy.mochymusic.ui.component.onChrome

internal object LookControls {
    val switch: SkinSwitch? get() = ActiveSkin.theme?.controls?.switch
    val slider: SkinSlider? get() = ActiveSkin.theme?.controls?.slider
    val segments: SkinSegments? get() = ActiveSkin.theme?.controls?.segments
    val select: SkinSelect? get() = ActiveSkin.theme?.controls?.select
    val chips: SkinChips? get() = ActiveSkin.theme?.controls?.chips
    val dialog: SkinDialog? get() = ActiveSkin.theme?.controls?.dialog
    val settings: SkinSettings? get() = ActiveSkin.theme?.settings

    /** a control's colour now: the look's accent where it has one, else the cover's */
    @Composable
    fun color(color: SkinColor): Color = color.onChrome(LookTheme.accent ?: MaterialTheme.colorScheme.primary, ActiveSkin.theme?.values.orEmpty())

    /** the same outside composition, for a colour that doesn't follow the cover */
    fun flatColor(color: SkinColor?): Color? = when (color) {
        null, SkinColor.Accent, SkinColor.Cover, SkinColor.Played, SkinColor.Remaining -> null
        else -> color.onChrome(LookTheme.accent ?: Color.White, ActiveSkin.theme?.values.orEmpty())
    }

    /** what the look's settings cards are filled with, for the pages that draw cards of their own */
    val card: Color? get() = flatColor(settings?.card)
}

/** a line of the look's own round something, nothing at zero width */
internal fun Modifier.lookLine(width: Dp, color: Color?, shape: Shape): Modifier =
    if (width > 0.dp && color != null) border(width, color, shape) else this

/** a control's thumb: a soft shadow, its fill, and a glassy rim as it turns clear mid-move */
internal fun DrawScope.drawLookThumb(center: Offset, width: Float, height: Float, corner: Dp?, color: Color, shadow: Float, clear: Float) {
    val box = Rect(center.x - width / 2f, center.y - height / 2f, center.x + width / 2f, center.y + height / 2f)
    val radius = (corner?.toPx() ?: (minOf(width, height) / 2f)).coerceAtMost(minOf(width, height) / 2f)
    if (shadow > 0f) {
        // a few faint rings instead of a real blur, which would cost a layer per switch
        for (ring in 3 downTo 1) {
            val spread = ring * 1.1.dp.toPx()
            val soft = box.inflate(spread).translate(0f, 1.dp.toPx())
            drawRoundRect(Color.Black.copy(alpha = 0.09f * shadow), soft.topLeft, soft.size, CornerRadius(radius + spread))
        }
    }
    drawRoundRect(color.copy(alpha = color.alpha * (1f - clear)), box.topLeft, box.size, CornerRadius(radius))
    if (clear > 0.01f) {
        val line = 1.dp.toPx()
        val rim = box.deflate(line / 2f)
        drawRoundRect(Color.White.copy(alpha = 0.16f * clear), box.topLeft, box.size, CornerRadius(radius))
        drawRoundRect(Color.White.copy(alpha = 0.7f * clear), rim.topLeft, rim.size, CornerRadius(radius), Stroke(line))
    }
}
