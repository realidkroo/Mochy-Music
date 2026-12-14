// what the server's copy of each shared playlist holds, kept in a small file per playlist so a song deleted on this phone can be told apart from one it never had

package com.mochyy.mochymusic.social

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SharedSnapshot(
    /** every entry the server had at the last sync */
    val entries: Set<String> = emptySet(),
    /** entries this phone couldn't add (no source for the song), so they're never mistaken for deletions */
    val missing: Set<String> = emptySet(),
)

class SharedPlaylistStore(context: Context) {
    private val folder = File(context.filesDir, "shared_playlists")
    private val json = Json { ignoreUnknownKeys = true }

    fun read(playlistId: String): SharedSnapshot =
        runCatching { json.decodeFromString<SharedSnapshot>(file(playlistId).readText()) }.getOrDefault(SharedSnapshot())

    fun write(playlistId: String, snapshot: SharedSnapshot) {
        folder.mkdirs()
        // written beside the old one and moved over it, so a crash halfway never leaves half a file
        val temp = File(folder, "$playlistId.tmp")
        temp.writeText(json.encodeToString(SharedSnapshot.serializer(), snapshot))
        temp.renameTo(file(playlistId))
    }

    fun forget(playlistId: String) {
        file(playlistId).delete()
    }

    private fun file(playlistId: String) = File(folder, "${playlistId.replace(Regex("[^A-Za-z0-9_-]"), "_")}.json")
}
