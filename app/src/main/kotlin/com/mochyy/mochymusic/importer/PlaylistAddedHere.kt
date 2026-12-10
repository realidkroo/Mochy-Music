// PlaylistAddedHere.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray

// for playlists that mirror youtube, tracks pending local additions and removals that haven't been confirmed on youtube yet plus what youtube had last time so two way sync keeps offline changes and mirrors remote additions and removals cleanly
object PlaylistAddedHere {
    private const val Prefs = "playlist_added_here"
    private const val MaxRemembered = 10_000
    private val lock = Any()

    fun add(context: Context, playlistId: String, songIds: List<String>) {
        if (songIds.isEmpty()) return
        synchronized(lock) {
            val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            val before = addedLocked(prefs, playlistId)
            val now = (songIds + before).distinct().take(MaxRemembered)
            val removals = pendingRemovalsLocked(prefs, playlistId) - songIds.toSet()
            prefs.edit {
                putString(addedKey(playlistId), JSONArray(now).toString())
                if (removals.isEmpty()) remove(removedKey(playlistId)) else putStringSet(removedKey(playlistId), removals)
            }
        }
    }

    /** Marks previously pending local additions as confirmed on YouTube so future remote deletions are respected. */
    fun confirmAdded(context: Context, playlistId: String, songIds: Collection<String>) {
        if (songIds.isEmpty()) return
        synchronized(lock) {
            val confirmed = songIds.toSet()
            val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            val remaining = addedLocked(prefs, playlistId).filterNot { it in confirmed }
            val seen = prefs.getStringSet(seenKey(playlistId), null)?.toSet()?.let { it + confirmed }
            prefs.edit {
                if (remaining.isEmpty()) remove(addedKey(playlistId)) else putString(addedKey(playlistId), JSONArray(remaining).toString())
                if (seen != null) putStringSet(seenKey(playlistId), seen)
            }
        }
    }

    /** Records local removal(s) of songs from a synced playlist so sync pushes them if offline / failed. */
    fun addRemoval(context: Context, playlistId: String, songIds: Collection<String>) {
        if (songIds.isEmpty()) return
        synchronized(lock) {
            val ids = songIds.toSet()
            val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            val remainingAdds = addedLocked(prefs, playlistId).filterNot { it in ids }
            val removals = pendingRemovalsLocked(prefs, playlistId) + ids
            prefs.edit {
                if (remainingAdds.isEmpty()) remove(addedKey(playlistId)) else putString(addedKey(playlistId), JSONArray(remainingAdds).toString())
                putStringSet(removedKey(playlistId), removals)
            }
        }
    }

    /** Clears pending removals once YouTube has confirmed them. */
    fun confirmRemoved(context: Context, playlistId: String, songIds: Collection<String>) {
        if (songIds.isEmpty()) return
        synchronized(lock) {
            val ids = songIds.toSet()
            val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            val remaining = pendingRemovalsLocked(prefs, playlistId) - ids
            val seen = prefs.getStringSet(seenKey(playlistId), null)?.toSet()?.let { it - ids }
            prefs.edit {
                if (remaining.isEmpty()) remove(removedKey(playlistId)) else putStringSet(removedKey(playlistId), remaining)
                if (seen != null) putStringSet(seenKey(playlistId), seen)
            }
        }
    }

    // newest first: songs added locally that have NOT yet been confirmed on YouTube
    fun added(context: Context, playlistId: String): List<String> = synchronized(lock) {
        addedLocked(context.getSharedPreferences(Prefs, Context.MODE_PRIVATE), playlistId)
    }

    // songs removed locally that have NOT yet been confirmed removed on YouTube
    fun pendingRemovals(context: Context, playlistId: String): Set<String> = synchronized(lock) {
        pendingRemovalsLocked(context.getSharedPreferences(Prefs, Context.MODE_PRIVATE), playlistId)
    }

    /** Total number of pending per-track additions and removals across all synced playlists. */
    fun pendingMutationCount(context: Context): Int = synchronized(lock) {
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        var count = 0
        for ((key, value) in prefs.all) {
            when {
                key.endsWith(":added") && value is String -> {
                    count += runCatching { JSONArray(value).length() }.getOrDefault(0)
                }
                key.endsWith(":removed") && value is Set<*> -> {
                    count += value.size
                }
            }
        }
        count
    }

    // what youtube's copy held at the last sync; null before the first one
    fun remoteSeen(context: Context, playlistId: String): Set<String>? = synchronized(lock) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).getStringSet(seenKey(playlistId), null)?.toSet()
    }

    // after a sync: youtube's list, and only the still-unpushed local additions (anything already in remoteIds is cleared!)
    fun remember(context: Context, playlistId: String, remoteIds: List<String>, stillAdded: List<String>, stillRemoved: Set<String> = emptySet()) {
        synchronized(lock) {
            val remoteSet = remoteIds.toSet()
            val unconfirmedAdds = stillAdded.filterNot { it in remoteSet }.take(MaxRemembered)
            context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit {
                putStringSet(seenKey(playlistId), remoteSet)
                if (unconfirmedAdds.isEmpty()) remove(addedKey(playlistId)) else putString(addedKey(playlistId), JSONArray(unconfirmedAdds).toString())
                if (stillRemoved.isEmpty()) remove(removedKey(playlistId)) else putStringSet(removedKey(playlistId), stillRemoved)
            }
        }
    }

    fun clearPlaylist(context: Context, playlistId: String) {
        synchronized(lock) {
            context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit {
                remove(addedKey(playlistId))
                remove(seenKey(playlistId))
                remove(removedKey(playlistId))
            }
        }
    }

    fun clearAll(context: Context) {
        synchronized(lock) {
            context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit { clear() }
        }
    }

    private fun addedLocked(prefs: android.content.SharedPreferences, playlistId: String): List<String> {
        val text = prefs.getString(addedKey(playlistId), null) ?: return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
    }

    private fun pendingRemovalsLocked(prefs: android.content.SharedPreferences, playlistId: String): Set<String> =
        prefs.getStringSet(removedKey(playlistId), null)?.toSet().orEmpty()

    private fun addedKey(playlistId: String) = "$playlistId:added"
    private fun seenKey(playlistId: String) = "$playlistId:seen"
    private fun removedKey(playlistId: String) = "$playlistId:removed"
}
