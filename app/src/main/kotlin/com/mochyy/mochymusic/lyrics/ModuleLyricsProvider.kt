// a lyrics module as one of mochy's lyrics sources, the module registry only hands these out while the module is on

package com.mochyy.mochymusic.lyrics

import android.content.Context
import com.mochyy.mochymusic.module.LyricsModule
import com.mochyy.mochymusic.module.TrackQuery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ModuleLyricsProvider(private val module: LyricsModule) : LyricsProvider {
    override val name = "module:${module.info.id}"

    val displayName: String get() = module.info.name

    override fun isEnabled(context: Context): Boolean = true

    override suspend fun getLyrics(
        id: String,
        title: String,
        artist: String,
        duration: Int,
        album: String?,
    ): Result<String> = runCatching {
        val navId = if (com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(id) != null) id else null
        val query = TrackQuery(title, listOf(artist), album, duration.takeIf { it > 0 }?.times(1000L), videoId = navId)
        withContext(Dispatchers.IO) { module.lyrics(query) } ?: error("${module.info.name} has no lyrics for $title")
    }
}
