package com.mochyy.mochymusic.playback

/** Library repairs supersede stale queue entries. Never use a remote URI as a device file. */
internal fun localPlaybackUri(saved: String?, queued: String?): String? {
    fun usable(value: String?): String? = when {
        value.isNullOrBlank() -> null
        value.startsWith("/") -> java.io.File(value).toURI().toASCIIString()
        value.startsWith("content://") && value.length > 10 -> value
        value.startsWith("file:/") && value.length > 6 -> value
        else -> null
    }
    return usable(saved) ?: usable(queued)
}
