// LyricsScreenViewModel.kt

package com.mochyy.mochymusic.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.lyrics.LyricsHelper
import com.mochyy.mochymusic.models.MediaMetadata
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@HiltViewModel
class LyricsScreenViewModel
@Inject
constructor(
    private val lyricsHelper: LyricsHelper,
    // exposed so the lyrics screen can hand it to the translation helper which saves a finished translation against the sogn row
    val database: MusicDatabase,
) : ViewModel() {
    val configVersion: StateFlow<Int> = lyricsHelper.configVersion

    private val requestedIds = ConcurrentHashMap.newKeySet<String>()
    private var requestedConfigVersion = -1

    fun ensureLyricsLoaded(mediaMetadata: MediaMetadata) {
        val id = mediaMetadata.id
        val version = lyricsHelper.configVersion.value
        synchronized(requestedIds) {
            if (requestedConfigVersion != version) {
                requestedIds.clear()
                requestedConfigVersion = version
            }
            if (!requestedIds.add(id)) return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val existing = database.lyrics(id).first()
            // youlyplus once cached syllables split by spaces ("wa nt yo u"), so a copy that still reads that way is fetched again once
            val staleSyllableSplit = existing != null &&
                existing.provider in SyllableFixedProviders &&
                com.mochyy.mochymusic.lyrics.LyricsUtils.isSyllableSplit(existing.lyrics)
            // lyrics kept from a provider that is now disabled or paused are fetched again from active ones
            val staleProvider = existing != null && lyricsHelper.shouldRefreshStored(existing)
            if (existing != null && existing.stillStands() && !staleSyllableSplit && !staleProvider) return@launch

            val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata, forceRefresh = existing != null)
            // nothing was asked (offline or packs still loading), or active providers missed while valid lyrics exist
            if (!lyricsHelper.shouldPersistResult(id, existing, lyricsWithProvider)) {
                if (!LyricsHelper.shouldCache(lyricsWithProvider)) {
                    synchronized(requestedIds) {
                        if (requestedConfigVersion == version) requestedIds.remove(id)
                    }
                }
                return@launch
            }
            database.query {
                upsert(LyricsEntity.fromLookup(id, lyricsWithProvider.lyrics, lyricsWithProvider.provider))
            }
        }
    }
}

private val SyllableFixedProviders = setOf("YouLyPlus")
