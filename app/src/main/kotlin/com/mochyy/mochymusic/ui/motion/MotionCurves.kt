// the app's animation curves, one for each kind of motion, mirrored here from the settings so specs can read them anywhere

package com.mochyy.mochymusic.ui.motion

import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateOf
import com.mochyy.mochymusic.R

/** what a curve moves; [bounces] is false where going past the end would break something, like a fade or the player closing */
enum class MotionGroup(@StringRes val titleRes: Int, val default: MotionCurve, val bounces: Boolean = true) {
    SHEETS(R.string.motion_sheets, MotionCurve(isSpring = true, seconds = 0.42f, bounce = 0.05f)),
    PLAYER(R.string.motion_player, MotionCurve(isSpring = true, seconds = 0.46f), bounces = false),
    PAGES(R.string.motion_pages, MotionCurve(isSpring = true, seconds = 0.4f, bounce = 0.05f)),
    BARS(R.string.motion_bars, MotionCurve(isSpring = true, seconds = 0.38f, bounce = 0.05f)),
    TABS(R.string.motion_tabs, MotionCurve(isSpring = true, seconds = 0.4f, bounce = 0.08f)),
    TAPS(R.string.motion_taps, MotionCurve(isSpring = true, seconds = 0.3f, bounce = 0.12f)),
    FADES(R.string.motion_fades, MotionCurve(isSpring = false, seconds = 0.35f), bounces = false),
    ;

    /** [curve] kept inside what this kind of motion can take */
    fun safe(curve: MotionCurve): MotionCurve =
        if (bounces) curve else curve.copy(bounce = 0f, y1 = curve.y1.coerceIn(0f, 1f), y2 = curve.y2.coerceIn(0f, 1f))
}

object MotionCurves {
    private val states = MotionGroup.entries.map { mutableStateOf(it.default) }

    operator fun get(group: MotionGroup): MotionCurve = states[group.ordinal].value

    /** what the setting holds, only the curves someone changed; the rest go back to their defaults */
    fun load(saved: String?) {
        val changed = decode(saved)
        MotionGroup.entries.forEach { states[it.ordinal].value = changed[it] ?: it.default }
    }

    fun decode(saved: String?): Map<MotionGroup, MotionCurve> = saved.orEmpty().split(';').mapNotNull { entry ->
        val group = MotionGroup.entries.firstOrNull { it.name == entry.substringBefore('=') } ?: return@mapNotNull null
        MotionCurve.decode(entry.substringAfter('='))?.let { group to group.safe(it) }
    }.toMap()

    fun encode(curves: Map<MotionGroup, MotionCurve>): String = curves
        .filter { (group, curve) -> curve != group.default }
        .map { (group, curve) -> "${group.name}=${curve.encode()}" }
        .joinToString(";")
}
