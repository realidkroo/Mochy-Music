package com.mochyy.mochymusic.tv

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mochyy.mochymusic.tv.data.TvSettings
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.mochyy.mochymusic.tv.playback.TvPlaybackService
import com.mochyy.mochymusic.tv.ui.LocalLowPowerMode
import com.mochyy.mochymusic.tv.ui.LocalTvMotion
import com.mochyy.mochymusic.tv.ui.MochyBrandMark
import com.mochyy.mochymusic.tv.ui.TvArtistScreen
import com.mochyy.mochymusic.tv.ui.TvBackButton
import com.mochyy.mochymusic.tv.ui.TvCategoryScreen
import com.mochyy.mochymusic.tv.ui.TvColors
import com.mochyy.mochymusic.tv.ui.TvDetailScreen
import com.mochyy.mochymusic.tv.ui.TvDetailTarget
import com.mochyy.mochymusic.tv.ui.TvHomeScreen
import com.mochyy.mochymusic.tv.ui.TvLibraryScreen
import com.mochyy.mochymusic.tv.ui.TvNowPlayingScreen
import com.mochyy.mochymusic.tv.ui.TvPhoneImportDialog
import com.mochyy.mochymusic.tv.ui.TvPhoneLinkDialog
import com.mochyy.mochymusic.tv.ui.TvSetupScreen
import com.mochyy.mochymusic.tv.ui.TvSearchScreen
import com.mochyy.mochymusic.tv.ui.TvSearchState
import com.mochyy.mochymusic.tv.ui.TvSettingsScreen
import com.mochyy.mochymusic.tv.ui.TvSpace
import com.mochyy.mochymusic.tv.ui.TvText
import com.mochyy.mochymusic.tv.ui.TvTrackContextMenuDialog
import com.mochyy.mochymusic.tv.ui.nextAudioQuality
import com.mochyy.mochymusic.tv.ui.nextCrossfadeSec
import com.mochyy.mochymusic.tv.ui.nextDiskCacheMb
import com.mochyy.mochymusic.tv.ui.nextEqPreset
import com.mochyy.mochymusic.tv.ui.tvFocusable
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException

private enum class TvTab(val labelRes: Int, val iconRes: Int, val selectedIconRes: Int = iconRes) {
    HOME(R.string.nav_home, R.drawable.nav_home, R.drawable.nav_home_filled),
    EXPLORE(R.string.nav_explore, R.drawable.nav_explore),
    LIBRARY(R.string.nav_library, R.drawable.nav_lib, R.drawable.nav_lib_fill),
}

private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

class MainActivity : ComponentActivity() {
    private var sessionConnection: ListenableFuture<MediaController>? = null
    private var nowPlayingRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openNowPlayingIfRequested(intent)
        val app = application as MochyTvApp
        setContent {
            MochyTvRoot(
                app = app,
                nowPlayingRequest = nowPlayingRequest,
                onKeepScreenOn = { keepOn ->
                    if (keepOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, TvPlaybackService::class.java))
        sessionConnection = MediaController.Builder(this, token).buildAsync()
        (application as? MochyTvApp)?.link?.startIfLinked()
    }

    override fun onStop() {
        sessionConnection?.let { MediaController.releaseFuture(it) }
        sessionConnection = null
        if (!isChangingConfigurations) {
            (application as? MochyTvApp)?.link?.stopBackground()
            (application as? MochyTvApp)?.trimUiMemory()
        }
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openNowPlayingIfRequested(intent)
    }

    private fun openNowPlayingIfRequested(intent: Intent) {
        if (intent.action == ACTION_NOW_PLAYING) nowPlayingRequest++
    }

    companion object {
        const val ACTION_NOW_PLAYING = "com.mochyy.mochymusic.tv.action.NOW_PLAYING"
    }
}

@Composable
private fun MochyTvRoot(
    app: MochyTvApp,
    nowPlayingRequest: Int,
    onKeepScreenOn: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val loadedSettings: TvSettings? by app.store.settings.collectAsState(initial = null)
    var splashHold by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(800L)
        splashHold = false
    }
    if (loadedSettings == null || splashHold) {
        TvSplashScreen()
        return
    }
    val settings = loadedSettings ?: return
    if (!settings.onboardingComplete) {
        var saving by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf(false) }
        TvSetupScreen(settings.lowPowerMode, saving, error) { lite ->
            saving = true
            error = false
            scope.launch {
                try {
                    app.store.completeOnboarding(lite)
                } catch (_: IOException) {
                    error = true
                    saving = false
                }
            }
        }
        return
    }
    val likedTracks by app.store.likedTracks.collectAsState(initial = emptyList())
    val recentTracks by app.store.recentTracks.collectAsState(initial = emptyList())
    val recentSearches by app.store.recentSearches.collectAsState(initial = emptyList())
    val followedArtists by app.store.followedArtists.collectAsState(initial = emptyList())
    val savedCollections by app.store.savedCollections.collectAsState(initial = emptyList())
    val playback by app.playback.state.collectAsState()
    val linkState by app.link.state.collectAsState()

    var activeTab by remember { mutableStateOf(TvTab.HOME) }
    var ambientMode by remember { mutableStateOf(false) }
    var importingPlaylist by remember { mutableStateOf(false) }
    var pairingPhone by remember { mutableStateOf(false) }
    var pendingLocalNetAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var contextMenuTrack by remember { mutableStateOf<TvTrack?>(null) }
    var homeEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { homeEntered = true }
    val requestLocalNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        val action = pendingLocalNetAction
        pendingLocalNetAction = null
        if (allowed) action?.invoke()
        else Toast.makeText(app, R.string.tv_import_permission_required, Toast.LENGTH_LONG).show()
    }
    fun withLocalNetwork(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 37 &&
            app.checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingLocalNetAction = action
            requestLocalNetwork.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            action()
        }
    }
    var playerOpen by remember { mutableStateOf(false) }
    var playerArtistDepth by remember { mutableStateOf<Int?>(null) }
    val playerVisible = playerOpen && playerArtistDepth == null
    val browseState = rememberSaveableStateHolder()
    val searchState = remember { TvSearchState() }
    val detailStack = remember { mutableStateListOf<TvDetailTarget>() }
    var navigationHasFocus by remember { mutableStateOf(false) }
    var focusedTab by remember { mutableStateOf<TvTab?>(null) }
    val tabFocus = remember { TvTab.entries.associateWith { FocusRequester() } }
    val detailBackFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }

    val currentDetail = detailStack.lastOrNull()

    fun openDetail(target: TvDetailTarget) {
        if (detailStack.lastOrNull() != target) {
            detailStack.add(target)
        }
    }

    fun openPlayer() {
        ambientMode = false
        playerArtistDepth = null
        playerOpen = true
    }

    fun goBack() {
        when {
            ambientMode -> ambientMode = false
            playerVisible -> playerOpen = false
            detailStack.isNotEmpty() -> {
                detailStack.removeAt(detailStack.lastIndex)
                if (detailStack.size == playerArtistDepth) playerArtistDepth = null
            }
            else -> tabFocus.getValue(activeTab).requestFocus()
        }
    }

    LaunchedEffect(playback.isPlaying, settings.keepScreenOn) {
        onKeepScreenOn(playback.isPlaying && settings.keepScreenOn)
    }

    fun cycleSleepTimer() {
        val next = when (playback.sleepRemainingMinutes) {
            null -> 15
            in 1..15 -> 30
            in 16..30 -> 60
            else -> null
        }
        app.playback.setSleepTimer(next)
    }

    fun cycleEqPreset() {
        scope.launch { app.store.setEqPreset(nextEqPreset(settings.eqPreset)) }
    }

    BackHandler(enabled = playerVisible || currentDetail != null || !navigationHasFocus, onBack = ::goBack)

    LaunchedEffect(nowPlayingRequest) {
        if (nowPlayingRequest > 0) openPlayer()
    }
    LaunchedEffect(Unit) {
        launch {
            app.link.openPlayerEvents.collect { openPlayer() }
        }
        launch {
            app.link.pairedEvents.collect { phone ->
                pairingPhone = false
                Toast.makeText(app, "Connected to ${phone.name}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(homeEntered, playerVisible, currentDetail) {
        if (homeEntered && !playerVisible) {
            if (currentDetail == null) tabFocus.getValue(activeTab).requestFocus()
            else detailBackFocus.requestFocus()
        }
    }

    CompositionLocalProvider(
        LocalLowPowerMode provides settings.lowPowerMode,
        LocalTvMotion provides (!settings.lowPowerMode && settings.motionEnabled),
    ) {
        if (importingPlaylist) {
            TvPhoneImportDialog(
                store = app.store,
                onImported = {
                    importingPlaylist = false
                    playerOpen = false
                    playerArtistDepth = null
                    ambientMode = false
                    detailStack.clear()
                    activeTab = TvTab.LIBRARY
                    Toast.makeText(app, R.string.tv_import_saved, Toast.LENGTH_SHORT).show()
                },
                onDismiss = { importingPlaylist = false },
            )
        }
        if (pairingPhone) {
            TvPhoneLinkDialog(
                link = app.link,
                onDismiss = { pairingPhone = false },
            )
        }
        contextMenuTrack?.let { menuTrack ->
            TvTrackContextMenuDialog(
                track = menuTrack,
                isLiked = likedTracks.any { it.id == menuTrack.id },
                onPlay = {
                    app.playback.playTracks(listOf(menuTrack))
                    openPlayer()
                },
                onPlayNext = {
                    app.playback.playNextInQueue(menuTrack)
                    Toast.makeText(app, "Added to Play Next", Toast.LENGTH_SHORT).show()
                },
                onAddToQueue = {
                    app.playback.addToQueue(menuTrack)
                    Toast.makeText(app, "Added to Queue", Toast.LENGTH_SHORT).show()
                },
                onToggleLike = { scope.launch { app.store.toggleLike(menuTrack) } },
                onOpenArtist = { id -> openDetail(TvDetailTarget.Artist(id)) },
                onOpenAlbum = { id -> openDetail(TvDetailTarget.Album(id)) },
                onDismiss = { contextMenuTrack = null },
            )
        }
        val useMotion = !settings.lowPowerMode && settings.motionEnabled
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(TvColors.Background)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.MediaPlayPause -> {
                            app.playback.togglePlayPause()
                            true
                        }
                        Key.MediaPause -> {
                            app.playback.pause()
                            true
                        }
                        Key.MediaPlay -> {
                            if (!playback.playWhenReady) app.playback.togglePlayPause()
                            true
                        }
                        Key.MediaNext -> {
                            app.playback.skipNext()
                            true
                        }
                        Key.MediaPrevious -> {
                            app.playback.skipPrevious()
                            true
                        }
                        Key.MediaFastForward -> {
                            app.playback.seekBy(10_000L)
                            true
                        }
                        Key.MediaRewind -> {
                            app.playback.seekBy(-10_000L)
                            true
                        }
                        else -> false
                    }
                },
        ) {
            if (playerVisible) {
                TvNowPlayingScreen(
                    playback = playback,
                    settings = settings,
                    ambientMode = ambientMode,
                    onAmbientModeChange = { ambientMode = it },
                    onBack = ::goBack,
                    isLiked = playback.currentTrack?.let { cur -> likedTracks.any { it.id == cur.id } } == true,
                    onTogglePlayPause = app.playback::togglePlayPause,
                    onRetry = app.playback::retryCurrentTrack,
                    onNext = app.playback::skipNext,
                    onPrevious = app.playback::skipPrevious,
                    onSeekBy = app.playback::seekBy,
                    onSeekTo = app.playback::seekTo,
                    onToggleLike = { t -> scope.launch { app.store.toggleLike(t) } },
                    onToggleShuffle = app.playback::toggleShuffle,
                    onToggleRepeat = app.playback::toggleRepeatOne,
                    onCycleSleepTimer = ::cycleSleepTimer,
                    onCycleEqPreset = ::cycleEqPreset,
                    onSelectLyricsSource = app.playback::selectLyricsSource,
                    onAdjustLyricsOffset = app.playback::adjustLyricsOffset,
                    onOpenArtist = {
                        val target = TvDetailTarget.Artist(it)
                        if (currentDetail == target) {
                            playerOpen = false
                        } else {
                            playerArtistDepth = detailStack.size
                            openDetail(target)
                        }
                    },
                    onPlayQueueIndex = app.playback::playQueueIndex,
                    onAttachVideoSurface = app.playback::attachVideoSurface,
                    onDetachVideoSurface = app.playback::detachVideoSurface,
                )
            } else {
                AnimatedVisibility(
                visible = homeEntered,
                enter = if (useMotion) {
                    fadeIn(tween(420, easing = FastOutSlowInEasing)) +
                        scaleIn(tween(420, easing = FastOutSlowInEasing), initialScale = 0.97f)
                } else fadeIn(tween(1)),
                exit = fadeOut(tween(1)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Full-bleed screen content underneath the floating acrylic top bar dock
                    browseState.SaveableStateProvider(currentDetail?.toString() ?: activeTab.name) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .focusRequester(contentFocus)
                                .focusGroup(),
                        ) {
                            when (currentDetail) {
                                is TvDetailTarget.Artist -> TvArtistScreen(
                                    artistId = currentDetail.artistId,
                                    followedArtists = followedArtists,
                                    onToggleFollow = { a -> scope.launch { app.store.toggleFollowArtist(a) } },
                                    onPlayTracks = { tracks, idx ->
                                        app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                        openPlayer()
                                    },
                                    onPlayTrack = { track ->
                                        app.playback.playTracks(listOf(track))
                                        openPlayer()
                                    },
                                    onTrackLongClick = { contextMenuTrack = it },
                                    onOpenAlbum = { openDetail(TvDetailTarget.Album(it)) },
                                    onOpenPlaylist = { openDetail(TvDetailTarget.Playlist(it)) },
                                    onOpenArtist = { openDetail(TvDetailTarget.Artist(it)) },
                                )

                                is TvDetailTarget.Album, is TvDetailTarget.Playlist -> TvDetailScreen(
                                    target = currentDetail,
                                    savedCollections = savedCollections,
                                    onToggleSaveCollection = { c -> scope.launch { app.store.toggleSaveCollection(c) } },
                                    onPlayTracks = { tracks, idx ->
                                        app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                        openPlayer()
                                    },
                                    onTrackLongClick = { contextMenuTrack = it },
                                    onOpenArtist = { openDetail(TvDetailTarget.Artist(it)) },
                                )

                                is TvDetailTarget.Category -> TvCategoryScreen(target = currentDetail) { item ->
                                    when (item) {
                                        is AlbumItem -> openDetail(TvDetailTarget.Album(item.browseId))
                                        is PlaylistItem -> openDetail(TvDetailTarget.Playlist(item.id))
                                        is ArtistItem -> openDetail(TvDetailTarget.Artist(item.id))
                                        is SongItem -> {
                                            app.playback.playTracks(listOf(item.toTvTrack()))
                                            openPlayer()
                                        }
                                    }
                                }

                                TvDetailTarget.Profile -> TvSettingsScreen(
                                    settings = settings,
                                    sleepRemainingMinutes = playback.sleepRemainingMinutes,
                                    audioSessionId = playback.audioSessionId,
                                    onToggleLowPower = { scope.launch { app.store.setLowPowerMode(!settings.lowPowerMode) } },
                                    onToggleMotion = { scope.launch { app.store.setMotionEnabled(!settings.motionEnabled) } },
                                    onImportPlaylist = { withLocalNetwork { importingPlaylist = true } },
                                    onCycleAudioQuality = { scope.launch { app.store.setAudioQuality(nextAudioQuality(settings.audioQuality)) } },
                                    onCycleEqPreset = ::cycleEqPreset,
                                    onToggleSpatialAudio = { scope.launch { app.store.setSpatialAudio(!settings.spatialAudio) } },
                                    onToggleLoudnessBoost = { scope.launch { app.store.setLoudnessBoost(!settings.loudnessBoost) } },
                                    onCycleDiskCache = { scope.launch { app.store.setDiskCacheMb(nextDiskCacheMb(settings.diskCacheMb)) } },
                                    onToggleKeepScreenOn = { scope.launch { app.store.setKeepScreenOn(!settings.keepScreenOn) } },
                                    onToggleOledShift = { scope.launch { app.store.setOledShift(!settings.oledBurnInShift) } },
                                    onCycleSleepTimer = ::cycleSleepTimer,
                                    onCycleCrossfade = { scope.launch { app.store.setCrossfadeSec(nextCrossfadeSec(settings.crossfadeSec)) } },
                                    onTogglePreferMonochrome = { scope.launch { app.store.setPreferMonochrome(!settings.preferMonochrome) } },
                                    linkState = linkState,
                                    onOpenPhonePairing = { withLocalNetwork { pairingPhone = true } },
                                    onTogglePhoneControl = { app.link.setControlAllowed(!linkState.controlAllowed) },
                                    onCheckPhoneNow = app.link::checkPhoneNow,
                                    onUnlinkPhone = app.link::unlinkPhone,
                                )

                                null -> when (activeTab) {
                                    TvTab.HOME -> TvHomeScreen(
                                        currentTrack = playback.currentTrack,
                                        recentTracks = recentTracks,
                                        likedTracks = likedTracks,
                                        followedArtists = followedArtists,
                                        savedCollections = savedCollections,
                                        onOpenPlayer = ::openPlayer,
                                        onPlayTrack = { track ->
                                            app.playback.playTracks(listOf(track))
                                            openPlayer()
                                        },
                                        onPlayTracks = { tracks, idx ->
                                            app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                            openPlayer()
                                        },
                                        onTrackLongClick = { contextMenuTrack = it },
                                        onOpenAlbum = { openDetail(TvDetailTarget.Album(it)) },
                                        onOpenPlaylist = { openDetail(TvDetailTarget.Playlist(it)) },
                                        onOpenArtist = { openDetail(TvDetailTarget.Artist(it)) },
                                    )
                                    TvTab.EXPLORE -> TvSearchScreen(
                                        searchState = searchState,
                                        onOpenCategory = ::openDetail,
                                        recentSearches = recentSearches,
                                        onRecordSearch = { q -> scope.launch { app.store.recordSearch(q) } },
                                        onPlayTrack = { track ->
                                            app.playback.playTracks(listOf(track))
                                            openPlayer()
                                        },
                                        onTrackLongClick = { contextMenuTrack = it },
                                        onOpenAlbum = { openDetail(TvDetailTarget.Album(it)) },
                                        onOpenPlaylist = { openDetail(TvDetailTarget.Playlist(it)) },
                                        onOpenArtist = { openDetail(TvDetailTarget.Artist(it)) },
                                    )
                                    TvTab.LIBRARY -> TvLibraryScreen(
                                        likedTracks = likedTracks,
                                        recentTracks = recentTracks,
                                        followedArtists = followedArtists,
                                        savedCollections = savedCollections,
                                        onPlayTracks = { tracks, idx ->
                                            app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                            openPlayer()
                                        },
                                        onTrackLongClick = { contextMenuTrack = it },
                                        onOpenArtist = { openDetail(TvDetailTarget.Artist(it)) },
                                        onOpenAlbum = { openDetail(TvDetailTarget.Album(it)) },
                                        onOpenPlaylist = { openDetail(TvDetailTarget.Playlist(it)) },
                                    )
                                }
                            }
                        }
                    }

                    // Top Layer: Floating Acrylic Glass Top Bar Dock (centered with wide horizontal margin)
                    val dockShape = CircleShape
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(2f)
                            .fillMaxWidth()
                            .padding(
                                start = TvSpace.OverscanX + 56.dp,
                                end = TvSpace.OverscanX + 56.dp,
                                top = 16.dp,
                            )
                            .shadow(elevation = 16.dp, shape = dockShape, clip = false)
                            .clip(dockShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color(0xFF1D1D24).copy(alpha = 0.78f),
                                        Color(0xFF121217).copy(alpha = 0.84f),
                                    ),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.16f), dockShape)
                            .height(52.dp)
                            .padding(horizontal = 10.dp)
                            .focusProperties { down = contentFocus }
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                                    runCatching { contentFocus.requestFocus() }.isSuccess
                                } else false
                            }
                            .onFocusChanged { navigationHasFocus = it.hasFocus },
                    ) {
                        Box(modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
                            if (currentDetail != null) {
                                TvBackButton(modifier = Modifier.focusRequester(detailBackFocus), onClick = ::goBack)
                            } else {
                                MochyBrandMark(size = 24.dp)
                            }
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvTab.entries.forEach { tab ->
                                val selected = tab == activeTab && currentDetail != TvDetailTarget.Profile
                                TvMenuItem(
                                    label = stringResource(tab.labelRes),
                                    icon = if (selected) tab.selectedIconRes else tab.iconRes,
                                    selected = selected,
                                    showLabel = tab == focusedTab || (focusedTab == null && selected),
                                    modifier = Modifier
                                        .focusRequester(tabFocus.getValue(tab))
                                        .onFocusChanged {
                                            if (it.isFocused) focusedTab = tab
                                            else if (focusedTab == tab) focusedTab = null
                                        },
                                    onClick = {
                                        playerOpen = false
                                        playerArtistDepth = null
                                        detailStack.clear()
                                        activeTab = tab
                                    },
                                )
                            }
                        }
                        val profileSelected = currentDetail == TvDetailTarget.Profile
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .tvFocusable(shape = CircleShape, scaleOnFocus = 1f) { openDetail(TvDetailTarget.Profile) }
                                .size(38.dp)
                                .background(if (profileSelected) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.nav_profile),
                                contentDescription = stringResource(R.string.nav_profile),
                                modifier = Modifier.size(22.dp),
                                tint = TvColors.TextPrimary,
                            )
                        }
                    }
                }
            }
            }

            val controllerName = linkState.activeController
            AnimatedVisibility(
                visible = controllerName != null && !ambientMode,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(220)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .zIndex(4f)
                    .padding(end = TvSpace.OverscanX, bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFF14141A).copy(alpha = 0.84f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399)),
                    )
                    Text(
                        text = "Controlled by ${controllerName.orEmpty()}",
                        style = TvText.Sub.copy(color = TvColors.TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSplashScreen() {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.86f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "SplashScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "SplashAlpha",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(Color(0xFF1A1B24), TvColors.Background),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            },
        ) {
            MochyBrandMark(size = 72.dp, tint = TvColors.Accent)
            Text(
                text = stringResource(R.string.app_name),
                style = TvText.Title,
            )
        }
    }
}

@Composable
private fun TvMenuItem(
    label: String,
    icon: Int,
    selected: Boolean,
    showLabel: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tint = if (selected) TvColors.TextPrimary else TvColors.TextSecondary
    Row(
        modifier = modifier
            .tvFocusable(shape = CircleShape, scaleOnFocus = 1f, onClick = onClick)
            .semantics { this.selected = selected }
            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .widthIn(min = 40.dp, max = 138.dp)
            .height(38.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = if (showLabel) null else label,
            modifier = Modifier.size(18.dp),
            tint = tint,
        )
        if (showLabel) {
            Text(label, style = TvText.Sub.copy(color = tint), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
