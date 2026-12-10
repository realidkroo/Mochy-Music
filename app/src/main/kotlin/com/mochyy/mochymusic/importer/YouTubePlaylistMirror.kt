// YouTubePlaylistMirror.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.completed
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** creates a youtube copy of a local playlist and links the two, so later edits reach both */
object YouTubePlaylistMirror {

    /** true when the playlist exists on youtube with all its (youtube) songs added */
    suspend fun mirror(context: Context, database: MusicDatabase, playlistId: String, name: String): Boolean {
        val newBrowseId = runCatching { CatalogBackend.createPlaylist(name) }.getOrNull() ?: return false
        val current = database.playlist(playlistId).first()?.playlist ?: return false
        database.update(current.copy(browseId = newBrowseId))

        val ids = database.playlistSongs(playlistId).first()
            .sortedBy { it.map.position }
            // songs from files on this phone or non-YouTube providers have no YouTube video to add
            .filterNot { it.song.song.isLocal || it.song.song.localUri != null || it.song.id.startsWith("LOCAL_") || ':' in it.song.id }
            .map { it.map.songId }
        if (ids.isEmpty()) return true

        // Protect every song in PlaylistAddedHere BEFORE pushing so failed/partial YouTube adds can never be wiped by the next sync
        PlaylistAddedHere.add(context, playlistId, ids)

        val addedPairs = CatalogBackend.addVideosToPlaylistWithSetVideoIds(newBrowseId, ids).getOrNull() ?: return false
        if (addedPairs.isNotEmpty()) {
            PlaylistAddedHere.confirmAdded(context, playlistId, addedPairs.map { it.first })
            val queues = addedPairs.groupBy({ it.first }, { it.second }).mapValues { ArrayDeque(it.value) }
            val maps = database.playlistSongs(playlistId).first().map { it.map }.sortedBy { it.position }
            database.withTransaction {
                maps.forEach { map ->
                    if (map.setVideoId == null) {
                        queues[map.songId]?.removeFirstOrNull()?.let { update(map.copy(setVideoId = it)) }
                    }
                }
            }
        } else {
            attachSetVideoIds(context, database, playlistId, newBrowseId)
        }
        return true
    }

    /** removing a song from a youtube playlist needs its per-entry setVideoId, which only exists once youtube has the songs, fill them in without dropping any local entry */
    private suspend fun attachSetVideoIds(context: Context, database: MusicDatabase, playlistId: String, browseId: String) {
        delay(1500)
        val remote = CatalogBackend.playlist(browseId).completed().getOrNull()?.songs ?: return
        val confirmedIds = remote.map { it.id }
        if (confirmedIds.isNotEmpty()) {
            PlaylistAddedHere.confirmAdded(context, playlistId, confirmedIds)
        }
        val queues = remote.filter { it.setVideoId != null }
            .groupBy({ it.id }, { it.setVideoId!! })
            .mapValues { ArrayDeque(it.value) }
        if (queues.isEmpty()) return
        val maps = database.playlistSongs(playlistId).first().map { it.map }.sortedBy { it.position }
        database.withTransaction {
            maps.forEach { map ->
                if (map.setVideoId == null) {
                    queues[map.songId]?.removeFirstOrNull()?.let { update(map.copy(setVideoId = it)) }
                }
            }
        }
    }
}
