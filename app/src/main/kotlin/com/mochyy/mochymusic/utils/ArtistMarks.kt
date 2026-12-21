// ArtistMarks.kt

package com.mochyy.mochymusic.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// a saved list of artists some filter keeps out of your recommendations, shared by the ai filter and the blocked artists
class ArtistMarks(private val prefsName: String) {
    private lateinit var prefs: SharedPreferences

    @Volatile
    private var cached: Marked? = null

    // ticks on every mark and unmark, so settings, sheets and home can show the new list
    private val changeCount = MutableStateFlow(0)
    val changes: StateFlow<Int> get() = changeCount

    // keys are the artist's youtube id, or its lowercased name when youtube gave none
    private class Marked(val byKey: Map<String, String>) {
        val names: Set<String> = byKey.values.mapTo(HashSet()) { it.trim().lowercase() }
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }

    // artist key to name, for the settings sheets
    val artists: Map<String, String> get() = marked().byKey

    val isEmpty: Boolean get() = marked().byKey.isEmpty()

    private fun marked(): Marked = cached ?: synchronized(this) {
        cached ?: Marked(
            prefs.getStringSet(KEY_ARTISTS, null).orEmpty().associate { entry ->
                entry.substringBefore(SEPARATOR) to entry.substringAfter(SEPARATOR)
            },
        ).also { cached = it }
    }

    // gives back the keys that weren't marked before, so an undo only takes those back out
    @Synchronized
    fun mark(artists: List<MediaMetadata.Artist>): Set<String> {
        val before = this.artists
        val added = artists.filter { it.name.isNotBlank() }.associate { keyFor(it.id, it.name) to it.name.trim() } - before.keys
        if (added.isNotEmpty()) save(before + added)
        return added.keys
    }

    @Synchronized
    fun unmark(keys: Collection<String>) = save(artists - keys.toSet())

    private fun save(next: Map<String, String>) {
        cached = Marked(next)
        prefs.edit { putStringSet(KEY_ARTISTS, next.mapTo(HashSet()) { (key, name) -> "$key$SEPARATOR$name" }) }
        changeCount.value++
    }

    private fun keyFor(id: String?, name: String) = id?.takeIf { it.isNotBlank() } ?: name.trim().lowercase()

    // an artist with an id only matches by id, so a real artist who shares a name with a marked one stays
    fun isMarked(id: String?, name: String): Boolean {
        val marked = marked()
        if (marked.byKey.isEmpty()) return false
        if (!id.isNullOrBlank()) return id in marked.byKey
        return name.trim().lowercase() in marked.names
    }

    fun anyMarked(artists: List<CatalogArtistRef>?) = artists.orEmpty().any { isMarked(it.id, it.name) }

    private companion object {
        const val KEY_ARTISTS = "artists"

        // each marked artist is saved as its key, a tab, then its name, so the settings sheet can list them by name
        const val SEPARATOR = '\t'
    }
}
