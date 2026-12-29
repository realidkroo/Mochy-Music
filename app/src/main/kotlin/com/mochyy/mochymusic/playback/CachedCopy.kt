package com.mochyy.mochymusic.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

// what a module's lossless copy in the song cache is, kept in the cache right beside it so it goes when the copy goes: enough to play it again without asking the module, its link left out as that stops working anyway
@UnstableApi
@Serializable
internal data class CachedCopy(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val sourceLabel: String,
    val qualityLabel: String,
    val codec: String?,
    val sampleRateHz: Int?,
    /** the quality picked for its module when it was saved */
    val quality: String?,
) {
    fun stream() = SourceStream(
        // never asked for while the copy is whole; if some of it goes mid-song, this can't load and the next provider takes over
        url = "https://cached.invalid/",
        format = StreamFormat.Progressive,
        sourceLabel = sourceLabel,
        qualityLabel = qualityLabel,
        matched = MatchedTrack(id, title, artist, album, durationMs, 1f),
        codec = codec,
        sampleRateHz = sampleRateHz,
    )

    fun save(cache: Cache, key: String) {
        val text = json.encodeToString(serializer(), this)
        if (cache.getContentMetadata(key).get(MetadataName, null as String?) == text) return
        cache.applyContentMetadataMutations(key, ContentMetadataMutations().set(MetadataName, text))
    }

    companion object {
        private const val MetadataName = "mochy_copy"
        private val json = Json { ignoreUnknownKeys = true }

        /** null for a stream that isn't kept in the cache as one file, or isn't lossless */
        fun of(stream: SourceStream, quality: String?): CachedCopy? {
            if (stream.format != StreamFormat.Progressive || stream.drm != null) return null
            if (QualityAutoUpgrade.codecOf(stream) !in setOf("FLAC", "ALAC", "WAV", "PCM")) return null
            val song = stream.matched
            return CachedCopy(song.id, song.title, song.artist, song.album, song.durationMs, stream.sourceLabel, stream.qualityLabel, stream.codec, stream.sampleRateHz, quality)
        }

        fun read(cache: Cache, key: String): CachedCopy? = runCatching {
            cache.getContentMetadata(key).get(MetadataName, null as String?)?.let { json.decodeFromString(serializer(), it) }
        }.getOrNull()

        /** the parts of a file the cache doesn't have, each as where it starts and how long it is; null when its size isn't known */
        fun missing(cache: Cache, key: String): List<Pair<Long, Long>>? {
            val size = ContentMetadata.getContentLength(cache.getContentMetadata(key)).takeIf { it > 0L } ?: return null
            val gaps = ArrayList<Pair<Long, Long>>()
            var at = 0L
            while (at < size) {
                val length = cache.getCachedLength(key, at, size - at)
                if (length == 0L) return null
                if (length < 0L) gaps += at to -length
                at += abs(length)
            }
            return gaps
        }

        /** marks a copy as just used, or the full cache could drop the end of an old one while its start plays */
        fun touch(cache: Cache, key: String) {
            for (span in cache.getCachedSpans(key).toList()) {
                val held = cache.startReadWriteNonBlocking(key, span.position, span.length) ?: continue
                if (held.isHoleSpan) cache.releaseHoleSpan(held)
            }
        }
    }
}
