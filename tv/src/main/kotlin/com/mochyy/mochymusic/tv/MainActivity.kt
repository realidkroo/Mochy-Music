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
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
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
import com.mochyy.mochymusic.tv.ui.TvSetupScreen
import com.mochyy.mochymusic.tv.ui.TvSearchScreen
import com.mochyy.mochymusic.tv.ui.TvSearchState
import com.mochyy.mochymusic.tv.ui.TvSettingsScreen
import com.mochyy.mochymusic.tv.ui.TvSpace
import com.mochyy.mochymusic.tv.ui.TvText
import com.mochyy.mochymusic.tv.ui.nextAudioQuality
import com.mochyy.mochymusic.tv.ui.nextDiskCacheMb
import com.mochyy.mochymusic.tv.ui.nextEqPreset
import com.mochyy.mochymusic.tv.ui.tvFocusable
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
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
    }

    override fun onStop() {
        sessionConnection?.let { MediaController.releaseFuture(it) }
        sessionConnection = null
        if (!isChangingConfigurations) {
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

    var activeTab by remember { mutableStateOf(TvTab.HOME) }
    var ambientMode by remember { mutableStateOf(false) }
    var importingPlaylist by remember { mutableStateOf(false) }
    val requestLocalNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) importingPlaylist = true
        else Toast.makeText(app, R.string.tv_import_permission_required, Toast.LENGTH_LONG).show()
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
    LaunchedEffect(playerVisible, currentDetail) {
        if (!playerVisible) {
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
        Column(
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
                )
                return@Column
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(1f)
                    .background(TvColors.Background)
                    .padding(horizontal = TvSpace.OverscanX, vertical = 10.dp)
                    .height(48.dp)
                    .onFocusChanged { navigationHasFocus = it.hasFocus }
                    .focusGroup(),
            ) {
                Box(modifier = Modifier.align(Alignment.CenterStart)) {
                    if (currentDetail != null) {
                        TvBackButton(modifier = Modifier.focusRequester(detailBackFocus), onClick = ::goBack)
                    } else {
                        MochyBrandMark(size = 24.dp)
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(TvColors.Surface, CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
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
                        .background(if (profileSelected) TvColors.CardFocused else TvColors.Surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.nav_profile),
                        contentDescription = stringResource(R.string.nav_profile),
                        modifier = Modifier.size(24.dp),
                        tint = TvColors.TextPrimary,
                    )
                }
            }

            browseState.SaveableStateProvider(currentDetail?.toString() ?: activeTab.name) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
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
                            onImportPlaylist = {
                                if (Build.VERSION.SDK_INT >= 37 &&
                                    app.checkSelfPermission(LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    requestLocalNetwork.launch(LOCAL_NETWORK_PERMISSION)
                                } else {
                                    importingPlaylist = true
                                }
                            },
                            onCycleAudioQuality = { scope.launch { app.store.setAudioQuality(nextAudioQuality(settings.audioQuality)) } },
                            onCycleEqPreset = ::cycleEqPreset,
                            onToggleSpatialAudio = { scope.launch { app.store.setSpatialAudio(!settings.spatialAudio) } },
                            onToggleLoudnessBoost = { scope.launch { app.store.setLoudnessBoost(!settings.loudnessBoost) } },
                            onCycleDiskCache = { scope.launch { app.store.setDiskCacheMb(nextDiskCacheMb(settings.diskCacheMb)) } },
                            onToggleKeepScreenOn = { scope.launch { app.store.setKeepScreenOn(!settings.keepScreenOn) } },
                            onToggleOledShift = { scope.launch { app.store.setOledShift(!settings.oledBurnInShift) } },
                            onCycleSleepTimer = ::cycleSleepTimer,
                        )

                        null -> when (activeTab) {
                            TvTab.HOME -> TvHomeScreen(
                                currentTrack = playback.currentTrack,
                                recentTracks = recentTracks,
                                likedTracks = likedTracks,
                                onOpenPlayer = ::openPlayer,
                                onPlayTrack = { track ->
                                    app.playback.playTracks(listOf(track))
                                    openPlayer()
                                },
                                onPlayTracks = { tracks, idx ->
                                    app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                    openPlayer()
                                },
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
                                onOpenArtist = { openDetail(TvDetailTarget.Artist(it)) },
                                onOpenAlbum = { openDetail(TvDetailTarget.Album(it)) },
                                onOpenPlaylist = { openDetail(TvDetailTarget.Playlist(it)) },
                            )
                        }
                    }
                }
            }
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
            .background(if (selected) TvColors.CardFocused else TvColors.Surface)
            .widthIn(min = 40.dp, max = 138.dp)
            .height(38.dp)
            .padding(horizontal = 10.dp),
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
