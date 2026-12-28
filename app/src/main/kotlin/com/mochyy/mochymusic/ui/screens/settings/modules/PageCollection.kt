// a part of the library as rows of the page's own list, so only what's on screen is made however many thousand there are (docs/notes/modules.md)

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.modules.skin.LibraryCollection
import com.mochyy.mochymusic.modules.skin.LibraryPart
import com.mochyy.mochymusic.modules.skin.LibrarySort
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.MenuState
import com.mochyy.mochymusic.ui.component.PlayingIndicatorBox
import com.mochyy.mochymusic.ui.component.homeSharedElement
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.viewmodels.LibraryHomeViewModel
import com.mochyy.mochymusic.viewmodels.LocalGenresViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** what one part of the library shows right now, gathered above the list so each row can be an item of its own */
@Stable
internal class PageCollection(
    val block: LibraryCollection,
    val page: PageContext,
    val entries: List<CollectionEntry>,
    /** true once it's sure there's nothing, so a page that's still reading doesn't flash its note */
    val empty: Boolean,
    val playing: State<String?>,
    val isPlaying: () -> Boolean,
    private val connection: PlayerConnection?,
    private val menus: MenuState,
    private val scope: CoroutineScope,
) {
    fun open(entry: CollectionEntry) {
        when (val target = entry.target) {
            is EntryTarget.Page -> page.navController.navigate(target.route)
            is EntryTarget.Songs -> play(entry.title, target.songs, 0)
            EntryTarget.InList -> {
                val songs = entries.mapNotNull { it.entity as? Song }
                play(page.subject.title.ifBlank { null }, songs, songs.indexOfFirst { it.id == entry.id }.coerceAtLeast(0))
            }
        }
    }

    fun playAll(shuffled: Boolean) {
        val songs = entries.mapNotNull { it.entity as? Song }
        if (songs.isEmpty()) return
        if (shuffled) connection?.player?.shuffleModeEnabled = true
        play(page.subject.title.ifBlank { null }, songs, if (shuffled) songs.indices.random() else 0)
    }

    // a library of thousands takes a moment to turn into a queue, so that happens off the main thread
    private fun play(title: String?, songs: List<Song>, start: Int) {
        val player = connection ?: return
        scope.launch {
            val items = withContext(Dispatchers.Default) { songs.map { it.toMediaItem() } }
            player.playQueue(ListQueue(title = title, items = items, startIndex = start))
        }
    }

    /** the long-press menu, null for rows that have none */
    fun menuOf(entry: CollectionEntry): (() -> Unit)? {
        if (!block.showMenu) return null
        val nav = page.navController
        val close = { menus.dismiss() }
        return when (val about = entry.entity) {
            is Playlist -> { { menus.show { PlaylistMenu(playlist = about, coroutineScope = scope, onDismiss = close, navController = nav) } } }
            is Album -> { { menus.show { AlbumMenu(originalAlbum = about, navController = nav, onDismiss = close) } } }
            is Artist -> { { menus.show { ArtistMenu(originalArtist = about, coroutineScope = scope, onDismiss = close) } } }
            is Song -> { { menus.show { SongMenu(originalSong = about, navController = nav, onDismiss = close) } } }
            else -> null
        }
    }
}

@Composable
internal fun rememberCollection(block: LibraryCollection, page: PageContext): PageCollection {
    val library: LibraryHomeViewModel = hiltViewModel()
    val resources = LocalContext.current.resources
    val connection = LocalPlayerConnection.current
    val menus = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val kind = remember(block, page.subject.args) { shelfOf(block.slice, page.subject.args[RouteArg].orEmpty()) }
    val source = remember(page.subject.args) { ImportSource.fromKey(page.subject.args["source"]) }

    val auto = remember(block, resources, page.skin) { autoEntries(block, page.skin, resources) }
    val read by if (block.part == LibraryPart.Genres) {
        val genres = hiltViewModel<LocalGenresViewModel>()
        remember(genres, resources) { genres.genreEntries(resources) }
    } else {
        remember(library, block, kind, source, resources) { library.collectionEntries(block, kind, source, resources) }
    }.collectAsState(initial = null)

    val sort = when (page.subjectSort) {
        SubjectSort.Default -> block.sort
        SubjectSort.Title -> LibrarySort.Title
        SubjectSort.Artist -> LibrarySort.Artist
    }
    val query = page.subjectQuery
    val shown by produceState<List<CollectionEntry>?>(null, read, sort, query, auto) {
        val all = read ?: return@produceState
        value = withContext(Dispatchers.Default) { auto.arranged(LibrarySort.Added, query, auto.size) + all.arranged(sort, query, block.limit) }
    }
    val entries = shown.orEmpty()
    val settled by produceState(false, entries.isEmpty()) {
        value = false
        if (entries.isEmpty()) {
            delay(EmptyAfterMs)
            value = true
        }
    }

    val metadata = connection?.mediaMetadata?.collectAsState()
    val playing = remember(metadata) { derivedStateOf { metadata?.value?.id } }
    val playState = connection?.isPlaying?.collectAsState()
    return remember(block, page, entries, settled, playing, playState, connection, menus, scope) {
        PageCollection(block, page, entries, settled, playing, { playState?.value == true }, connection, menus, scope)
    }
}

internal fun LazyListScope.collection(shown: PageCollection, key: String, side: Dp) {
    val block = shown.block
    if (shown.entries.isEmpty()) {
        if (shown.empty && block.empty?.isEmpty() != true) item(key = "$key:empty", contentType = "collection-empty") { CollectionEmpty(block, side) }
        return
    }
    if (block.actions) item(key = "$key:actions", contentType = "collection-actions") { CollectionActions(shown, side) }
    if (block.grid) {
        val rows = shown.entries.chunked(block.columns)
        itemsIndexed(rows, key = { _, row -> "$key:${row.first().id}" }, contentType = { _, _ -> "collection-tiles" }) { _, row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(block.gap),
                modifier = Modifier.fillMaxWidth().padding(start = side, end = side, bottom = 15.dp),
            ) {
                row.forEach { entry ->
                    CollectionTile(entry, shown, Modifier.weight(1f))
                }
                repeat(block.columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        return
    }
    val last = shown.entries.lastIndex
    itemsIndexed(shown.entries, key = { _, entry -> "$key:${entry.id}" }, contentType = { _, _ -> "collection-row" }) { index, entry ->
        CollectionRow(entry, shown, line = index < last || block.row.lastLine, modifier = Modifier.padding(horizontal = side))
    }
}

@Composable
private fun CollectionRow(entry: CollectionEntry, shown: PageCollection, line: Boolean, modifier: Modifier) {
    val row = shown.block.row
    val song = entry.target == EntryTarget.InList
    val active = song && shown.playing.value == entry.id
    FlatRow(
        look = row,
        title = entry.title,
        subtitle = entry.subtitle,
        line = line,
        onClick = { shown.open(entry) },
        onLongClick = shown.menuOf(entry),
        ink = if (active) MaterialTheme.colorScheme.primary else Color.White,
        starred = entry.starred,
        trailing = if (song) shown.menuOf(entry)?.let { menu -> { RowDots(menu) } } else null,
        modifier = modifier,
    ) {
        Box(Modifier.size(row.thumb)) {
            FlatThumb(entry.cover, entry.icon, row.thumb, row.corner, entry.round, Modifier.homeSharedElement(entry.transition, row.corner, entry.cover as? String))
            if (song) PlayingIndicatorBox(Modifier.fillMaxSize(), active, { active && shown.isPlaying() }, shape = ExactCornerShape(row.corner))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionTile(entry: CollectionEntry, shown: PageCollection, modifier: Modifier) {
    val row = shown.block.row
    val shape = if (entry.round) CircleShape else ExactCornerShape(row.corner)
    Column(
        horizontalAlignment = if (entry.round) Alignment.CenterHorizontally else Alignment.Start,
        modifier = modifier.combinedClickable(interactionSource = null, indication = null, onClick = { shown.open(entry) }, onLongClick = shown.menuOf(entry)),
    ) {
        FlatCover(entry.cover, entry.icon, Modifier.fillMaxWidth().aspectRatio(1f).homeSharedElement(entry.transition, row.corner, entry.cover as? String).clip(shape))
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                entry.title, fontFamily = InterFontFamily, fontSize = row.subSize.sp, lineHeight = (row.subSize * 1.28f).sp,
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (entry.starred) FavouriteMark((row.subSize * 0.8f).dp)
        }
        if (!entry.subtitle.isNullOrBlank()) {
            Text(
                entry.subtitle, fontFamily = InterFontFamily, fontSize = row.subSize.sp, lineHeight = (row.subSize * 1.28f).sp,
                color = LabColors.Secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CollectionActions(shown: PageCollection, side: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(start = side, end = side, bottom = 12.dp)) {
        PillButton(stringResource(R.string.play), Modifier.weight(1f), icon = R.drawable.play, onClick = { shown.playAll(shuffled = false) })
        PillButton(stringResource(R.string.shuffle), Modifier.weight(1f), icon = R.drawable.shuffle, onClick = { shown.playAll(shuffled = true) })
    }
}

@Composable
private fun CollectionEmpty(block: LibraryCollection, side: Dp) {
    val note = block.empty ?: stringResource(
        when (block.part) {
            LibraryPart.Playlists -> R.string.module_page_empty_playlists
            LibraryPart.Artists -> R.string.module_page_empty_artists
            LibraryPart.Albums, LibraryPart.Added -> R.string.module_page_empty_albums
            LibraryPart.Songs -> R.string.module_page_empty_songs
            LibraryPart.Folders -> R.string.module_page_empty_folders
            LibraryPart.Genres -> R.string.module_page_empty_genres
            LibraryPart.Imported -> R.string.module_page_empty_imported
        },
    )
    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = side, vertical = 64.dp)) {
        Text(note, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 17.sp, color = LabColors.Secondary)
    }
}

/** where the page's own route rides among its arguments, so a page can tell which of the library's lists it took over */
internal const val RouteArg = "route"
private const val EmptyAfterMs = 400L
