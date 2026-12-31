// the library's playlists, artists, albums, songs, folders and the rest, turned into plain rows off the main thread

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.content.res.Resources
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.modules.skin.LibraryCollection
import com.mochyy.mochymusic.modules.skin.LibraryPart
import com.mochyy.mochymusic.modules.skin.LibrarySlice
import com.mochyy.mochymusic.modules.skin.LibrarySort
import com.mochyy.mochymusic.modules.skin.ModuleSkin
import com.mochyy.mochymusic.ui.screens.library.importedServices
import com.mochyy.mochymusic.ui.screens.library.localFolderRoute
import com.mochyy.mochymusic.viewmodels.LibraryHomeViewModel
import com.mochyy.mochymusic.viewmodels.LibraryShelfKind
import com.mochyy.mochymusic.viewmodels.LocalGenresViewModel
import com.mochyy.mochymusic.viewmodels.ShelfAlbum
import com.mochyy.mochymusic.viewmodels.localGenreRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.text.Collator
import java.time.LocalDateTime

@Immutable
internal class CollectionEntry(
    val id: String,
    val title: String,
    val subtitle: String?,
    val cover: Any?,
    val icon: Int,
    val target: EntryTarget,
    val artist: String = subtitle.orEmpty(),
    val round: Boolean = false,
    val starred: Boolean = false,
    val transition: String? = null,
    /** what its long-press menu is about */
    val entity: Any? = null,
    val added: LocalDateTime? = null,
)

/** what a tap on a row does */
internal sealed interface EntryTarget {
    data class Page(val route: String) : EntryTarget
    /** an album that's only a tag on some files has no page, so it plays */
    class Songs(val songs: List<Song>) : EntryTarget
    /** a song in the list plays the whole list from there */
    data object InList : EntryTarget
}

internal fun shelfOf(slice: LibrarySlice, route: String): LibraryShelfKind? {
    val key = if (slice == LibrarySlice.Page) route.split('/').getOrNull(1) else slice.key
    return LibraryShelfKind.entries.firstOrNull { it.key == key }
}

internal fun LibraryHomeViewModel.collectionEntries(
    block: LibraryCollection,
    kind: LibraryShelfKind?,
    /** the service whose music it is, on a page one of the imported lists was handed to */
    source: ImportSource?,
    resources: Resources,
): Flow<List<CollectionEntry>> {
    val shelf = kind?.let(::shelf)
    val pinned = pinnedItems.map { items -> items.mapTo(HashSet()) { it.id } }
    val entries = when (block.part) {
        LibraryPart.Playlists -> combine(shelf?.playlists ?: playlists, pinned, playlistSources) { list, pins, sources ->
            list.filter { source == null || sources[it.id] == source }.map { playlistEntry(it, it.id in pins, block.showCount, resources) }
        }
        LibraryPart.Albums -> if (shelf != null) {
            combine(shelf.albums, pinned) { list, pins -> list.map { shelfAlbumEntry(it, it.albumId in pins) } }
        } else {
            combine(source?.let(::importedAlbumsOf) ?: albums, pinned) { list, pins -> list.map { albumEntry(it, it.id in pins) } }
        }
        LibraryPart.Artists -> combine(shelf?.artists ?: artists, pinned) { list, pins ->
            list.map { artist ->
                CollectionEntry(
                    id = artist.id,
                    title = artist.artist.name,
                    subtitle = if (block.showCount) resources.getQuantityString(R.plurals.n_song, artist.songCount, artist.songCount) else null,
                    cover = artist.artist.thumbnailUrl,
                    icon = R.drawable.artist,
                    target = EntryTarget.Page("artist/${Uri.encode(artist.id)}"),
                    round = true,
                    starred = artist.id in pins,
                    entity = artist,
                )
            }
        }
        LibraryPart.Songs -> (shelf?.songs ?: source?.let(::importedSongsOf) ?: songs).map { list -> list.map(::songEntry) }
        LibraryPart.Added -> added(kind, pinned, block.showCount, resources)
        LibraryPart.Folders -> localFolders.map { folders ->
            folders.flat.map { folder ->
                CollectionEntry(
                    id = folder.path,
                    title = folder.name.ifEmpty { resources.getString(R.string.lib_folder_other_files) },
                    subtitle = resources.getQuantityString(R.plurals.n_song, folder.songCount, folder.songCount),
                    cover = folder.covers.firstOrNull { it != null },
                    icon = R.drawable.folder,
                    target = EntryTarget.Page(localFolderRoute(folder.path)),
                )
            }
        }
        // these have a view model of their own, the page asks it
        LibraryPart.Genres -> flowOf(emptyList())
        LibraryPart.Imported -> combine(importedSources, playlists, playlistSources, importedAlbums, ::importedServices).map { services ->
            services.filterNot { it.isEmpty }.map { service ->
                CollectionEntry(
                    id = service.source.key,
                    title = service.source.label,
                    subtitle = resources.getQuantityString(R.plurals.n_song, service.songCount, service.songCount),
                    cover = service.songCovers.firstOrNull() ?: service.playlists.firstNotNullOfOrNull { it.thumbnails.firstOrNull() },
                    icon = R.drawable.cloud,
                    target = EntryTarget.Page("library/imported/${service.source.key}" + if (service.songCount == 0) "/playlists" else ""),
                )
            }
        }
    }
    return entries.flowOn(Dispatchers.Default)
}

internal fun LocalGenresViewModel.genreEntries(resources: Resources): Flow<List<CollectionEntry>?> = genres.map { list ->
    list?.map { genre ->
        CollectionEntry(
            id = genre.name,
            title = genre.name.replaceFirstChar { it.uppercase() },
            subtitle = resources.getQuantityString(R.plurals.n_song, genre.songs.size, genre.songs.size),
            cover = genre.songs.firstNotNullOfOrNull { it.song.thumbnailUrl },
            icon = R.drawable.music_note,
            target = EntryTarget.Page(localGenreRoute(genre.name)),
        )
    }
}.flowOn(Dispatchers.Default)

/** mochy's own lists that go on top of the playlists, with the module's words and pictures for them */
internal fun autoEntries(block: LibraryCollection, skin: ModuleSkin, resources: Resources): List<CollectionEntry> {
    if (block.part != LibraryPart.Playlists) return emptyList()
    return block.auto.mapNotNull { key ->
        val (name, icon, route) = when (key) {
            "liked" -> Triple(R.string.module_page_auto_liked, R.drawable.favorite, "auto_playlist/liked")
            "downloaded" -> Triple(R.string.module_page_auto_downloaded, R.drawable.download, "auto_playlist/downloaded")
            "top" -> Triple(R.string.module_page_auto_top, R.drawable.trending_up, "top_playlist/50")
            "cached" -> Triple(R.string.module_page_auto_cached, R.drawable.cached, "cache_playlist/cached")
            "local" -> Triple(R.string.library_tab_local, R.drawable.smartphone, "auto_playlist/local")
            else -> return@mapNotNull null
        }
        CollectionEntry(
            id = "auto_$key",
            title = block.labels[key] ?: resources.getString(name),
            subtitle = null,
            cover = skin.resolve(block.art[key]),
            icon = icon,
            target = EntryTarget.Page(route),
        )
    }
}

// albums, playlists and the phone's own albums together, whatever came in last first
private fun LibraryHomeViewModel.added(kind: LibraryShelfKind?, pinned: Flow<Set<String>>, counts: Boolean, resources: Resources): Flow<List<CollectionEntry>> {
    if (kind != null) return combine(shelf(kind).albums, pinned) { list, pins -> list.map { shelfAlbumEntry(it, it.albumId in pins) } }
    return combine(albums, playlists, local.albums, pinned) { saved, lists, files, pins ->
        val known = saved.mapTo(HashSet()) { it.id }
        // an album made of files only shows up here when the library doesn't list it already
        val onPhone = files.filter { it.albumId !in known }.map { shelfAlbumEntry(it, starred = false) }
        (saved.map { albumEntry(it, it.id in pins) } + lists.map { playlistEntry(it, it.id in pins, counts, resources) } + onPhone)
            .sortedByDescending { it.added ?: LocalDateTime.MIN }
    }
}

private fun playlistEntry(playlist: Playlist, starred: Boolean, counts: Boolean, resources: Resources) = CollectionEntry(
    id = playlist.id,
    title = playlist.playlist.name,
    subtitle = if (counts) resources.getQuantityString(R.plurals.n_song, playlist.songCount, playlist.songCount) else null,
    cover = playlist.thumbnails.firstOrNull(),
    icon = R.drawable.queue_music,
    target = EntryTarget.Page("local_playlist/${Uri.encode(playlist.id)}"),
    starred = starred,
    transition = "playlist-${playlist.id}",
    entity = playlist,
    added = playlist.playlist.bookmarkedAt ?: playlist.playlist.createdAt,
)

private fun albumEntry(album: Album, starred: Boolean) = CollectionEntry(
    id = album.id,
    title = album.album.title,
    subtitle = album.artists.joinToString { it.name }.ifBlank { null },
    cover = album.album.thumbnailUrl,
    icon = R.drawable.album,
    target = EntryTarget.Page("album/${Uri.encode(album.id)}"),
    starred = starred,
    transition = "album-${album.id}",
    entity = album,
    added = album.album.bookmarkedAt ?: album.album.inLibrary ?: album.album.likedDate,
)

private fun shelfAlbumEntry(album: ShelfAlbum, starred: Boolean) = CollectionEntry(
    id = album.key,
    title = album.title,
    subtitle = album.artists,
    cover = album.thumbnailUrl,
    icon = R.drawable.album,
    target = album.albumId?.let { EntryTarget.Page("album/${Uri.encode(it)}") } ?: EntryTarget.Songs(album.songs),
    starred = starred,
    transition = album.albumId?.let { "album-$it" },
    added = album.songs.mapNotNull { it.song.inLibrary ?: it.song.dateDownload }.maxOrNull(),
)

private fun songEntry(song: Song) = CollectionEntry(
    id = song.id,
    title = song.song.title,
    subtitle = song.artists.joinToString { it.name }.ifBlank { null },
    cover = song.song.thumbnailUrl,
    icon = R.drawable.music_note,
    target = EntryTarget.InList,
    starred = song.song.liked,
    entity = song,
)

/** in the picked order and with only what was typed; by date is simply how they came */
internal fun List<CollectionEntry>.arranged(sort: LibrarySort, query: String, limit: Int): List<CollectionEntry> {
    val asked = query.trim()
    val found = if (asked.isEmpty()) this else filter { it.title.contains(asked, true) || it.subtitle.orEmpty().contains(asked, true) }
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    return when (sort) {
        LibrarySort.Added -> found
        LibrarySort.Title -> found.sortedWith(compareBy(collator) { it.title })
        LibrarySort.Artist -> found.sortedWith(compareBy(collator) { it.artist })
    }.take(limit)
}
