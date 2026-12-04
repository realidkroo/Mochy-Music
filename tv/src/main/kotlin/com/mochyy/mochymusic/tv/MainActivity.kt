package com.mochyy.mochymusic.tv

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.data.TvSettings
import com.mochyy.mochymusic.tv.ui.LocalLowPowerMode
import com.mochyy.mochymusic.tv.ui.TvArtwork
import com.mochyy.mochymusic.tv.ui.TvColors
import com.mochyy.mochymusic.tv.ui.TvDetailScreen
import com.mochyy.mochymusic.tv.ui.TvDetailTarget
import com.mochyy.mochymusic.tv.ui.TvHomeScreen
import com.mochyy.mochymusic.tv.ui.TvLibraryScreen
import com.mochyy.mochymusic.tv.ui.TvNowPlayingScreen
import com.mochyy.mochymusic.tv.ui.TvSearchScreen
import com.mochyy.mochymusic.tv.ui.TvSettingsScreen
import com.mochyy.mochymusic.tv.ui.TvSpace
import com.mochyy.mochymusic.tv.ui.TvText
import com.mochyy.mochymusic.tv.ui.nextAudioQuality
import com.mochyy.mochymusic.tv.ui.nextDiskCacheMb
import com.mochyy.mochymusic.tv.ui.tvFocusable
import kotlinx.coroutines.launch

private enum class TvTab(val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.nav_home, Icons.Default.Home),
    SEARCH(R.string.nav_search, Icons.Default.Search),
    LIBRARY(R.string.nav_library, Icons.AutoMirrored.Filled.List),
    NOW_PLAYING(R.string.nav_now_playing, Icons.Default.PlayArrow),
    SETTINGS(R.string.nav_settings, Icons.Default.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as MochyTvApp
        setContent {
            MochyTvRoot(
                app = app,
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

    override fun onStop() {
        if (!isChangingConfigurations) {
            (application as? MochyTvApp)?.trimUiMemory()
        }
        super.onStop()
    }
}

@Composable
private fun MochyTvRoot(
    app: MochyTvApp,
    onKeepScreenOn: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by app.store.settings.collectAsState(initial = TvSettings())
    val likedTracks by app.store.likedTracks.collectAsState(initial = emptyList())
    val recentTracks by app.store.recentTracks.collectAsState(initial = emptyList())
    val recentSearches by app.store.recentSearches.collectAsState(initial = emptyList())
    val playback by app.playback.state.collectAsState()

    var activeTab by remember { mutableStateOf(TvTab.HOME) }
    var detailTarget by remember { mutableStateOf<TvDetailTarget?>(null) }
    var railHasFocus by remember { mutableStateOf(false) }
    val railFocus = remember { FocusRequester() }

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

    // Back from detail -> close detail; Back from tab content -> focus navigation rail first
    BackHandler(enabled = detailTarget != null || !railHasFocus) {
        if (detailTarget != null) {
            detailTarget = null
        } else {
            runCatching { railFocus.requestFocus() }
        }
    }

    CompositionLocalProvider(LocalLowPowerMode provides settings.lowPowerMode) {
        Row(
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
            // Left Navigation Rail (10-foot safe)
            Column(
                modifier = Modifier
                    .width(TvSpace.RailWidth)
                    .fillMaxHeight()
                    .background(TvColors.Surface)
                    .padding(vertical = TvSpace.OverscanY, horizontal = 10.dp)
                    .focusGroup()
                    .onFocusChanged { railHasFocus = it.hasFocus },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                TvTab.entries.forEachIndexed { idx, tab ->
                    val selected = detailTarget == null && activeTab == tab
                    Column(
                        modifier = Modifier
                            .then(if (idx == 0) Modifier.focusRequester(railFocus) else Modifier)
                            .fillMaxWidth()
                            .tvFocusable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.06f) {
                                detailTarget = null
                                activeTab = tab
                            }
                            .background(if (selected) TvColors.CardFocused else TvColors.Surface)
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = if (selected) TvColors.Accent else TvColors.TextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            style = TvText.Sub.copy(
                                color = if (selected) TvColors.Accent else TvColors.TextSecondary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            // Main content area
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Compact Now Playing mini pill at top when browsing outside Now Playing
                val playingTrack = playback.currentTrack
                if (playingTrack != null && (activeTab != TvTab.NOW_PLAYING || detailTarget != null)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = TvSpace.OverscanX, end = TvSpace.OverscanX, top = TvSpace.OverscanY),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.app_name), style = TvText.Section)
                        Row(
                            modifier = Modifier
                                .tvFocusable(shape = CircleShape, scaleOnFocus = 1.04f) {
                                    detailTarget = null
                                    activeTab = TvTab.NOW_PLAYING
                                }
                                .background(TvColors.Card)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvArtwork(url = playingTrack.thumbnailUrl, size = 28.dp, shape = CircleShape)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                "${playingTrack.title} · ${playingTrack.artist}",
                                style = TvText.Sub.copy(color = TvColors.TextPrimary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val currentDetail = detailTarget
                    if (currentDetail != null) {
                        TvDetailScreen(
                            target = currentDetail,
                            onPlayTracks = { tracks, idx ->
                                app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                detailTarget = null
                                activeTab = TvTab.NOW_PLAYING
                            },
                        )
                    } else {
                        when (activeTab) {
                            TvTab.HOME -> TvHomeScreen(
                                recentTracks = recentTracks,
                                onPlayTrack = { track ->
                                    app.playback.playTracks(listOf(track))
                                    activeTab = TvTab.NOW_PLAYING
                                },
                                onOpenAlbum = { detailTarget = TvDetailTarget.Album(it) },
                                onOpenPlaylist = { detailTarget = TvDetailTarget.Playlist(it) },
                            )
                            TvTab.SEARCH -> TvSearchScreen(
                                recentSearches = recentSearches,
                                onRecordSearch = { q -> scope.launch { app.store.recordSearch(q) } },
                                onPlayTrack = { track ->
                                    app.playback.playTracks(listOf(track))
                                    activeTab = TvTab.NOW_PLAYING
                                },
                                onOpenAlbum = { detailTarget = TvDetailTarget.Album(it) },
                                onOpenPlaylist = { detailTarget = TvDetailTarget.Playlist(it) },
                            )
                            TvTab.LIBRARY -> TvLibraryScreen(
                                likedTracks = likedTracks,
                                recentTracks = recentTracks,
                                onPlayTracks = { tracks, idx ->
                                    app.playback.playTracks(tracks, idx, fetchRadioIfSingle = false)
                                    activeTab = TvTab.NOW_PLAYING
                                },
                            )
                            TvTab.NOW_PLAYING -> TvNowPlayingScreen(
                                playback = playback,
                                settings = settings,
                                isLiked = playback.currentTrack?.let { cur -> likedTracks.any { it.id == cur.id } } == true,
                                onTogglePlayPause = app.playback::togglePlayPause,
                                onNext = app.playback::skipNext,
                                onPrevious = app.playback::skipPrevious,
                                onSeekBy = app.playback::seekBy,
                                onToggleLike = { t -> scope.launch { app.store.toggleLike(t) } },
                                onToggleShuffle = app.playback::toggleShuffle,
                                onToggleRepeat = app.playback::toggleRepeatOne,
                                onCycleSleepTimer = ::cycleSleepTimer,
                                onPlayQueueIndex = app.playback::playQueueIndex,
                            )
                            TvTab.SETTINGS -> TvSettingsScreen(
                                settings = settings,
                                sleepRemainingMinutes = playback.sleepRemainingMinutes,
                                onToggleLowPower = { scope.launch { app.store.setLowPowerMode(!settings.lowPowerMode) } },
                                onCycleAudioQuality = { scope.launch { app.store.setAudioQuality(nextAudioQuality(settings.audioQuality)) } },
                                onCycleDiskCache = { scope.launch { app.store.setDiskCacheMb(nextDiskCacheMb(settings.diskCacheMb)) } },
                                onToggleKeepScreenOn = { scope.launch { app.store.setKeepScreenOn(!settings.keepScreenOn) } },
                                onToggleOledShift = { scope.launch { app.store.setOledShift(!settings.oledBurnInShift) } },
                                onCycleSleepTimer = ::cycleSleepTimer,
                            )
                        }
                    }
                }
            }
        }
    }
}
