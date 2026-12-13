// one folder page of the local tab, worked out from the same songs the tab counts so a folder never shows more than local does

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.constants.SongSortType
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.AlbumEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** a folder page once its songs have been read, page is null when nothing is in that folder anymore, album is set when the folder holds one whole album and nothing else */
@Immutable
data class LocalFolderPageState(val page: LocalFolderPage?, val album: AlbumEntity? = null)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LocalFolderViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    private val database: MusicDatabase,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val path: String = savedStateHandle.get<String>("path").orEmpty()

    /** null until the songs have been read once, so the page waits instead of flashing empty */
    val state: StateFlow<LocalFolderPageState?> = database.localFilesShown(context, SongSortType.CREATE_DATE, true)
        .map { LocalFolderTree(it).page(path) }
        .flowOn(Dispatchers.Default)
        .mapLatest { withAlbum(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // a folder of one album's songs and no folders of its own reads like the album: its cover on top and its songs in track order
    private suspend fun withAlbum(page: LocalFolderPage?): LocalFolderPageState {
        if (page == null || page.folders.isNotEmpty() || page.songs.size < 2) return LocalFolderPageState(page)
        val album = page.songs.first().album ?: return LocalFolderPageState(page)
        if (page.songs.any { it.album?.id != album.id }) return LocalFolderPageState(page)
        val order = withContext(Dispatchers.IO) {
            // under the 999 bound parameters older sqlite builds allow in one statement
            page.songs.map { it.id }.chunked(900).flatMap { database.songAlbumMaps(it) }
        }.associate { it.songId to it.index }
        val ordered = page.songs.sortedBy { order[it.id] ?: Int.MAX_VALUE }
        return LocalFolderPageState(page.copy(songs = ordered, allSongs = ordered), album)
    }
}
