package com.mochyy.mochymusic.modules.libexpose

import android.content.Context
import android.os.Looper
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.db.entities.PlaylistSongMap
import com.mochyy.mochymusic.modules.ModuleOrigin
import dagger.Lazy
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDateTime

internal fun PlaylistEntity.canExpose(): Boolean =
    isEditable && bookmarkedAt != null && browseId == null && !isAutoSync &&
        id != PlaylistEntity.LIKED_PLAYLIST_ID && id != PlaylistEntity.DOWNLOADED_PLAYLIST_ID

/** Grants belong to one version of one verified pack, outside module-controlled storage. */
internal class PlaylistGrants(context: Context, pack: ModuleOrigin.Pack, providerId: String) {
    private val prefs = context.getSharedPreferences(
        "libexpose_${pack.packSha256}_$providerId", Context.MODE_PRIVATE,
    )

    var startup: Boolean
        get() = prefs.getBoolean("startup", false)
        set(value) { prefs.edit().putBoolean("startup", value).apply() }

    fun level(id: String): Int = prefs.getInt("playlist:$id", 0)

    fun grant(id: String, level: Int) {
        require(level in 0..2)
        val edit = prefs.edit()
        if (level == 0) edit.remove("playlist:$id") else edit.putInt("playlist:$id", level)
        edit.apply()
    }

    fun clear() = prefs.edit().clear().apply()

    fun request(library: Lazy<MusicDatabase>, request: String, enabled: () -> Boolean): String {
        if (!enabled() || Looper.myLooper() == Looper.getMainLooper()) return Denied
        if (request.length > 1024 * 1024) return """{"error":"too_large"}"""
        val before = prefs.all
        val ids = before.keys.filter { it.startsWith("playlist:") }.map { it.substringAfter(':') }.toSet()
        return try {
            val db = library.get()
            db.playlistTransaction {
                val access = PlaylistAccess(object : PlaylistAccess.Library {
                    override fun grantedIds() = ids
                    override fun canRead(id: String) = id in ids && level(id) >= 1 && enabled()
                    override fun canEdit(id: String) = canRead(id) && level(id) == 2

                    override fun name(id: String): String? =
                        db.playlistEntity(id)?.takeIf { it.canExpose() }?.name

                    override fun tracks(id: String) = JSONArray().apply {
                        db.playlistSongsBlocking(id).forEach { row ->
                            val track = row.song
                            put(JSONObject().apply {
                                put("id", track.id)
                                put("title", track.title)
                                put("artists", JSONArray(track.artists.map { it.name }))
                                put("durationSeconds", track.song.duration)
                            })
                        }
                    }

                    override fun replace(id: String, name: String, songIds: List<String>) {
                        val playlist = db.playlistEntity(id) ?: throw SecurityException()
                        if (!canEdit(id) || !playlist.canExpose()) throw SecurityException()
                        val maps = db.playlistSongMaps(id, Int.MIN_VALUE)
                        // Keep row IDs for retained songs, including repeated occurrences.
                        val remaining = maps.groupBy { it.songId }.mapValues { ArrayDeque(it.value) }
                        songIds.forEachIndexed { index, songId ->
                            val existing = remaining[songId]?.removeFirstOrNull()
                            if (existing == null) {
                                db.insert(PlaylistSongMap(playlistId = id, songId = songId, position = index))
                            } else if (existing.position != index) {
                                db.update(existing.copy(position = index))
                            }
                        }
                        remaining.values.forEach { rows -> rows.forEach { db.delete(it) } }
                        db.update(playlist.copy(name = name, lastUpdateTime = LocalDateTime.now()))
                    }
                })
                val result = access.handle(request)
                // Roll back if the user withdrew a permission while Room was busy.
                if (!enabled() || prefs.all != before) throw SecurityException()
                result
            }
        } catch (_: SecurityException) {
            Denied
        } catch (_: StackOverflowError) {
            // Android JSON can recurse on deeply nested untrusted input.
            """{"error":"invalid"}"""
        } catch (_: JSONException) {
            """{"error":"invalid"}"""
        } catch (_: Exception) {
            """{"error":"unavailable"}"""
        }
    }

    private companion object {
        const val Denied = """{"error":"denied"}"""
    }
}
