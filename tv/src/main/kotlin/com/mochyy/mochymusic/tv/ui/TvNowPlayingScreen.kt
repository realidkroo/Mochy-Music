package com.mochyy.mochymusic.tv.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.LyricLine
import com.mochyy.mochymusic.tv.data.TvLyricSource
import com.mochyy.mochymusic.tv.data.TvSettings
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvNowPlayingScreen(
    playback: PlaybackUiState,
    settings: TvSettings,
    ambientMode: Boolean,
    onAmbientModeChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    isLiked: Boolean,
    onTogglePlayPause: () -> Unit,
    onRetry: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleLike: (TvTrack) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onCycleEqPreset: () -> Unit,
    onSelectLyricsSource: (TvLyricSource) -> Unit,
    onAdjustLyricsOffset: (Long) -> Unit,
    onOpenArtist: (String) -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
) {
    val track = playback.currentTrack
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(track == null) {
        if (!ambientMode) backFocus.requestFocus()
    }
    if (track == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TvBackButton(
                modifier = Modifier.align(Alignment.TopStart)
                    .padding(horizontal = TvSpace.OverscanX, vertical = TvSpace.OverscanY)
                    .focusRequester(backFocus),
                onClick = onBack,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MochyBrandMark(size = 44.dp, tint = TvColors.TextMuted)
                Text(stringResource(R.string.nav_now_playing), style = TvText.Title)
            }
        }
        return
    }

    val lowPower = LocalLowPowerMode.current
    var showQueue by remember { mutableStateOf(false) }
    val enterAmbientFocus = remember { FocusRequester() }
    val exitAmbientFocus = remember { FocusRequester() }
    var restoreAmbientFocus by remember { mutableStateOf(false) }
    LaunchedEffect(ambientMode) {
        if (ambientMode) {
            exitAmbientFocus.requestFocus()
        } else if (restoreAmbientFocus) {
            enterAmbientFocus.requestFocus()
            restoreAmbientFocus = false
        }
    }
    var shiftStep by remember { mutableIntStateOf(0) }

    // 60fps interpolated playback clock for silky word-by-word YouLy Plus karaoke
    var smoothPositionMs by remember(track.id) { mutableLongStateOf(playback.positionMs) }
    LaunchedEffect(playback.positionMs, playback.positionUpdatedAtMs, playback.isPlaying, lowPower) {
        smoothPositionMs = playback.positionMs
        if (!playback.isPlaying || lowPower) return@LaunchedEffect
        val basePos = playback.positionMs
        val baseWall = playback.positionUpdatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        while (true) {
            withFrameNanos {
                val elapsed = (System.currentTimeMillis() - baseWall).coerceAtLeast(0L)
                smoothPositionMs = basePos + elapsed
            }
        }
    }

    val lyricTimeMs = smoothPositionMs + playback.lyricsOffsetMs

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

    val hasSyncedLyrics = remember(playback.lyrics) {
        playback.lyrics.isNotEmpty() && playback.lyrics.first().timeMs >= 0L
    }
    val hasWordSync = remember(playback.lyrics) {
        playback.lyrics.any { it.words.isNotEmpty() }
    }
    val activeLyricIndex = remember(playback.lyrics, lyricTimeMs, hasSyncedLyrics) {
        if (!hasSyncedLyrics) -1
        else playback.lyrics.indexOfLast { it.timeMs <= lyricTimeMs + 120L }
    }

    val lyricsListState = rememberLazyListState()
    LaunchedEffect(activeLyricIndex) {
        if (activeLyricIndex >= 0) {
            runCatching {
                lyricsListState.animateScrollToItem(
                    index = (activeLyricIndex - 2).coerceAtLeast(0),
                    scrollOffset = 0,
                )
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val artworkSize = (maxHeight - 336.dp).coerceIn(92.dp, 160.dp)
        TvAmbientBackdrop(artworkUrl = track.thumbnailUrl, scrimAlpha = 0.72f)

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!ambientMode) {
                        TvBackButton(modifier = Modifier.focusRequester(backFocus), onClick = onBack)
                    }
                    playback.formatBadge?.let { TvBadge(text = it, accent = true) }
                    playback.streamSourceLabel?.let { TvBadge(text = it) }
                    if (settings.eqPreset.name != "FLAT") {
                        TvBadge(text = "EQ · ${settings.eqPreset.label}", accent = true)
                    }
                }
                if (!ambientMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvPillButton(
                            text = "-0.25s",
                            compact = true,
                            onClick = { onAdjustLyricsOffset(-250L) },
                        )
                        val offsetLabel = "%+.2fs".format(playback.lyricsOffsetMs / 1000f)
                        Text(offsetLabel, style = TvText.Sub, modifier = Modifier.padding(horizontal = 4.dp))
                        TvPillButton(
                            text = "+0.25s",
                            compact = true,
                            onClick = { onAdjustLyricsOffset(250L) },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(36.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left column: artwork, metadata, progress, D-pad transport
                Column(
                    modifier = Modifier
                        .weight(if (ambientMode) 0.40f else 0.46f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    TvArtwork(
                        url = track.thumbnailUrl,
                        size = if (ambientMode) 240.dp else artworkSize,
                        shape = TvCardShape,
                    )
                    Text(track.title, style = TvText.Hero, maxLines = 2, overflow = TextOverflow.Ellipsis)

                    val artistId = track.artistId
                    if (!artistId.isNullOrBlank() && !ambientMode) {
                        Box(
                            modifier = Modifier
                                .tvFocusable(shape = RoundedCornerShape(8.dp), scaleOnFocus = 1.03f) {
                                    onOpenArtist(artistId)
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = track.artist,
                                style = TvText.Section.copy(color = TvColors.AccentMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Text(track.artist, style = TvText.Section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    if (playback.error != null) {
                        Text(playback.error, style = TvText.Sub.copy(color = Color(0xFFFF8A80)))
                        if (!ambientMode) {
                            TvPillButton(text = stringResource(R.string.retry), onClick = onRetry)
                        }
                    }

                    val progress = if (playback.durationMs > 0L) {
                        (smoothPositionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = TvColors.Accent,
                        trackColor = Color.White.copy(alpha = 0.18f),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(smoothPositionMs), style = TvText.Sub)
                        Text(
                            if (playback.isBuffering) stringResource(R.string.loading) else formatDuration(playback.durationMs),
                            style = TvText.Sub,
                        )
                    }

                    if (!ambientMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            TvPlayerTransport(R.drawable.skip_previous, "Previous", onClick = onPrevious)
                            TvPlayerTransport(
                                icon = if (playback.playWhenReady) R.drawable.pause else R.drawable.play,
                                label = stringResource(if (playback.playWhenReady) R.string.pause else R.string.play),
                                primary = true,
                                onClick = onTogglePlayPause,
                            )
                            TvPlayerTransport(R.drawable.skip_next, stringResource(R.string.playing_next), onClick = onNext)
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val timerLabel = playback.sleepRemainingMinutes?.let { "${it}m" } ?: stringResource(R.string.sleep_off)
                            TvPillButton(
                                text = "${stringResource(R.string.sleep_timer)}: $timerLabel",
                                selected = playback.sleepRemainingMinutes != null,
                                compact = true,
                                onClick = onCycleSleepTimer,
                            )
                            TvPillButton(
                                text = "EQ: ${settings.eqPreset.label.substringBefore(" ")}",
                                selected = settings.eqPreset.name != "FLAT",
                                compact = true,
                                onClick = onCycleEqPreset,
                            )
                            TvPillButton(
                                text = stringResource(R.string.playing_next),
                                selected = showQueue,
                                compact = true,
                                onClick = { showQueue = !showQueue },
                            )
                            TvPillButton(
                                text = stringResource(R.string.living_room_mode),
                                compact = true,
                                modifier = Modifier.focusRequester(enterAmbientFocus),
                                onClick = {
                                    showQueue = false
                                    restoreAmbientFocus = true
                                    onAmbientModeChange(true)
                                },
                            )
                        }
                    } else {
                        TvPillButton(
                            text = "Exit ${stringResource(R.string.living_room_mode)}",
                            modifier = Modifier.focusRequester(exitAmbientFocus),
                            onClick = { onAmbientModeChange(false) },
                        )
                    }
                }

                // Right column: Living-room 60fps YouLy Plus Karaoke Lyrics with alpha-mask fade
                Column(
                    modifier = Modifier.weight(if (ambientMode) 0.60f else 0.54f).fillMaxHeight(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val modeTag = when {
                            hasWordSync -> "Word-Synced"
                            hasSyncedLyrics -> "Synced"
                            else -> "Plain"
                        }
                        Text(
                            text = "${playback.lyricSource.label} · $modeTag",
                            style = TvText.Sub.copy(color = TvColors.TextSecondary),
                        )
                        if (!ambientMode) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TvLyricSource.entries.forEach { src ->
                                    TvPillButton(
                                        text = src.label,
                                        selected = playback.lyricSource == src,
                                        compact = true,
                                        onClick = { onSelectLyricsSource(src) },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.10f to Color.Black,
                                        0.88f to Color.Black,
                                        1.0f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        when {
                            playback.lyricsLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                Text(stringResource(R.string.loading), style = TvText.LyricInactive)
                            }
                            playback.lyrics.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                Text(stringResource(R.string.lyrics_unavailable), style = TvText.LyricInactive)
                            }
                            else -> {
                                LazyColumn(
                                    state = lyricsListState,
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                    contentPadding = PaddingValues(top = 48.dp, bottom = 120.dp),
                                ) {
                                    itemsIndexed(playback.lyrics, key = { idx, line -> "${line.timeMs}#$idx" }) { idx, line ->
                                        val isActive = idx == activeLyricIndex
                                        val distance = if (activeLyricIndex < 0) 1 else abs(idx - activeLyricIndex)
                                        TvKaraokeLyricRow(
                                            line = line,
                                            isActive = isActive,
                                            distance = distance,
                                            lyricTimeMs = lyricTimeMs,
                                            lowPower = lowPower,
                                            canSeek = line.timeMs >= 0L,
                                            onClick = { if (line.timeMs >= 0L) onSeekTo(line.timeMs) },
                                        )
                                    }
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
                                    .width(230.dp)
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
}

@Composable
private fun TvKaraokeLyricRow(
    line: LyricLine,
    isActive: Boolean,
    distance: Int,
    lyricTimeMs: Long,
    lowPower: Boolean,
    canSeek: Boolean,
    onClick: () -> Unit,
) {
    val targetAlpha = when {
        isActive -> 1f
        distance == 1 -> 0.56f
        distance == 2 -> 0.36f
        else -> 0.22f
    }
    val targetScale = if (isActive && !lowPower) 1.04f else 1f

    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lyricAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "lyricScale",
    )

    val baseStyle = (if (isActive) TvText.LyricActive else TvText.LyricInactive).let { st ->
        if (line.isBackground) st.copy(fontStyle = FontStyle.Italic) else st
    }

    val rowModifier = Modifier
        .fillMaxWidth()
        .graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
        .then(
            if (canSeek) {
                Modifier.tvFocusable(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1.01f, onClick = onClick)
            } else {
                Modifier
            },
        )
        .padding(horizontal = 8.dp, vertical = 4.dp)

    if (isActive && line.words.isNotEmpty()) {
        val annotated = buildAnnotatedString {
            line.words.forEach { w ->
                val wordColor = when {
                    lyricTimeMs >= w.endTimeMs -> Color.White
                    lyricTimeMs >= w.timeMs -> {
                        val span = (w.endTimeMs - w.timeMs).coerceAtLeast(1L)
                        val frac = ((lyricTimeMs - w.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                        Color.White.copy(alpha = 0.50f + 0.50f * frac)
                    }
                    else -> Color.White.copy(alpha = 0.38f)
                }
                withStyle(SpanStyle(color = wordColor, fontWeight = FontWeight.Bold)) {
                    append(w.text)
                }
            }
        }
        Text(text = annotated, style = baseStyle, modifier = rowModifier)
    } else {
        Text(
            text = line.text,
            style = baseStyle.copy(color = if (isActive) Color.White else TvColors.TextSecondary),
            modifier = rowModifier,
        )
    }
}
