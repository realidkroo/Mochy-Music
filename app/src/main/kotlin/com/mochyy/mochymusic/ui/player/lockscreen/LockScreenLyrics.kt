package com.mochyy.mochymusic.ui.player.lockscreen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.LyricsHighBloomKey
import com.mochyy.mochymusic.constants.LyricsMotionStyle
import com.mochyy.mochymusic.constants.LyricsMotionStyleKey
import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.lyrics.LyricsUtils
import com.mochyy.mochymusic.ui.player.KaraokeSweepText
import com.mochyy.mochymusic.ui.player.LyricsAlignment
import com.mochyy.mochymusic.ui.player.LyricsInterludeDots
import com.mochyy.mochymusic.ui.player.PlaybackClock
import com.mochyy.mochymusic.ui.player.SweepProbe
import com.mochyy.mochymusic.ui.player.TickerSlot
import com.mochyy.mochymusic.ui.player.alignmentFor
import com.mochyy.mochymusic.ui.player.rememberLyricsMirrored
import com.mochyy.mochymusic.ui.player.rememberShownLyric
import com.mochyy.mochymusic.ui.player.smoothstepF
import com.mochyy.mochymusic.ui.player.splitBackingVocal
import com.mochyy.mochymusic.ui.player.tickerSlot
import com.mochyy.mochymusic.ui.player.styles.isRtlText
import com.mochyy.mochymusic.ui.player.usesAgentAlignment
import com.mochyy.mochymusic.ui.player.spacedFor
import com.mochyy.mochymusic.ui.player.withLetterMotionFeatures
import com.mochyy.mochymusic.ui.player.styles.LivePosition
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.utils.AppMotion
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

private val LockActiveFontSize = 15.5.sp
private val LockActiveLineHeight = 21.sp
private val LockActiveRowHeight = 25.dp
private const val LockMotionScale = 15.5f / 32f
private val LockEdgeFade = 20.dp
private const val LockSweepKeepFraction = 0.60f
private const val LockSlideFollowSec = 0.32f
private const val LockUnsungAlpha = 0.45f

private val LockSubFontSize = 12.sp
private val LockSubLineHeight = 16.sp
private val LockSubRowHeight = 17.dp

private val LockRollSpring = spring(
    dampingRatio = 0.86f,
    stiffness = Spring.StiffnessLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)
private val LockFadeSpring = spring<Float>(dampingRatio = 1f, stiffness = Spring.StiffnessMediumLow)
private val LockScaleSpring = spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow)
private val LockListSpring = spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessLow)

// flowing 4-line lock screen lyrics matching the main player: karaoke word sweep, sideways scrolling with disappearing edges, smooth vertical flow, and left/center/right vocal alignment
@Composable
internal fun LockScreenFlowingLyrics(
    lines: List<LyricsEntry>,
    fallbackPosition: LivePosition,
    live: Boolean,
    modifier: Modifier = Modifier,
) {
    if (lines.isEmpty()) return

    val connection = LocalPlayerConnection.current
    val positionProvider: () -> Long = remember(connection, live, fallbackPosition) {
        if (live && connection != null) {
            val clock = PlaybackClock(connection) { connection.lyricsOffsetMs.value.toLong() }
            clock::invoke
        } else {
            { fallbackPosition.positionMs() }
        }
    }

    val slot = if (live && connection != null) {
        val observed by remember(lines, connection) {
            combine(connection.progressState, connection.lyricsOffsetMs) { progress, offsetMs ->
                tickerSlot(lines, progress.position + offsetMs)
            }.distinctUntilChanged()
        }.collectAsState(initial = tickerSlot(lines, positionProvider()))
        observed
    } else {
        remember(lines, fallbackPosition) {
            tickerSlot(lines, fallbackPosition.positionMs())
        }
    }

    val (motionStyle) = rememberEnumPreference(LyricsMotionStyleKey, defaultValue = LyricsMotionStyle.MOTION)
    val waveEnabled = motionStyle.shaded
    val (highBloom) = rememberPreference(LyricsHighBloomKey, defaultValue = true)

    val useAgentAlignment = remember(lines) { usesAgentAlignment(lines) }
    val mirrored = rememberLyricsMirrored(lines)

    val activeIdx = when (slot.kind) {
        TickerSlot.LINE, TickerSlot.END -> slot.index
        TickerSlot.GAP -> slot.index
        else -> -1
    }

    // 1 past line above the active line (skipping blank spacer entries)
    val pastIndex = remember(lines, activeIdx, slot.kind) {
        val start = if (slot.kind == TickerSlot.GAP) activeIdx else activeIdx - 1
        var i = start.coerceAtMost(lines.lastIndex)
        while (i >= 0 && lines[i].text.isBlank()) i--
        i
    }

    // 2 upcoming lines below the active line
    val firstUpcoming = when (slot.kind) {
        TickerSlot.LINE, TickerSlot.GAP -> slot.index + 1
        else -> lines.size
    }
    val upcomingIndices = remember(lines, firstUpcoming) {
        (firstUpcoming.coerceAtLeast(0) until lines.size)
            .filter { lines[it].text.isNotBlank() }
            .take(2)
    }

    val density = LocalDensity.current
    val activeRowPx = with(density) { LockActiveRowHeight.roundToPx() }
    val subStepPx = with(density) { (LockSubRowHeight + 3.dp).toPx() }

    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        // Past line: rolls gently upward and fades away
        AnimatedContent(
            targetState = pastIndex,
            transitionSpec = {
                val roll = (subStepPx * 0.9f).roundToInt()
                (slideInVertically(LockRollSpring) { roll } + fadeIn(LockFadeSpring))
                    .togetherWith(slideOutVertically(LockRollSpring) { -roll } + fadeOut(LockFadeSpring))
                    .using(SizeTransform(clip = false))
            },
            label = "lockLyricsPast",
            modifier = Modifier
                .fillMaxWidth()
                .height(LockSubRowHeight),
        ) { idx ->
            val entry = lines.getOrNull(idx)
            if (entry != null) {
                val align = alignmentFor(entry, useAgentAlignment, mirrored)
                LockSubLyricLine(
                    text = rememberShownLyric(entry).entry.text,
                    alignment = align,
                    alpha = 0.36f,
                    blur = 0.55.dp,
                )
            } else {
                Box(Modifier.fillMaxWidth().height(LockSubRowHeight))
            }
        }

        // Active line: flowing karaoke sweep, sideways scrolling with disappearing edges, aligned left/center/right
        AnimatedContent(
            targetState = slot,
            transitionSpec = {
                val targetAlign = when (targetState.kind) {
                    TickerSlot.LINE, TickerSlot.END -> lines.getOrNull(targetState.index)
                        ?.let { alignmentFor(it, useAgentAlignment, mirrored) } ?: LyricsAlignment.START
                    TickerSlot.GAP -> lines.getOrNull(targetState.index + 1)
                        ?.let { alignmentFor(it, useAgentAlignment, mirrored) } ?: LyricsAlignment.START
                    else -> LyricsAlignment.START
                }
                val origin = transformOriginFor(targetAlign)
                val rise = (activeRowPx * 0.85f).roundToInt()
                (slideInVertically(LockRollSpring) { rise } +
                    scaleIn(LockScaleSpring, LockSubFontSize.value / LockActiveFontSize.value, origin) +
                    fadeIn(LockFadeSpring, 0.45f))
                    .togetherWith(
                        slideOutVertically(LockRollSpring) { -rise } +
                            scaleOut(LockScaleSpring, 0.86f, origin) +
                            fadeOut(LockFadeSpring)
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "lockLyricsActive",
            modifier = Modifier
                .fillMaxWidth()
                .height(LockActiveRowHeight),
        ) { current ->
            when (current.kind) {
                TickerSlot.LINE, TickerSlot.END -> {
                    val entry = lines.getOrNull(current.index)
                    if (entry != null) {
                        val align = alignmentFor(entry, useAgentAlignment, mirrored)
                        LockActiveFlowLine(
                            entry = entry,
                            dim = current.kind == TickerSlot.END,
                            lineEndMs = LyricsUtils.lineEndMs(lines, current.index),
                            positionProvider = positionProvider,
                            alignment = align,
                            motionStyle = motionStyle,
                            waveEnabled = waveEnabled,
                            highBloom = highBloom,
                            live = live,
                        )
                    }
                }

                TickerSlot.GAP -> {
                    val startMs = if (current.index < 0) 0L else LyricsUtils.lineEndMs(lines, current.index)
                    val endMs = lines.getOrNull(current.index + 1)?.time ?: startMs
                    val align = lines.getOrNull(current.index + 1)
                        ?.let { alignmentFor(it, useAgentAlignment, mirrored) }
                        ?: LyricsAlignment.START
                    Box(
                        contentAlignment = boxAlignmentFor(align),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(LockActiveRowHeight),
                    ) {
                        LyricsInterludeDots(
                            startMs = startMs,
                            endMs = endMs,
                            positionProvider = positionProvider,
                            bloom = waveEnabled,
                            highBloom = highBloom,
                            alignment = align,
                            mirrored = mirrored,
                            modifier = Modifier.graphicsLayer {
                                scaleX = 0.42f
                                scaleY = 0.42f
                                transformOrigin = transformOriginFor(align)
                            },
                        )
                    }
                }

                else -> Box(Modifier.fillMaxWidth().height(LockActiveRowHeight))
            }
        }

        // Upcoming 2 lines: glide upward smoothly on each line advance, each with its own vocal alignment
        LockUpcomingStack(
            lines = lines,
            firstUpcoming = firstUpcoming,
            upcomingIndices = upcomingIndices,
            useAgentAlignment = useAgentAlignment,
            mirrored = mirrored,
            stepPx = subStepPx,
        )
    }
}

@Composable
private fun LockActiveFlowLine(
    entry: LyricsEntry,
    dim: Boolean,
    lineEndMs: Long,
    positionProvider: () -> Long,
    alignment: LyricsAlignment,
    motionStyle: LyricsMotionStyle,
    waveEnabled: Boolean,
    highBloom: Boolean,
    live: Boolean,
) {
    val line = rememberShownLyric(entry).entry
    val parts = remember(line.text, line.words) { splitBackingVocal(line.text, line.words) }
    val text = parts.lead.ifBlank { line.text }
    val words = parts.leadWords
    val karaoke = live && !dim && !words.isNullOrEmpty() && text.isNotEmpty()

    val probe = remember(entry) { SweepProbe() }
    val viewport = remember { mutableFloatStateOf(0f) }
    val scroll = remember(entry) { mutableFloatStateOf(0f) }

    val playingState = LocalPlayerConnection.current?.isPlaying?.collectAsState()

    // Critically-damped sideways scroll tracking the karaoke sweep (or line progress for line-synced lyrics)
    LaunchedEffect(entry, karaoke, live) {
        if (!live) {
            scroll.floatValue = 0f
            return@LaunchedEffect
        }
        var value = 0f
        var velocity = 0f
        var lastMs = -1L
        while (true) {
            var settled = false
            var hasOverflow = false
            withFrameMillis { frameMs ->
                val dt = if (lastMs < 0L) 0.016f else ((frameMs - lastMs) / 1000f).coerceIn(0f, 0.064f)
                lastMs = frameMs
                val overflow = (probe.textWidth - viewport.floatValue).coerceAtLeast(0f)
                hasOverflow = overflow > 0f
                val target = when {
                    overflow <= 0f -> 0f
                    karaoke -> (probe.travelled - viewport.floatValue * LockSweepKeepFraction).coerceIn(0f, overflow)
                    else -> {
                        val span = (lineEndMs - entry.time).coerceAtLeast(1L).toFloat()
                        val through = (positionProvider() - entry.time) / span
                        overflow * smoothstepF((through - 0.1f) / 0.75f)
                    }
                }
                val omega = 1f / LockSlideFollowSec
                val y = value - target
                val e = exp(-omega * dt)
                val tmp = (velocity + omega * y) * dt
                value = target + (y + tmp) * e
                velocity = (velocity - omega * tmp) * e
                if (abs(value - target) < 0.05f && abs(velocity) < 1f) {
                    value = target
                    velocity = 0f
                    settled = true
                }
                if (value != scroll.floatValue) scroll.floatValue = value
            }
            if (settled && (!hasOverflow || playingState?.value == false)) {
                lastMs = -1L
                delay(180L)
            }
        }
    }

    // a long line shows the end it's read from first and slides toward its other end
    val rtlText = remember(text) { isRtlText(text) }
    val overflows = probe.textWidth > viewport.floatValue + 0.5f
    val containerAlign = if (overflows) {
        if (rtlText) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft
    } else {
        boxAlignmentFor(alignment)
    }

    Box(
        contentAlignment = containerAlign,
        modifier = Modifier
            .fillMaxWidth()
            .height(LockActiveRowHeight)
            .onSizeChanged { viewport.floatValue = it.width.toFloat() }
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val overflow = (probe.textWidth - size.width).coerceAtLeast(0f)
                if (overflow <= 0f) return@drawWithContent
                val fade = LockEdgeFade.toPx()
                val left = if (rtlText) {
                    ((overflow - scroll.floatValue) / fade).coerceIn(0f, 1f)
                } else {
                    (scroll.floatValue / fade).coerceIn(0f, 1f)
                }
                val right = if (rtlText) {
                    (scroll.floatValue / fade).coerceIn(0f, 1f)
                } else {
                    ((overflow - scroll.floatValue) / fade).coerceIn(0f, 1f)
                }
                val edge = (fade / size.width).coerceIn(0f, 0.5f)
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 1f - left),
                        edge to Color.Black,
                        1f - edge to Color.Black,
                        1f to Color.Black.copy(alpha = 1f - right),
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    ) {
        Box(
            modifier = Modifier
                .wrapContentWidth(
                    align = if (overflows) {
                        if (rtlText) AbsoluteAlignment.Right else AbsoluteAlignment.Left
                    } else {
                        horizontalAlignmentFor(alignment)
                    },
                    unbounded = true,
                )
                .graphicsLayer {
                    translationX = if (rtlText) scroll.floatValue else -scroll.floatValue
                },
        ) {
            if (karaoke) {
                KaraokeSweepText(
                    text = text,
                    words = words,
                    positionProvider = positionProvider,
                    waveAmplitudeProvider = { if (waveEnabled) 1f else 0f },
                    riseAmplitudeProvider = { 1f },
                    baseColor = { Color.White.copy(alpha = LockUnsungAlpha) },
                    highlightColor = Color.White,
                    fontSize = LockActiveFontSize,
                    lineHeight = LockActiveLineHeight,
                    highBloom = highBloom,
                    motionStyle = motionStyle,
                    singleLine = true,
                    motionScale = LockMotionScale,
                    probe = probe,
                )
            } else {
                Text(
                    text = text,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = InterFontFamily,
                        fontSize = LockActiveFontSize,
                        lineHeight = LockActiveLineHeight,
                        letterSpacing = (-0.02).em,
                    ).withLetterMotionFeatures(motionStyle.risesWords).spacedFor(text),
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = if (dim) 0.55f else 1f),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { probe.textWidth = it.size.width.toFloat() },
                )
            }
        }
    }
}

@Composable
private fun LockUpcomingStack(
    lines: List<LyricsEntry>,
    firstUpcoming: Int,
    upcomingIndices: List<Int>,
    useAgentAlignment: Boolean,
    mirrored: Boolean,
    stepPx: Float,
) {
    val listOffset = remember(lines) { Animatable(0f) }
    val currentFirst by rememberUpdatedState(firstUpcoming)

    LaunchedEffect(lines, stepPx) {
        var shownFrom = currentFirst
        listOffset.snapTo(0f)
        snapshotFlow { currentFirst }.collectLatest { first ->
            when {
                first > shownFrom -> listOffset.snapTo(listOffset.value + stepPx)
                first < shownFrom -> listOffset.snapTo(0f)
            }
            shownFrom = first
            listOffset.animateTo(0f, LockListSpring)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(LockSubRowHeight * 2 + 3.dp)
            .clipToBounds()
            .graphicsLayer { translationY = listOffset.value },
    ) {
        upcomingIndices.forEachIndexed { i, index ->
            key(index) {
                val entry = lines[index]
                val align = alignmentFor(entry, useAgentAlignment, mirrored)
                LockSubLyricLine(
                    text = rememberShownLyric(entry).entry.text,
                    alignment = align,
                    alpha = if (i == 0) 0.46f else 0.30f,
                    blur = if (i == 0) 0.45.dp else 0.85.dp,
                )
            }
        }
    }
}

@Composable
private fun LockSubLyricLine(
    text: String,
    alignment: LyricsAlignment,
    alpha: Float,
    blur: Dp,
) {
    val shownAlpha = remember { Animatable(alpha) }
    LaunchedEffect(alpha) { shownAlpha.animateTo(alpha, LockListSpring) }

    val textWidth = remember(text) { mutableFloatStateOf(0f) }
    val boxWidth = remember { mutableFloatStateOf(0f) }

    Box(
        contentAlignment = boxAlignmentFor(alignment),
        modifier = Modifier
            .fillMaxWidth()
            .height(LockSubRowHeight)
            .onSizeChanged { boxWidth.floatValue = it.width.toFloat() }
            .clipToBounds()
            .graphicsLayer {
                this.alpha = shownAlpha.value
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                if (textWidth.floatValue <= size.width + 0.5f) return@drawWithContent
                val edge = (LockEdgeFade.toPx() / size.width).coerceIn(0f, 0.35f)
                val brush = when (alignment) {
                    LyricsAlignment.START -> Brush.horizontalGradient(
                        0f to Color.Black,
                        1f - edge to Color.Black,
                        1f to Color.Transparent,
                    )
                    LyricsAlignment.END -> Brush.horizontalGradient(
                        0f to Color.Transparent,
                        edge to Color.Black,
                        1f to Color.Black,
                    )
                    LyricsAlignment.CENTER -> Brush.horizontalGradient(
                        0f to Color.Transparent,
                        edge to Color.Black,
                        1f - edge to Color.Black,
                        1f to Color.Transparent,
                    )
                }
                drawRect(brush = brush, blendMode = BlendMode.DstIn)
            },
    ) {
        Text(
            text = text,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            textAlign = when (alignment) {
                LyricsAlignment.START -> TextAlign.Start
                LyricsAlignment.CENTER -> TextAlign.Center
                LyricsAlignment.END -> TextAlign.End
            },
            style = TextStyle(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = LockSubFontSize,
                lineHeight = LockSubLineHeight,
                letterSpacing = (-0.01).em,
                color = Color.White,
            ).spacedFor(text),
            onTextLayout = { textWidth.floatValue = it.size.width.toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .blur(if (AppMotion.elementBlur) blur else 0.dp, BlurredEdgeTreatment.Unbounded),
        )
    }
}

private fun boxAlignmentFor(alignment: LyricsAlignment): Alignment = when (alignment) {
    LyricsAlignment.START -> Alignment.CenterStart
    LyricsAlignment.CENTER -> Alignment.Center
    LyricsAlignment.END -> Alignment.CenterEnd
}

private fun horizontalAlignmentFor(alignment: LyricsAlignment): Alignment.Horizontal = when (alignment) {
    LyricsAlignment.START -> Alignment.Start
    LyricsAlignment.CENTER -> Alignment.CenterHorizontally
    LyricsAlignment.END -> Alignment.End
}

private fun transformOriginFor(alignment: LyricsAlignment): TransformOrigin = when (alignment) {
    LyricsAlignment.START -> TransformOrigin(0f, 0.5f)
    LyricsAlignment.CENTER -> TransformOrigin(0.5f, 0.5f)
    LyricsAlignment.END -> TransformOrigin(1f, 0.5f)
}
