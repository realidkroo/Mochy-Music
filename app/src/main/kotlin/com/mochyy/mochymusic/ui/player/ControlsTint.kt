package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.mochyy.mochymusic.ui.component.BackdropTintSupported
import com.mochyy.mochymusic.ui.component.BottomSheetState
import com.mochyy.mochymusic.ui.component.LocalBackdropTint
import com.mochyy.mochymusic.ui.player.flagship.AmbientColors

// the sheet's own fade is over by 85% of the way up, so the tint comes in over the last of it
private const val SheetTintFrom = 0.86f
private const val SheetTintOver = 0.12f

// the last bit of a fade is kept for the tint, a fading layer has no backdrop in it and the tint would show as a flat grey there
private const val TintHandoff = 0.08f

// a layer's alpha while its parts are this much shown: whole for the last bit, while the tint comes and goes
internal fun alphaBesideTint(shown: Float): Float = (shown / (1f - TintHandoff)).coerceIn(0f, 1f)

// how much of the tint a layer's parts get while they're this much shown: none until the layer is whole
internal fun tintBesideAlpha(shown: Float): Float = ((shown - (1f - TintHandoff)) / TintHandoff).coerceIn(0f, 1f)

// the backdrop's colour in the player's grey parts, only on the open player and gone again before the sheet starts to fade; null where they stay plain
@Composable
internal fun rememberControlsTint(
    sheet: BottomSheetState,
    colors: AmbientColors,
    // whether the colours follow the song, without them a white cover can't be told from a dark one
    enabled: Boolean,
    // the editor has pieces of the player lifted off it, away from the backdrop
    lifted: () -> Boolean,
): (() -> Float)? {
    val currentLifted by rememberUpdatedState(lifted)
    if (!enabled || !BackdropTintSupported) return null
    return remember(sheet, colors) {
        // settled at 0 or 1 nearly always, so the sheet's spring redraws none of the buttons
        val share = derivedStateOf {
            val open = ((sheet.progress - SheetTintFrom) / SheetTintOver).coerceIn(0f, 1f)
            // on a white cover the lift would end up as bright as the played part, so it stays plain there
            if (open <= 0f || currentLifted()) 0f else open * (1f - colors.glare().coerceIn(0f, 1f))
        }
        val read: () -> Float = { share.value }
        read
    }
}

// tints the grey parts of a layer that fades by itself, whose alpha has to come from alphaBesideTint
@Composable
internal fun FadingTint(tint: (() -> Float)?, shown: () -> Float, content: @Composable () -> Unit) {
    val currentShown by rememberUpdatedState(shown)
    val inside: (() -> Float)? = remember(tint) {
        tint?.let { whole ->
            val share = derivedStateOf { whole() * tintBesideAlpha(currentShown()) }
            val read: () -> Float = { share.value }
            read
        }
    }
    CompositionLocalProvider(LocalBackdropTint provides inside, content = content)
}
