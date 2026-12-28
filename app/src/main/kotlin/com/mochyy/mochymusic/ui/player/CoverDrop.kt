// how far the full cover's top was pulled down in the editor, what it leaves empty above is the cover itself turned over and blurred

package com.mochyy.mochymusic.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import com.mochyy.mochymusic.constants.PlayerCoverDropKey
import com.mochyy.mochymusic.ui.player.customize.coverDropMax
import com.mochyy.mochymusic.ui.player.customize.coverDropWhole
import com.mochyy.mochymusic.ui.player.studio.Motion
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.abs

/** past an end the cover only gives this share of the finger's travel */
private const val EndGive = 0.22f

@Stable
class CoverDrop internal constructor(private val motion: Motion, private val snapPx: Float) {
    /** a finger has the handle */
    var held by mutableStateOf(false)
        private set

    /** something that fills the whole cover lies over it, so the pull and its frost can't be seen */
    var covered by mutableStateOf(false)
        internal set

    // the finger's own place, without the give at the ends
    private var wanted = 0f

    private var width by mutableFloatStateOf(0f)
    private var region: () -> Float = { 0f }

    /** saves the pull in px */
    internal var save: (Float) -> Unit = {}

    internal fun setLimits(widthPx: Float, regionPx: () -> Float) {
        width = widthPx
        region = regionPx
    }

    private fun max(): Float = coverDropMax(width, region()).coerceAtLeast(0f)

    /** how far down the cover's top is right now, px; read while laying out or drawing only */
    fun now(): Float = if (held || motion.settling) motion.value else motion.value.coerceIn(0f, max())

    /** 0 at the top, 1 as low as it goes */
    fun share(): Float = max().let { if (it <= 0f) 0f else (now() / it).coerceIn(0f, 1f) }

    internal fun canMove(up: Boolean): Boolean = if (up) now() > 0.5f else now() < max() - 0.5f

    internal fun seed(px: Float) {
        if (!held && !motion.settling) motion.value = px
    }

    internal fun grab() {
        motion.value = now()
        wanted = motion.value
        held = true
    }

    /** moves with the finger; true when it passed a place worth feeling: an end, or the picture just whole */
    internal fun drag(dy: Float): Boolean {
        val before = wanted
        wanted += dy
        val end = max()
        motion.value = when {
            wanted < 0f -> wanted * EndGive
            wanted > end -> end + (wanted - end) * EndGive
            else -> wanted
        }
        return listOfNotNull(0f, coverDropWhole(width, region()), end).any { stop -> (before < stop) != (wanted < stop) }
    }

    /** let go: it stays where it is, or eases onto an end or the whole picture when it's close */
    internal fun release() {
        if (!held) return
        held = false
        settleAt(motion.value)
    }

    internal fun moveTo(share: Float) = settleAt(max() * share.coerceIn(0f, 1f))

    private fun settleAt(px: Float) {
        val end = max()
        val target = listOfNotNull(0f, coverDropWhole(width, region()), end).firstOrNull { abs(it - px) < snapPx } ?: px.coerceIn(0f, end)
        motion.animateTo(target)
        save(target)
    }
}

/** the full cover's pull, kept in the settings */
@Composable
internal fun rememberCoverDrop(): CoverDrop {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val (dropDp, saveDropDp) = rememberPreference(PlayerCoverDropKey, 0f)
    // seeded straight away, so the player opens with the cover where it was left
    val drop = remember(scope, density) { CoverDrop(Motion(scope, dropDp * density.density), snapPx = 12f * density.density) }
    drop.save = { px -> saveDropDp(px / density.density) }
    LaunchedEffect(drop, dropDp) { drop.seed(dropDp * density.density) }
    return drop
}
