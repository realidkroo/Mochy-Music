package com.mochyy.mochymusic.ui.player.lockscreen

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.LockScreenIosCardShowCodecBadgeKey
import com.mochyy.mochymusic.constants.LockScreenIosCardShowLyricsKey
import com.mochyy.mochymusic.constants.LockScreenIosCardSurfaceStyleKey
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.studio.inert
import com.mochyy.mochymusic.ui.player.styles.rememberDurationMs
import com.mochyy.mochymusic.ui.player.styles.rememberLivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics
import com.mochyy.mochymusic.ui.player.styles.withLyricsOffset
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.utils.rememberPreference

/**
 * iOS-style expanded player lock screen preset ("IOS_CARD"):
 * 3 clear zones:
 * 1. Top prominent clock & date header.
 * 2. Center square artwork card with smooth rounded corners matching the card junction.
 * 3. Compact frosted/glass/solid bottom card with left-aligned title/artist, high-contrast like button, progress with times, and centered transport row.
 */
@Composable
fun IosCardLockScreen(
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

    // Persistent preferences for IOS_CARD
    val showLyrics by rememberPreference(LockScreenIosCardShowLyricsKey, defaultValue = false)
    val showCodecBadge by rememberPreference(LockScreenIosCardShowCodecBadgeKey, defaultValue = false)
    val surfaceStyle by rememberPreference(LockScreenIosCardSurfaceStyleKey, defaultValue = "FROSTED")

    val position = rememberLivePosition(preview = preview)
    val lyricsPosition = position.withLyricsOffset()
    val duration = rememberDurationMs()
    val lyrics = rememberStyleLyrics(readings = live)
    val time = rememberLockScreenTime(live)

    var seeking by remember { mutableStateOf(false) }

    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C0E12))
            .then(if (preview) Modifier.inert() else Modifier),
    ) {
        val w = maxWidth
        val artworkUrl = track.thumbnailUrl

        // Full-bleed blurred background with dark contrast veil
        Box(modifier = Modifier.fillMaxSize()) {
            if (artworkUrl != null) {
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val veil = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.45f),
                            0.5f to Color.Black.copy(alpha = 0.40f),
                            1f to Color.Black.copy(alpha = 0.65f),
                        )
                        onDrawBehind { drawRect(veil) }
                    },
            )
        }

        // Main Stack (Clock + Unified Media Block)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = statusTop + 16.dp, bottom = navBottom + 20.dp),
        ) {
            // Zone 1: Prominent iOS-style Clock & Date Header centered at top
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = time.time.ifEmpty { "12:00" },
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 48.sp,
                        color = Color.White,
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.4f), offset = Offset(0f, 2f), blurRadius = 10f),
                    ),
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = time.date.ifEmpty { "Today" },
                    style = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.3f), offset = Offset(0f, 1f), blurRadius = 6f),
                    ),
                )
            }

            Spacer(Modifier.height(18.dp))

            // Optional reubicable lyrics
            if (showLyrics && lyrics.lines.isNotEmpty()) {
                LockScreenFlowingLyrics(
                    lines = lyrics.lines,
                    fallbackPosition = lyricsPosition,
                    live = live,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Spacer(Modifier.height(10.dp))
            }

            // Zones 2 & 3: Unified Media Block with matching radii (no micro-halos)
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Zone 2: Square Artwork Card with matching bottom corners
                val coverSize = (w - 48.dp).coerceIn(210.dp, 330.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverSize)
                        .shadow(elevation = 16.dp, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                        .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomStart = 10.dp, bottomEnd = 10.dp))
                        .background(Color(0xFF1E2026)),
                ) {
                    if (artworkUrl != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(artworkUrl.resize(900, 900))
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Zero distance with matching top corners on card to prevent micro-halos
                Spacer(Modifier.height(0.dp))

                // Zone 3: Bottom Frosted Card with matching top corners
                val cardBackground = when (surfaceStyle) {
                    "GLASS" -> Color.White.copy(alpha = 0.08f)
                    "SOLID" -> Color(0xFF16181D).copy(alpha = 0.88f)
                    else -> Color.White.copy(alpha = 0.14f) // FROSTED
                }
                val cardBorder = when (surfaceStyle) {
                    "GLASS" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)))
                    "SOLID" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)))
                    else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.12f)))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 28.dp, bottomEnd = 28.dp))
                        .background(cardBackground)
                        .border(width = 1.dp, brush = cardBorder, shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 28.dp, bottomEnd = 28.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Left-aligned Title & Artist + High-Contrast Like Button on right
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = track.title.ifEmpty { "Not Playing" },
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.5.sp,
                                        color = Color.White,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = track.artist.ifEmpty { "Mochy Music" },
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.5.sp,
                                        color = Color.White.copy(alpha = 0.72f),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (showCodecBadge) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "OPUS · 48.0 kHz",
                                        style = TextStyle(
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 10.sp,
                                            color = Color.White.copy(alpha = 0.5f),
                                        ),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            IosCardHighContrastLikeButton(
                                liked = track.liked,
                                enabled = live,
                                onClick = { connection?.toggleLike() },
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        // Progress Bar with elapsed & remaining times at the ends
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LockScreenProgressBar(
                                position = position,
                                duration = duration,
                                interactive = live,
                                onSeekingChange = { active -> seeking = active },
                                onSeek = { ms -> connection?.seekTo(ms) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = formatDuration(position.positionMs()),
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                    ),
                                )
                                Text(
                                    text = "-" + formatDuration((duration - position.positionMs()).coerceAtLeast(0L)),
                                    style = TextStyle(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                    ),
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        // Centered Transport Row
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LockScreenTransportRow(
                                isPlaying = isPlaying,
                                playbackState = playbackState,
                                canSkipPrevious = canSkipPrevious,
                                canSkipNext = canSkipNext,
                                interactive = live,
                                spacing = 34.dp,
                                modifier = Modifier.wrapContentWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

// High-contrast like button with increased translucent background opacity and subtle white border for clear visibility on bright/brown album covers
@Composable
private fun IosCardHighContrastLikeButton(
    liked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.82f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 700f),
        label = "iosLikePress",
    )
    val containerColor by animateColorAsState(
        targetValue = if (liked) Color.White else Color.White.copy(alpha = 0.32f),
        animationSpec = tween(200),
        label = "iosLikeContainer",
    )
    val iconTint by animateColorAsState(
        targetValue = if (liked) Color(0xFF141416) else Color.White,
        animationSpec = tween(200),
        label = "iosLikeTint",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(containerColor)
            .border(width = 0.75.dp, color = Color.White.copy(alpha = 0.38f), shape = CircleShape)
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

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
