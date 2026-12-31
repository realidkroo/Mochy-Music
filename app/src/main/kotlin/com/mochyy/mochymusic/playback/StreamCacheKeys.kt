package com.mochyy.mochymusic.playback

// a dash stream's init and media segments don't carry the song's cache key since media3 keys each segment request by the segment's own resolved url, such a key is an already resolved address and not a song id and must never be looked up on youtube, and youtube song ids, module keys and linked phone keys never start with a url scheme
internal fun isResolvedUrlCacheKey(key: String): Boolean =
    key.startsWith("https://", ignoreCase = true) ||
        key.startsWith("http://", ignoreCase = true) ||
        key.startsWith("data:", ignoreCase = true)

// An open-ended request needs a known end. Treating the first cached chunk as
// the whole file leaves the next cache miss with a bare song id instead of a URL.
internal inline fun requiredCachedBytes(position: Long, requested: Long, total: () -> Long?): Long? =
    if (requested >= 0L) requested else total()?.takeIf { it > position }?.minus(position)
