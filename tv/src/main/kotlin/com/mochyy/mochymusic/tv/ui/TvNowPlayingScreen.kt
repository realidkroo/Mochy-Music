package com.mochyy.mochymusic.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvSettings
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.playback.PlaybackUiState
import kotlinx.coroutines.delay

@Composable
fun TvNowPlayingScreen(
    playback: PlaybackUiState,
    settings: TvSettings,
    isLiked: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleLike: (TvTrack) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
) {
    val track = playback.currentTrack
    if (track == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.nav_now_playing), style = TvText.Title)
        }
        return
    }

    var ambientMode by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var shiftStep by remember { mutableIntStateOf(0) }

    // Subtle 1-minute OLED burn-in pixel shift when enabled
    LaunchedEffect(settings.oledBurnInShift) {
        if (!settings.oledBurnInShift) {
            shiftStep = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(60_000L)
            shiftStep = (shiftStep + 1) % 4
        }
    }

    val oledOffset = when (shiftStep) {
        1 -> IntOffset(4, 2)
        2 -> IntOffset(-4, 2)
        3 -> IntOffset(0, -4)
        else -> IntOffset.Zero
    }

    val activeLyricIndex = remember(playback.lyrics, playback.positionMs) {
        if (playback.lyrics.isEmpty() || playback.lyrics.first().timeMs < 0L) -1
        else playback.lyrics.indexOfLast { it.timeMs <= playback.positionMs + 250L }
    }
    val lyricsListState = rememberLazyListState()
    LaunchedEffect(activeLyricIndex) {
        if (activeLyricIndex >= 0) {
            runCatching { lyricsListState.animateScrollToItem((activeLyricIndex - 1).coerceAtLeast(0)) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .offset { oledOffset }
            .padding(horizontal = TvSpace.OverscanX, vertical = TvSpace.OverscanY)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.MediaFastForward -> {
                        onSeekBy(10_000L)
                        true
                    }
                    Key.MediaRewind -> {
                        onSeekBy(-10_000L)
                        true
                    }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(36.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left column: large artwork, metadata, progress, transport
            Column(
                modifier = Modifier.weight(if (ambientMode) 0.42f else 0.48f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TvArtwork(
                    url = track.thumbnailUrl,
                    size = if (ambientMode) 260.dp else 220.dp,
                    shape = RoundedCornerShape(20.dp),
                )
                Text(track.title, style = TvText.Hero, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(track.artist, style = TvText.Section, maxLines = 1, overflow = TextOverflow.Ellipsis)

                if (playback.error != null) {
                    Text(playback.error, style = TvText.Sub.copy(color = Color(0xFFFF8A80)))
                }

                val progress = if (playback.durationMs > 0L) {
                    (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = TvColors.Accent,
                    trackColor = TvColors.CardFocused,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(playback.positionMs), style = TvText.Sub)
                    Text(
                        if (playback.isBuffering) stringResource(R.string.loading) else formatDuration(playback.durationMs),
                        style = TvText.Sub,
                    )
                }

                if (!ambientMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvPillButton(text = "Prev", onClick = onPrevious)
                        TvPillButton(
                            text = if (playback.isPlaying) stringResource(R.string.pause) else stringResource(R.string.play),
                            icon = Icons.Default.PlayArrow,
                            selected = true,
                            onClick = onTogglePlayPause,
                        )
                        TvPillButton(text = "Next", onClick = onNext)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvPillButton(
                            text = if (isLiked) "Liked" else "Like",
                            icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            selected = isLiked,
                            onClick = { onToggleLike(track) },
                        )
                        TvPillButton(
                            text = stringResource(R.string.shuffle),
                            selected = playback.shuffleEnabled,
                            onClick = onToggleShuffle,
                        )
                        TvPillButton(
                            text = if (playback.repeatOne) "Repeat 1" else "Repeat",
                            selected = playback.repeatOne,
                            onClick = onToggleRepeat,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val timerLabel = playback.sleepRemainingMinutes?.let { "${it}m" } ?: stringResource(R.string.sleep_off)
                        TvPillButton(
                            text = "${stringResource(R.string.sleep_timer)}: $timerLabel",
                            selected = playback.sleepRemainingMinutes != null,
                            onClick = onCycleSleepTimer,
                        )
                        TvPillButton(
                            text = stringResource(R.string.playing_next),
                            selected = showQueue,
                            onClick = { showQueue = !showQueue },
                        )
                        TvPillButton(
                            text = stringResource(R.string.living_room_mode),
                            onClick = { ambientMode = true; showQueue = false },
                        )
                    }
                } else {
                    TvPillButton(
                        text = "Exit ${stringResource(R.string.living_room_mode)}",
                        onClick = { ambientMode = false },
                    )
                }
            }

            // Right column: Large living-room synced lyrics
            Column(
                modifier = Modifier.weight(0.52f).fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(stringResource(R.string.lyrics), style = TvText.Section)
                Spacer(Modifier.height(10.dp))
                when {
                    playback.lyricsLoading -> Text(stringResource(R.string.loading), style = TvText.LyricInactive)
                    playback.lyrics.isEmpty() -> Text(stringResource(R.string.lyrics_unavailable), style = TvText.LyricInactive)
                    else -> {
                        LazyColumn(
                            state = lyricsListState,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(vertical = 24.dp),
                        ) {
                            itemsIndexed(playback.lyrics, key = { idx, line -> "${line.timeMs}#$idx" }) { idx, line ->
                                val isActive = idx == activeLyricIndex
                                Text(
                                    text = line.text,
                                    style = if (isActive) TvText.LyricActive else TvText.LyricInactive,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showQueue && playback.queue.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.playing_next), style = TvText.Section)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(playback.queue, key = { idx, item -> "${item.id}#$idx" }) { idx, item ->
                        Row(
                            modifier = Modifier
                                .width(220.dp)
                                .tvFocusable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.03f) {
                                    onPlayQueueIndex(idx)
                                }
                                .background(if (idx == playback.currentIndex) TvColors.CardFocused else TvColors.Surface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvArtwork(url = item.thumbnailUrl, size = 40.dp, shape = RoundedCornerShape(8.dp))
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    item.title,
                                    style = TvText.Item.copy(
                                        color = if (idx == playback.currentIndex) TvColors.AccentMuted else TvColors.TextPrimary,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(item.artist, style = TvText.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
