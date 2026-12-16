package com.mochyy.mochymusic.ui.screens.setup

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.launch.LaunchGate
import com.mochyy.mochymusic.ui.utils.MochyMotion
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import kotlinx.coroutines.launch
import com.mochyy.mochymusic.ui.component.backdropClick

private val SetupBackdropShapes = Array(33) { RoundedCornerShape(it.dp) }

// a beat with the bones settled before the sheet slides over them
private const val SheetAfterIntroMillis = 120L

@Composable
fun SetupWizardContainer(
    isVisible: Boolean,
    isStacked: Boolean = false,
    modulePackOnly: Boolean = false,
    onModulePackDone: () -> Unit = {},
    onSetupCompleted: (String, Uri?) -> Unit,
    content: @Composable () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val overlayProgress = remember { Animatable(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isFirstLaunch by remember { mutableStateOf(true) }
    // the shown bar's height: this wraps the whole app, and the live one recomposed all of it each time the player hid the bars
    val topInset = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()

    LaunchedEffect(isVisible) {
        if (isVisible) {
            if (isFirstLaunch) {
                // first launch: the splash mark flies into home and its bones rise before onboarding comes up
                LaunchGate.awaitIntro()
                kotlinx.coroutines.delay(SheetAfterIntroMillis)
                isFirstLaunch = false
            }
            overlayProgress.animateTo(1f, MochyMotion.Sheet)
        } else {
            isFirstLaunch = false
            overlayProgress.animateTo(0f, MochyMotion.Sheet)
        }
    }

    val showOverlay by remember { derivedStateOf { overlayProgress.value > 0f } }
    // skip the extra root graphics layer once onboarding is dismissed so normal app rendering has zero overhead
    if (!isVisible && !showOverlay) {
        content()
        return
    }

    fun effectiveProgress(): Float {
        val dragProgress = (1f - (dragOffsetY / 1200f)).coerceIn(0f, 1f)
        return overlayProgress.value * dragProgress
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val backgroundTopEdge = topInset + 8.dp
        val foregroundTopEdge = if (isStacked) 0.dp else backgroundTopEdge + 12.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = effectiveProgress()
                    if (p > 0.001f) {
                        val scale = 1f - 0.08f * p
                        scaleX = scale
                        scaleY = scale

                        val targetTranslationY = topInset.toPx() + 8.dp.toPx() - (size.height * 0.04f)
                        translationY = targetTranslationY * p

                        clip = true
                        shape = SetupBackdropShapes[(32f * p).toInt().coerceIn(0, 32)]
                    } else {
                        clip = false
                    }
                }
        ) {
            content()
        }

        if (showOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val p = effectiveProgress().coerceIn(0f, 1f)
                        if (p > 0.001f) drawRect(Color.Black.copy(alpha = 0.7f * p))
                    }
                    .backdropClick()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = foregroundTopEdge)
                    .graphicsLayer {
                        val inverseProgress = 1f - overlayProgress.value
                        translationY = inverseProgress * (size.height * 1.15f) + dragOffsetY
                    }
            ) {
                SetupWizardScreen(
                    modulePackOnly = modulePackOnly,
                    onModulePackDone = onModulePackDone,
                    onComplete = onSetupCompleted,
                    onDrag = { delta ->
                        val resistance = 1f - (dragOffsetY / 2000f).coerceIn(0f, 0.8f)
                        val newOffset = dragOffsetY + delta * resistance
                        if (newOffset > 0) {
                            dragOffsetY = newOffset
                        }
                    },
                    onDragRelease = {
                        coroutineScope.launch {
                            androidx.compose.animation.core.animate(
                                initialValue = dragOffsetY,
                                targetValue = 0f,
                                animationSpec = MochyMotion.Sheet
                            ) { value, _ ->
                                dragOffsetY = value
                            }
                        }
                    }
                )
            }
        }
    }
}
