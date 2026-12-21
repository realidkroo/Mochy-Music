// validates every browser sign-in contract before a module's origin, session or cookie is used
package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.SignInSpec
import java.net.URI

// domains belonging to mochy's own logins that an untrusted third-party module can't hijack via shared webview cookies
private val ProtectedSignInHosts = setOf(
    "google.com", "youtube.com", "googleapis.com", "discord.com", "discordapp.com",
    "spotify.com", "apple.com", "dropbox.com", "onedrive.live.com", "live.com", "microsoftonline.com",
    "last.fm", "libre.fm", "listenbrainz.org", "musicbrainz.org", "feed.mochy.fun", "mochy-module-feed.mochyy.workers.dev",
)

internal fun isAllowedSignInUrl(url: String, trusted: Boolean): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    if (!ModuleUrlGuard.isSafeRemoteUrl(url)) return false
    if (trusted) return true
    val host = runCatching { URI(url).host?.lowercase()?.trimEnd('.') }.getOrNull() ?: return false
    return ProtectedSignInHosts.none { blocked -> host == blocked || host.endsWith(".$blocked") }
}

/** scheme://host[:port] for a URL, or null when it isn't a clean https URL */
internal fun signInOriginKey(raw: String): String? {
    val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "https") return null
    if (!uri.rawUserInfo.isNullOrEmpty()) return null
    val host = uri.host?.lowercase()?.trimEnd('.')?.takeIf { it.isNotBlank() } ?: return null
    val port = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
    return "https://$host$port"
}

private fun isOriginOnly(raw: String): Boolean {
    val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
    val path = uri.path.orEmpty()
    return (path.isEmpty() || path == "/") && uri.query == null && uri.fragment == null
}

/**
 * Returns [spec] only when every URL and origin is https and safe, the sign-in starts inside its declared origins,
 * session origins stay inside those same declared origins, and cookie origins are both declared and allowed.
 * [trusted] is only for Mochy's own Apple Music/Spotify specs, which may pass through the protected login hosts.
 */
internal fun validateSignInSpec(spec: SignInSpec, trusted: Boolean): SignInSpec? {
    if (!isAllowedSignInUrl(spec.startUrl, trusted)) return null
    val startOrigin = signInOriginKey(spec.startUrl) ?: return null
    if (spec.origins.isEmpty() || spec.origins.any { !isOriginOnly(it) || !isAllowedSignInUrl(it, trusted) }) return null
    val declared = spec.origins.mapNotNull(::signInOriginKey).toSet()
    if (declared.size != spec.origins.size || startOrigin !in declared) return null
    if (spec.sessionOrigins.isEmpty() || spec.sessionOrigins.any {
            !isOriginOnly(it) || !isAllowedSignInUrl(it, trusted) || signInOriginKey(it) !in declared
        }) return null
    if (spec.cookieOrigins.any {
            !isOriginOnly(it) || !isAllowedSignInUrl(it, trusted) || signInOriginKey(it) !in declared
        }) return null
    return spec
}
