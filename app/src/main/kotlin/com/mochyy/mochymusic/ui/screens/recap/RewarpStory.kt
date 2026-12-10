// the yearly Rewrap story in a fixed portrait sheet: one clock runs every page, taps glide it, hold shares, swipe down or end of story collapses it

package com.mochyy.mochymusic.ui.screens.recap

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

private const val RewarpTag = "Rewarp"

// the story's fixed portrait aspect ratio (401 x 874 concept frame)
private const val RewarpPortraitAspect = 401f / 874f

// below this sheet height (e.g. phone in landscape), show the gray rotate prompt instead of squishing the story
private val RewarpMinPlayableHeight = 460.dp

// neutral gray surface shown when the screen is too short to display Rewrap
private val RewarpRotateGray = Color(0xFF3A3A3C)

// genres come from the network the first time; the story waits this long for them before opening without
private const val GenreWaitMs = 2500L

private data class RewarpSnippetCue(val songId: String?, val paused: Boolean, val live: Boolean)

// opens the yearly Rewrap story in a fixed portrait sheet; [anytime] is the experimental preview, which opens outside december and january too
fun PopupSheetState.showRewarpStory(anytime: Boolean = false) {
    var handleRef: PopupSheetHandle? = null
    handleRef = showWithHandle(
        fullBleed = true,
        edgeToEdge = true,
        topFade = false,
        surface = Color.Black,
        fixedPortraitAspect = RewarpPortraitAspect,
        tag = "rewrap_story",
    ) {
        val handle = handleRef ?: return@showWithHandle
        RewarpStorySheet(
            sheetState = this@showRewarpStory,
            handle = handle,
            anytime = anytime,
        )
    }
}

@Composable
private fun RewarpStorySheet(
    sheetState: PopupSheetState,
    handle: PopupSheetHandle,
    anytime: Boolean,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val emptyMessage = stringResource(R.string.rw_empty_history)

    // the main player rests while the story plays its own snippets, and picks up after
    val playerConnection = LocalPlayerConnection.current
    DisposableEffect(playerConnection) {
        val player = playerConnection?.player
        val wasPlaying = player?.isPlaying == true
        player?.pause()
        onDispose { if (wasPlaying) player.play() }
    }

    var loaded by remember { mutableStateOf<RewarpBundle?>(null) }

    LaunchedEffect(database, anytime) {
        val year = loadRewarpYear(database, LocalDate.now(), anytime)
        if (year == null) {
            TopToaster.show(emptyMessage, iconRes = R.drawable.history)
            handle.dismiss()
            return@LaunchedEffect
        }
        val (stats, plays) = year
        val extras = rewarpExtras(plays, stats.topArtists)
        val genres = withTimeoutOrNull(GenreWaitMs) { rewarpGenres(context, stats) }
        loaded = RewarpBundle(stats, extras, genres)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val tooShort = maxHeight < RewarpMinPlayableHeight
        val bundle = loaded

        if (bundle == null) {
            if (tooShort) {
                RotatePhoneOverlay()
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RewarpTones.Scrim),
                ) {
                    CircularProgressIndicator(
                        color = Color.White.copy(alpha = 0.75f),
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
        } else {
            RewarpStory(
                initial = bundle,
                sheetState = sheetState,
                handle = handle,
                tooShort = tooShort,
                widthPx = constraints.maxWidth.toFloat(),
                heightPx = constraints.maxHeight.toFloat(),
            )
        }
    }
}

@Composable
private fun RotatePhoneOverlay() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(RewarpRotateGray)
            .padding(horizontal = 28.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.screen_rotation),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(34.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.rw_rotate_prompt),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                letterSpacing = (-0.01).em,
                color = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun RewarpStory(
    initial: RewarpBundle,
    sheetState: PopupSheetState,
    handle: PopupSheetHandle,
    tooShort: Boolean,
    widthPx: Float,
    heightPx: Float,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    var bundle by remember { mutableStateOf(initial) }
    val timeline = remember { RewarpTimeline(initial.chapters) }
    LaunchedEffect(bundle.chapters) { timeline.syncChapters(bundle.chapters) }
    LaunchedEffect(tooShort) { timeline.isTooShort = tooShort }

    // the highlight pictures, each fading in from whenever it arrived so a late one never pops
    val photos = remember { mutableStateMapOf<String, RewarpPhoto>() }
    LaunchedEffect(bundle.photoUrls()) {
        for (url in bundle.photoUrls()) {
            if (url in photos) continue
            launch {
                val bitmap = loadRewarpPhoto(context, url) ?: return@launch
                photos[url] = RewarpPhoto(bitmap, shownFrom = timeline.storySeconds)
            }
        }
    }

    LaunchedEffect(initial) {
        launch { warmPictures(context, initial.allPictureUrls().map { it to ArtTile }) }
        // genres that missed the wait still arrive, and their page slots in further along
        if (initial.genres == null) {
            val genres = rewarpGenres(context, initial.stats)
            if (genres != null) bundle = bundle.copy(genres = genres)
        }
    }

    val songSource = remember(playerConnection) { playerConnection?.service?.shareDataSourceFactory() }
    val snippet = remember { RecapSnippetPlayer(context, scope, database, songSource) }
    DisposableEffect(snippet) { onDispose { snippet.release() } }

    // where each song starts: part way in straight away, then youtube's most replayed part once it answers, long before the song's page comes
    val songStarts = remember { mutableStateMapOf<String, Long>() }
    val askedStarts = remember { HashSet<String>() }
    LaunchedEffect(bundle.soundtrackSongs()) {
        for (id in bundle.soundtrackSongs()) {
            if (!askedStarts.add(id)) continue
            // on the story's own scope, so a genre page arriving late doesn't cancel the songs already being looked up
            scope.launch {
                partWayInMs(database, id)?.let { if (id !in songStarts) songStarts[id] = it }
                replayStartMs(context, id)?.let { songStarts[id] = it }
            }
        }
    }

    val exportState = remember { RecapExportState() }
    val captureLayer = rememberGraphicsLayer()
    var offscreenHost by remember { mutableStateOf<ViewGroup?>(null) }

    val chrome = remember { Animatable(0f) }
    val holdSqueeze = remember { Animatable(0f) }
    val hintAlpha = remember { Animatable(0f) }
    val pausedAlpha = remember { Animatable(0f) }
    var ready by remember { mutableStateOf(false) }

    fun dismissHint() {
        if (!timeline.isHintOpen) return
        scope.launch {
            hintAlpha.animateTo(0f, tween(320, easing = AppleSmooth))
            timeline.isHintOpen = false
        }
    }

    // while the hint overlay is up, back dismisses the hint first; otherwise PopupSheet's own BackHandler collapses the sheet
    BackHandler(enabled = timeline.isHintOpen && !handle.isClosing && handle.depthAbove < 0.01f) {
        dismissHint()
    }

    // stop audio and exports as soon as the sheet starts collapsing
    LaunchedEffect(handle) {
        snapshotFlow { handle.isClosing }.collect { closing ->
            if (closing) {
                exportState.cancel()
                snippet.stop(350L)
            }
        }
    }

    // the snippet follows whichever page is on screen
    LaunchedEffect(timeline, handle) {
        snapshotFlow {
            val song = bundle.snippetFor(timeline.currentChapter)
            RewarpSnippetCue(song, timeline.effectivelyPaused, ready && !handle.isClosing)
        }.collect { cue ->
            if (!cue.live) {
                snippet.stop(350L)
                return@collect
            }
            snippet.setPaused(cue.paused)
            if (cue.songId != null) snippet.play(cue.songId, startMs = songStarts[cue.songId] ?: 0L, fadeInMs = 1400L) else snippet.stop(1100L)
        }
    }

    LaunchedEffect(timeline.isPaused) {
        pausedAlpha.animateTo(if (timeline.isPaused) 1f else 0f, tween(220, easing = AppleSmooth))
    }

    // the one clock, one step per frame
    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        var lastNanos = -1L
        while (!handle.isClosing) {
            withFrameNanos { nanos ->
                if (lastNanos >= 0L) timeline.step((nanos - lastNanos) / 1_000_000_000f)
                lastNanos = nanos
            }
        }
    }

    // auto-collapse the sheet when the story reaches the end
    LaunchedEffect(timeline.finished) {
        if (timeline.finished && !handle.isClosing) handle.dismiss()
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        ready = true
        launch { chrome.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        timeline.isHintOpen = true
        launch { hintAlpha.animateTo(1f, tween(380, easing = AppleSmooth)) }
    }

    if (tooShort) {
        RotatePhoneOverlay()
        return
    }

    val mock = remember(widthPx, heightPx) { Mock(widthPx, heightPx) }

    fun openShare() {
        if (!ready || handle.isClosing || timeline.isShareOpen) return
        timeline.isShareOpen = true
        exportState.statusRes = null
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { holdSqueeze.animateTo(0f, tween(180, easing = AppleSmooth)) }
        sheetState.showRecapShare(
            state = exportState,
            onPhoto = {
                if (!exportState.isBusy) {
                    exportState.activeMode = RecapExportMode.Photo
                    exportState.statusRes = null
                    sheetState.setLocked(true)
                    exportState.job = scope.launch {
                        try {
                            val saved = exportRecapPhoto(context, captureLayer, "rewrap-${bundle.year}")
                            exportState.statusRes = if (saved) R.string.rc_new_export_saved else null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.e(RewarpTag, "Photo export failed", e)
                            exportState.statusRes = R.string.rc_new_export_failed
                        } finally {
                            exportState.activeMode = null
                            sheetState.setLocked(false)
                        }
                    }
                }
            },
            onVideo = {
                val host = offscreenHost
                if (!exportState.isBusy && host != null) {
                    exportState.activeMode = RecapExportMode.Video
                    exportState.progress = 0f
                    exportState.statusRes = null
                    sheetState.setLocked(true)
                    val index = timeline.currentIndex
                    val request = RewarpVideoRequest(
                        bundle = bundle,
                        chapter = timeline.chapters[index],
                        previous = timeline.chapters.getOrNull(index - 1),
                        photos = photos.mapValues { (_, photo) -> RewarpPhoto(photo.bitmap, shownFrom = -10f) },
                        colors = colorScheme,
                        typography = typography,
                        screenWidthDp = widthPx / density.density,
                        songSource = songSource,
                        database = database,
                        songStarts = songStarts.toMap(),
                    )
                    exportState.job = scope.launch {
                        try {
                            val saved = exportRewarpVideo(context, host, request, exportState)
                            exportState.statusRes = if (saved) R.string.rc_new_export_saved else null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.e(RewarpTag, "Video export failed", e)
                            exportState.statusRes = R.string.rc_new_export_failed
                        } finally {
                            exportState.activeMode = null
                            sheetState.setLocked(false)
                        }
                    }
                }
            },
            onReceipt = { sheetState.showRewrapCard(bundle) },
            receiptTitle = R.string.rw_card_title,
            receiptSubtitle = R.string.rw_card_sub,
            onClosed = {
                exportState.cancel()
                exportState.statusRes = null
                timeline.isShareOpen = false
            },
        )
    }

    val hintShowing by remember { derivedStateOf { timeline.isHintOpen || hintAlpha.value > 0.005f } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx -> FrameLayout(ctx).apply { visibility = View.INVISIBLE }.also { offscreenHost = it } },
            modifier = Modifier.size(1.dp),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val squeeze = holdSqueeze.value
                    val scale = 1f - 0.035f * squeeze
                    scaleX = scale
                    scaleY = scale
                    val cornerPx = squeeze * 18.dp.toPx()
                    if (cornerPx > 0.5f) {
                        shape = cachedRecapCornerShape(cornerPx / scale.coerceAtLeast(0.1f))
                        clip = true
                    }
                }
                .rewarpGestures(
                    enabled = ready && !handle.isClosing,
                    timeline = timeline,
                    width = widthPx,
                    holdSqueeze = holdSqueeze,
                    onHint = ::dismissHint,
                    onHold = ::openShare,
                    onHaptic = { haptics.performHapticFeedback(it) },
                ),
        ) {
            // what a shared photo shows: everything but the bar, the paused pill and the guide
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        captureLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(captureLayer)
                    },
            ) {
                RewarpBackdrop(
                    sky = { out ->
                        bundle.skyAt(timeline.chapters, timeline.chapterStarts, timeline.storySeconds, photos, out)
                    },
                    photos = photos,
                    forExport = false,
                    modifier = Modifier.fillMaxSize(),
                )
                RewarpChaptersHost(timeline = timeline, bundle = bundle, mock = mock)
            }

            RecapProgressBar(
                segmentCount = timeline.chapters.size,
                activeIndex = { timeline.currentIndex },
                activeProgress = { timeline.progressOf(timeline.currentIndex) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 16.dp, start = 16.dp, end = 16.dp)
                    .graphicsLayer { alpha = chrome.value },
            )

            RecapPausedPill(
                alpha = { pausedAlpha.value },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 30.dp, end = 18.dp),
            )

            if (hintShowing) {
                RecapHintOverlay(alpha = { hintAlpha.value }, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

// every page that's on screen or about to be, later ones over earlier ones, each reading its own slice of the clock
@Composable
private fun RewarpChaptersHost(timeline: RewarpTimeline, bundle: RewarpBundle, mock: Mock) {
    val range by remember(timeline) { derivedStateOf { timeline.mountedRange() } }
    val chapters = timeline.chapters
    val first = (range / 32).coerceIn(0, chapters.lastIndex)
    val last = (range % 32).coerceIn(first, chapters.lastIndex)
    for (index in first..last) {
        val chapter = chapters[index]
        val start = timeline.startOf(index)
        key(chapter) {
            RewarpChapterContent(
                chapter = chapter,
                bundle = bundle,
                m = mock,
                seconds = { timeline.storySeconds - start },
                previous = chapters.getOrNull(index - 1),
                next = chapters.getOrNull(index + 1),
            )
        }
    }
}

private fun Modifier.rewarpGestures(
    enabled: Boolean,
    timeline: RewarpTimeline,
    width: Float,
    holdSqueeze: Animatable<Float, AnimationVector1D>,
    onHint: () -> Unit,
    onHold: () -> Unit,
    onHaptic: (HapticFeedbackType) -> Unit,
): Modifier = this
    .pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val slop = viewConfiguration.touchSlop
        kotlinx.coroutines.coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (timeline.isShareOpen || timeline.isHintOpen) return@awaitEachGesture
                val holdJob = launch {
                    delay(140L)
                    holdSqueeze.animateTo(1f, tween(260, easing = AppleSmooth))
                    val extra = (viewConfiguration.longPressTimeoutMillis - 400L).coerceAtLeast(0L)
                    if (extra > 0L) delay(extra)
                    if (!timeline.isShareOpen && !timeline.isHintOpen) onHold()
                }
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || (change.position - down.position).getDistance() > slop) break
                }
                holdJob.cancel()
                if (holdSqueeze.value > 0.001f) launch { holdSqueeze.animateTo(0f, tween(200, easing = AppleSmooth)) }
            }
        }
    }
    .pointerInput(enabled) {
        if (!enabled) return@pointerInput
        detectTapGestures(
            onTap = { offset ->
                when {
                    timeline.isHintOpen -> onHint()
                    timeline.isShareOpen -> Unit
                    offset.x < width * 0.22f -> if (timeline.tapPrevious()) onHaptic(HapticFeedbackType.TextHandleMove)
                    else -> if (timeline.tapNext()) onHaptic(HapticFeedbackType.TextHandleMove)
                }
            },
            onDoubleTap = {
                if (!timeline.isShareOpen && !timeline.isHintOpen) {
                    timeline.togglePause()
                    onHaptic(HapticFeedbackType.ContextClick)
                }
            },
        )
    }
