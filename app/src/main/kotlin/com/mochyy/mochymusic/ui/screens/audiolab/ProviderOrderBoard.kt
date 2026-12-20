// the provider order on the audio quality page: numbered cards on a dotted board, held to move, swiped away to leave the order

package com.mochyy.mochymusic.ui.screens.audiolab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioQuality
import com.mochyy.mochymusic.constants.DownloadQuality
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.jiosaavn.JioSaavnModule
import com.mochyy.mochymusic.module.monochrome.MonochromeModule
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.modules.graph.QualityView
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.StackRow
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.screens.settings.appmanager.StackIconView
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val BoardSurface = Color(0xFF111113)
private val BoardDot = Color.White.copy(alpha = 0.065f)
private val ProviderCardSurface = Color(0xFF1D1D20)
private val ProviderCardLifted = Color(0xFF27272B)
private val StepCircleBg = Color(0xFF28282C)
private val DeleteTrayBg = Color(0xFF3E181B)
private val DeleteIconTint = Color(0xFFFF6961)
internal val MutedText = Color.White.copy(alpha = 0.54f)

@Composable
internal fun ProviderOrderBoard(
    slot: Slot,
    rows: List<StackRow>,
    qualities: Map<String, QualityView>,
    metered: Boolean,
    onReorder: (List<String>) -> Unit,
    onDelete: (StackRow) -> Unit,
    onOpenQuality: (StackRow) -> Unit,
    onEmptyClick: () -> Unit,
) {
    val haptics = LocalMochyHaptics.current
    val density = LocalDensity.current
    val fontExtra = 18.dp * (density.fontScale - 1f).coerceAtLeast(0f)
    val badgeSize = 26.dp
    val badgeToCardGap = 10.dp
    val badgeRowHeight = badgeSize + badgeToCardGap
    val cardHeight = 84.dp + fontExtra
    val stepGap = 14.dp
    val slotHeight = badgeRowHeight + cardHeight + stepGap
    val slotPx = with(density) { slotHeight.toPx() }
    val badgeRowPx = with(density) { badgeRowHeight.toPx() }
    val badgeCenterX = with(density) { (badgeSize / 2).toPx() }
    val badgeRadiusPx = with(density) { (badgeSize / 2).toPx() }

    var items by remember { mutableStateOf(rows) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var beforeOrder by remember { mutableStateOf<List<String>?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(rows) {
        if (draggingId == null) items = rows
    }

    val currentItems by rememberUpdatedState(items)
    val currentOnReorder by rememberUpdatedState(onReorder)

    fun startDrag(id: String) {
        if (currentItems.size <= 1) return
        draggingId = id
        beforeOrder = currentItems.map { it.id }
        dragOffset = 0f
        haptics.play(HapticCue.LONG_PRESS)
    }

    fun dragBy(id: String, dy: Float) {
        if (draggingId != id) return
        dragOffset += dy
        val list = currentItems
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + (dragOffset / slotPx).roundToInt()).coerceIn(0, list.size - 1)
        if (to != from) {
            items = list.toMutableList().apply { add(to, removeAt(from)) }
            dragOffset -= (to - from) * slotPx
            haptics.play(HapticCue.TICK)
        }
    }

    fun endDrag() {
        val was = beforeOrder
        draggingId = null
        beforeOrder = null
        dragOffset = 0f
        val now = currentItems.map { it.id }
        if (was != null && now != was) currentOnReorder(now)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .boardDots()
            .padding(16.dp),
    ) {
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onEmptyClick),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.aq_empty_order),
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = MutedText,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            val totalHeight = (slotHeight * items.size - stepGap).coerceAtLeast(badgeRowHeight + cardHeight)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight)
                    .drawBehind {
                        // the line that strings the numbers together, behind the cards
                        val lineEnd = (items.size - 1) * slotPx + badgeRowPx + 10.dp.toPx()
                        drawLine(
                            color = Color.White.copy(alpha = 0.14f),
                            start = Offset(badgeCenterX, badgeRadiusPx),
                            end = Offset(badgeCenterX, lineEnd.coerceAtMost(size.height)),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    },
            ) {
                // the numbers stay put on the line while the cards slide between them
                items.indices.forEach { slotIndex ->
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, (slotIndex * slotPx).roundToInt()) }
                            .size(badgeSize)
                            .clip(CircleShape)
                            .background(StepCircleBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = slotIndex + 1,
                            transitionSpec = {
                                val up = targetState < initialState
                                (slideInVertically(tween(200)) { if (up) it else -it } + fadeIn(tween(200))) togetherWith
                                    (slideOutVertically(tween(200)) { if (up) -it else it } + fadeOut(tween(150)))
                            },
                            label = "stepNum",
                        ) { n ->
                            Text(
                                text = "$n",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = Color.White,
                            )
                        }
                    }
                }

                // a long press picks a card up to move it, a swipe left takes it out of the order
                items.forEachIndexed { index, row ->
                    key(row.id) {
                        val isDragged = draggingId == row.id
                        val targetY = index * slotPx + badgeRowPx
                        val yAnim = remember { Animatable(targetY) }
                        val heldY = remember { floatArrayOf(targetY) }
                        var wasDragged by remember { mutableStateOf(false) }

                        LaunchedEffect(isDragged, targetY) {
                            if (!isDragged) {
                                if (wasDragged) yAnim.snapTo(heldY[0])
                                yAnim.animateTo(targetY, spring(dampingRatio = 0.82f, stiffness = 520f))
                            }
                            wasDragged = isDragged
                        }

                        val lift by animateFloatAsState(
                            targetValue = if (isDragged) 1f else 0f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f),
                            label = "cardLift",
                        )

                        val tags = remember(row.id, row.usable, row.needsSignIn, slot, qualities[row.id], metered) {
                            providerFormatTags(row, slot, qualities[row.id], metered)
                        }

                        SwipeableProviderCard(
                            row = row,
                            tags = tags,
                            height = cardHeight,
                            lifted = lift,
                            swipeEnabled = draggingId == null,
                            onDelete = { onDelete(row) },
                            onOpenQuality = {
                                haptics.play(HapticCue.TAP)
                                onOpenQuality(row)
                            },
                            modifier = Modifier
                                .zIndex(if (isDragged) 2f else 1f)
                                .offset {
                                    if (isDragged) heldY[0] = targetY + dragOffset
                                    IntOffset(0, (if (isDragged) heldY[0] else yAnim.value).roundToInt())
                                }
                                .pointerInput(row.id) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startDrag(row.id) },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragBy(row.id, amount.y)
                                        },
                                        onDragEnd = ::endDrag,
                                        onDragCancel = ::endDrag,
                                    )
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwipeableProviderCard(
    row: StackRow,
    tags: List<String>,
    height: androidx.compose.ui.unit.Dp,
    lifted: Float,
    swipeEnabled: Boolean,
    onDelete: () -> Unit,
    onOpenQuality: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalMochyHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val deleteThresholdPx = with(density) { 88.dp.toPx() }
    val maxSwipePx = with(density) { 140.dp.toPx() }
    val swipeX = remember { Animatable(0f) }
    var armed by remember { mutableStateOf(false) }

    LaunchedEffect(swipeEnabled) {
        if (!swipeEnabled && swipeX.value != 0f) {
            swipeX.snapTo(0f)
            armed = false
        }
    }

    val cardBg by animateColorAsState(
        targetValue = if (lifted > 0.2f) ProviderCardLifted else ProviderCardSurface,
        animationSpec = tween(160),
        label = "cardBg",
    )
    val dim = !row.usable

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                scaleX = 1f + 0.025f * lifted
                scaleY = 1f + 0.025f * lifted
                shadowElevation = 22f * lifted
                shape = RoundedCornerShape(22.dp)
                clip = true
            }
            // the swipe sits on the box that stays put, so the card sliding under the finger doesn't feed back into the drag
            .draggable(
                enabled = swipeEnabled,
                orientation = Orientation.Horizontal,
                state = rememberDraggableState { delta ->
                    val next = (swipeX.value + delta).coerceIn(-maxSwipePx, 0f)
                    scope.launch { swipeX.snapTo(next) }
                    val nowArmed = abs(next) >= deleteThresholdPx
                    if (nowArmed != armed) {
                        armed = nowArmed
                        if (nowArmed) haptics.play(HapticCue.TICK)
                    }
                },
                onDragStopped = {
                    if (abs(swipeX.value) >= deleteThresholdPx) {
                        haptics.play(HapticCue.REJECT)
                        armed = false
                        onDelete()
                    } else {
                        armed = false
                        scope.launch {
                            swipeX.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 500f))
                        }
                    }
                },
            ),
    ) {
        // the red tray behind only draws once a swipe starts, so a resting card has nothing peeking round its corners
        val reveal = (-swipeX.value / deleteThresholdPx).coerceIn(0f, 1f)
        if (reveal > 0.02f) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DeleteTrayBg.copy(alpha = reveal))
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val iconScale = 0.85f + 0.2f * reveal
                Icon(
                    painter = painterResource(R.drawable.delete),
                    contentDescription = stringResource(R.string.aq_remove_from_order),
                    tint = DeleteIconTint.copy(alpha = reveal),
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.aq_remove_from_order),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = DeleteIconTint.copy(alpha = reveal),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(swipeX.value.roundToInt(), 0) }
                .clip(RoundedCornerShape(22.dp))
                .background(cardBg)
                .clickable(onClick = onOpenQuality)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.graphicsLayer { alpha = if (dim) 0.48f else 1f }) {
                StackIconView(row.icon, row.name, size = 50)
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = if (dim) 0.58f else 1f },
            ) {
                Text(
                    text = row.name,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tags.take(2).forEach { tag ->
                        FormatChip(tag)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenQuality),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.settings),
                    contentDescription = stringResource(R.string.aq_module_settings, row.name),
                    tint = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun FormatChip(label: String) {
    Box(
        modifier = Modifier
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.sp,
            letterSpacing = 0.4.sp,
            color = Color.White.copy(alpha = 0.64f),
            maxLines = 1,
        )
    }
}

// the format and bitrate a provider gives at a quality, as the card's chips and the sheet's values write them
internal fun providerFormatTags(row: StackRow, slot: Slot, quality: QualityView?, metered: Boolean): List<String> {
    if (row.needsSignIn) return listOf(com.mochyy.mochymusic.App.string(com.mochyy.mochymusic.R.string.s3_provider_sign_in))
    if (!row.usable) return listOf(com.mochyy.mochymusic.App.string(com.mochyy.mochymusic.R.string.s3_provider_off))
    val picked = quality?.picked
    return formatTags(row.id, slot, picked, quality?.options?.firstOrNull { it.id == picked }?.label, metered)
}

internal fun formatTags(id: String, slot: Slot, picked: String?, pickedLabel: String?, metered: Boolean): List<String> {
    return when (id) {
        SourceModules.YouTubeId -> {
            if (slot == Slot.Download) {
                when (picked) {
                    DownloadQuality.MEDIUM.name -> listOf("AAC", "128 KBPS")
                    DownloadQuality.LOW.name -> listOf("OPUS", "64 KBPS")
                    else -> listOf("OPUS", "160 KBPS")
                }
            } else {
                when (picked) {
                    AudioQuality.HIGH.name -> listOf("OPUS", "160 KBPS")
                    AudioQuality.MEDIUM.name -> listOf("AAC", "128 KBPS")
                    AudioQuality.LOW.name -> listOf("OPUS", "64 KBPS")
                    else -> if (metered) listOf("AUTO", "AAC 128KBPS") else listOf("AUTO", "OPUS 160KBPS")
                }
            }
        }
        MonochromeModule.Id -> listOf("FLAC", "LOSSLESS")
        ServiceIds.NAVIDROME -> when (picked) {
            "raw" -> listOf("ORIGINAL", "LOSSLESS")
            "flac" -> listOf("FLAC", "LOSSLESS")
            "opus192" -> listOf("OPUS", "192 KBPS")
            "mp3_320" -> listOf("MP3", "320 KBPS")
            "mp3_192" -> listOf("MP3", "192 KBPS")
            else -> listOf("FLAC", "LOSSLESS")
        }
        ServiceIds.APPLE_MUSIC -> if (picked == "he64") listOf("HE-AAC", "64 KBPS") else listOf("AAC", "256 KBPS")
        JioSaavnModule.Id -> listOf("AAC", "${picked ?: JioSaavnModule.Option320} KBPS")
        else -> {
            if (pickedLabel.isNullOrBlank()) {
                listOf("AUDIO")
            } else {
                val upper = pickedLabel.trim().uppercase()
                val parts = upper.split(" · ", " - ", " / ", " ").filter { it.isNotBlank() }
                if (parts.size >= 2 && parts[0].length <= 10 && parts[1].length <= 10) {
                    listOf(parts[0], parts[1])
                } else {
                    listOf(upper.take(14))
                }
            }
        }
    }
}

// the board's dots: one small tile repeated by a shader, so dragging a card never draws hundreds of circles again
private fun Modifier.boardDots(): Modifier = drawWithCache {
    val step = 18.dp.toPx().roundToInt().coerceAtLeast(6)
    val bitmap = android.graphics.Bitmap.createBitmap(step, step, android.graphics.Bitmap.Config.ARGB_8888)
    android.graphics.Canvas(bitmap).drawCircle(
        step / 2f, step / 2f, 1.4.dp.toPx(),
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = BoardDot.toArgb() },
    )
    val brush = ShaderBrush(android.graphics.BitmapShader(bitmap, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT))
    onDrawBehind {
        drawRect(BoardSurface)
        drawRect(brush)
    }
}
