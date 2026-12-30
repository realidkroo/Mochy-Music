// what was opened from search, newest first, so the search page can offer the songs and albums themselves and not just the words

package com.mochyy.mochymusic.utils

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.PauseSearchHistoryKey
import com.mochyy.mochymusic.constants.RecentFindsKey
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

object RecentFinds {
    private const val Most = 24
    private val json = Json { ignoreUnknownKeys = true; classDiscriminator = "find" }

    fun flow(context: Context): Flow<List<CatalogItem>> =
        context.dataStore.data.map { it[RecentFindsKey].orEmpty() }.distinctUntilChanged().map(::read).flowOn(Dispatchers.Default)

    /** nothing is kept while the search history is paused */
    suspend fun add(context: Context, item: CatalogItem) {
        context.dataStore.edit { prefs ->
            if (prefs[PauseSearchHistoryKey] == true) return@edit
            val rest = read(prefs[RecentFindsKey].orEmpty()).filter { it.id != item.id }
            prefs[RecentFindsKey] = json.encodeToString((listOf(item) + rest).take(Most))
        }
    }

    suspend fun clear(context: Context) {
        context.dataStore.edit { it.remove(RecentFindsKey) }
    }

    // an older or broken list just starts over
    private fun read(raw: String): List<CatalogItem> =
        if (raw.isBlank()) emptyList() else runCatching { json.decodeFromString<List<CatalogItem>>(raw) }.getOrDefault(emptyList())
}

/** something from the library in the shape a search result has */
fun LocalItem.asFind(): CatalogItem? = when (this) {
    is Song -> SongItem(id = id, title = song.title, artists = artists.map { CatalogArtistRef(it.name, it.id) }, thumbnail = song.thumbnailUrl.orEmpty(), explicit = song.explicit)
    is Album -> AlbumItem(
        browseId = id, playlistId = album.playlistId.orEmpty(), title = album.title,
        artists = artists.map { CatalogArtistRef(it.name, it.id) }, year = album.year, thumbnail = album.thumbnailUrl.orEmpty(), explicit = album.explicit,
    )
    is Artist -> ArtistItem(id = id, title = artist.name, thumbnail = artist.thumbnailUrl)
    is Playlist -> PlaylistItem(id = id, title = playlist.name, thumbnail = playlist.thumbnailUrl ?: thumbnails.firstOrNull())
    else -> null
}
