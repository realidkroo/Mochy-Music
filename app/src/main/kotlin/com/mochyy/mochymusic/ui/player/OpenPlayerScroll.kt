package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState
import kotlinx.coroutines.flow.filterNotNull

/** how often a line of the player that's too long scrolls by: not at all while the player is down, unseen there it repainted the whole window every frame */
@Composable
internal fun scrollsWhileOpen(times: Int): Int {
    val sheet = LocalPlayerBottomSheetState.current ?: return times
    var open by remember(sheet) { mutableStateOf(sheet.progress > 0.98f) }
    LaunchedEffect(sheet) {
        // starts once it has landed and stops once it's all the way down, so a line never jumps back under a finger
        snapshotFlow {
            when {
                sheet.progress > 0.98f -> true
                sheet.progress < 0.001f -> false
                else -> null
            }
        }.filterNotNull().collect { open = it }
    }
    return if (open) times else 0
}
