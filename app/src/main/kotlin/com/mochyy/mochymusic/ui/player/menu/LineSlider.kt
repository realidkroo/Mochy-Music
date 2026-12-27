// LineSlider.kt

package com.mochyy.mochymusic.ui.player.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mochyy.mochymusic.ui.component.LookSliderBar
import com.mochyy.mochymusic.ui.component.reach
import com.mochyy.mochymusic.ui.theme.LookControls
import androidx.compose.ui.unit.dp

@Composable
fun LineSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    trackHeight: Dp = 6.dp,

    touchHeight: Dp = 28.dp,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.22f),
) {
    val widthPx = remember { mutableFloatStateOf(0f) }
    val latest by rememberUpdatedState(onValueChange)
    val look = LookControls.slider
    var held by remember { mutableStateOf(false) }

    fun report(x: Float) {
        val w = widthPx.floatValue
        if (w > 0f) latest((x / w).coerceIn(0f, 1f))
    }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .height(maxOf(touchHeight, look?.reach ?: 0.dp))
            .layout { measurable, constraints ->
                widthPx.floatValue = constraints.maxWidth.toFloat()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset -> report(offset.x) }
            }
            .pointerInput(Unit) {

                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        held = true
                        report(offset.x)
                    },
                    onDragEnd = { held = false },
                    onDragCancel = { held = false },
                    onHorizontalDrag = { change, _ -> report(change.position.x) },
                )
            }
    ) {
        if (look != null) {
            LookSliderBar(look, { value }, held = held, enabled = true)
            return@Box
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(com.mochyy.mochymusic.ui.theme.RoundedCornerShape(50))
                .background(inactiveColor)
        )
        Box(
            modifier = Modifier
                .height(trackHeight)
                .layout { measurable, constraints ->
                    val w = (constraints.maxWidth * value.coerceIn(0f, 1f)).toInt()
                    val placeable = measurable.measure(
                        Constraints.fixed(w.coerceAtLeast(0), constraints.maxHeight)
                    )
                    layout(constraints.maxWidth, placeable.height) { placeable.place(0, 0) }
                }
                .clip(com.mochyy.mochymusic.ui.theme.RoundedCornerShape(50))
                .background(activeColor)
        )
    }
}
