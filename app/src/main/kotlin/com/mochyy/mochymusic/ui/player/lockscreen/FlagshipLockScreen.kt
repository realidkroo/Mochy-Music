package com.mochyy.mochymusic.ui.player.lockscreen

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.LockScreenFlagshipControlsKey
import com.mochyy.mochymusic.lyrics.LyricsEntry
import com.mochyy.mochymusic.lyrics.LyricsUtils
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.studio.inert
import com.mochyy.mochymusic.ui.player.styles.LivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberDurationMs
import com.mochyy.mochymusic.ui.player.styles.rememberLivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics
import com.mochyy.mochymusic.ui.player.styles.withLyricsOffset
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberPreference
import kotlin.math.roundToInt

// two copied/mirrored cover images stretched above and below the sharp square cover, with progressive blur melting both seams into the clock and controls
@Composable
fun FlagshipLockScreen(
    modifier: Modifier = Modifier,
    preview: Boolean = false,
) {
    val live = !preview
    val connection = LocalPlayerConnection.current
    val track = connection?.uiState?.trackInfo?.collectAsState()?.value ?: TrackInfo()
    val transport = connection?.uiState?.transportState?.collectAsState()?.value
    val isPlaying = transport?.isPlaying ?: false
    val playbackState = transport?.playbackState ?: 0
    val canSkipPrevious = transport?.canSkipPrevious ?: true
    val canSkipNext = transport?.canSkipNext ?: true

    val position = rememberLivePosition(animated = live)
    val lyricsPosition = position.withLyricsOffset()
    val duration = rememberDurationMs()
    val lyrics = rememberStyleLyrics(readings = live)
    val time = rememberLockScreenTime(live)

    var showControls by rememberPreference(LockScreenFlagshipControlsKey, defaultValue = true)
    val effectiveControls = if (preview) true else showControls

    val glassState = remember { GlassState() }
    val blurAvailable = live && rememberGlassBlurAvailable()
    val smooth = Build.VERSION.SDK_INT >= 33 && LocalBlurQuality.current == BlurQuality.HIGH
    val preApi31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    val density = LocalDensity.current
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E10))
            .then(if (preview) Modifier.inert() else Modifier),
    ) {
        val w = maxWidth
        val h = maxHeight
        // square album art in the upper-middle, leaving room above for the top blurred copy + clock and below for the bottom blurred copy + lyrics/controls
        val coverSize = minOf(w, h * 0.45f)
        val coverTop = (h * 0.145f).coerceAtLeast(statusTop + 54.dp)
        val coverBottom = coverTop + coverSize
        val overlap = coverSize * 0.14f
        val artworkUrl = track.thumbnailUrl

        // background layer captured into glassState: two copied mirrored images stretched top & bottom around the crisp center artwork
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurAvailable) Modifier.glassRoot(glassState) else Modifier),
        ) {
            if (artworkUrl != null) {
                // top copied image: vertically mirrored and stretched from top edge down past the cover's top seam
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverTop + overlap)
                        .align(Alignment.TopCenter)
                        .graphicsLayer { scaleY = -1f },
                )

                // bottom copied image: vertically mirrored and stretched from the cover's bottom seam all the way to the bottom edge
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((h - coverBottom + overlap).coerceAtLeast(1.dp))
                        .offset(y = coverBottom - overlap)
                        .graphicsLayer { scaleY = -1f },
                )

                // crisp square album artwork in the center; in preview/no-blur both top and bottom edges feather softly into the two blurred copies
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(artworkUrl.resize(900, 900))
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(coverSize)
                        .height(coverSize)
                        .align(Alignment.TopCenter)
                        .offset(y = coverTop)
                        .then(if (!blurAvailable) Modifier.bothVerticalEdgesFade() else Modifier),
                )
            }
        }

        // progressive blur overlays on top of both seams when live glass blur is available
        if (blurAvailable && artworkUrl != null) {
            val topBlurHeight = coverTop + coverSize * 0.17f
            val bottomBlurTop = (coverBottom - coverSize * 0.17f).coerceAtLeast(0.dp)
            val bottomBlurHeight = (h - bottomBlurTop + 16.dp).coerceAtLeast(1.dp)
            val topRadiusPx = with(density) { 40.dp.toPx() }
            val bottomRadiusPx = with(density) { 44.dp.toPx() }

            // top progressive blur: heavy over the top stretched copy & clock, melting to sharp into the top of the cover
            GlassPillBackground(
                state = glassState,
                blurRadius = { topRadiusPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (smooth) TopProgressiveMask else TopFlatMask,
                progressive = if (smooth || preApi31) BlurDirection.BottomToTop else null,
                progressiveRamp = 0.72f,
                fallbackMaskMode = 2,
                fallbackMaskParam = 0.08f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBlurHeight)
                    .align(Alignment.TopCenter),
            )

            // bottom progressive blur: melting from sharp at the cover's bottom edge into rich frost across lyrics and controls
            GlassPillBackground(
                state = glassState,
                blurRadius = { bottomRadiusPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (smooth) BottomProgressiveMask else BottomFlatMask,
                progressive = if (smooth || preApi31) BlurDirection.TopToBottom else null,
                progressiveRamp = 0.34f,
                fallbackMaskMode = 1,
                fallbackMaskParam = 0.08f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bottomBlurHeight)
                    .offset { IntOffset(0, bottomBlurTop.toPx().roundToInt()) },
            )
        }

        // subtle contrast scrims so the clock, lyrics, title and progress bar stay legible on bright album art
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(coverTop + 20.dp)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val topScrim = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.24f),
                        0.72f to Color.Black.copy(alpha = 0.10f),
                        1f to Color.Transparent,
                    )
                    onDrawBehind { drawRect(topScrim) }
                },
        )
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height((h - coverBottom + coverSize * 0.14f).coerceAtLeast(1.dp))
                .align(Alignment.BottomCenter)
                .drawWithCache {
                    val bottomScrim = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.28f to Color.Black.copy(alpha = 0.22f),
                        1f to Color.Black.copy(alpha = 0.42f),
                    )
                    onDrawBehind { drawRect(bottomScrim) }
                },
        )

        // centered clock & date over the top blurred band
        LockScreenClockHeader(
            time = time,
            alpha = 0.92f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = ((coverTop + statusTop) / 2f - 10.dp).coerceAtLeast(statusTop + 14.dp)),
        )

        // bottom stack: synced lyrics snippet + inline title/artist/circle button + progress bar + collapsible transport controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = navBottom + 40.dp),
        ) {
            if (lyrics.lines.isNotEmpty()) {
                LockScreenLyricsSnippet(
                    lines = lyrics.lines,
                    position = lyricsPosition,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(22.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LockScreenTitleInline(
                    title = track.title,
                    artist = track.artist,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                FlagshipControlsToggleDot(
                    expanded = effectiveControls,
                    enabled = live,
                    onClick = { showControls = !showControls },
                )
            }

            Spacer(Modifier.height(10.dp))

            LockScreenProgressBar(
                position = position,
                duration = duration,
                interactive = live,
                onSeek = { ms -> connection?.seekTo(ms) },
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(
                visible = effectiveControls,
                enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 360f)) + fadeIn(tween(200)),
                exit = shrinkVertically(spring(dampingRatio = 0.85f, stiffness = 360f)) + fadeOut(tween(150)),
            ) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    LockScreenTransportRow(
                        isPlaying = isPlaying,
                        playbackState = playbackState,
                        canSkipPrevious = canSkipPrevious,
                        canSkipNext = canSkipNext,
                        interactive = live,
                    )
                }
            }
        }
    }
}

// compact 4-line synced lyrics window (1 past line, 1 bright active line, 2 upcoming lines) matching the flagship lock screen mockup
@Composable
private fun LockScreenLyricsSnippet(
    lines: List<LyricsEntry>,
    position: LivePosition,
    modifier: Modifier = Modifier,
) {
    val current by remember(lines, position) {
        derivedStateOf { LyricsUtils.findCurrentLineIndex(lines, position.positionMs()) }
    }
    val activeIdx = current.coerceIn(0, (lines.size - 1).coerceAtLeast(0))
    val prevLine = if (activeIdx > 0) lines.getOrNull(activeIdx - 1)?.text else null
    val activeLine = lines.getOrNull(activeIdx)?.text.orEmpty()
    val next1 = lines.getOrNull(activeIdx + 1)?.text
    val next2 = lines.getOrNull(activeIdx + 2)?.text

    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        if (!prevLine.isNullOrBlank()) {
            Text(
                text = prevLine,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = 0.36f),
                ),
            )
        }
        if (activeLine.isNotBlank()) {
            Text(
                text = activeLine,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    lineHeight = 18.sp,
                    letterSpacing = (-0.02).em,
                    color = Color.White,
                ),
            )
        }
        if (!next1.isNullOrBlank()) {
            Text(
                text = next1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = 0.44f),
                ),
            )
        }
        if (!next2.isNullOrBlank()) {
            Text(
                text = next2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = 0.32f),
                ),
            )
        }
    }
}

// the clean white circle on the right of the title row: tapping smoothly toggles the transport controls row (iPhone 18 Pro - 5 <-> 6)
@Composable
private fun FlagshipControlsToggleDot(
    expanded: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "lockCirclePress",
    )
    val alpha by animateFloatAsState(
        targetValue = if (expanded) 1f else 0.88f,
        animationSpec = tween(180),
        label = "lockCircleAlpha",
    )
    Box(
        modifier = Modifier
            .size(22.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(Color.White)
            .then(
                if (enabled) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ) else Modifier
            ),
    )
}

// clean pill progress bar with direct drag & tap seek on the lock screen
@Composable
private fun LockScreenProgressBar(
    position: LivePosition,
    duration: Long,
    interactive: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .height(18.dp)
            .then(
                if (!interactive) Modifier else Modifier
                    .pointerInput(duration) {
                        detectTapGestures { offset ->
                            if (size.width > 0 && duration > 0L) {
                                val f = (offset.x / size.width).coerceIn(0f, 1f)
                                onSeek((f * duration).toLong())
                            }
                        }
                    }
                    .pointerInput(duration) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                if (size.width > 0) dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (size.width > 0) dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                dragging = false
                                if (duration > 0L) onSeek((dragFraction * duration).toLong())
                            },
                            onDragCancel = { dragging = false },
                        )
                    }
            )
            .drawBehind {
                val barHeight = (if (dragging) 6.5.dp else 4.5.dp).toPx()
                val top = (size.height - barHeight) / 2f
                val corner = CornerRadius(barHeight / 2f)
                val fraction = if (dragging) {
                    dragFraction
                } else {
                    (position.positionMs().toFloat() / duration.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                }
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.28f),
                    topLeft = Offset(0f, top),
                    size = Size(size.width, barHeight),
                    cornerRadius = corner,
                )
                val fillW = (size.width * fraction).coerceAtLeast(0f)
                if (fillW > 0f) {
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(0f, top),
                        size = Size(fillW, barHeight),
                        cornerRadius = corner,
                    )
                }
            },
    )
}

// feathers both top and bottom edges of the crisp center cover when live glass blur is off or in selector preview cards
private fun Modifier.bothVerticalEdgesFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val edge = 0.22f
        val mask = Brush.verticalGradient(
            0f to Color.Transparent,
            edge * 0.45f to Color.Black.copy(alpha = 0.45f),
            edge to Color.Black,
            1f - edge to Color.Black,
            1f - edge * 0.45f to Color.Black.copy(alpha = 0.45f),
            1f to Color.Transparent,
        )
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

private val TopProgressiveMask = Brush.verticalGradient(
    0f to Color.Black,
    0.94f to Color.Black,
    1f to Color.Transparent,
)

private val TopFlatMask = Brush.verticalGradient(
    0f to Color.Black,
    0.58f to Color.Black,
    0.82f to Color.Black.copy(alpha = 0.45f),
    1f to Color.Transparent,
)

private val BottomProgressiveMask = Brush.verticalGradient(
    0f to Color.Transparent,
    0.06f to Color.Black,
    1f to Color.Black,
)

private val BottomFlatMask = Brush.verticalGradient(
    0f to Color.Transparent,
    0.16f to Color.Black.copy(alpha = 0.45f),
    0.34f to Color.Black,
    1f to Color.Black,
)
