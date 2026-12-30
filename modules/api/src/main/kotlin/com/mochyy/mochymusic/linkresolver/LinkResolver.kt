// LinkResolver.kt

package com.mochyy.mochymusic.linkresolver

/** Supported streaming destinations. [id] is the stable provider identifier used by preferences and tests. */
enum class StreamingPlatform(val id: String, val label: String) {
    SPOTIFY("spotify", "Spotify"),
    APPLE_MUSIC("appleMusic", "Apple Music"),
    YOUTUBE_MUSIC("youtubeMusic", "YouTube Music"),
    YOUTUBE("youtube", "YouTube"),
    SOUNDCLOUD("soundcloud", "SoundCloud"),
    AMAZON_MUSIC("amazonMusic", "Amazon Music"),
    TIDAL("tidal", "Tidal"),
    DEEZER("deezer", "Deezer"),
    PANDORA("pandora", "Pandora"),
}

/**
 * One destination link. [exact] means Mochy verified the recording itself. [reported] is a direct track link
 * from an external resolver that Mochy could not verify on its own, so the UI labels it. When both are false
 * the resolver could only hand back a search page, so the session keeps looking and returns it as a last resort.
 */
data class ResolvedLink(
    val platform: StreamingPlatform,
    val url: String,
    val title: String?,
    val artist: String?,
    val exact: Boolean,
    val via: String?,
    val resolver: String,
    val reported: Boolean = false,
)

class ResolveException(val kind: Kind, message: String, cause: Throwable? = null) : Exception(message, cause) {
    enum class Kind { NETWORK, TIMEOUT, HTTP, INVALID_RESPONSE, NOT_FOUND }
}

/** A service that turns a track link into a link on another platform. Implementations throw [ResolveException]. */
interface LinkResolver {
    val name: String

    suspend fun resolve(sourceUrl: String, target: StreamingPlatform): ResolvedLink

    /** Same, with what Mochy already knows about the song. Resolvers that can use it override this. */
    suspend fun resolve(sourceUrl: String, target: StreamingPlatform, hint: SourceHint?): ResolvedLink =
        resolve(sourceUrl, target)
}

// only https links are accepted from a resolver, so a custom endpoint can't hand back intent: or javascript: URLs
fun isSafeLink(url: String): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    val host = runCatching { java.net.URI(url).host }.getOrNull()
    return !host.isNullOrBlank()
}
