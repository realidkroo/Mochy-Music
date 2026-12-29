// CanvasArtworkPlayer.kt

package com.mochyy.mochymusic.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.mochyy.mochymusic.ui.utils.rememberSettled
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.constants.CanvasBestQualityKey
import com.mochyy.mochymusic.constants.KeepCanvasesKey
import com.mochyy.mochymusic.ui.component.damageBoundary
import com.mochyy.mochymusic.utils.rememberDataSaverActive
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import java.util.Locale
import android.app.ActivityManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.Surface
import android.view.ViewGroup
import android.view.TextureView
import android.view.ViewGroup.LayoutParams.MATCH_PARENT

private const val CanvasVideoFolder = "canvas_video"

private object CanvasVideoCache {
    @Volatile private var cache: SimpleCache? = null

    // empties it when keep animated covers is turned off; a canvas reading a file right now still has it open
    fun clear(context: Context) {
        val all = get(context)
        all.keys.toList().forEach { key -> runCatching { all.removeResource(key) } }
    }

    fun get(context: Context): SimpleCache =
        cache ?: synchronized(this) {
            cache ?: SimpleCache(
                java.io.File(context.cacheDir, CanvasVideoFolder),
                LeastRecentlyUsedCacheEvictor(300L * 1024 * 1024),
                StandaloneDatabaseProvider(context),
            ).also { cache = it }
        }
}

// keep animated covers turned off: forgets every song's cover and deletes the kept videos
internal suspend fun forgetKeptCanvases(context: Context) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    CanvasLookupStore.clear(context)
    CanvasArtworkPlaybackCache.clear()
    runCatching { CanvasVideoCache.clear(context.applicationContext) }
}

// how much room the kept covers and their videos take, for storage
internal suspend fun keptCanvasBytes(context: Context): Long = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val videos = java.io.File(context.applicationContext.cacheDir, CanvasVideoFolder).walkTopDown().filter { it.isFile }.sumOf { it.length() }
    videos + CanvasLookupStore.bytes(context)
}

/** how long a canvas has to stay before its video starts */
private const val CanvasSettleMs = 700L

// the playing canvas is read this small, this often, for the backdrop's colours
private const val CanvasSamplePx = 32
private const val CanvasSampleMs = 1_500L

// step down automatically when a phone's video decoder drops frames on animated covers
private const val CanvasDropThreshold = 20
private const val CanvasDropWindowMs = 8_000L
private const val CanvasMinSide = 360

// remembers a lowered cap across animated covers for this run once a phone's decoder proves it can't keep up
private object AdaptiveCanvasCap {
    @Volatile var maxSide: Int = Int.MAX_VALUE

    fun stepDownFrom(currentMax: Int): Int? {
        val next = when {
            currentMax > 1080 -> 1080
            currentMax > 720 -> 720
            currentMax > 480 -> 480
            currentMax > CanvasMinSide -> CanvasMinSide
            else -> return null
        }
        if (next < maxSide) maxSide = next
        return maxSide
    }
}

private fun isLowRamPhone(context: Context): Boolean =
    runCatching { context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true }.getOrDefault(false)

private fun displayShortSidePx(context: Context): Int {
    val m = context.resources.displayMetrics
    return minOf(m.widthPixels, m.heightPixels).coerceIn(480, 1440)
}

private fun buildCanvasMediaSourceFactory(appContext: Context, keepCanvases: Boolean): MediaSource.Factory {
    val upstreamFactory = DefaultDataSource.Factory(
        appContext,
        OkHttpDataSource.Factory(CanvasHttpClient),
    )
    // with keep animated covers off the video streams and nothing is written to the phone
    if (!keepCanvases) return DefaultMediaSourceFactory(upstreamFactory)
    val cacheDataSourceFactory = CacheDataSource.Factory()
        .setCache(CanvasVideoCache.get(appContext))
        .setUpstreamDataSourceFactory(upstreamFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    return DefaultMediaSourceFactory(cacheDataSourceFactory)
}

// one shared client for every animated cover riding the app's shared dispatcher and connection pool
private val CanvasHttpClient: OkHttpClient by lazy {
    com.mochyy.mochymusic.utils.AppProxy.sharedClient
        .newBuilder()
        .build()
}

@Composable
fun CanvasArtworkPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    blurRadiusPx: Float = 0f,
    // told when the first frame is up and when it's gone again, so a mirror of it knows when there's something to show
    onReadyChange: ((Boolean) -> Unit)? = null,
    // the flagship's moving backdrop, fed four tones from a tiny copy of the playing frame
    onFrameColors: ((List<androidx.compose.ui.graphics.Color>) -> Unit)? = null,
    // told the short side of the picture playing, and 0 once it's gone, so the player's menu can say what it shows
    onPlayingSize: ((Int) -> Unit)? = null,
    // told the picture's shape, width over height, before its first frame is up
    onAspect: ((Float) -> Unit)? = null,
    // shows the whole picture with room round it instead of zooming past the box, for a module's cover that isn't the video's shape
    fit: Boolean = false,
    // optional cap on decoded short side for secondary surfaces like home hero and artist banners (0 uses the display short side)
    maxSizePx: Int = 0,
    // skips off-thread frame color reads while hidden, morphing, or under lyrics
    sampleActive: () -> Boolean = { true },
) {
    val context = LocalContext.current
    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    // like the video background: no decoder for each canvas skipped past, only once it has stayed
    val initial = rememberSettled(primary ?: fallback ?: return, CanvasSettleMs) ?: return
    var currentUrl by remember(initial) { mutableStateOf(initial) }
    var isVideoReady by remember(initial) { mutableStateOf(false) }
    var playingSide by remember(initial) { mutableIntStateOf(0) }
    val currentOnReadyChange by rememberUpdatedState(onReadyChange)
    val currentOnPlayingSize by rememberUpdatedState(onPlayingSize)
    val currentOnAspect by rememberUpdatedState(onAspect)
    val currentSampleActive by rememberUpdatedState(sampleActive)
    // data saver keeps covers on the light version even with the sharpest one picked
    val bestQuality = rememberPreference(CanvasBestQualityKey, defaultValue = true).value && !rememberDataSaverActive()
    val keepCanvases by rememberPreference(KeepCanvasesKey, defaultValue = true)
    val obscured = LocalAppContentObscured.current.value
    // release the canvas decoder and texture surface while the app is backgrounded so media codecs and gl buffers drop to zero
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    if (!lifecycleState.isAtLeast(Lifecycle.State.STARTED)) return
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val shouldPlay = isPlaying && !obscured && focused
    LaunchedEffect(isVideoReady) { currentOnReadyChange?.invoke(isVideoReady) }
    LaunchedEffect(isVideoReady, playingSide) { currentOnPlayingSize?.invoke(if (isVideoReady) playingSide else 0) }
    DisposableEffect(Unit) {
        onDispose {
            currentOnReadyChange?.invoke(false)
            currentOnPlayingSize?.invoke(0)
        }
    }

    val aspectRatioFrameLayout = remember {
        AspectRatioFrameLayout(context).apply {
            // zoomed past the cover's box and centred inside the frame below, not by compose
            layoutParams = android.widget.FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, android.view.Gravity.CENTER)
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    // exactly the cover's size, given the zoomed view itself compose shifted it left to centre it and the cover's glass recorded it from that shifted corner so its mirror and blurred copy lost their right side, the cut on animated covers
    val frame = remember {
        android.widget.FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
            clipChildren = true
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }
    // the texture and session outlive url swaps, so skipping tracks reuses one mediacodec instead of tearing down and rebuilding exoplayer
    val texture = remember { CanvasTexture() }
    val appContext = remember(context) { context.applicationContext }
    val session = remember(keepCanvases, maxSizePx) {
        // read here on the main thread: the canvas thread builds the factory, and reading the preference's state there before this composition applied crashed the app
        val keep = keepCanvases
        CanvasVideoSession(
            context = appContext,
            mediaSourceFactoryProvider = { buildCanvasMediaSourceFactory(appContext, keep) },
            playing = shouldPlay,
            bestQuality = bestQuality,
            maxSizePx = maxSizePx,
        )
    }

    // the frame clock can stop before the next composition tears down the decoder
    LifecycleStartEffect(session, shouldPlay) {
        session.setPlaying(shouldPlay)
        onStopOrDispose { session.setPlaying(false) }
    }
    LaunchedEffect(session, bestQuality) { session.setBestQuality(bestQuality) }

    DisposableEffect(session, primary, fallback) {
        val listener =
            object : Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    if (session.stepDownOnError(error)) return
                    aspectRatioFrameLayout.post {
                        val next =
                            when (currentUrl) {
                                primary -> fallback
                                else -> null
                            }
                        if (!next.isNullOrBlank()) {
                            currentUrl = next
                            isVideoReady = false
                        }
                    }
                }

                override fun onRenderedFirstFrame() {
                    aspectRatioFrameLayout.post { isVideoReady = true }
                }

                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                    if (videoSize.width > 0 && videoSize.height > 0) {
                        // callbacks land on the canvas thread, but the view only takes changes on the main one
                        aspectRatioFrameLayout.post {
                            aspectRatioFrameLayout.setAspectRatio(videoSize.width.toFloat() / videoSize.height)
                            currentOnAspect?.invoke(videoSize.width.toFloat() / videoSize.height)
                            playingSide = minOf(videoSize.width, videoSize.height)
                        }
                    }
                }
            }
        session.addListener(listener)
        onDispose { session.removeListener(listener) }
    }

    LaunchedEffect(currentUrl, session) {
        val normalized = currentUrl.trim()
        val mimeType = canvasMimeType(normalized, isFallback = fallback != null && currentUrl == fallback && currentUrl != primary)

        val mediaItem =
            MediaItem.Builder()
                .setUri(normalized)
                .setMimeType(mimeType)
                .build()

        isVideoReady = false
        session.load(mediaItem)
    }

    DisposableEffect(session) {
        texture.session = session
        onDispose {
            session.release()
        }
    }

    val alphaState = animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = com.mochyy.mochymusic.ui.utils.MochyMotion.NavFade,
        label = "canvasAlpha"
    )

    val currentOnFrameColors by rememberUpdatedState(onFrameColors)
    val sampling = onFrameColors != null
    LaunchedEffect(session, isVideoReady, sampling, shouldPlay, lifecycle, focused, obscured) {
        if (!focused || obscured || !isVideoReady || !sampling) return@LaunchedEffect
        val sampler = com.mochyy.mochymusic.ui.player.video.VideoFrameSampler(CanvasSamplePx)
        val pixels = IntArray(CanvasSamplePx * CanvasSamplePx)
        try {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                do {
                    // sleep through the sheet motion and the lyrics page until the cover needs colours again
                    if (!currentSampleActive()) snapshotFlow { currentSampleActive() }.first { it }
                    if (sampler.read(session.frameSurface, null)) {
                        val tones = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            sampler.bitmap.getPixels(pixels, 0, CanvasSamplePx, 0, 0, CanvasSamplePx, CanvasSamplePx)
                            com.mochyy.mochymusic.ui.player.flagship.ambientTones(pixels, CanvasSamplePx, CanvasSamplePx)
                        }
                        currentOnFrameColors?.invoke(tones)
                    }
                    if (shouldPlay) kotlinx.coroutines.delay(CanvasSampleMs)
                } while (shouldPlay)
            }
        } finally {
            sampler.recycle()
        }
    }

    AndroidView(
        factory = { viewContext ->
            if (aspectRatioFrameLayout.childCount == 0) {
                val textureView = TextureView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    surfaceTextureListener = texture
                }
                aspectRatioFrameLayout.addView(textureView)
            }
            frame.apply { if (childCount == 0) addView(aspectRatioFrameLayout) }
        },
        update = { view ->
            aspectRatioFrameLayout.resizeMode = if (fit) AspectRatioFrameLayout.RESIZE_MODE_FIT else AspectRatioFrameLayout.RESIZE_MODE_ZOOM

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                view.setRenderEffect(
                    com.mochyy.mochymusic.ui.component.BlurEffectCache.getNative(
                        blurRadiusPx,
                        android.graphics.Shader.TileMode.CLAMP
                    )
                )
            }
        },
        modifier = modifier
            .graphicsLayer { this.alpha = alphaState.value }
            // every video frame otherwise repainted the whole window and re-blurred every glass layer on it, the frame clips the zoomed picture so nothing draws outside
            .damageBoundary(),
    )
}

// whether a canvas link is an hls playlist or a plain mp4, so the song share's export reads it the same way the player does
internal fun canvasMimeType(url: String, isFallback: Boolean = false): String {
    val lower = url.lowercase(Locale.ROOT)
    return when {
        lower.contains(".m3u8") || lower.split('?').first().endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        lower.contains(".mp4") -> MimeTypes.VIDEO_MP4
        // a module's own loop can be webm, which isn't a playlist either
        lower.contains(".webm") -> MimeTypes.VIDEO_WEBM
        isFallback -> MimeTypes.VIDEO_MP4
        else -> MimeTypes.APPLICATION_M3U8
    }
}

// one thread runs every canvas player, so building or releasing one never stalls the main thread mid-scroll
private object CanvasVideoThread {
    val handler: Handler by lazy { Handler(HandlerThread("CanvasVideo").apply { start() }.looper) }
}

// one canvas video's player, touched only on the canvas thread; the main thread just posts to it
internal class CanvasVideoSession(
    context: Context,
    mediaSourceFactoryProvider: () -> MediaSource.Factory,
    playing: Boolean,
    // prefers display-matched sharpness over the lighter 720p tier, without forcing 4k decode on phone screens
    private var bestQuality: Boolean = false,
    private val maxSizePx: Int = 0,
) {
    constructor(
        context: Context,
        mediaSourceFactory: MediaSource.Factory,
        playing: Boolean,
        bestQuality: Boolean = false,
    ) : this(context, { mediaSourceFactory }, playing, bestQuality, 0)

    private val appContext = context.applicationContext
    private val displayShortSide = displayShortSidePx(appContext)
    private val lowRam = isLowRamPhone(appContext)
    private val handler = CanvasVideoThread.handler
    private var player: ExoPlayer? = null
    private var currentCapSide: Int = Int.MAX_VALUE
    @Volatile private var surface: Surface? = null

    // what the decoder draws into, for reading its colours off the main thread
    val frameSurface: Surface? get() = surface

    private val frameWatch = object : AnalyticsListener {
        override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
            if (droppedFrames >= CanvasDropThreshold && elapsedMs in 1..CanvasDropWindowMs) {
                stepDownQuality()
            }
        }
    }

    init {
        handler.post {
            // cache setup runs here off the ui thread so opening simplecache never stalls composition
            val factory = mediaSourceFactoryProvider()
            // looping canvas clips are a few seconds long, so cap buffers instead of claiming media3's default 131 mb video budget
            val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(2_000, 6_000, 500, 1_000)
                .setTargetBufferBytes(4 * 1024 * 1024)
                .build()
            player = ExoPlayer.Builder(appContext, DefaultRenderersFactory(appContext).setEnableDecoderFallback(true))
                .setLooper(handler.looper)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(factory)
                .build()
                .apply {
                    applyQuality(bestQuality)
                    // keep 24/30fps animated cover loops from pulling 90hz and 120hz displays down to 30hz or 60hz
                    setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
                    setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                            .build(),
                        false,
                    )
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                    playWhenReady = playing
                    addAnalyticsListener(frameWatch)
                    surface?.let(::setVideoSurface)
                }
        }
    }

    fun setPlaying(playing: Boolean) = handler.post {
        player?.let { if (it.playWhenReady != playing) it.playWhenReady = playing }
    }

    // a change switches the picture where it plays, no reload
    fun setBestQuality(best: Boolean) = handler.post {
        if (best == bestQuality) return@post
        bestQuality = best
        player?.let { p ->
            p.applyQuality(best)
            p.restartAtNewSize()
        }
    }

    private fun stepDownQuality(): Boolean {
        val next = AdaptiveCanvasCap.stepDownFrom(currentCapSide) ?: return false
        currentCapSide = next
        player?.let { p ->
            p.applyQuality(bestQuality)
            p.restartAtNewSize()
        }
        return true
    }

    // a new picture size starts the clip again where it was instead of switching mid-loop, which drew it in a corner of the cover on some phones
    private fun ExoPlayer.restartAtNewSize() {
        if (playbackState == Player.STATE_IDLE || currentMediaItem == null) return
        val at = currentPosition
        stop()
        seekTo(at)
        prepare()
    }

    // recovers when a device's mediacodec rejects a high-resolution or 10-bit variant by stepping down one tier and retrying
    fun stepDownOnError(error: androidx.media3.common.PlaybackException): Boolean {
        val decoderError = error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
            error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
            error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED ||
            error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
            error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        if (!decoderError) return false
        val p = player ?: return false
        if (!stepDownQuality()) return false
        // the error left it idle, so the step down didn't start it again
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        return true
    }

    // caps canvas decoding to what the display and decoder can smoothly sustain instead of forcing 4k hevc on phone covers
    private fun ExoPlayer.applyQuality(best: Boolean) {
        val baseCap = if (best && !lowRam) displayShortSide else minOf(displayShortSide, 720)
        val surfaceCap = if (maxSizePx > 0) minOf(baseCap, maxSizePx) else baseCap
        val side = minOf(surfaceCap, AdaptiveCanvasCap.maxSide).coerceAtLeast(CanvasMinSide)
        currentCapSide = side
        val maxBitrate = when {
            side <= 480 -> 1_200_000
            side <= 720 || !best || lowRam -> 2_200_000
            else -> 8_000_000
        }
        trackSelectionParameters = trackSelectionParameters.buildUpon().apply {
            // Cover clips never play their own sound.
            setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            setMaxVideoSize(side, side)
            setMaxVideoBitrate(maxBitrate)
            setViewportSizeToPhysicalDisplaySize(true)
            // one picture size for the whole clip: switching sizes mid-loop drew the picture in a corner of the cover on some phones
            setForceHighestSupportedBitrate(true)
        }.build()
    }

    fun addListener(listener: Player.Listener) = handler.post { player?.addListener(listener) }

    fun removeListener(listener: Player.Listener) = handler.post { player?.removeListener(listener) }

    fun load(mediaItem: MediaItem) = handler.post {
        player?.apply {
            stop()
            setMediaItem(mediaItem)
            prepare()
        }
    }

    // back to the start of what's loaded, so a share's video starts over with its song
    fun restart() = handler.post { player?.seekTo(0L) }

    fun attach(texture: SurfaceTexture) = handler.post {
        surface?.release()
        surface = Surface(texture).also { player?.setVideoSurface(it) }
    }

    // waits here, off the main thread, until the decoder lets go of the texture, then hands it back to be freed
    fun detach(texture: SurfaceTexture) = handler.post {
        surface?.let { player?.clearVideoSurface(it) }
        surface?.release()
        surface = null
        mainHandler.post { texture.release() }
    }

    fun release() = handler.post {
        player?.removeAnalyticsListener(frameWatch)
        player?.release()
        player = null
        surface?.release()
        surface = null
    }

    private companion object {
        val mainHandler = Handler(Looper.getMainLooper())
    }
}

// keeps the view's texture alive until the canvas thread is done with it, and gives it to whichever session is current
internal class CanvasTexture : TextureView.SurfaceTextureListener {
    private var available: SurfaceTexture? = null

    var session: CanvasVideoSession? = null
        set(value) {
            if (field === value) return
            field = value
            available?.let { value?.attach(it) }
        }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        available = texture
        session?.attach(texture)
    }

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        available = null
        val current = session
        if (current == null) return true
        current.detach(texture)
        // false: the texture is freed after the decoder lets go of it, not while it still draws into it
        return false
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
