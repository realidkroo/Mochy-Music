// the controls a module keeps at the foot of its lyrics and queue pages, as the pages see them

package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop

@Stable
class PageControls(/** whether they slide away while someone reads */ val mayHide: Boolean) {
    // written as the controls are measured and read as the page is, so a taller strip never recomposes the lyrics
    internal var measured by mutableStateOf(0.dp)
    private var wakes by mutableIntStateOf(0)

    /** the page's own word on whether they're out of the way right now */
    var hidden by mutableStateOf(false)

    fun height(): Dp = measured

    /** a tap wants them back */
    fun wake() {
        wakes++
    }

    internal fun woken(): Int = wakes
}

@Composable
internal fun WakeControls(controls: PageControls?, show: () -> Unit) {
    if (controls == null) return
    LaunchedEffect(controls) { snapshotFlow(controls::woken).drop(1).collect { show() } }
}
