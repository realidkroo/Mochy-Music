// WidgetPreviewMorph.kt

package com.mochyy.mochymusic.widget

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import com.mochyy.mochymusic.ui.utils.MochyMotion

// the picker's own shared-bounds scopes: the app-wide pair is wired for navigation, and this sheet has no nav entry of its own
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalWidgetMorphScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalWidgetMorphVisibility = compositionLocalOf<AnimatedVisibilityScope?> { null }

// the style preview in the list, flying out to the confirmation's larger slot
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.widgetPreviewSource(key: String): Modifier = widgetPreviewBounds(key, zIndexInOverlay = 0f)

// the confirmation's slot, drawn over the list while the two swap
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.widgetPreviewTarget(key: String): Modifier = widgetPreviewBounds(key, zIndexInOverlay = 1f)

// both copies stay enabled, a match needs two of them: the flight is driven by the pair, so only the drawing of the one we are not flying to is hidden
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.widgetPreviewBounds(key: String, zIndexInOverlay: Float): Modifier {
    val scope = LocalWidgetMorphScope.current ?: return this
    val visibility = LocalWidgetMorphVisibility.current ?: return this
    // the incoming content of a transition is the one that owns the flight, this is the same check shared bounds makes internally
    val destination = visibility.transition.targetState == EnterExitState.Visible
    val flying = scope.isTransitionActive
    return with(scope) {
        this@widgetPreviewBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = visibility,
            enter = EnterTransition.None,
            exit = ExitTransition.None,
            boundsTransform = widgetMorphBounds,
            // same fit on both ends, a 2x2 must not stretch to fill the confirmation slot on the way in or out
            resizeMode = widgetMorphResize,
            zIndexInOverlay = zIndexInOverlay,
        )
    }
        // inside the shared bounds so the recorded layer itself is transparent: the other copy would otherwise
        // be a second widget stacked in the same moving frame, and it must stay in the tree for the match to exist
        .graphicsLayer { alpha = if (flying && !destination) 0f else 1f }
}

// fit and centre rather than fill: the widget keeps its own proportions at both ends of the flight
@OptIn(ExperimentalSharedTransitionApi::class)
private val widgetMorphResize = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Fit, Alignment.Center)

// the sheet's own spring, so the flight settles exactly like the sheet moving around it (bounds are Rects, so it needs their threshold)
@OptIn(ExperimentalSharedTransitionApi::class)
private val widgetMorphBounds = BoundsTransform { _, _ ->
    spring(
        dampingRatio = MochyMotion.Morph.dampingRatio,
        stiffness = MochyMotion.Morph.stiffness,
        visibilityThreshold = Rect.VisibilityThreshold,
    )
}
