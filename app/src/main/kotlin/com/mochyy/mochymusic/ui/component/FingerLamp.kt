// a lamp under the finger on a wide piece of glass: soft, reaching far past what is touched, and gone once the finger is (docs/notes/module-glass.md)

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.ActiveSkin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Stable
internal class FingerLamp(private val scope: CoroutineScope) {
    private val lit = Animatable(0f)

    var at by mutableStateOf(Offset.Zero)
        private set
    val glow: Float get() = lit.value.coerceIn(0f, 1f)

    fun shine(finger: Offset) {
        at = finger
        if (lit.targetValue < 1f) scope.launch { lit.animateTo(1f, LampUp) }
    }

    fun goOut() {
        scope.launch {
            // a quick tap still gets to be seen
            if (lit.value < 0.7f) lit.animateTo(1f, tween(TapMs))
            lit.animateTo(0f, tween(OutMs))
        }
    }
}

/** the lamp for a piece of glass, null while no look asks for one */
@Composable
internal fun rememberFingerLamp(): FingerLamp? {
    val scope = rememberCoroutineScope()
    val wanted = (ActiveSkin.press?.lamp ?: 0f) > 0f
    return remember(scope, wanted) { if (wanted) FingerLamp(scope) else null }
}

/** the closed player's lamp: the sheet feels the finger, the pill's glass inside it is what lights up */
internal val LocalPillLamp = staticCompositionLocalOf<FingerLamp?> { null }

/** the lamp goes where the finger goes, and takes nothing from whoever wants the touch */
internal fun Modifier.carriesLamp(lamp: FingerLamp?, enabled: () -> Boolean = { true }): Modifier = if (lamp == null) this else pointerInput(lamp) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!enabled()) return@awaitEachGesture
        lamp.shine(down.position)
        try {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed || !enabled()) break
                lamp.shine(change.position)
            }
        } finally {
            lamp.goOut()
        }
    }
}

/** goes over the glass and under what stands on it, whoever holds it does the clipping */
internal fun Modifier.litBy(lamp: FingerLamp?, strength: Float = ActiveSkin.press?.lamp ?: 0f): Modifier = if (lamp == null || strength <= 0f) this else drawWithCache {
    val light = wideLamp(strength, LampRoom.toPx())
    onDrawBehind {
        val glow = lamp.glow
        if (glow < 0.004f) return@onDrawBehind
        val at = lamp.at
        translate(at.x, at.y) { drawRect(light, topLeft = -at, size = size, alpha = glow) }
    }
}

/** round the origin like the buttons' own, but it holds up close by and only then falls away */
internal fun wideLamp(strength: Float, reach: Float): Brush = Brush.radialGradient(
    *WideFall.map { (far, share) -> far to Color.White.copy(alpha = strength * share) }.toTypedArray(),
    center = Offset.Zero,
    radius = reach.coerceAtLeast(1f),
)

private val WideFall = listOf(0f to 1f, 0.15f to 0.95f, 0.275f to 0.81f, 0.36f to 0.69f, 0.55f to 0.42f, 0.715f to 0.2f, 0.85f to 0.07f, 1f to 0f)
internal val LampRoom = 200.dp
private val LampUp = spring<Float>(dampingRatio = 1f, stiffness = 900f)
private const val TapMs = 80
private const val OutMs = 320
