// LibrarySongsScreen.kt

package com.mochyy.mochymusic.ui.screens.library

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.PlaylistSongSortType
import com.mochyy.mochymusic.ui.component.detail.PlaylistSortControl
import com.mochyy.mochymusic.ui.screens.playlist.playlistSortLabel
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.SongSwipeBox
import com.mochyy.mochymusic.ui.component.detail.PlaylistTrackBones
import com.mochyy.mochymusic.ui.component.detail.PlaylistTrackRow
import com.mochyy.mochymusic.ui.component.librarySwipeAction
import com.mochyy.mochymusic.ui.component.queueSwipeAction
import com.mochyy.mochymusic.ui.screens.playlist.GeneratedGroupHeader
import com.mochyy.mochymusic.ui.screens.playlist.GeneratedNoResults
import com.mochyy.mochymusic.ui.screens.playlist.GeneratedPlaylistPage
import com.mochyy.mochymusic.ui.utils.backToMain
import com.mochyy.mochymusic.utils.makeTimeString
import com.mochyy.mochymusic.viewmodels.LibraryHomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// a letter heading, or a song with its line already written ("artist • 3:41")
private sealed interface SongRow {
    val key: String

    @Immutable
    class Heading(override val key: String, val text: String) : SongRow

    @Immutable
    class Track(val song: Song, val subtitle: String) : SongRow {
        override val key = "s_${song.id}"
    }
}

// the rows a to z under their letters, the songs in that same order for play and shuffle, and the row each letter on the rail starts at
@Immutable
private class SongLayout(
    val rows: List<SongRow>,
    val ordered: List<Song>,
    val sections: List<IndexSection>,
    val firstRowOf: Map<String, Int>,
    val totalSeconds: Int,
    val coverUrl: String?,
)

// caches the last full a-to-z layout so reopening all songs lands populated on frame zero with no loading bones flash
private object LibrarySongsLayoutCache {
    private class Entry(val songs: List<Song>, val layout: SongLayout)
    @Volatile private var cached: Entry? = null

    fun get(songs: List<Song>, query: String, sort: PlaylistSongSortType, descending: Boolean): SongLayout? =
        cached?.takeIf { query.isBlank() && sort == PlaylistSongSortType.NAME && !descending && it.songs === songs }?.layout

    fun put(songs: List<Song>, query: String, sort: PlaylistSongSortType, descending: Boolean, layout: SongLayout) {
        if (query.isBlank() && sort == PlaylistSongSortType.NAME && !descending) cached = Entry(songs, layout)
    }
}

private fun songLayout(songs: List<Song>, query: String, sort: PlaylistSongSortType, descending: Boolean): SongLayout {
    val q = query.trim()
    val visible = if (q.isEmpty()) {
        songs
    } else {
        songs.filter { song -> song.matchesMetadata(q) }
    }
    var totalSeconds = 0
    var coverUrl: String? = null
    for (i in 0 until songs.size) {
        val entity = songs[i].song
        if (entity.duration > 0) totalSeconds += entity.duration
        if (coverUrl == null && !entity.thumbnailUrl.isNullOrEmpty()) coverUrl = entity.thumbnailUrl
    }
    val rows = ArrayList<SongRow>(visible.size + 30)
    val ordered = ArrayList<Song>(visible.size)
    val sections = ArrayList<IndexSection>()
    val firstRowOf = HashMap<String, Int>()
    val grouped: List<Pair<IndexSection?, List<Song>>> = when (sort) {
        PlaylistSongSortType.ARTIST -> indexSections(visible) { it.artists.firstOrNull()?.name.orEmpty() }
        PlaylistSongSortType.ALBUM -> indexSections(visible) { it.song.albumName ?: it.album?.title.orEmpty() }
        PlaylistSongSortType.YEAR -> listOf(null to visible.sortedBy { it.song.year ?: it.album?.year })
        PlaylistSongSortType.DURATION -> listOf(null to visible.sortedBy { it.song.duration })
        PlaylistSongSortType.CREATE_DATE -> listOf(null to visible.sortedBy { it.song.inLibrary })
        PlaylistSongSortType.PLAY_TIME -> listOf(null to visible.sortedBy { it.song.totalPlayTime })
        else -> indexSections(visible) { it.song.title }
    }
    (if (descending) grouped.asReversed() else grouped).forEach { (section, entries) ->
        if (section != null) {
            sections += section
            firstRowOf[section.key] = rows.size
            rows += SongRow.Heading("h_${section.key}", section.label)
        }
        (if (descending) entries.asReversed() else entries).forEach { song ->
            val artistStr = song.artists.joinToString { it.name }
            val durStr = song.song.duration.takeIf { it > 0 }?.let { makeTimeString(it * 1000L) }
            val subtitle = when {
                artistStr.isNotBlank() && durStr != null -> "$artistStr • $durStr"
                artistStr.isNotBlank() -> artistStr
                durStr != null -> durStr
                else -> ""
            }
            rows += SongRow.Track(song, subtitle)
            ordered += song
        }
    }
    return SongLayout(rows, ordered, sections, firstRowOf, totalSeconds, coverUrl)
}

// every song in the library, a to z, laid out like Recently added
@Composable
fun LibrarySongsScreen(
    navController: NavController,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") pureBlack: Boolean = false,
) {
    val viewModel: LibraryHomeViewModel = hiltViewModel()
    val songs by viewModel.songs.collectAsState()
    val playerConnection = LocalPlayerConnection.current ?: return
    val title = stringResource(R.string.lib_all_songs_title)
    val nowPlaying = playerConnection.mediaMetadata.collectAsState()
    val isPlaying = playerConnection.isEffectivelyPlaying.collectAsState()
    val currentQueue by playerConnection.queueTitle.collectAsState()

    var query by remember { mutableStateOf(TextFieldValue()) }
    val listState = rememberLazyListState()
    val glide = rememberIndexGlide(listState, landing = indexLandingUnderBar())
    // stage track rows and index rail by one frame so opening all songs paints the header immediately
    var tracksReady by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!tracksReady) {
            androidx.compose.runtime.withFrameNanos { }
            tracksReady = true
        }
    }
    // start from cached layout when unchanged so opening all songs paints rows on frame zero
    var sort by rememberSaveable { mutableStateOf(PlaylistSongSortType.NAME) }
    var descending by rememberSaveable { mutableStateOf(false) }
    val initialLayout = remember(songs, query.text, sort, descending) { LibrarySongsLayoutCache.get(songs, query.text, sort, descending) }
    val layout by produceState<SongLayout?>(initialLayout, songs, query.text, sort, descending) {
        val hit = LibrarySongsLayoutCache.get(songs, query.text, sort, descending)
        if (hit != null) {
            value = hit
        } else {
            val input = songs
            val text = query.text
            val order = sort
            val reversed = descending
            val built = withContext(Dispatchers.Default) { songLayout(input, text, order, reversed) }
            LibrarySongsLayoutCache.put(input, text, order, reversed, built)
            value = built
        }
    }
    val totalSeconds = layout?.totalSeconds ?: remember(songs) { songs.sumOf { it.song.duration.coerceAtLeast(0) } }
    val coverUrl = layout?.coverUrl ?: remember(songs) { songs.firstOrNull { !it.song.thumbnailUrl.isNullOrEmpty() }?.song?.thumbnailUrl }
    val isThisQueue = currentQueue == title

    fun play(ordered: List<Song>, start: Song?, shuffle: Boolean) {
        if (ordered.isEmpty()) return
        val queue = if (shuffle) ordered.shuffled() else ordered
        playerConnection.playQueue(
            ListQueue(
                title = title,
                items = queue.map { it.toMediaItem() },
                startIndex = start?.let { queue.indexOf(it).coerceAtLeast(0) } ?: 0,
            ),
        )
    }

    val visibleIds = remember(layout) { layout?.ordered.orEmpty().map { it.id } }
    val selection = com.mochyy.mochymusic.ui.menu.rememberTrackSelection(
        navController, hiltViewModel(), visibleIds, emptyList(), query.text,
    )
    androidx.compose.runtime.LaunchedEffect(selection.selected != null) {
        if (selection.selected != null) listState.scrollToItem(0)
    }

    GeneratedPlaylistPage(
        title = title,
        coverUrl = coverUrl,
        stats = stringResource(
            R.string.lib_stats_in_library_time,
            pluralStringResource(R.plurals.n_song, songs.size, songs.size),
            listeningTime(totalSeconds),
        ),
        lazyListState = listState,
        contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)
            .union(WindowInsets.ime).asPaddingValues(),
        isPlaying = isThisQueue && isPlaying.value,
        onPlayClick = {
            if (isThisQueue) playerConnection.togglePlayPause() else play(layout?.ordered ?: songs, null, shuffle = false)
        },
        onShuffleClick = { play(layout?.ordered ?: songs, null, shuffle = true) },
        query = query,
        onQueryChange = { query = it },
        searchPlaceholder = stringResource(R.string.lib_songs_search),
        sortControl = {
            PlaylistSortControl(
                current = sort,
                descending = descending,
                options = PlaylistSongSortType.entries.filterNot { it == PlaylistSongSortType.CUSTOM },
                label = { stringResource(playlistSortLabel(it)) },
                onSelect = { sort = it },
                onToggleDirection = { descending = !descending },
            )
        },
        onBackClick = { navController.navigateUp() },
        onBackLongClick = { navController.backToMain() },
        overlay = {
            val shown = layout
            if (tracksReady && shown != null && shown.sections.size > 1 && query.text.isBlank()) {
                LibraryIndexRail(
                    sections = shown.sections,
                    // +1 for the header above the rows
                    onSectionSelected = { key -> shown.firstRowOf[key]?.let { row -> glide.glideTo(row + if (selection.selected == null) 1 else 2) } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        },
    ) {
        if (!tracksReady) return@GeneratedPlaylistPage
        val shown = layout
        if (shown == null) {
            item(key = "loading", contentType = "loading") { PlaylistTrackBones() }
            return@GeneratedPlaylistPage
        }
        if (shown.rows.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                if (query.text.isNotBlank()) GeneratedNoResults(query.text) else LibraryEmptyState()
            }
        }
        if (selection.selected != null) item("selection") {
            com.mochyy.mochymusic.ui.menu.TrackSelectionBar(selection)
        }
        items(shown.rows, key = { it.key }, contentType = { if (it is SongRow.Heading) "heading" else "track" }) { row ->
            when (row) {
                is SongRow.Heading -> GeneratedGroupHeader(row.text)
                // left queues the song, right takes it out of the library (it's already in it)
                is SongRow.Track -> SongSwipeBox(
                    enabled = selection.selected == null,
                    library = { librarySwipeAction(row.song.song) },
                    queue = { queueSwipeAction { row.song.toMediaItem() } },
                ) {
                    val active = row.song.id == nowPlaying.value?.id
                    val selected = selection.selected
                    val toggle = { selection.toggle(row.song.id) }
                    val open = { if (selected == null) selection.open(row.song.id) else toggle() }
                    PlaylistTrackRow(
                        thumbnailUrl = row.song.song.thumbnailUrl,
                        songId = row.song.id,
                        title = row.song.song.title,
                        subtitle = row.subtitle,
                        isActive = active,
                        isPlaying = active && isPlaying.value,
                        onClick = {
                            if (selected != null) toggle() else if (active) playerConnection.togglePlayPause() else play(shown.ordered, row.song, shuffle = false)
                        },
                        onLongClick = open,
                        onMenuClick = open,
                        selected = row.song.id in selected.orEmpty(),
                        trailing = if (selected == null) null else ({
                            androidx.compose.material3.Checkbox(row.song.id in selected, onCheckedChange = { toggle() })
                        }),
                    )
                }
            }
        }
        item(key = "bottom_spacer", contentType = "spacer") { Spacer(Modifier.height(50.dp)) }
    }
}
