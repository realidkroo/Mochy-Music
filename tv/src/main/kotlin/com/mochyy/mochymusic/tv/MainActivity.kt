package com.mochyy.mochymusic.tv

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.mochyy.mochymusic.tv.data.TvSettings
import com.mochyy.mochymusic.tv.playback.TvPlaybackService
import com.mochyy.mochymusic.tv.ui.LocalLowPowerMode
import com.mochyy.mochymusic.tv.ui.MochyBrandMark
import com.mochyy.mochymusic.tv.ui.TvArtistScreen
import com.mochyy.mochymusic.tv.ui.TvBackButton
import com.mochyy.mochymusic.tv.ui.TvColors
import com.mochyy.mochymusic.tv.ui.TvDetailScreen
import com.mochyy.mochymusic.tv.ui.TvDetailTarget
import com.mochyy.mochymusic.tv.ui.TvHomeScreen
import com.mochyy.mochymusic.tv.ui.TvLibraryScreen
import com.mochyy.mochymusic.tv.ui.TvNowPlayingScreen
import com.mochyy.mochymusic.tv.ui.TvSearchScreen
import com.mochyy.mochymusic.tv.ui.TvSearchState
import com.mochyy.mochymusic.tv.ui.TvSettingsScreen
import com.mochyy.mochymusic.tv.ui.TvSpace
import com.mochyy.mochymusic.tv.ui.TvText
import com.mochyy.mochymusic.tv.ui.nextAudioQuality
import com.mochyy.mochymusic.tv.ui.nextDiskCacheMb
import com.mochyy.mochymusic.tv.ui.nextEqPreset
import com.mochyy.mochymusic.tv.ui.tvFocusable
import kotlinx.coroutines.launch

private enum class TvTab(val labelRes: Int, val iconRes: Int, val selectedIconRes: Int = iconRes) {
    HOME(R.string.nav_home, R.drawable.nav_home, R.drawable.nav_home_filled),
    EXPLORE(R.string.nav_explore, R.drawable.nav_explore),
    LIBRARY(R.string.nav_library, R.drawable.nav_lib, R.drawable.nav_lib_fill),
}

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
    val settings by app.store.settings.collectAsState(initial = TvSettings())
    val likedTracks by app.store.likedTracks.collectAsState(initial = emptyList())
    val recentTracks by app.store.recentTracks.collectAsState(initial = emptyList())
    val recentSearches by app.store.recentSearches.collectAsState(initial = emptyList())
    val followedArtists by app.store.followedArtists.collectAsState(initial = emptyList())
    val savedCollections by app.store.savedCollections.collectAsState(initial = emptyList())
    val playback by app.playback.state.collectAsState()

    var activeTab by remember { mutableStateOf(TvTab.HOME) }
    var ambientMode by remember { mutableStateOf(false) }
    var playerOpen by remember { mutableStateOf(false) }
    var playerArtistDepth by remember { mutableStateOf<Int?>(null) }
    val playerVisible = playerOpen && playerArtistDepth == null
    val browseState = rememberSaveableStateHolder()
    val searchState = remember { TvSearchState() }
    val detailStack = remember { mutableStateListOf<TvDetailTarget>() }
    var navigationHasFocus by remember { mutableStateOf(false) }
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

    CompositionLocalProvider(LocalLowPowerMode provides settings.lowPowerMode) {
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TvColors.Surface)
                    .padding(horizontal = TvSpace.OverscanX, vertical = 8.dp)
                    .onFocusChanged { navigationHasFocus = it.hasFocus }
                    .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (currentDetail != null) {
                    TvBackButton(modifier = Modifier.focusRequester(detailBackFocus), onClick = ::goBack)
                } else {
                    MochyBrandMark(size = 26.dp, modifier = Modifier.padding(end = 4.dp))
                }
                TvTab.entries.forEach { tab ->
                    val selected = tab == activeTab && currentDetail != TvDetailTarget.Profile
                    TvMenuItem(
                        label = stringResource(tab.labelRes),
                        icon = if (selected) tab.selectedIconRes else tab.iconRes,
                        selected = selected,
                        modifier = Modifier.weight(1f).focusRequester(tabFocus.getValue(tab)),
                        onClick = {
                            playerOpen = false
                            playerArtistDepth = null
                            detailStack.clear()
                            activeTab = tab
                        },
                    )
                }
                val profileSelected = currentDetail == TvDetailTarget.Profile
                Box(
                    modifier = Modifier
                        .tvFocusable(shape = CircleShape, scaleOnFocus = 1f) { openDetail(TvDetailTarget.Profile) }
                        .size(42.dp)
                        .background(if (profileSelected) TvColors.CardFocused else TvColors.Surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.nav_profile),
                        contentDescription = stringResource(R.string.nav_profile),
                        modifier = Modifier.size(28.dp),
                        tint = TvColors.TextPrimary,
                    )
                }
            }

            browseState.SaveableStateProvider(currentDetail?.toString() ?: activeTab.name) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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

                        TvDetailTarget.Profile -> TvSettingsScreen(
                            settings = settings,
                            sleepRemainingMinutes = playback.sleepRemainingMinutes,
                            audioSessionId = playback.audioSessionId,
                            onToggleLowPower = { scope.launch { app.store.setLowPowerMode(!settings.lowPowerMode) } },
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
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tint = if (selected) TvColors.TextPrimary else TvColors.TextSecondary
    Row(
        modifier = modifier
            .tvFocusable(shape = CircleShape, scaleOnFocus = 1f, onClick = onClick)
            .background(if (selected) TvColors.CardFocused else TvColors.Surface)
            .height(42.dp)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp), tint = tint)
        Text(label, style = TvText.Sub.copy(color = tint), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
