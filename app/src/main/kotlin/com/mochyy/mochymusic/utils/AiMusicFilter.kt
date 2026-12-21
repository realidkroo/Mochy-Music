// AiMusicFilter.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import androidx.media3.common.MediaItem
import com.mochyy.mochymusic.constants.DisableAiFilterKey
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.isAiGeneratedText
import kotlinx.coroutines.flow.StateFlow

/** keeps ai-made music out of what youtube picks for you: songs whose names say so, and artists you marked as ai yourself */
object AiMusicFilter {
    const val PREFS_NAME = "ai_artists"

    private lateinit var appContext: Context
    private val marks = ArtistMarks(PREFS_NAME)

    // ticks on every mark and unmark, so the settings page and its sheet can show the new list
    val changes: StateFlow<Int> get() = marks.changes

    fun init(context: Context) {
        appContext = context.applicationContext
        marks.init(context)
    }

    // the setting stores the filter being switched off, so it's on until someone turns it off
    val isOn: Boolean get() = !appContext.dataStore.get(DisableAiFilterKey, false)

    // artist key to name, for the settings sheet
    val artists: Map<String, String> get() = marks.artists

    // gives back the keys that weren't marked before, so an undo only takes those back out
    fun mark(artists: List<MediaMetadata.Artist>): Set<String> = marks.mark(artists)

    fun unmark(keys: Collection<String>) = marks.unmark(keys)

    private fun isMarked(id: String?, name: String) = marks.isMarked(id, name)

    private fun anyMarked(artists: List<CatalogArtistRef>?) = marks.anyMarked(artists)

    fun looksAi(item: CatalogItem): Boolean = isAiGeneratedText(item.title) || when (item) {
        is SongItem -> isAiGeneratedText(item.album?.name) || item.artists.any { isAiGeneratedText(it.name) } || anyMarked(item.artists)
        is AlbumItem -> item.artists.orEmpty().any { isAiGeneratedText(it.name) } || anyMarked(item.artists)
        is PlaylistItem -> isAiGeneratedText(item.author?.name)
        else -> false
    }

    fun looksAi(metadata: MediaMetadata): Boolean =
        isAiGeneratedText(metadata.title) || isAiGeneratedText(metadata.album?.title) ||
            metadata.artists.any { isAiGeneratedText(it.name) || isMarked(it.id, it.name) }

    // a song already in the database, which has names rather than a youtube item
    fun looksAi(song: Song): Boolean =
        isAiGeneratedText(song.song.title) || isAiGeneratedText(song.song.albumName) ||
            song.artists.any { isAiGeneratedText(it.name) || isMarked(it.id, it.name) }

    // songs on the phone are yours, only what comes from online gets judged
    fun looksAi(item: MediaItem): Boolean {
        if (item.mediaId.startsWith("LOCAL_")) return false
        return item.metadata?.let(::looksAi) == true
    }
}

fun CatalogItem.isAiMusic() = AiMusicFilter.looksAi(this)

fun Song.isAiMusic() = AiMusicFilter.looksAi(this)

fun <T : CatalogItem> List<T>.withoutAi(enabled: Boolean = AiMusicFilter.isOn): List<T> =
    if (enabled) filterNot { AiMusicFilter.looksAi(it) } else this

@JvmName("mediaItemsWithoutAi")
fun List<MediaItem>.withoutAi(enabled: Boolean = AiMusicFilter.isOn): List<MediaItem> =
    if (enabled) filterNot { AiMusicFilter.looksAi(it) } else this
