package com.mochyy.mochymusic.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.spring
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

// from here on the bar shows, late enough that the buttons above it lead the way
private const val RideFrom = 0.6f

// how much further the bar has to come than the player it sits on, so it lands a touch after the buttons above it
private val RideRoom = 40.dp

// the app has settled by then, building the bar costs one frame nobody is looking at
private const val BuildAfterMs = 1400L

// past this the player counts as open
private const val OpenFrom = 0.98f

// the open player's bottom bar, built ahead of the first open so the way up never has to, whichever style it has
@Stable
internal class BottomBarRide(private val progress: () -> Float) {
    var built by mutableStateOf(progress() > OpenFrom)

    // runs only when the player was opened before the bar could be built, so it still comes up instead of popping in
    val late = Animatable(1f)

    /** any part of the player is up, the bar's own clocks and listeners rest until then */
    val awake: Boolean by derivedStateOf { progress() > 0.001f }

    /** the player is all the way up, or as good as */
    val open: Boolean by derivedStateOf { progress() > OpenFrom }

    fun landed(): Float = smoothstepF((progress() - RideFrom) / (1f - RideFrom)) * late.value
}

@Composable
internal fun rememberBottomBarRide(progress: () -> Float): BottomBarRide {
    val current by rememberUpdatedState(progress)
    val ride = remember { BottomBarRide { current() } }
    LaunchedEffect(ride) {
        if (ride.built) return@LaunchedEffect
        val openedFirst = withTimeoutOrNull(BuildAfterMs) { snapshotFlow { ride.open }.first { it } } != null
        // someone is opening it right now, so it's built once the player has landed
        if (!openedFirst) snapshotFlow { ride.open || !ride.awake }.first { it }
        if (ride.open) {
            ride.late.snapTo(0f)
            ride.built = true
            ride.late.animateTo(1f, MotionGroup.PLAYER.spring(dampingRatio = 1f, stiffness = 260f))
        } else {
            ride.built = true
        }
    }
    return ride
}

/** comes up with the player over the last of its way, a little behind it, and leaves the same way */
internal fun Modifier.ridesUp(ride: BottomBarRide): Modifier = graphicsLayer {
    val landed = ride.landed()
    alpha = landed
    translationY = (1f - landed) * RideRoom.toPx()
    // faded draw by draw, a buffer here would take the backdrop away from the tinted parts
    compositingStrategy = CompositingStrategy.ModulateAlpha
}
