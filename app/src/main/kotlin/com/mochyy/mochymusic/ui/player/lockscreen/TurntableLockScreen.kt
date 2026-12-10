package com.mochyy.mochymusic.ui.player.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.LocalArtworkColor
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.constants.PlayerCoverStyle
import com.mochyy.mochymusic.ui.player.customize.DiscCoverStack
import com.mochyy.mochymusic.ui.player.models.TrackInfo
import com.mochyy.mochymusic.ui.player.studio.inert
import com.mochyy.mochymusic.ui.utils.stableStatusBars

// Frame 166: moody dark artwork-tinted backdrop, centered clock, spinning vinyl record & tonearm, bottom-left title + artist + transport controls
@Composable
fun TurntableLockScreen(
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

    val seed = LocalArtworkColor.current
    val time = rememberLockScreenTime(live)
    val statusTop = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val deepTop = remember(seed) { lerp(Color(0xFF0A1016), seed, 0.14f) }
    val deepMid = remember(seed) { lerp(Color(0xFF070C11), seed, 0.08f) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF06090D))
            .then(if (preview) Modifier.inert() else Modifier),
    ) {
        val w = maxWidth
        val h = maxHeight

        // moody artwork-tinted dark studio glow behind the turntable
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val bg = Brush.verticalGradient(
                        0f to deepTop,
                        0.55f to deepMid,
                        1f to Color(0xFF040608),
                    )
                    val glow = Brush.radialGradient(
                        colors = listOf(seed.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.25f, size.height * 0.36f),
                        radius = size.maxDimension * 0.72f,
                    )
                    onDrawBehind {
                        drawRect(bg)
                        drawRect(glow)
                    }
                },
        )

        // centered turntable record & tonearm stage
        val stageTop = statusTop + 60.dp
        val stageHeight = (h * 0.68f).coerceAtLeast(240.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight)
                .offset(y = stageTop),
        ) {
            DiscCoverStack(
                style = PlayerCoverStyle.TURNTABLE,
                artworkUrl = track.thumbnailUrl,
                mediaId = track.mediaId,
                isPlaying = isPlaying,
                spinActive = live,
                editMode = preview,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // soft dark bottom fade so the bottom-left title and controls sit cleanly over the lower edge of the vinyl stage
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(h * 0.42f)
                .align(Alignment.BottomCenter)
                .drawWithCache {
                    val scrim = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color(0xFF05080B).copy(alpha = 0.72f),
                        0.78f to Color(0xFF05080B).copy(alpha = 0.94f),
                        1f to Color(0xFF05080B),
                    )
                    onDrawBehind { drawRect(scrim) }
                },
        )

        // centered top clock & date
        LockScreenClockHeader(
            time = time,
            alpha = 0.74f,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = statusTop + 26.dp),
        )

        // bottom-left inline title + artist and transport controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = navBottom + 44.dp),
        ) {
            LockScreenTitleInline(
                title = track.title,
                artist = track.artist,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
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
