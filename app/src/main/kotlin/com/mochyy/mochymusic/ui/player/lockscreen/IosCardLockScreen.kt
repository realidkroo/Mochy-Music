package com.mochyy.mochymusic.ui.player.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.ui.player.flagship.BlurredCoverPicture
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.studio.inert
import com.mochyy.mochymusic.ui.player.styles.rememberDurationMs
import com.mochyy.mochymusic.ui.player.styles.rememberLivePosition
import com.mochyy.mochymusic.ui.player.styles.rememberStyleLyrics
import com.mochyy.mochymusic.ui.player.styles.withLyricsOffset
import com.mochyy.mochymusic.ui.utils.resize
import com.mochyy.mochymusic.ui.utils.stableStatusBars

/**
 * iOS-style expanded player lock screen preset ("iOS Card"):
 * 3 visual layers:
 * 1. Full-screen blurred album artwork background with dark contrast veil.
 * 2. Centered album cover card with wide rounded corners and subtle drop shadow.
 * 3. Translucent glassmorphism bottom card grouping title/artist, progress bar, and transport row.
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
        val h = maxHeight
        val artworkUrl = track.thumbnailUrl

        // Layer 1: Full-bleed blurred background with dark veil scrim for legibility
        Box(modifier = Modifier.fillMaxSize()) {
            if (artworkUrl != null) {
                BlurredCoverPicture(
                    url = artworkUrl,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // subtle dark gradient scrim overlay across full screen
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val veil = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.42f),
                            0.5f to Color.Black.copy(alpha = 0.38f),
                            1f to Color.Black.copy(alpha = 0.62f),
                        )
                        onDrawBehind { drawRect(veil) }
                    },
            )
        }

        // Top Clock Header
        LockScreenClockHeader(
            time = time,
            alpha = 0.94f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusTop + 18.dp),
        )

        // Layer 2: Main centered artwork card (iOS expanded player style)
        val coverSize = (minOf(w * 0.76f, h * 0.36f)).coerceIn(200.dp, 340.dp)
        val coverTop = statusTop + 84.dp

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = coverTop)
                .size(coverSize)
                .shadow(elevation = 16.dp, shape = RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF1E2026)),
        ) {
            if (artworkUrl != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(artworkUrl.resize(800, 800))
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // Bottom Column containing optional lyrics + translucent glass card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = navBottom + 28.dp),
        ) {
            if (lyrics.lines.isNotEmpty()) {
                LockScreenFlowingLyrics(
                    lines = lyrics.lines,
                    fallbackPosition = lyricsPosition,
                    live = live,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(16.dp))
            }

            // Layer 3: Translucent Glassmorphic Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.08f),
                            ),
                        ),
                        shape = RoundedCornerShape(28.dp),
                    )
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Inline Title, Artist & Like button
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
                                connection?.toggleLike()
                            },
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Progress bar
                    LockScreenProgressBar(
                        position = position,
                        duration = duration,
                        interactive = live,
                        onSeekingChange = { active ->
                            seeking = active
                        },
                        onSeek = { ms ->
                            connection?.seekTo(ms)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(16.dp))

                    // Transport Row (Play/Pause, Skip)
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
