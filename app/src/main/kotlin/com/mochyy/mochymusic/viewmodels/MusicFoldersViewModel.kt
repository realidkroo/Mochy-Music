// the music folders page: every folder the user's files sit in, switched off ones included so they can come back

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.constants.HiddenLocalFoldersKey
import com.mochyy.mochymusic.constants.SongSortType
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MusicFoldersViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    /** every imported file, the ones in switched off folders too, for take songs out */
    val files: StateFlow<List<Song>> = database.localSongs(SongSortType.CREATE_DATE, true)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** the same folders the local tab opens on, worked out off the main thread */
    val folders: StateFlow<List<LocalFolderCard>> = files
        .map { LocalFolderTree(it).roots() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hidden: StateFlow<Set<String>> = context.dataStore.data
        .map { hiddenLocalFolders(it[HiddenLocalFoldersKey]) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** a switched off folder keeps its songs in the library but leaves the local tab */
    fun setShown(path: String, shown: Boolean) {
        viewModelScope.launch {
            context.dataStore.edit { prefs ->
                val now = hiddenLocalFolders(prefs[HiddenLocalFoldersKey])
                prefs[HiddenLocalFoldersKey] = (if (shown) now - path else now + path).joinToString("\n")
            }
        }
    }
}
