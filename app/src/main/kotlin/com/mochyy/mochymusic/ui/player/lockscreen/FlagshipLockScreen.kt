package com.mochyy.mochymusic.ui.player.lockscreen

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.ui.component.BlurDirection
import com.mochyy.mochymusic.ui.component.GlassPillBackground
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LocalBlurQuality
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.component.rememberGlassBlurAvailable
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.studio.inert
import com.mochyy.mochymusic.ui.player.styles.LivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberDurationMs
import com.mochyy.mochymusic.ui.player.styles.rememberLivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics
import com.mochyy.mochymusic.ui.player.styles.withLyricsOffset
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// how long transport buttons stay visible before smoothly collapsing so the seekbar & lyrics glide down
private const val ControlsAutoHideMs = 4_000L

// edgeless full-bleed cover with optimized progressive blur melting top and bottom seams into the clock and controls, flowing lyrics, like button, and auto-hiding transport row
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

    val position = rememberLivePosition(preview = preview)
    val lyricsPosition = position.withLyricsOffset()
    val duration = rememberDurationMs()
    val lyrics = rememberStyleLyrics(readings = live)
    val time = rememberLockScreenTime(live)

    // transport controls start visible and auto-hide after inactivity; tapping reveals/toggles them
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    var seeking by remember { mutableStateOf(false) }

    fun bumpControls() {
        controlsVisible = true
        interactionNonce++
    }

    LaunchedEffect(live, controlsVisible, interactionNonce, seeking) {
        if (!live || !controlsVisible || seeking) return@LaunchedEffect
        delay(ControlsAutoHideMs)
        controlsVisible = false
    }

    val effectiveControls = if (preview) true else controlsVisible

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
            .then(
                if (preview) {
                    Modifier.inert()
                } else {
                    Modifier.pointerInput(Unit) {
                        detectTapGestures {
                            if (controlsVisible) {
                                controlsVisible = false
                            } else {
                                bumpControls()
                            }
                        }
                    }
                }
            ),
    ) {
        val w = maxWidth
        val h = maxHeight
        // full-width square artwork in the upper-middle so both top & bottom edges melt edgelessly into the blurred extensions
        val coverSize = minOf(w, h * 0.48f)
        val coverTop = (h * 0.145f).coerceAtLeast(statusTop + 52.dp)
        val coverBottom = coverTop + coverSize
        val overlap = coverSize * 0.24f
        val artworkUrl = track.thumbnailUrl

        // background layer captured into glassState: pre-blurred full-bleed cover + soft-blended mirrored top/bottom extensions + edgeless feathered sharp cover
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (blurAvailable) Modifier.glassRoot(glassState) else Modifier),
        ) {
            if (artworkUrl != null) {
                // seamless pre-blurred base so no pixel anywhere can ever expose a hard seam
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier.fillMaxSize(),
                )

                // top mirrored blurred extension softly fading at its inner (bottom) edge into the cover's upper tones
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverTop + overlap)
                        .align(Alignment.TopCenter)
                        .softBottomEdgeFade()
                        .graphicsLayer { scaleY = -1f },
                )

                // bottom mirrored blurred extension softly fading at its inner (top) edge into the cover's lower tones
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((h - coverBottom + overlap).coerceAtLeast(1.dp))
                        .offset(y = coverBottom - overlap)
                        .softTopEdgeFade()
                        .graphicsLayer { scaleY = -1f },
                )

                // crisp full-width album artwork whose top & bottom edges ALWAYS melt smoothly into the blurred backdrop
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(artworkUrl.resize(900, 900))
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverSize)
                        .align(Alignment.TopCenter)
                        .offset(y = coverTop)
                        .bothVerticalEdgesFade(),
                )
            }
        }

        // optimized downscaled progressive blur overlays calibrated so blur reaches full silky softness right across both cover fade zones
        if (blurAvailable && artworkUrl != null) {
            val topBlurHeight = coverTop + coverSize * 0.28f
            val bottomBlurTop = (coverBottom - coverSize * 0.28f).coerceAtLeast(0.dp)
            val bottomBlurHeight = (h - bottomBlurTop + 16.dp).coerceAtLeast(1.dp)
            val topRadiusPx = with(density) { 38.dp.toPx() }
            val bottomRadiusPx = with(density) { 42.dp.toPx() }

            // top progressive blur: starts clear inside the upper cover, blooms across the top feather into rich frost behind the clock
            GlassPillBackground(
                state = glassState,
                blurRadius = { topRadiusPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (smooth) TopProgressiveMask else TopFlatMask,
                progressive = if (smooth || preApi31) BlurDirection.BottomToTop else null,
                progressiveRamp = 0.52f,
                fallbackMaskMode = 2,
                fallbackMaskParam = 0.08f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(topBlurHeight)
                    .align(Alignment.TopCenter),
            )

            // bottom progressive blur: starts clear inside the lower cover, blooms across the bottom feather into rich frost behind lyrics & controls
            GlassPillBackground(
                state = glassState,
                blurRadius = { bottomRadiusPx },
                tileMode = android.graphics.Shader.TileMode.CLAMP,
                mask = if (smooth) BottomProgressiveMask else BottomFlatMask,
                progressive = if (smooth || preApi31) BlurDirection.TopToBottom else null,
                progressiveRamp = 0.26f,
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
                .height(coverTop + 28.dp)
                .align(Alignment.TopCenter)
                .drawWithCache {
                    val topScrim = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.28f),
                        0.68f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Transparent,
                    )
                    onDrawBehind { drawRect(topScrim) }
                },
        )
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height((h - coverBottom + coverSize * 0.22f).coerceAtLeast(1.dp))
                .align(Alignment.BottomCenter)
                .drawWithCache {
                    val bottomScrim = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.30f to Color.Black.copy(alpha = 0.24f),
                        1f to Color.Black.copy(alpha = 0.48f),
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

        // bottom stack: flowing aligned lyrics + inline title/artist/like button + progress bar + auto-hiding transport controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = navBottom + 42.dp),
        ) {
            if (lyrics.lines.isNotEmpty()) {
                LockScreenFlowingLyrics(
                    lines = lyrics.lines,
                    fallbackPosition = lyricsPosition,
                    live = live,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(20.dp))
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
                FlagshipLockLikeButton(
                    liked = track.liked,
                    enabled = live,
                    onClick = {
                        bumpControls()
                        connection?.toggleLike()
                    },
                )
            }

            Spacer(Modifier.height(10.dp))

            LockScreenProgressBar(
                position = position,
                duration = duration,
                interactive = live,
                onSeekingChange = { active ->
                    seeking = active
                    if (active) bumpControls()
                },
                onSeek = { ms ->
                    bumpControls()
                    connection?.seekTo(ms)
                },
                modifier = Modifier.fillMaxWidth(),
            )

            AnimatedVisibility(
                visible = effectiveControls,
                enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 320f)) + fadeIn(tween(220)),
                exit = shrinkVertically(spring(dampingRatio = 0.88f, stiffness = 320f)) + fadeOut(tween(180)),
            ) {
                Column {
                    Spacer(Modifier.height(16.dp))
                    LockScreenTransportRow(
                        isPlaying = isPlaying,
                        playbackState = playbackState,
                        canSkipPrevious = canSkipPrevious,
                        canSkipNext = canSkipNext,
                        interactive = live,
                        onInteraction = { bumpControls() },
                    )
                }
            }
        }
    }
}

// circular like button on the right of the title row matching the flagship player's heart pill
@Composable
internal fun FlagshipLockLikeButton(
    liked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 700f),
        label = "lockLikePress",
    )
    val containerColor by animateColorAsState(
        targetValue = if (liked) Color.White else Color.White.copy(alpha = 0.22f),
        animationSpec = tween(200),
        label = "lockLikeContainer",
    )
    val iconTint by animateColorAsState(
        targetValue = if (liked) Color(0xFF141416) else Color.White,
        animationSpec = tween(200),
        label = "lockLikeTint",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(containerColor)
            .then(
                if (enabled) Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onClick,
                ) else Modifier
            ),
    ) {
        Icon(
            painter = painterResource(if (liked) R.drawable.ic_untitled_heart else R.drawable.ic_untitled_heart_unfill),
            contentDescription = stringResource(R.string.ps_action_like),
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
    }
}

// clean pill progress bar with direct drag & tap seek on the lock screen
@Composable
internal fun LockScreenProgressBar(
    position: LivePosition,
    duration: Long,
    interactive: Boolean,
    onSeekingChange: (Boolean) -> Unit,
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
                                onSeekingChange(true)
                                if (size.width > 0) dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                if (size.width > 0) dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                dragging = false
                                onSeekingChange(false)
                                if (duration > 0L) onSeek((dragFraction * duration).toLong())
                            },
                            onDragCancel = {
                                dragging = false
                                onSeekingChange(false)
                            },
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

// smoothstep vertical feather on BOTH top and bottom edges of the crisp center cover so it melts completely edgelessly into the blurred backdrop
private fun Modifier.bothVerticalEdgesFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val topEdge = 0.20f
        val bottomEdge = 0.22f
        val stops = buildList {
            for (i in 0..8) {
                val t = i / 8f
                val s = t * t * (3f - 2f * t)
                add((t * topEdge) to Color.Black.copy(alpha = s))
            }
            for (i in 0..8) {
                val t = i / 8f
                val s = t * t * (3f - 2f * t)
                add((1f - bottomEdge + t * bottomEdge) to Color.Black.copy(alpha = 1f - s))
            }
        }.toTypedArray()
        val mask = Brush.verticalGradient(*stops)
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

// feathers the bottom of the top mirrored extension into the full-bleed base
private fun Modifier.softBottomEdgeFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val mask = Brush.verticalGradient(
            0f to Color.Black,
            0.70f to Color.Black,
            1f to Color.Transparent,
        )
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }

// feathers the top of the bottom mirrored extension into the full-bleed base
private fun Modifier.softTopEdgeFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val mask = Brush.verticalGradient(
            0f to Color.Transparent,
            0.22f to Color.Black,
            1f to Color.Black,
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
    *Array(9) { i ->
        val t = i / 8f
        val s = t * t * (3f - 2f * t)
        (0.45f + t * 0.55f) to Color.Black.copy(alpha = 1f - s)
    },
)

private val BottomProgressiveMask = Brush.verticalGradient(
    0f to Color.Transparent,
    0.05f to Color.Black,
    1f to Color.Black,
)

private val BottomFlatMask = Brush.verticalGradient(
    *Array(9) { i ->
        val t = i / 8f
        val s = t * t * (3f - 2f * t)
        (t * 0.36f) to Color.Black.copy(alpha = s)
    },
    1f to Color.Black,
)
