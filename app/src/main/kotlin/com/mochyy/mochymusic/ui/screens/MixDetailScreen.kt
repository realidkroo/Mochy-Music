package com.mochyy.mochymusic.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.catalog.CatalogAlbumRef
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.NewAction
import com.mochyy.mochymusic.ui.component.NewActionGrid
import com.mochyy.mochymusic.ui.component.SongSwipeBox
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.detail.FeaturedArtistUi
import com.mochyy.mochymusic.ui.component.detail.FeaturedArtistsRow
import com.mochyy.mochymusic.ui.component.detail.PlaylistEndOfLine
import com.mochyy.mochymusic.ui.component.detail.PlaylistTrackRow
import com.mochyy.mochymusic.ui.component.librarySwipeAction
import com.mochyy.mochymusic.ui.component.queueSwipeAction
import com.mochyy.mochymusic.ui.component.rememberRevealSeenState
import com.mochyy.mochymusic.ui.component.revealOnAppear
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.screens.playlist.GeneratedNoResults
import com.mochyy.mochymusic.ui.screens.playlist.GeneratedPlaylistPage
import com.mochyy.mochymusic.ui.screens.playlist.generatedStats
import com.mochyy.mochymusic.ui.utils.backToMain
import com.mochyy.mochymusic.utils.makeTimeString
import com.mochyy.mochymusic.viewmodels.HomeMix
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * a mix from Home ("Your mixes" or "Mixes of your artists") opened as a page of its own, the same page the
 * app's other made-up lists use (most played, history...): play, shuffle, search, every song with its usual
 * menu and swipes, the save button in the header and weekly saving in the ••• menu
 */
@Composable
fun MixDetailScreen(
    navController: NavController,
    mixId: String,
    homeViewModel: HomeViewModel,
) {
    val moodMixes by homeViewModel.yourMixes.collectAsState()
    val styleMixes by homeViewModel.styleMixes.collectAsState()
    val savedKeys by homeViewModel.savedMixKeys.collectAsState()
    val liveIds by homeViewModel.liveMixIds.collectAsState()
    val mix = remember(moodMixes, styleMixes, mixId) {
        moodMixes.orEmpty().firstOrNull { it.id == mixId } ?: styleMixes.orEmpty().firstOrNull { it.id == mixId }
    }

    // the mix can be gone after the app was closed in the background and Home hasn't loaded it again yet
    if (mix == null) {
        LaunchedEffect(Unit) { navController.navigateUp() }
        return
    }

    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()

    val title = mixTitle(mix)
    val savedKey = remember(mix) { homeViewModel.mixSavedKey(mix) }
    val saved = savedKey in savedKeys
    val weekly = mix.id in liveIds
    val songs = mix.songs

    var query by remember { mutableStateOf(TextFieldValue()) }
    val lazyListState = rememberLazyListState()
    val revealSeen = rememberRevealSeenState()

    val totalSeconds = remember(songs) { songs.sumOf { it.duration.coerceAtLeast(0) } }
    val featuredArtists = remember(songs) {
        val ids = LinkedHashMap<String, Pair<String, Int>>()
        songs.flatMap { it.artists }.forEach { a ->
            val id = a.id ?: return@forEach
            ids[id] = a.name to ((ids[id]?.second ?: 0) + 1)
        }
        ids.entries.sortedByDescending { it.value.second }.take(10).map { FeaturedArtistUi(it.key, it.value.first) }
    }
    val visible = remember(songs, query.text) {
        val q = query.text.trim()
        songs.withIndex().filter { (_, song) ->
            q.isEmpty() || song.title.contains(q, ignoreCase = true) ||
                song.artists.any { it.name.contains(q, ignoreCase = true) }
        }
    }
    val isThisQueue = queueTitle == title

    fun play(startIndex: Int = 0, shuffled: Boolean = false) {
        val list = if (shuffled) songs.shuffled() else songs
        if (list.isEmpty()) return
        playerConnection.playQueue(
            ListQueue(title = title, items = list.map { it.toMediaItem() }, startIndex = startIndex.coerceIn(0, list.lastIndex)),
        )
    }

    // a song of your library gets the library's menu, one from the catalog the catalog's, as everywhere else
    fun showMenu(song: MediaMetadata) {
        coroutineScope.launch {
            val local = database.song(song.id).first()
            menuState.show {
                if (local != null) {
                    SongMenu(originalSong = local, navController = navController, onDismiss = menuState::dismiss)
                } else {
                    YouTubeSongMenu(song = song.toSongItem(), navController = navController, onDismiss = menuState::dismiss)
                }
            }
        }
    }

    GeneratedPlaylistPage(
        title = title,
        coverUrl = mix.thumbnailUrl ?: songs.firstOrNull()?.thumbnailUrl,
        stats = generatedStats(songs.size, totalSeconds),
        lazyListState = lazyListState,
        contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)
            .union(WindowInsets.ime).asPaddingValues(),
        isPlaying = isThisQueue && isPlaying,
        onPlayClick = { if (isThisQueue) playerConnection.togglePlayPause() else play() },
        onShuffleClick = { play(shuffled = true) },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.mix_search, title),
        onBackClick = { navController.navigateUp() },
        onBackLongClick = { navController.backToMain() },
        creator = "mochy",
        isSaved = saved,
        onSaveClick = { if (!saved) saveYourMix(context, homeViewModel, mix, title) },
        onMoreClick = {
            menuState.show {
                MixPageMenu(
                    saved = saved,
                    weekly = weekly,
                    onQueue = {
                        menuState.dismiss()
                        playerConnection.addToQueue(songs.map { it.toMediaItem() })
                    },
                    onSave = {
                        menuState.dismiss()
                        saveYourMix(context, homeViewModel, mix, title)
                    },
                    onSaveWeekly = {
                        menuState.dismiss()
                        saveYourMix(context, homeViewModel, mix, title, weekly = true)
                    },
                )
            }
        },
    ) {
        if (visible.isEmpty() && query.text.isNotBlank()) {
            item(key = "no_results") { GeneratedNoResults(query.text) }
        }

        itemsIndexed(
            items = visible,
            key = { _, (index, song) -> "${song.id}_$index" },
            contentType = { _, _ -> "track" },
        ) { position, (index, song) ->
            val active = song.id == mediaMetadata?.id
            SongSwipeBox(
                modifier = Modifier.animateItem(),
                library = { librarySwipeAction(song.toSongItem()) },
                queue = { queueSwipeAction { song.toMediaItem() } },
            ) {
                PlaylistTrackRow(
                    thumbnailUrl = song.thumbnailUrl,
                    songId = song.id,
                    title = song.title,
                    subtitle = listOfNotNull(
                        song.artists.joinToString { it.name }.ifBlank { null },
                        song.duration.takeIf { it > 0 }?.let { makeTimeString(it * 1000L) },
                    ).joinToString(" • "),
                    isActive = active,
                    isPlaying = active && isPlaying,
                    modifier = Modifier.revealOnAppear(
                        key = "row_${song.id}_$index",
                        seenState = revealSeen,
                        delayMillis = minOf(position, 8) * 28,
                    ),
                    onClick = { if (active) playerConnection.togglePlayPause() else play(index) },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showMenu(song)
                    },
                    onMenuClick = { showMenu(song) },
                )
            }
        }

        if (query.text.isBlank() && songs.isNotEmpty()) {
            item(key = "end_of_line") {
                PlaylistEndOfLine(songCount = songs.size, totalSeconds = totalSeconds)
            }
        }

        if (query.text.isBlank() && featuredArtists.isNotEmpty()) {
            item(key = "featured_artists") {
                FeaturedArtistsRow(
                    artists = featuredArtists,
                    onArtistClick = { navController.navigate("artist/${it.id}") },
                    modifier = Modifier.padding(top = 25.dp),
                )
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(50.dp))
        }
    }
}

/** the page's ••• menu: queue the mix, or keep it in the library once or renewed every week */
@Composable
private fun MixPageMenu(
    saved: Boolean,
    weekly: Boolean,
    onQueue: () -> Unit,
    onSave: () -> Unit,
    onSaveWeekly: () -> Unit,
) {
    NewActionGrid(
        actions = listOf(
            NewAction(
                icon = { Icon(painterResource(if (saved) R.drawable.check else R.drawable.playlist_add), contentDescription = null, modifier = Modifier.size(28.dp)) },
                text = stringResource(if (saved) R.string.mix_already_saved else R.string.mix_save_to_library),
                onClick = { if (!saved) onSave() },
            ),
            NewAction(
                icon = { Icon(painterResource(if (weekly) R.drawable.check else R.drawable.refresh), contentDescription = null, modifier = Modifier.size(28.dp)) },
                text = stringResource(if (weekly) R.string.mix_weekly_on else R.string.mix_save_weekly),
                onClick = { if (!weekly) onSaveWeekly() },
            ),
            NewAction(
                icon = { Icon(painterResource(R.drawable.queue_music), contentDescription = null, modifier = Modifier.size(28.dp)) },
                text = stringResource(R.string.add_to_queue),
                onClick = { onQueue() },
            ),
        ),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

/** a mix's name: the mood's own ("Chill mix") or built from the genre or artist it grew from */
@Composable
internal fun mixTitle(mix: HomeMix): String =
    mix.mood?.let { stringResource(it.titleRes) }
        ?: stringResource(R.string.mix_style_title, mix.styleName.orEmpty())

/**
 * keeps a mix in the library and says so: dated, so it stands apart from the ones saved before, or with
 * [weekly] under one name that keeps getting the mix's newest songs
 */
internal fun saveYourMix(context: Context, viewModel: HomeViewModel, mix: HomeMix, title: String, weekly: Boolean = false) {
    val name = if (weekly) {
        "$title · ${context.getString(R.string.mix_weekly_suffix)}"
    } else {
        "$title · ${java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))}"
    }
    val saved = viewModel.saveMixToLibrary(mix, name, live = weekly)
    TopToaster.show(
        text = when {
            !saved -> context.getString(R.string.mix_already_saved)
            weekly -> context.getString(R.string.mix_saved_weekly, name)
            else -> context.getString(R.string.mix_saved_to_library, name)
        },
        thumbnail = mix.thumbnailUrl,
        iconRes = if (saved) R.drawable.playlist_add else R.drawable.check,
    )
}

/** the catalog's own shape of a song, for the menus and swipes that take one */
private fun MediaMetadata.toSongItem() = SongItem(
    id = id,
    title = title,
    artists = artists.map { CatalogArtistRef(name = it.name, id = it.id) },
    album = album?.let { CatalogAlbumRef(name = it.title, id = it.id) },
    duration = duration.takeIf { it > 0 },
    musicVideoType = musicVideoType,
    thumbnail = thumbnailUrl.orEmpty(),
    explicit = explicit,
    setVideoId = setVideoId,
    libraryAddToken = libraryAddToken,
    libraryRemoveToken = libraryRemoveToken,
)
