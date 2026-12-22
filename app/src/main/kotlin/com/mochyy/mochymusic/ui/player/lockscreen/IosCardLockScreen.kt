package com.mochyy.mochymusic.ui.player.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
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
 * 2. Center square artwork card with smooth rounded corners.
 * 3. Compact frosted/glass/solid bottom card with left-aligned title/artist, like button, progress with times, and centered transport row.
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

            // Zones 2 & 3: Unified Media Block (Artwork Cover + Bottom Card sharing exact same width)
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Zone 2: Square Artwork Card
                val coverSize = (w - 48.dp).coerceIn(210.dp, 330.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(coverSize)
                        .shadow(elevation = 16.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 16.dp, bottomEnd = 16.dp))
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

                // Minimal distance (4.dp) between artwork cover and bottom card
                Spacer(Modifier.height(4.dp))

                // Zone 3: Bottom Frosted Card (left-aligned title/artist, like button, progress with times, centered transport)
                val cardBackground = when (surfaceStyle) {
                    "GLASS" -> Color.White.copy(alpha = 0.08f)
                    "SOLID" -> Color(0xFF16181D).copy(alpha = 0.88f)
                    else -> Color.White.copy(alpha = 0.14f) // FROSTED
                }
                val cardBorder = when (surfaceStyle) {
                    "GLASS" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f)))
                    "SOLID" -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.03f)))
                    else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f)))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 26.dp, bottomEnd = 26.dp))
                        .background(cardBackground)
                        .border(width = 1.dp, brush = cardBorder, shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 26.dp, bottomEnd = 26.dp))
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Left-aligned Title & Artist + Like Button on right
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
                            FlagshipLockLikeButton(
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

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
