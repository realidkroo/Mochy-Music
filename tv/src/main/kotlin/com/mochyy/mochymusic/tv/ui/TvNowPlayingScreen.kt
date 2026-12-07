package com.mochyy.mochymusic.tv.ui

import android.os.Build
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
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
    onAttachVideoSurface: (SurfaceView?) -> Unit = {},
    onDetachVideoSurface: (SurfaceView) -> Unit = {},
) {
    val track = playback.currentTrack
    if (track == null) {
        val backFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { backFocus.requestFocus() }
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
    val motion = LocalTvMotion.current && !lowPower
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val foreground = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var dockVisible by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var queueHasFocus by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showStreamInfo by remember { mutableStateOf(false) }
    var lyricsVisible by remember { mutableStateOf(true) }
    var lyricsHaveFocus by remember { mutableStateOf(false) }
    var lyricSeekIndex by remember(track.id) { mutableIntStateOf(-1) }
    val controlsFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val queueFocus = remember { FocusRequester() }
    val lyricSeekFocus = remember { FocusRequester() }
    val exitAmbientFocus = remember { FocusRequester() }

    fun closeDock() {
        controlsFocus.requestFocus()
        showQueue = false
        dockVisible = false
    }

    BackHandler(enabled = !ambientMode && (dockVisible || lyricSeekIndex >= 0)) {
        if (lyricSeekIndex >= 0) {
            controlsFocus.requestFocus()
            lyricSeekIndex = -1
        } else if (showQueue) {
            queueFocus.requestFocus()
            showQueue = false
        } else {
            closeDock()
        }
    }
    LaunchedEffect(ambientMode) {
        if (ambientMode) exitAmbientFocus.requestFocus() else controlsFocus.requestFocus()
    }
    LaunchedEffect(dockVisible) {
        if (dockVisible) playFocus.requestFocus()
    }
    if (showStreamInfo && !ambientMode) {
        TvStreamInfoDialog(
            format = playback.formatBadge,
            source = playback.streamSourceLabel,
            onDismiss = { showStreamInfo = false },
        )
    }
    var shiftStep by remember { mutableIntStateOf(0) }

    // 60fps interpolated playback clock for silky word-by-word YouLy Plus karaoke
    val smoothPositionMs = remember(track.id) { mutableLongStateOf(playback.positionMs) }
    LaunchedEffect(playback.positionMs, playback.positionUpdatedAtMs, playback.isPlaying, lowPower, foreground) {
        smoothPositionMs.longValue = playback.positionMs
        if (!playback.isPlaying || lowPower || !foreground) return@LaunchedEffect
        val basePos = playback.positionMs
        val baseWall = playback.positionUpdatedAtMs.takeIf { it > 0L } ?: System.currentTimeMillis()
        while (true) {
            withFrameNanos {
                val elapsed = (System.currentTimeMillis() - baseWall).coerceAtLeast(0L)
                smoothPositionMs.longValue = basePos + elapsed
            }
        }
    }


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

    val isVideo = playback.isVideoMode
    val showLyricsPane = !isVideo && lyricsVisible
    val hasSyncedLyrics = remember(playback.lyrics, isVideo) {
        !isVideo && playback.lyrics.isNotEmpty() && playback.lyrics.first().timeMs >= 0L
    }
    val hasWordSync = remember(playback.lyrics) {
        playback.lyrics.any { it.words.isNotEmpty() }
    }
    val lyricTime = remember(smoothPositionMs, playback.lyricsOffsetMs) {
        { smoothPositionMs.longValue + playback.lyricsOffsetMs }
    }
    val activeLyricIndex by remember(playback.lyrics, hasSyncedLyrics, lyricTime) {
        derivedStateOf {
            if (!hasSyncedLyrics) -1
            else {
                val currentTime = lyricTime() + 120L
                playback.lyrics.indexOfLast { it.timeMs <= currentTime }
            }
        }
    }

    if (showOptions && !ambientMode) {
        TvPlayerDialog(
            title = stringResource(R.string.tv_player_options),
            width = 500.dp,
            onDismiss = { showOptions = false },
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val timer = playback.sleepRemainingMinutes?.let { "${it}m" } ?: stringResource(R.string.sleep_off)
                TvPillButton(text = "${stringResource(R.string.sleep_timer)}: $timer", compact = true, onClick = onCycleSleepTimer)
                TvPillButton(text = "EQ: ${settings.eqPreset.label}", compact = true, onClick = onCycleEqPreset)
                track.artistId?.takeIf { it.isNotBlank() }?.let { artistId ->
                    TvPillButton(text = stringResource(R.string.tv_player_view_artist), compact = true) {
                        showOptions = false
                        onOpenArtist(artistId)
                    }
                }
                TvPillButton(text = stringResource(R.string.living_room_mode), compact = true) {
                    showOptions = false
                    showQueue = false
                    dockVisible = false
                    onAmbientModeChange(true)
                }
            }
            if (!isVideo && lyricsVisible && hasSyncedLyrics) {
                TvPillButton(text = stringResource(R.string.tv_player_seek_lyrics), compact = true) {
                    showOptions = false
                    showQueue = false
                    dockVisible = false
                    lyricSeekIndex = activeLyricIndex.coerceAtLeast(0)
                }
            }
            if (!isVideo) {
                Text(stringResource(R.string.lyrics), style = TvText.Section)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvLyricSource.entries.forEach { source ->
                        TvPillButton(
                            text = source.label,
                            selected = playback.lyricSource == source,
                            compact = true,
                            onClick = { onSelectLyricsSource(source) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvPillButton(text = "-0.25s", compact = true) { onAdjustLyricsOffset(-250L) }
                    Text("%+.2fs".format(playback.lyricsOffsetMs / 1000f), style = TvText.Sub)
                    TvPillButton(text = "+0.25s", compact = true) { onAdjustLyricsOffset(250L) }
                }
            }
        }
    }

    val lyricsListState = rememberLazyListState()
    LaunchedEffect(lyricSeekIndex) {
        if (lyricSeekIndex >= 0) lyricsListState.scrollToItem(lyricSeekIndex)
    }
    LaunchedEffect(activeLyricIndex, lyricsHaveFocus, lyricsVisible, lyricSeekIndex) {
        if (activeLyricIndex >= 0 && lyricsVisible && !lyricsHaveFocus && lyricSeekIndex < 0) {
            val targetIndex = (activeLyricIndex - 1).coerceAtLeast(0)
            if (motion) lyricsListState.animateScrollToItem(targetIndex)
            else lyricsListState.scrollToItem(targetIndex)
        }
    }

    Box(Modifier.fillMaxSize().background(TvColors.Background)) {
        // Music mode: silky color-matched Gaussian gradient backdrop; Video mode: pure cinema black
        if (!isVideo) {
            if (motion) {
                Crossfade(track.thumbnailUrl, animationSpec = tween(550), label = "Track backdrop") { artwork ->
                    TvAmbientBackdrop(
                        artworkUrl = artwork,
                        scrimAlpha = 0.34f,
                        animated = playback.isPlaying && foreground,
                    )
                }
            } else {
                TvAmbientBackdrop(artworkUrl = track.thumbnailUrl, scrimAlpha = 0.48f, animated = false)
            }
        }

        // Main stage
        Box(
            Modifier.fillMaxSize()
                .offset { if (isVideo) IntOffset.Zero else oledOffset }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when {
                        event.key == Key.DirectionDown && !ambientMode && !dockVisible && lyricSeekIndex < 0 -> {
                            dockVisible = true
                            true
                        }
                        event.key == Key.DirectionUp && dockVisible && !queueHasFocus && !lyricsHaveFocus -> {
                            closeDock()
                            true
                        }
                        else -> false
                    }
                },
        ) {
            if (isVideo) {
                // Fullscreen Music Video / Video Player Stage (preserves real video aspect ratio, lyrics strictly disabled)
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    val containerRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else (16f / 9f)
                    val videoRatio = playback.videoAspectRatio.coerceIn(0.25f, 4.0f)
                    val videoModifier = if (videoRatio >= containerRatio) {
                        Modifier.fillMaxWidth().aspectRatio(videoRatio, matchHeightConstraintsFirst = false)
                    } else {
                        Modifier.fillMaxHeight().aspectRatio(videoRatio, matchHeightConstraintsFirst = true)
                    }
                    AndroidView(
                        factory = { ctx ->
                            SurfaceView(ctx).also { onAttachVideoSurface(it) }
                        },
                        update = { view -> onAttachVideoSurface(view) },
                        onRelease = { view -> onDetachVideoSurface(view) },
                        modifier = videoModifier,
                    )
                    // Soft bottom legibility gradient for video metadata & timeline
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.55f to Color.Black.copy(alpha = 0.45f),
                                    1.0f to Color.Black.copy(alpha = 0.85f),
                                ),
                            ),
                    )
                    AnimatedVisibility(
                        visible = !dockVisible && !ambientMode,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.75f)
                            .padding(
                                start = TvSpace.OverscanX,
                                end = 24.dp,
                                bottom = TvSpace.OverscanY + 52.dp,
                            ),
                        enter = if (motion) fadeIn(tween(180)) else fadeIn(snap()),
                        exit = if (motion) fadeOut(tween(120)) else fadeOut(snap()),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvBadge(text = "VIDEO", accent = true)
                            Text(
                                text = track.title,
                                style = TvText.Hero.copy(fontSize = 32.sp, lineHeight = 38.sp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
                                style = TvText.Section.copy(
                                    fontSize = 19.sp,
                                    lineHeight = 24.sp,
                                    color = Color.White.copy(alpha = 0.86f),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (playback.error != null) {
                                Text(
                                    text = playback.error,
                                    style = TvText.Sub.copy(color = Color(0xFFFF8A80)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            } else {
                // Smooth vertical shift between Full-Immersive Lyrics Stage and Minimized Control + Up Next View
                AnimatedContent(
                    targetState = dockVisible && !ambientMode,
                    transitionSpec = {
                        if (motion) {
                            if (targetState) {
                                (fadeIn(tween(240)) + slideInVertically(tween(300, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))) { it / 5 }) togetherWith
                                    (fadeOut(tween(180)) + slideOutVertically(tween(240)) { -it / 6 })
                            } else {
                                (fadeIn(tween(240)) + slideInVertically(tween(300, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))) { -it / 6 }) togetherWith
                                    (fadeOut(tween(180)) + slideOutVertically(tween(240)) { it / 5 })
                            }
                        } else {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        }
                    },
                    label = "NowPlayingStageShift",
                    modifier = Modifier.fillMaxSize(),
                ) { expandedControls ->
                    if (!expandedControls) {
                        // State A: Full-Immersive Apple Music tvOS Stage (Square Discography Cover + Bold Lyrics + Bottom Timeline)
                        Box(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        start = TvSpace.OverscanX + 12.dp,
                                        end = TvSpace.OverscanX + 12.dp,
                                        top = TvSpace.OverscanY + 8.dp,
                                        bottom = TvSpace.OverscanY + 52.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(48.dp),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(if (showLyricsPane) 0.40f else 1f)
                                        .fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    TvDiscographyCover(
                                        artworkUrl = track.thumbnailUrl,
                                        size = if (showLyricsPane) 272.dp else 320.dp,
                                        motion = motion,
                                    )
                                    Spacer(Modifier.height(18.dp))
                                    Row(
                                        modifier = Modifier.widthIn(max = if (showLyricsPane) 290.dp else 440.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TvMiniEqualizerBars(active = playback.isPlaying && foreground && !lowPower)
                                        Text(
                                            text = track.title,
                                            style = TvText.Item.copy(
                                                fontSize = 17.sp,
                                                lineHeight = 22.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White,
                                            ),
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = track.artist,
                                        modifier = Modifier.widthIn(max = if (showLyricsPane) 290.dp else 440.dp),
                                        style = TvText.Sub.copy(
                                            fontSize = 14.sp,
                                            lineHeight = 19.sp,
                                            color = Color.White.copy(alpha = 0.72f),
                                        ),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (playback.error != null) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = playback.error,
                                            style = TvText.Sub.copy(color = Color(0xFFFF8A80)),
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                if (showLyricsPane) {
                                    Box(
                                        Modifier
                                            .weight(0.60f)
                                            .fillMaxHeight()
                                            .onFocusChanged { lyricsHaveFocus = it.hasFocus }
                                            .focusGroup()
                                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                            .drawWithContent {
                                                drawContent()
                                                drawRect(
                                                    Brush.verticalGradient(
                                                        0f to Color.Transparent,
                                                        0.12f to Color.Black,
                                                        0.84f to Color.Black,
                                                        1f to Color.Transparent,
                                                    ),
                                                    blendMode = BlendMode.DstIn,
                                                )
                                            },
                                    ) {
                                        when {
                                            playback.lyricsLoading -> Text(
                                                stringResource(R.string.loading),
                                                modifier = Modifier.align(Alignment.CenterStart),
                                                style = TvText.LyricInactive,
                                            )
                                            playback.lyrics.isEmpty() -> Text(
                                                stringResource(R.string.lyrics_unavailable),
                                                modifier = Modifier.align(Alignment.CenterStart),
                                                style = TvText.LyricInactive,
                                            )
                                            else -> LazyColumn(
                                                state = lyricsListState,
                                                modifier = Modifier.fillMaxSize(),
                                                verticalArrangement = Arrangement.spacedBy(22.dp),
                                                contentPadding = PaddingValues(top = 72.dp, bottom = 140.dp),
                                            ) {
                                                itemsIndexed(playback.lyrics, key = { index, line -> "${line.timeMs}#$index" }) { index, line ->
                                                    val focusOnOpen = index == lyricSeekIndex
                                                    if (focusOnOpen) {
                                                        LaunchedEffect(Unit) { lyricSeekFocus.requestFocus() }
                                                    }
                                                    TvKaraokeLyricRow(
                                                        line = line,
                                                        isActive = index == activeLyricIndex,
                                                        distance = if (activeLyricIndex < 0) 1 else abs(index - activeLyricIndex),
                                                        lyricTime = lyricTime,
                                                        motion = motion,
                                                        canSeek = lyricSeekIndex >= 0 && line.timeMs >= 0L,
                                                        modifier = if (focusOnOpen) Modifier.focusRequester(lyricSeekFocus) else Modifier,
                                                        onClick = {
                                                            onSeekTo(line.timeMs)
                                                            controlsFocus.requestFocus()
                                                            lyricSeekIndex = -1
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = TvSpace.OverscanX, vertical = TvSpace.OverscanY),
                            ) {
                                TvPlaybackTimeline(
                                    position = remember(smoothPositionMs) { { smoothPositionMs.longValue } },
                                    durationMs = playback.durationMs,
                                    buffering = playback.isBuffering,
                                ) {
                                    if (ambientMode) {
                                        TvPillButton(
                                            text = stringResource(R.string.tv_player_exit_ambient),
                                            compact = true,
                                            modifier = Modifier.focusRequester(exitAmbientFocus),
                                        ) { onAmbientModeChange(false) }
                                    } else {
                                        TvPillButton(
                                            text = stringResource(R.string.tv_player_controls),
                                            compact = true,
                                            modifier = Modifier.focusRequester(controlsFocus).onPreviewKeyEvent { event ->
                                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (event.key) {
                                                    Key.DirectionLeft -> {
                                                        onSeekBy(-10_000L)
                                                        true
                                                    }
                                                    Key.DirectionRight -> {
                                                        onSeekBy(10_000L)
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            },
                                        ) {
                                            dockVisible = true
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // State B: Shifted Control Screen (Song Info -> Progress Bar -> Controls -> Up Next Queue)
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    horizontal = TvSpace.OverscanX + 12.dp,
                                    vertical = TvSpace.OverscanY + 12.dp,
                                ),
                            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                        ) {
                            // 1. Compact Song Info Header (replaces lyrics cleanly with zero overlap)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TvDiscographyCover(
                                    artworkUrl = track.thumbnailUrl,
                                    size = 124.dp,
                                    motion = motion,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = track.title,
                                        style = TvText.Hero.copy(fontSize = 28.sp, lineHeight = 33.sp),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = listOfNotNull(track.artist, track.albumTitle?.takeIf { it.isNotBlank() })
                                            .joinToString(" · "),
                                        style = TvText.Section.copy(color = Color.White.copy(alpha = 0.78f)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (playback.error != null) {
                                        Text(
                                            text = playback.error,
                                            style = TvText.Sub.copy(color = Color(0xFFFF8A80)),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            // 2. Progress Bar (directly below song info)
                            TvPlaybackTimeline(
                                position = remember(smoothPositionMs) { { smoothPositionMs.longValue } },
                                durationMs = playback.durationMs,
                                buffering = playback.isBuffering,
                            ) {
                                TvPillButton(
                                    text = stringResource(R.string.tv_player_hide_controls),
                                    compact = true,
                                ) { closeDock() }
                            }

                            // 3. Controls Row (directly below progress bar, never overlapping)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                itemVerticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TvPlayerTransport(R.drawable.skip_previous, stringResource(R.string.tv_player_previous), onClick = onPrevious)
                                    TvPlayerTransport(
                                        icon = if (playback.playWhenReady) R.drawable.pause else R.drawable.play,
                                        label = stringResource(if (playback.playWhenReady) R.string.pause else R.string.play),
                                        modifier = Modifier.focusRequester(playFocus),
                                        primary = true,
                                        onClick = onTogglePlayPause,
                                    )
                                    TvPlayerTransport(R.drawable.skip_next, stringResource(R.string.tv_player_next), onClick = onNext)
                                }
                                TvPillButton(
                                    text = stringResource(if (isLiked) R.string.tv_player_liked else R.string.tv_player_like),
                                    icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    selected = isLiked,
                                    compact = true,
                                ) { onToggleLike(track) }
                                TvPillButton(stringResource(R.string.shuffle), selected = playback.shuffleEnabled, compact = true, onClick = onToggleShuffle)
                                TvPillButton(stringResource(R.string.tv_player_repeat), selected = playback.repeatOne, compact = true, onClick = onToggleRepeat)
                                TvPillButton(stringResource(R.string.lyrics), selected = lyricsVisible, compact = true) { lyricsVisible = !lyricsVisible }
                                TvPillButton(stringResource(R.string.tv_player_options), compact = true) { showOptions = true }
                                TvPillButton(stringResource(R.string.stream_info), compact = true) { showStreamInfo = true }
                                if (playback.error != null) {
                                    TvPillButton(stringResource(R.string.retry), compact = true, onClick = onRetry)
                                }
                            }

                            // 4. Up Next Queue (directly below controls)
                            if (playback.queue.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { queueHasFocus = it.hasFocus }
                                        .focusGroup(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(stringResource(R.string.playing_next), style = TvText.Section)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        itemsIndexed(playback.queue, key = { index, item -> "${item.id}#$index" }) { index, item ->
                                            val isCurrent = index == playback.currentIndex
                                            Row(
                                                Modifier
                                                    .width(248.dp)
                                                    .tvFocusable(shape = RoundedCornerShape(16.dp), scaleOnFocus = 1.03f) {
                                                        onPlayQueueIndex(index)
                                                    }
                                                    .background(
                                                        if (isCurrent) Color.White.copy(alpha = 0.20f)
                                                        else Color.White.copy(alpha = 0.08f),
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isCurrent) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.12f),
                                                        RoundedCornerShape(16.dp),
                                                    )
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                TvArtwork(item.thumbnailUrl, size = 48.dp, shape = RoundedCornerShape(10.dp))
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(item.title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            }

            // Video-mode bottom timeline & controls overlay (keeps SurfaceView uninterrupted)
            if (isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = TvSpace.OverscanX, vertical = TvSpace.OverscanY),
                ) {
                    TvPlaybackTimeline(
                        position = remember(smoothPositionMs) { { smoothPositionMs.longValue } },
                        durationMs = playback.durationMs,
                        buffering = playback.isBuffering,
                    ) {
                        TvPillButton(
                            text = stringResource(if (dockVisible) R.string.tv_player_hide_controls else R.string.tv_player_controls),
                            compact = true,
                            modifier = Modifier.focusRequester(controlsFocus).onPreviewKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (event.key) {
                                    Key.DirectionLeft -> { onSeekBy(-10_000L); true }
                                    Key.DirectionRight -> { onSeekBy(10_000L); true }
                                    else -> false
                                }
                            },
                        ) {
                            if (dockVisible) closeDock() else dockVisible = true
                        }
                    }
                }
                AnimatedVisibility(
                    visible = dockVisible && !ambientMode,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = TvSpace.OverscanX,
                            end = TvSpace.OverscanX,
                            bottom = TvSpace.OverscanY + 46.dp,
                        ),
                    enter = if (motion) fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 2 } else fadeIn(snap()),
                    exit = if (motion) fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 3 } else fadeOut(snap()),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF141418).copy(alpha = 0.88f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TvPlayerTransport(R.drawable.skip_previous, stringResource(R.string.tv_player_previous), onClick = onPrevious)
                                TvPlayerTransport(
                                    icon = if (playback.playWhenReady) R.drawable.pause else R.drawable.play,
                                    label = stringResource(if (playback.playWhenReady) R.string.pause else R.string.play),
                                    modifier = Modifier.focusRequester(playFocus),
                                    primary = true,
                                    onClick = onTogglePlayPause,
                                )
                                TvPlayerTransport(R.drawable.skip_next, stringResource(R.string.tv_player_next), onClick = onNext)
                            }
                            TvPillButton(
                                text = stringResource(if (isLiked) R.string.tv_player_liked else R.string.tv_player_like),
                                icon = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                selected = isLiked,
                                compact = true,
                            ) { onToggleLike(track) }
                            TvPillButton(stringResource(R.string.shuffle), selected = playback.shuffleEnabled, compact = true, onClick = onToggleShuffle)
                            TvPillButton(stringResource(R.string.tv_player_repeat), selected = playback.repeatOne, compact = true, onClick = onToggleRepeat)
                            TvPillButton(stringResource(R.string.tv_player_options), compact = true) { showOptions = true }
                            TvPillButton(stringResource(R.string.stream_info), compact = true) { showStreamInfo = true }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPlaybackTimeline(
    position: () -> Long,
    durationMs: Long,
    buffering: Boolean,
    controls: @Composable () -> Unit,
) {
    val elapsed by remember(position) { derivedStateOf { formatDuration(position()) } }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(elapsed, style = TvText.Sub)
        LinearProgressIndicator(
            progress = { if (durationMs > 0L) (position().toFloat() / durationMs).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = TvColors.Accent,
            trackColor = Color.White.copy(alpha = 0.22f),
        )
        Text(if (buffering) stringResource(R.string.loading) else formatDuration(durationMs), style = TvText.Sub)
        controls()
    }
}

/**
 * Crisp square discography album artwork with subtle elevation shadow (Apple Music tvOS style).
 */
@Composable
private fun TvDiscographyCover(
    artworkUrl: String?,
    size: Dp,
    motion: Boolean,
) {
    val decodeLimit = if (LocalLowPowerMode.current) 640 else 960
    val pixels = with(LocalDensity.current) { size.roundToPx() }.coerceIn(320, decodeLimit)
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(elevation = 24.dp, shape = shape, clip = false)
            .clip(shape)
            .background(TvColors.Card),
    ) {
        Crossfade(artworkUrl, animationSpec = if (motion) tween(450) else snap(), label = "DiscographyCover") { url ->
            val context = LocalContext.current
            var source by remember(url, pixels) { mutableStateOf(url?.let { largerTvArtwork(it, pixels) }) }
            val request = remember(context, source, pixels) {
                source?.let { ImageRequest.Builder(context).data(it).size(pixels).build() }
            }
            if (request != null) {
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = {
                        if (url != null && source != null) {
                            fallbackTvArtwork(url, source!!)?.let { next -> source = next }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun TvMiniEqualizerBars(active: Boolean) {
    val heights = if (active) {
        val loop = rememberInfiniteTransition(label = "MiniEq")
        val a by loop.animateFloat(0.35f, 1.0f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "eq1")
        val b by loop.animateFloat(0.95f, 0.30f, infiniteRepeatable(tween(510), RepeatMode.Reverse), label = "eq2")
        val c by loop.animateFloat(0.45f, 0.90f, infiniteRepeatable(tween(370), RepeatMode.Reverse), label = "eq3")
        listOf(a, b, c)
    } else {
        listOf(0.45f, 0.80f, 0.55f)
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(12.dp),
    ) {
        heights.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((12f * frac).dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(Color.White.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
private fun TvPlayerDialog(
    title: String,
    width: Dp,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val closeFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.padding(TvSpace.OverscanY).widthIn(max = width).fillMaxWidth()
                .background(TvColors.Surface, TvCardShape).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = TvText.Title)
            content()
            TvPillButton(
                text = stringResource(R.string.stream_info_close),
                modifier = Modifier.align(Alignment.End).focusRequester(closeFocus),
                onClick = onDismiss,
            )
            LaunchedEffect(Unit) { closeFocus.requestFocus() }
        }
    }
}

@Composable
private fun TvStreamInfoDialog(format: String?, source: String?, onDismiss: () -> Unit) {
    TvPlayerDialog(stringResource(R.string.stream_info), width = 320.dp, onDismiss = onDismiss) {
        val unavailable = stringResource(R.string.stream_info_unavailable)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.stream_info_format), style = TvText.Sub)
            Text(format ?: unavailable, style = TvText.Item)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.stream_info_source), style = TvText.Sub)
            Text(source ?: unavailable, style = TvText.Item)
        }
    }
}

@Composable
private fun TvKaraokeLyricRow(
    line: LyricLine,
    isActive: Boolean,
    distance: Int,
    lyricTime: () -> Long,
    motion: Boolean,
    canSeek: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val targetAlpha = when {
        isActive -> 1f
        distance == 1 -> 0.52f
        distance == 2 -> 0.34f
        else -> 0.20f
    }
    val targetScale = if (isActive && motion) 1.045f else 1f
    val blurDp = if (motion && !isActive && !canSeek && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        when (distance) {
            1 -> 1.5.dp
            2 -> 3.0.dp
            else -> 4.5.dp
        }
    } else 0.dp

    val alpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = if (motion) spring(stiffness = Spring.StiffnessMediumLow) else snap(),
        label = "lyricAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (motion) spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow) else snap(),
        label = "lyricScale",
    )

    val baseStyle = (if (isActive) TvText.LyricActive else TvText.LyricInactive).let { st ->
        if (line.isBackground) st.copy(fontStyle = FontStyle.Italic) else st
    }

    val rowModifier = modifier
        .fillMaxWidth()
        .then(
            if (canSeek) {
                Modifier.tvFocusable(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1f, onClick = onClick)
            } else {
                Modifier
            },
        )
        .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier)
        .graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0.5f)
        }
        .padding(horizontal = 8.dp, vertical = 4.dp)

    if (isActive && line.words.isNotEmpty()) {
        val lyricTimeMs = lyricTime()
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
