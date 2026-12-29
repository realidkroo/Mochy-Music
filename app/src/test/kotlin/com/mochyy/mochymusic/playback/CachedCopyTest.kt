package com.mochyy.mochymusic.playback

import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.DefaultContentMetadata
import com.mochyy.mochymusic.module.MatchedTrack
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.reflect.Proxy

class CachedCopyTest {
    private var metadata = DefaultContentMetadata.EMPTY
    // which of the file's bytes are there
    private var there = BooleanArray(0)

    private val cache = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Cache::class.java)) { _, method, args ->
        when (method.name) {
            "getContentMetadata" -> metadata
            "applyContentMetadataMutations" -> {
                metadata = metadata.copyWithMutationsApplied(args[1] as ContentMetadataMutations)
                null
            }
            "getCachedLength" -> {
                val at = (args[1] as Long).toInt()
                val end = at + (args[2] as Long).toInt()
                var to = at
                while (to < end && there[to] == there[at]) to++
                (to - at).toLong() * if (there[at]) 1 else -1
            }
            else -> error(method.name)
        }
    } as Cache

    private fun stream(codec: String?, format: StreamFormat = StreamFormat.Progressive) = SourceStream(
        url = "https://example.com/song?token=1", format = format, sourceLabel = "Source", qualityLabel = "CD",
        matched = MatchedTrack("7", "Cicada", "Good Kid", null, 200_000, 0.9f), codec = codec, sampleRateHz = 44_100,
    )

    @Test
    fun aSavedCopyComesBackWithoutItsLink() {
        CachedCopy.of(stream("FLAC"), "lossless")!!.save(cache, "key")
        val copy = CachedCopy.read(cache, "key")!!
        assertEquals("lossless", copy.quality)
        val back = copy.stream()
        // what its cache key is made of
        assertEquals(listOf("7", "FLAC", 44_100, "CD"), listOf(back.matched.id, back.codec, back.sampleRateHz, back.qualityLabel))
        assertEquals("https://cached.invalid/", back.url)
    }

    @Test
    fun onlyLosslessCopiesKeptAsOneFileCount() {
        assertNull(CachedCopy.of(stream("AAC"), null))
        assertNull(CachedCopy.of(stream("FLAC", StreamFormat.Hls), null))
        assertNull(CachedCopy.read(cache, "key"))
    }

    @Test
    fun findsWhatIsMissing() {
        there = BooleanArray(100) { it !in 10..29 }
        assertNull(CachedCopy.missing(cache, "key"))
        metadata = metadata.copyWithMutationsApplied(ContentMetadataMutations().also { ContentMetadataMutations.setContentLength(it, 100) })
        assertEquals(listOf(10L to 20L), CachedCopy.missing(cache, "key"))
        there = BooleanArray(100) { true }
        assertEquals(emptyList<Any>(), CachedCopy.missing(cache, "key"))
        assertEquals(100L, ContentMetadata.getContentLength(metadata))
    }
}
