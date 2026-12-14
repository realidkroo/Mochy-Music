// DraggableScrollBarOverlay.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

@Composable
fun DraggableScrollbar(
    scrollState: LazyListState,
    modifier: Modifier = Modifier,
    thumbColor: Color = LocalContentColor.current.copy(alpha = 0.8f),
    thumbColorActive: Color = MaterialTheme.colorScheme.secondary,
    thumbHeight: Dp = 72.dp,
    thumbWidth: Dp = 8.dp,
    thumbCornerRadius: Dp = 4.dp,
    trackWidth: Dp = 24.dp,
    minItemCountForScroll: Int = 15,
    minScrollRangeForDrag: Int = 5,
    headerItems: Int = 0
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val currentHeaderItems by rememberUpdatedState(headerItems)
    var isDragging by remember { mutableStateOf(false) }
    var lastScrollTime by remember { mutableLongStateOf(0L) }
    var smoothedY by remember { mutableFloatStateOf(0f) }
    var smoothedThumbY by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    // kept out of snapshot state so computing thumb position never writes state inside derivedStateOf
    val lastThumbHolder = remember { FloatArray(1) }
    val animatedThumbY = remember { Animatable(0f) }

    val isScrollable by remember(scrollState, minItemCountForScroll) {
        derivedStateOf {
            val layoutInfo = scrollState.layoutInfo
            val total = layoutInfo.totalItemsCount
            val visible = layoutInfo.visibleItemsInfo.size
            val contentCount = total - currentHeaderItems
            contentCount > minItemCountForScroll && contentCount > visible
        }
    }

    if (!isScrollable) return

    var lastTargetIndex by remember { mutableIntStateOf(-1) }
    val constThumbHeight = with(density) { thumbHeight.toPx() }

    LaunchedEffect(scrollState, constThumbHeight, minScrollRangeForDrag) {
        snapshotFlow {
            val dragging = isDragging
            val scrolling = scrollState.isScrollInProgress
            val layoutInfo = scrollState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val totalContentItems = layoutInfo.totalItemsCount - currentHeaderItems
            val targetY = if (dragging) {
                smoothedThumbY
            } else if (visibleItems.isEmpty()) {
                lastThumbHolder[0]
            } else {
                val maxScrollIndex = max(1, totalContentItems - visibleItems.size)
                if (maxScrollIndex <= minScrollRangeForDrag) {
                    lastThumbHolder[0]
                } else {
                    val rawIndex = (scrollState.firstVisibleItemIndex - currentHeaderItems).coerceAtLeast(0)
                    val maxThumbY = (viewportHeightPx - constThumbHeight).coerceAtLeast(0f)
                    val scrollProgress = if (totalContentItems < 30) {
                        val currentProgress = rawIndex.toFloat() / maxScrollIndex
                        val previousProgress = if (maxThumbY > 0f) (lastThumbHolder[0] / maxThumbY).coerceIn(0f, 1f) else 0f
                        previousProgress * 0.8f + currentProgress * 0.2f
                    } else {
                        rawIndex.toFloat() / maxScrollIndex
                    }
                    val next = (scrollProgress * maxThumbY).coerceIn(0f, maxThumbY)
                    lastThumbHolder[0] = next
                    next
                }
            }
            Triple(targetY, dragging || (scrolling && totalContentItems >= 30), totalContentItems < 30)
        }.collectLatest { (targetY, snap, shortList) ->
            if (snap) {
                animatedThumbY.snapTo(targetY)
            } else {
                animatedThumbY.animateTo(
                    targetValue = targetY,
                    animationSpec = spring(
                        stiffness = if (shortList) 80f else 150f,
                        dampingRatio = if (shortList) 1.5f else 0.9f,
                    ),
                )
            }
        }
    }

    Box(
        modifier = modifier
            .width(trackWidth)
            .fillMaxHeight()
            .onSizeChanged { viewportHeightPx = it.height.toFloat() }
            .pointerInput(scrollState) {
                detectDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        lastTargetIndex = -1
                        val viewportHeight = size.height.toFloat()
                        val maxThumbY = (viewportHeight - constThumbHeight).coerceAtLeast(0f)
                        smoothedThumbY = (offset.y - constThumbHeight / 2).coerceIn(0f, maxThumbY)
                    },
                    onDragEnd = {
                        isDragging = false
                        lastScrollTime = 0L
                    },
                    onDragCancel = {
                        isDragging = false
                        lastScrollTime = 0L
                    }
                ) { change, _ ->
                    val currentTime = System.currentTimeMillis()
                    val viewportHeight = size.height.toFloat()
                    val maxThumbY = (viewportHeight - constThumbHeight).coerceAtLeast(0f)

                    val targetThumbY = (change.position.y - constThumbHeight / 2).coerceIn(0f, maxThumbY)

                    val layoutInfo = scrollState.layoutInfo
                    val headers = currentHeaderItems
                    val totalContentItems = layoutInfo.totalItemsCount - headers

                    val thumbSmoothingFactor = when {
                        totalContentItems < 20 -> 0.1f
                        totalContentItems < 50 -> 0.3f
                        else -> 0.7f
                    }

                    smoothedThumbY = smoothedThumbY * (1f - thumbSmoothingFactor) + targetThumbY * thumbSmoothingFactor

                    if (currentTime - lastScrollTime < 40) return@detectDragGestures
                    lastScrollTime = currentTime

                    val visibleItems = layoutInfo.visibleItemsInfo
                    if (visibleItems.isEmpty()) return@detectDragGestures

                    val maxScrollIndex = max(1, totalContentItems - visibleItems.size)

                    if (maxScrollIndex > minScrollRangeForDrag && size.height > 0 && layoutInfo.totalItemsCount > headers) {
                        val touchProgress = (change.position.y / size.height).coerceIn(0f, 1f)

                        val listSmoothingFactor = when {
                            totalContentItems < 20 -> 0.15f
                            totalContentItems < 50 -> 0.4f
                            else -> 0.8f
                        }

                        smoothedY = smoothedY * (1f - listSmoothingFactor) + touchProgress * listSmoothingFactor

                        val targetFractionalIndex = smoothedY * maxScrollIndex
                        val targetIndex = (headers + targetFractionalIndex.toInt())
                            .coerceIn(headers, layoutInfo.totalItemsCount - 1)

                        if (abs(targetIndex - lastTargetIndex) >= 1) {
                            lastTargetIndex = targetIndex
                            coroutineScope.launch {
                                try {
                                    scrollState.animateScrollToItem(
                                        index = targetIndex,
                                        scrollOffset = 0
                                    )
                                } catch (e: Exception) {
                                }
                            }
                        }
                    }
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .width(thumbWidth)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
        ) {
            val color = if (isDragging) thumbColorActive else thumbColor
            val cornerRadiusPx = thumbCornerRadius.toPx()

            drawRoundRect(
                color = color,
                topLeft = Offset(0f, animatedThumbY.value),
                size = Size(this.size.width, constThumbHeight),
                cornerRadius = CornerRadius(cornerRadiusPx)
            )
        }
    }
}
