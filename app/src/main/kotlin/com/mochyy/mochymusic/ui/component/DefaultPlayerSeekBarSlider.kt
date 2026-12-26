package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mochyy.mochymusic.ui.theme.LookControls
import androidx.compose.ui.unit.dp

/** A settings slider that uses the player's default rounded seek-bar treatment. */
@Composable
fun DefaultPlayerSeekBarSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    val haptics = LocalMochyHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val isDragged by interactionSource.collectIsDraggedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val lastBucket = remember { intArrayOf(Int.MIN_VALUE) }
    val activeColor = if (enabled) MaterialTheme.colorScheme.onSurface else
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val inactiveColor = if (enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f) else
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    val look = LookControls.slider
    Slider(
        value = value,
        onValueChange = { next ->
            val span = valueRange.endInclusive - valueRange.start
            if (span > 0f) {
                val buckets = if (steps > 0) steps + 1 else 20
                val bucket = (((next - valueRange.start) / span).coerceIn(0f, 1f) * buckets).toInt()
                if (lastBucket[0] != Int.MIN_VALUE && bucket != lastBucket[0]) {
                    val cue = if (bucket == 0 || bucket == buckets) HapticCue.EDGE_BUMP else HapticCue.TICK
                    haptics.play(cue)
                }
                lastBucket[0] = bucket
            }
            onValueChange(next)
        },
        onValueChangeFinished = { lastBucket[0] = Int.MIN_VALUE },
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        interactionSource = interactionSource,
        thumb = { Spacer(Modifier.size(0.dp)) },
        track = { sliderState ->
            val range = sliderState.valueRange
            val span = (range.endInclusive - range.start).takeIf { it > 0f }
            val fraction = span?.let { (sliderState.value - range.start) / it } ?: 0f
            if (look != null) LookSliderBar(look, { fraction }, held = isDragged || isPressed, enabled = enabled) else SeekBarTrack(
                style = SeekBarStyle.DEFAULT,
                fraction = fraction,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                animateWave = false,
                active = isDragged || isPressed,
            )
        },
        modifier = modifier.fillMaxWidth().height(look?.reach ?: 28.dp),
    )
}
