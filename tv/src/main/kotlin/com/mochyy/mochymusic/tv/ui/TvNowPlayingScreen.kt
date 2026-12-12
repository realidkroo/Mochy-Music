package com.mochyy.mochymusic.tv.ui

import android.content.Context
import android.media.AudioManager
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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
    var showRightQueue by remember { mutableStateOf(false) }
    var showLyricsPopover by remember { mutableStateOf(false) }
    var showMorePopover by remember { mutableStateOf(false) }
    var showVolumePill by remember { mutableStateOf(false) }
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
    val volumeFocus = remember { FocusRequester() }
    val popoverFocus = remember { FocusRequester() }

    val context = LocalContext.current
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    var volumePercent by remember {
        mutableIntStateOf(
            audioManager?.let { am ->
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                ((am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max) * 100f).toInt().coerceIn(0, 100)
            } ?: 50,
        )
    }

    fun stepVolume(deltaSteps: Int) {
        val am = audioManager ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (cur + deltaSteps).coerceIn(0, max)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        volumePercent = ((next.toFloat() / max) * 100f).toInt().coerceIn(0, 100)
    }

    fun closeDock() {
        controlsFocus.requestFocus()
        showQueue = false
        dockVisible = false
    }

    val anyOverlayOpen = showLyricsPopover || showMorePopover || showVolumePill || showRightQueue
    BackHandler(enabled = !ambientMode && (dockVisible || lyricSeekIndex >= 0 || anyOverlayOpen)) {
        when {
            showLyricsPopover -> {
                showLyricsPopover = false
                runCatching { playFocus.requestFocus() }
            }
            showMorePopover -> {
                showMorePopover = false
                runCatching { playFocus.requestFocus() }
            }
            showVolumePill -> {
                showVolumePill = false
                runCatching { playFocus.requestFocus() }
            }
            lyricSeekIndex >= 0 -> {
                runCatching { playFocus.requestFocus() }
                lyricSeekIndex = -1
            }
            showRightQueue -> {
                showRightQueue = false
                runCatching { playFocus.requestFocus() }
            }
            showQueue -> {
                queueFocus.requestFocus()
                showQueue = false
            }
            else -> closeDock()
        }
    }
    LaunchedEffect(ambientMode, playback.isVideoMode) {
        if (ambientMode) {
            showLyricsPopover = false
            showMorePopover = false
            showVolumePill = false
            runCatching { exitAmbientFocus.requestFocus() }
        } else if (playback.isVideoMode) {
            runCatching { controlsFocus.requestFocus() }
        } else {
            runCatching { playFocus.requestFocus() }
        }
    }
    LaunchedEffect(dockVisible) {
        if (dockVisible) runCatching { playFocus.requestFocus() }
    }
    LaunchedEffect(showVolumePill) {
        if (showVolumePill) {
            audioManager?.let { am ->
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                volumePercent = ((am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max) * 100f).toInt().coerceIn(0, 100)
            }
            runCatching { volumeFocus.requestFocus() }
        }
    }
    LaunchedEffect(showLyricsPopover, showMorePopover) {
        if (showLyricsPopover || showMorePopover) runCatching { popoverFocus.requestFocus() }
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
                        isVideo && event.key == Key.DirectionDown && !ambientMode && !dockVisible -> {
                            dockVisible = true
                            true
                        }
                        isVideo && event.key == Key.DirectionUp && dockVisible -> {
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
                // Mochy Desktop-inspired Music Now Playing Stage:
                // Left: Discography Cover + Inline Title/Artist + Thin Progress Bar + 5 Minimalist Controls
                // Right: Smooth switch between 60fps Synced Lyrics and Right-Pane Queue (Now Playing + Playing Next)
                // Far-Right: Floating Circular Action Rail (Volume Pill, Lyrics Popover, More Popover, Queue Toggle)
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = TvSpace.OverscanX + 8.dp,
                                end = if (ambientMode) TvSpace.OverscanX + 8.dp else TvSpace.OverscanX + 76.dp,
                                top = TvSpace.OverscanY + 8.dp,
                                bottom = TvSpace.OverscanY + 12.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(42.dp),
                    ) {
                        val showRightPane = showRightQueue || showLyricsPane
                        Column(
                            modifier = Modifier
                                .weight(if (showRightPane) 0.43f else 1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            TvDiscographyCover(
                                artworkUrl = track.thumbnailUrl,
                                size = if (showRightPane) 276.dp else 320.dp,
                                motion = motion,
                            )
                            Spacer(Modifier.height(22.dp))

                            // Inline Metadata (Mochy Desktop style: bold Title + muted Album - Artist)
                            Column(
                                modifier = Modifier.widthIn(max = if (showRightPane) 360.dp else 460.dp).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TvMiniEqualizerBars(active = playback.isPlaying && foreground && !lowPower)
                                    Text(
                                        text = track.title,
                                        style = TvText.Title.copy(
                                            fontSize = 20.sp,
                                            lineHeight = 24.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val metaSub = listOfNotNull(
                                        track.albumTitle?.takeIf { it.isNotBlank() && !it.equals(track.title, ignoreCase = true) },
                                        track.artist,
                                    ).joinToString(" - ")
                                    Text(
                                        text = metaSub,
                                        modifier = Modifier.weight(1f),
                                        style = TvText.Sub.copy(
                                            fontSize = 13.sp,
                                            color = Color.White.copy(alpha = 0.68f),
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                if (playback.error != null) {
                                    Text(
                                        text = playback.error,
                                        style = TvText.Sub.copy(color = Color(0xFFFF8A80)),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                // Sleek Thin Progress Bar with timestamps underneath (Mochy Desktop style)
                                TvDesktopProgressBar(
                                    position = remember(smoothPositionMs) { { smoothPositionMs.longValue } },
                                    durationMs = playback.durationMs,
                                    buffering = playback.isBuffering,
                                )

                                // 5 Minimalist Centered Transport Controls (Shuffle, Prev, Play/Pause, Next, Repeat)
                                if (!ambientMode) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TvDesktopIconButton(
                                            active = playback.shuffleEnabled,
                                            size = 38.dp,
                                            onClick = onToggleShuffle,
                                        ) { tint -> TvShuffleGlyph(tint = tint) }

                                        TvDesktopIconButton(
                                            active = false,
                                            size = 42.dp,
                                            onClick = onPrevious,
                                        ) { tint ->
                                            Icon(
                                                painterResource(R.drawable.skip_previous),
                                                contentDescription = stringResource(R.string.tv_player_previous),
                                                modifier = Modifier.size(22.dp),
                                                tint = tint,
                                            )
                                        }

                                        TvDesktopIconButton(
                                            active = true,
                                            size = 50.dp,
                                            modifier = Modifier.focusRequester(playFocus),
                                            onClick = onTogglePlayPause,
                                        ) { tint ->
                                            Icon(
                                                painterResource(if (playback.playWhenReady) R.drawable.pause else R.drawable.play),
                                                contentDescription = stringResource(if (playback.playWhenReady) R.string.pause else R.string.play),
                                                modifier = Modifier.size(26.dp),
                                                tint = tint,
                                            )
                                        }

                                        TvDesktopIconButton(
                                            active = false,
                                            size = 42.dp,
                                            onClick = onNext,
                                        ) { tint ->
                                            Icon(
                                                painterResource(R.drawable.skip_next),
                                                contentDescription = stringResource(R.string.tv_player_next),
                                                modifier = Modifier.size(22.dp),
                                                tint = tint,
                                            )
                                        }

                                        TvDesktopIconButton(
                                            active = playback.repeatOne,
                                            size = 38.dp,
                                            onClick = onToggleRepeat,
                                        ) { tint -> TvRepeatGlyph(tint = tint, repeatOne = playback.repeatOne) }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                        TvPillButton(
                                            text = stringResource(R.string.tv_player_exit_ambient),
                                            compact = true,
                                            modifier = Modifier.focusRequester(exitAmbientFocus),
                                        ) { onAmbientModeChange(false) }
                                    }
                                }
                            }
                        }

                        // Right Pane: Smoothly switches between 60fps Synced Lyrics and Desktop-Style Queue
                        if (showRightPane) {
                            AnimatedContent(
                                targetState = showRightQueue && !ambientMode,
                                transitionSpec = {
                                    if (motion) fadeIn(tween(220)) togetherWith fadeOut(tween(160))
                                    else fadeIn(snap()) togetherWith fadeOut(snap())
                                },
                                label = "RightPaneMode",
                                modifier = Modifier.weight(0.57f).fillMaxHeight(),
                            ) { queueMode ->
                                if (queueMode) {
                                    TvDesktopQueuePane(
                                        currentTrack = track,
                                        queue = playback.queue,
                                        currentIndex = playback.currentIndex,
                                        shuffleEnabled = playback.shuffleEnabled,
                                        repeatOne = playback.repeatOne,
                                        onToggleShuffle = onToggleShuffle,
                                        onToggleRepeat = onToggleRepeat,
                                        onPlayQueueIndex = onPlayQueueIndex,
                                    )
                                } else {
                                    Box(
                                        Modifier
                                            .fillMaxSize()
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
                                                            runCatching { playFocus.requestFocus() }
                                                            lyricSeekIndex = -1
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Far-Right Floating Circular Action Rail (Mochy Desktop style: Volume, Lyrics, More, Queue)
                    if (!ambientMode) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = TvSpace.OverscanX - 8.dp, bottom = TvSpace.OverscanY + 12.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Vertical Volume Pill (expands right above the rail when Volume is active)
                            AnimatedVisibility(
                                visible = showVolumePill,
                                enter = if (motion) fadeIn(tween(160)) else fadeIn(snap()),
                                exit = if (motion) fadeOut(tween(120)) else fadeOut(snap()),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "$volumePercent%",
                                        style = TvText.Sub.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(34.dp)
                                            .height(136.dp)
                                            .focusRequester(volumeFocus)
                                            .tvFocusable(shape = CircleShape, scaleOnFocus = 1.04f) {
                                                showVolumePill = false
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                when (event.key) {
                                                    Key.DirectionUp -> { stepVolume(1); true }
                                                    Key.DirectionDown -> { stepVolume(-1); true }
                                                    else -> false
                                                }
                                            }
                                            .background(Color.White.copy(alpha = 0.22f))
                                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight((volumePercent / 100f).coerceIn(0.06f, 1f))
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.88f)),
                                        )
                                    }
                                }
                            }

                            TvRailCircleButton(
                                active = showVolumePill,
                                onClick = {
                                    showLyricsPopover = false
                                    showMorePopover = false
                                    showVolumePill = !showVolumePill
                                },
                            ) { tint -> TvVolumeGlyph(tint = tint) }

                            TvRailCircleButton(
                                active = showLyricsPopover,
                                onClick = {
                                    showVolumePill = false
                                    showMorePopover = false
                                    showLyricsPopover = !showLyricsPopover
                                },
                            ) { tint -> TvLyricsGlyph(tint = tint) }

                            TvRailCircleButton(
                                active = showMorePopover,
                                onClick = {
                                    showVolumePill = false
                                    showLyricsPopover = false
                                    showMorePopover = !showMorePopover
                                },
                            ) { tint -> TvMoreDotsGlyph(tint = tint) }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Queue",
                                    style = TvText.Sub.copy(color = Color.White.copy(alpha = if (showRightQueue) 0.95f else 0.72f)),
                                )
                                TvRailCircleButton(
                                    active = showRightQueue,
                                    onClick = {
                                        showVolumePill = false
                                        showLyricsPopover = false
                                        showMorePopover = false
                                        showRightQueue = !showRightQueue
                                    },
                                ) { tint -> TvQueueGlyph(tint = tint) }
                            }
                        }
                    }

                    // Desktop-Style Dark-Glass Lyrics Popover (Image 2)
                    AnimatedVisibility(
                        visible = showLyricsPopover && !ambientMode,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = TvSpace.OverscanX + 52.dp, bottom = 36.dp),
                        enter = if (motion) fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.95f) else fadeIn(snap()),
                        exit = if (motion) fadeOut(tween(140)) else fadeOut(snap()),
                    ) {
                        TvDesktopLyricsPopover(
                            activeSource = playback.lyricSource,
                            offsetMs = playback.lyricsOffsetMs,
                            hasWordSync = hasWordSync,
                            hasSyncedLyrics = hasSyncedLyrics,
                            lyricsVisible = lyricsVisible,
                            firstFocus = popoverFocus,
                            onAdjustOffset = onAdjustLyricsOffset,
                            onSelectSource = { source ->
                                onSelectLyricsSource(source)
                                showRightQueue = false
                            },
                            onToggleLyricsVisible = {
                                lyricsVisible = !lyricsVisible
                                showLyricsPopover = false
                            },
                            onSeekWithLyrics = {
                                showLyricsPopover = false
                                showRightQueue = false
                                lyricsVisible = true
                                lyricSeekIndex = activeLyricIndex.coerceAtLeast(0)
                            },
                        )
                    }

                    // Desktop-Style Dark-Glass More Action Popover (Image 4)
                    AnimatedVisibility(
                        visible = showMorePopover && !ambientMode,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = TvSpace.OverscanX + 52.dp, bottom = 36.dp),
                        enter = if (motion) fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.95f) else fadeIn(snap()),
                        exit = if (motion) fadeOut(tween(140)) else fadeOut(snap()),
                    ) {
                        TvDesktopMorePopover(
                            isLiked = isLiked,
                            eqPresetLabel = settings.eqPreset.label,
                            sleepMinutes = playback.sleepRemainingMinutes,
                            hasArtist = !track.artistId.isNullOrBlank(),
                            hasError = playback.error != null,
                            firstFocus = popoverFocus,
                            onToggleLike = { onToggleLike(track) },
                            onEnterAmbient = {
                                showMorePopover = false
                                onAmbientModeChange(true)
                            },
                            onOpenArtist = {
                                showMorePopover = false
                                track.artistId?.takeIf { it.isNotBlank() }?.let(onOpenArtist)
                            },
                            onCycleEq = onCycleEqPreset,
                            onCycleSleep = onCycleSleepTimer,
                            onOpenStreamInfo = {
                                showMorePopover = false
                                showStreamInfo = true
                            },
                            onRetry = {
                                showMorePopover = false
                                onRetry()
                            },
                        )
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


@Composable
private fun TvDesktopProgressBar(
    position: () -> Long,
    durationMs: Long,
    buffering: Boolean,
) {
    val elapsed by remember(position) { derivedStateOf { formatDuration(position()) } }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        LinearProgressIndicator(
            progress = { if (durationMs > 0L) (position().toFloat() / durationMs).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
            color = Color.White,
            trackColor = Color.White.copy(alpha = 0.24f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(elapsed, style = TvText.Sub.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.70f)))
            Text(
                if (buffering) stringResource(R.string.loading) else formatDuration(durationMs),
                style = TvText.Sub.copy(fontSize = 11.sp, color = Color.White.copy(alpha = 0.70f)),
            )
        }
    }
}

@Composable
private fun TvDesktopIconButton(
    active: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .tvFocusable(shape = CircleShape, scaleOnFocus = 1.08f, onClick = onClick)
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        icon(if (active) Color.White else Color.White.copy(alpha = 0.76f))
    }
}

@Composable
private fun TvRailCircleButton(
    active: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color) -> Unit,
) {
    val bg = if (active) Color.White else Color.White.copy(alpha = 0.14f)
    val tint = if (active) Color(0xFF141418) else Color.White
    Box(
        modifier = Modifier
            .size(38.dp)
            .tvFocusable(shape = CircleShape, scaleOnFocus = 1.08f, onClick = onClick)
            .background(bg)
            .border(1.dp, Color.White.copy(alpha = if (active) 0.9f else 0.18f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        icon(tint)
    }
}

@Composable
private fun TvDesktopQueuePane(
    currentTrack: TvTrack,
    queue: List<TvTrack>,
    currentIndex: Int,
    shuffleEnabled: Boolean,
    repeatOne: Boolean,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Now playing", style = TvText.Section.copy(color = Color.White))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvArtwork(currentTrack.thumbnailUrl, size = 42.dp, shape = RoundedCornerShape(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(currentTrack.title, style = TvText.Item.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(currentTrack.artist, style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.72f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.playing_next), style = TvText.Section.copy(color = Color.White))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvRailCircleButton(active = shuffleEnabled, onClick = onToggleShuffle) { tint -> TvShuffleGlyph(tint = tint) }
                TvRailCircleButton(active = repeatOne, onClick = onToggleRepeat) { tint -> TvRepeatGlyph(tint = tint, repeatOne = repeatOne) }
            }
        }

        val upcoming = remember(queue, currentIndex) {
            if (currentIndex in queue.indices) {
                queue.mapIndexed { idx, item -> idx to item }.drop(currentIndex + 1)
            } else {
                queue.mapIndexed { idx, item -> idx to item }
            }
        }

        if (upcoming.isEmpty()) {
            Text(
                text = "End of queue",
                style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.56f)),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                itemsIndexed(upcoming, key = { _, (idx, item) -> "${item.id}#$idx" }) { _, (queueIdx, item) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tvFocusable(shape = RoundedCornerShape(12.dp), scaleOnFocus = 1.02f) {
                                onPlayQueueIndex(queueIdx)
                            }
                            .background(Color.White.copy(alpha = 0.05f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TvArtwork(item.thumbnailUrl, size = 40.dp, shape = RoundedCornerShape(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = TvText.Item.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.artist, style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.68f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvDesktopLyricsPopover(
    activeSource: TvLyricSource,
    offsetMs: Long,
    hasWordSync: Boolean,
    hasSyncedLyrics: Boolean,
    lyricsVisible: Boolean,
    firstFocus: FocusRequester,
    onAdjustOffset: (Long) -> Unit,
    onSelectSource: (TvLyricSource) -> Unit,
    onToggleLyricsVisible: () -> Unit,
    onSeekWithLyrics: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .width(304.dp)
            .shadow(24.dp, shape, clip = false)
            .clip(shape)
            .background(Color(0xFF1A1A20).copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                TvLyricsGlyph(tint = Color(0xFF141418))
            }
            Column {
                Text(stringResource(R.string.lyrics), style = TvText.Item.copy(fontWeight = FontWeight.Bold, color = Color.White))
                Text(activeSource.label, style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.65f)))
            }
        }

        // Timing Offset Card (Mochy Desktop style)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Timing offset", style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.85f)))
                Text("%+.1fs".format(offsetMs / 1000f), style = TvText.Sub.copy(color = Color.White.copy(alpha = 0.72f)))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-500L to "-0.5s", -100L to "-0.1s", 100L to "+0.1s", 500L to "+0.5s").forEachIndexed { idx, (delta, label) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                            .tvFocusable(shape = CircleShape, scaleOnFocus = 1.04f) { onAdjustOffset(delta) }
                            .background(Color.White.copy(alpha = 0.10f))
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = TvText.Sub.copy(fontSize = 11.sp, color = Color.White), maxLines = 1)
                    }
                }
            }
        }

        // Provider List with Word / Line / Plain tags
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TvLyricSource.entries.forEach { source ->
                val selected = source == activeSource
                val tag = when (source) {
                    TvLyricSource.YOULY_PLUS -> if (hasWordSync) "Word" else "Sync"
                    TvLyricSource.LRCLIB -> "Line"
                    TvLyricSource.YOUTUBE_MUSIC -> "Plain"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusable(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1.02f) { onSelectSource(source) }
                        .background(if (selected) Color.White else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selected) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF141418))
                        }
                        Text(
                            text = source.label,
                            style = TvText.Sub.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color(0xFF141418) else Color.White,
                            ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color(0xFF141418).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = tag,
                            style = TvText.Sub.copy(fontSize = 10.sp, color = if (selected) Color(0xFF141418) else Color.White.copy(alpha = 0.8f)),
                        )
                    }
                }
            }
        }

        if (hasSyncedLyrics) {
            TvPopoverActionRow(label = stringResource(R.string.tv_player_seek_lyrics), onClick = onSeekWithLyrics)
        }
        TvPopoverActionRow(
            label = if (lyricsVisible) "Hide lyrics pane" else "Show lyrics pane",
            onClick = onToggleLyricsVisible,
        )
    }
}

@Composable
private fun TvDesktopMorePopover(
    isLiked: Boolean,
    eqPresetLabel: String,
    sleepMinutes: Int?,
    hasArtist: Boolean,
    hasError: Boolean,
    firstFocus: FocusRequester,
    onToggleLike: () -> Unit,
    onEnterAmbient: () -> Unit,
    onOpenArtist: () -> Unit,
    onCycleEq: () -> Unit,
    onCycleSleep: () -> Unit,
    onOpenStreamInfo: () -> Unit,
    onRetry: () -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .width(292.dp)
            .shadow(24.dp, shape, clip = false)
            .clip(shape)
            .background(Color(0xFF1A1A20).copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Top 2 Quick Action Tiles (Mochy Desktop style)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(firstFocus)
                    .tvFocusable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.03f, onClick = onToggleLike)
                    .background(if (isLiked) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (isLiked) Color(0xFFFB7185) else Color.White,
                )
                Text(
                    stringResource(if (isLiked) R.string.tv_player_liked else R.string.tv_player_like),
                    style = TvText.Sub.copy(fontWeight = FontWeight.SemiBold, color = Color.White),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .tvFocusable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.03f, onClick = onEnterAmbient)
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("✦", style = TvText.Item.copy(color = Color.White))
                Text(
                    stringResource(R.string.living_room_mode),
                    style = TvText.Sub.copy(fontWeight = FontWeight.SemiBold, color = Color.White),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (hasArtist) {
                TvPopoverActionRow(label = stringResource(R.string.tv_player_view_artist), onClick = onOpenArtist)
            }
            TvPopoverActionRow(label = "Equalizer", badge = eqPresetLabel, onClick = onCycleEq)
            TvPopoverActionRow(
                label = stringResource(R.string.sleep_timer),
                badge = sleepMinutes?.let { "${it}m" } ?: stringResource(R.string.sleep_off),
                onClick = onCycleSleep,
            )
            TvPopoverActionRow(label = stringResource(R.string.stream_info), onClick = onOpenStreamInfo)
            if (hasError) {
                TvPopoverActionRow(label = stringResource(R.string.retry), onClick = onRetry)
            }
        }
    }
}

@Composable
private fun TvPopoverActionRow(
    label: String,
    badge: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusable(shape = RoundedCornerShape(10.dp), scaleOnFocus = 1.02f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = TvText.Sub.copy(color = Color.White, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(badge, style = TvText.Sub.copy(fontSize = 10.sp, color = Color.White), maxLines = 1)
            }
        }
    }
}

@Composable
private fun TvShuffleGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val p1 = Path().apply {
            moveTo(w * 0.12f, h * 0.28f)
            lineTo(w * 0.42f, h * 0.28f)
            lineTo(w * 0.62f, h * 0.72f)
            lineTo(w * 0.88f, h * 0.72f)
        }
        val p2 = Path().apply {
            moveTo(w * 0.12f, h * 0.72f)
            lineTo(w * 0.42f, h * 0.72f)
            lineTo(w * 0.62f, h * 0.28f)
            lineTo(w * 0.88f, h * 0.28f)
        }
        drawPath(p1, tint, style = stroke)
        drawPath(p2, tint, style = stroke)
    }
}

@Composable
private fun TvRepeatGlyph(tint: Color, repeatOne: Boolean) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.14f, h * 0.22f),
            size = Size(w * 0.72f, h * 0.56f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = stroke,
        )
        if (repeatOne) {
            drawCircle(color = tint, radius = 2.2.dp.toPx(), center = Offset(w * 0.5f, h * 0.5f))
        }
    }
}

@Composable
private fun TvVolumeGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        val speaker = Path().apply {
            moveTo(w * 0.14f, h * 0.38f)
            lineTo(w * 0.34f, h * 0.38f)
            lineTo(w * 0.56f, h * 0.18f)
            lineTo(w * 0.56f, h * 0.82f)
            lineTo(w * 0.34f, h * 0.62f)
            lineTo(w * 0.14f, h * 0.62f)
            close()
        }
        drawPath(speaker, tint)
        drawArc(
            color = tint,
            startAngle = -45f,
            sweepAngle = 90f,
            useCenter = false,
            topLeft = Offset(w * 0.56f, h * 0.26f),
            size = Size(w * 0.30f, h * 0.48f),
            style = stroke,
        )
    }
}

@Composable
private fun TvLyricsGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.12f, h * 0.16f),
            size = Size(w * 0.76f, h * 0.58f),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = stroke,
        )
        drawLine(tint, Offset(w * 0.30f, h * 0.38f), Offset(w * 0.70f, h * 0.38f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.30f, h * 0.54f), Offset(w * 0.58f, h * 0.54f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun TvMoreDotsGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val r = 1.7.dp.toPx()
        val cy = size.height * 0.5f
        drawCircle(tint, radius = r, center = Offset(size.width * 0.22f, cy))
        drawCircle(tint, radius = r, center = Offset(size.width * 0.50f, cy))
        drawCircle(tint, radius = r, center = Offset(size.width * 0.78f, cy))
    }
}

@Composable
private fun TvQueueGlyph(tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val sw = 1.8.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(tint, Offset(w * 0.16f, h * 0.26f), Offset(w * 0.84f, h * 0.26f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.50f), Offset(w * 0.84f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, h * 0.74f), Offset(w * 0.64f, h * 0.74f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}
