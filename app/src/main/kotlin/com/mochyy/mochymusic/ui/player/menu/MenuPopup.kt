// a player menu handed to the app's popups, for a look that opens menus out of the button instead of up from the bottom

package com.mochyy.mochymusic.ui.player.menu

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import com.mochyy.mochymusic.ui.component.LocalPopupMenu
import com.mochyy.mochymusic.ui.component.LocalSheetHandleRoom
import com.mochyy.mochymusic.ui.component.PopupOpening
import com.mochyy.mochymusic.ui.component.PopupSheetState

@Composable
internal fun MenuSheetAsPopup(
    popups: PopupSheetState,
    opening: PopupOpening,
    onDismiss: () -> Unit,
    dismissEnabled: Boolean,
    content: @Composable ColumnScope.(dragHandle: Modifier) -> Unit,
) {
    // the popup is drawn far from here, so it takes this place's locals (the player, the view models, the accent) along
    val locals by rememberUpdatedState(currentCompositionLocalContext)
    val currentContent by rememberUpdatedState(content)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    DisposableEffect(popups) {
        var gone = false
        val close: () -> Unit = { popups.frames.lastOrNull { it.popup === opening }?.closing = true }
        popups.showPopup(opening, locked = !dismissEnabled, onClosed = { if (!gone) currentOnDismiss() }) {
            val column = this
            val menu = LocalPopupMenu.current
            CompositionLocalProvider(locals) {
                CompositionLocalProvider(
                    LocalPopupMenu provides menu,
                    LocalSheetHandleRoom provides null,
                    LocalMenuSheetClose provides close,
                ) {
                    currentContent(column, Modifier)
                }
            }
        }
        // whoever opened it dropped it (a row was tapped), so it folds away by itself
        onDispose {
            gone = true
            close()
        }
    }
}
