package com.mochyy.mochymusic.modules.web

import android.util.Base64
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.module.TrackMatcher
import com.mochyy.mochymusic.module.TrackQuery

internal data class ProviderRow(
    val track: CatalogTrack,
    val badge: String?,
    val albumId: String?,
    val artistId: String?,
    val explicit: Boolean,
)

internal object ProviderCatalog {
    private const val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    const val prefix = "mochytrack:"

    fun mediaId(provider: String, id: String) = "$prefix$provider:" + Base64.encodeToString(id.toByteArray(), flags)

    fun parse(mediaId: String): Pair<String, String>? {
        if (!mediaId.startsWith(prefix)) return null
        val parts = mediaId.split(':', limit = 3)
        if (parts.size != 3 || parts[1].isBlank()) return null
        return runCatching { parts[1] to Base64.decode(parts[2], flags).decodeToString() }.getOrNull()
    }

    // load the transliterator only after the native spelling missed
    fun variants(track: TrackQuery): Sequence<Pair<String, TrackQuery>> = sequence {
        val title = TrackMatcher.core(track.title).ifBlank { track.title }
        val artist = track.artists.firstOrNull().orEmpty()
        val full = "$artist $title".trim()
        yield(full to track)
        if (title != full) yield(title to track)
        if (android.os.Build.VERSION.SDK_INT >= 29 && full.any { it.code > 127 }) {
            val latin = runCatching {
                val converter = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII")
                track.copy(title = converter.transliterate(track.title), artists = track.artists.map { converter.transliterate(it) })
            }.getOrNull() ?: return@sequence
            val query = "${latin.artists.firstOrNull().orEmpty()} ${TrackMatcher.core(latin.title)}".trim()
            if (query != full && query != title && query.isNotEmpty()) yield(query to latin)
        }
    }
}
