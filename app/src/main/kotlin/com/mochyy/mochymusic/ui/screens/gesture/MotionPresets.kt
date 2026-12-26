// the ready-made curves on the animation curves page

package com.mochyy.mochymusic.ui.screens.gesture

import androidx.annotation.StringRes
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.motion.MotionCurve
import com.mochyy.mochymusic.ui.motion.MotionGroup

internal class MotionPreset(@StringRes val titleRes: Int, val curve: MotionCurve, val bouncy: Boolean = false)

private val SharedPresets = listOf(
    MotionPreset(R.string.motion_preset_smooth, MotionCurve(isSpring = true, seconds = 0.5f)),
    MotionPreset(R.string.motion_preset_snappy, MotionCurve(isSpring = true, seconds = 0.28f, bounce = 0.04f)),
    MotionPreset(R.string.motion_preset_bouncy, MotionCurve(isSpring = true, seconds = 0.5f, bounce = 0.3f), bouncy = true),
    MotionPreset(R.string.motion_preset_gentle, MotionCurve(isSpring = true, seconds = 0.75f)),
    MotionPreset(R.string.motion_preset_ease, MotionCurve(isSpring = false, seconds = 0.4f, x1 = 0.25f, y1 = 0.1f, x2 = 0.25f, y2 = 1f)),
    MotionPreset(R.string.motion_preset_sharp, MotionCurve(isSpring = false, seconds = 0.24f, x1 = 0.2f, y1 = 0f, x2 = 0f, y2 = 1f)),
    MotionPreset(R.string.motion_preset_overshoot, MotionCurve(isSpring = false, seconds = 0.45f, x1 = 0.34f, y1 = 1.4f, x2 = 0.64f, y2 = 1f), bouncy = true),
)

/** the group's own default first, then the shared ones, without the bouncy ones where nothing may bounce */
internal fun motionPresets(group: MotionGroup): List<MotionPreset> =
    listOf(MotionPreset(R.string.motion_preset_default, group.default)) +
        SharedPresets.filter { group.bounces || !it.bouncy }.map { MotionPreset(it.titleRes, group.safe(it.curve), it.bouncy) }

/** the same motion, whatever the numbers of the kind that isn't in use say */
internal fun MotionCurve.looksLike(other: MotionCurve): Boolean = isSpring == other.isSpring && seconds == other.seconds &&
    if (isSpring) bounce == other.bounce else x1 == other.x1 && y1 == other.y1 && x2 == other.x2 && y2 == other.y2
