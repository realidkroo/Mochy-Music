// BlockedArtists.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import androidx.media3.common.MediaItem
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.SongItem
import kotlinx.coroutines.flow.StateFlow

// artists you blocked: their songs, albums and cards stay out of home, radio and autoplay, whatever the ai filter is set to
object BlockedArtists {
    const val PREFS_NAME = "blocked_artists"

    private val marks = ArtistMarks(PREFS_NAME)

    val changes: StateFlow<Int> get() = marks.changes

    // artist key to name, for the settings sheet
    val artists: Map<String, String> get() = marks.artists

    val isEmpty: Boolean get() = marks.isEmpty

    fun init(context: Context) = marks.init(context)

    // gives back the keys that weren't blocked before, so an undo only lets those back in
    fun block(artists: List<MediaMetadata.Artist>): Set<String> = marks.mark(artists)

    fun unblock(keys: Collection<String>) = marks.unmark(keys)

    // the key an artist was blocked under: its youtube id, or its lowercased name when it had none
    fun unblock(artist: MediaMetadata.Artist) =
        unblock(listOf(artist.id?.takeIf { it.isNotBlank() } ?: artist.name.trim().lowercase()))

    fun blocks(item: CatalogItem): Boolean = when (item) {
        is SongItem -> marks.anyMarked(item.artists)
        is AlbumItem -> marks.anyMarked(item.artists)
        is ArtistItem -> marks.isMarked(item.id, item.title)
        else -> false
    }

    fun blocks(metadata: MediaMetadata): Boolean = metadata.artists.any { marks.isMarked(it.id, it.name) }

    fun blocks(song: Song): Boolean = song.artists.any { marks.isMarked(it.id, it.name) }

    fun blocks(artistId: String?, name: String): Boolean = marks.isMarked(artistId, name)

    fun blocks(item: MediaItem): Boolean = item.metadata?.let(::blocks) == true
}
