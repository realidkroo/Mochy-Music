package com.mochyy.mochymusic.ui.component

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSupported

// how much of the backdrop's own colour shows in the grey parts lying on it, 0 to 1 and read while drawing; null where they stay plain white
val LocalBackdropTint = staticCompositionLocalOf<(() -> Float)?> { null }

// the blend that lifts colours only exists from android 10, older phones keep the plain see-through white
internal val BackdropTintSupported: Boolean
    get() = BlendMode.ColorDodge.isSupported()

// a tint this faint isn't drawn, so a plain part costs the one draw it always did
internal const val HiddenTint = 0.004f

// a tinted part keeps half of its white, enough to be seen on a black backdrop; the rest of its light is the backdrop's
private const val WashKept = 0.5f

// how much a part lifts the backdrop: a little for the faintest white, more for a stronger one, never so much that a bright cover turns white
private const val LiftBase = 0.177f
private const val LiftPerAlpha = 0.55f

// the white left in a part of this strength once the backdrop colours it
internal fun washAlpha(plain: Float, share: Float): Float = plain * (1f - (1f - WashKept) * share)

// the grey that makes the backdrop under it brighter without washing its colour out, by 1 / (1 - level)
internal fun liftInk(plain: Float, share: Float): Color {
    val level = LiftBase + LiftPerAlpha * plain
    return Color(level, level, level, share)
}

// draws a see-through white shape so the backdrop's colour comes up through it, straight onto what's there with no layer or capture, so it follows a moving cover for free
internal inline fun DrawScope.drawTinted(color: Color, share: Float, draw: DrawScope.(Color, BlendMode) -> Unit) {
    val tinted = share.coerceIn(0f, 1f)
    if (tinted <= HiddenTint) {
        draw(color, BlendMode.SrcOver)
        return
    }
    draw(color.copy(alpha = washAlpha(color.alpha, tinted)), BlendMode.SrcOver)
    draw(liftInk(color.alpha, tinted), BlendMode.ColorDodge)
}
