// validates every browser sign-in contract before a module's origin, session or cookie is used
package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.SignInSpec
import java.net.URI

// domains belonging to mochy's own logins that an untrusted third-party module can't hijack via shared webview cookies
private val ProtectedSignInHosts = setOf(
    "google.com", "youtube.com", "googleapis.com", "discord.com", "discordapp.com",
    "spotify.com", "apple.com", "tidal.com", "dropbox.com", "onedrive.live.com", "live.com", "microsoftonline.com",
    "last.fm", "libre.fm", "listenbrainz.org", "musicbrainz.org", "feed.mochy.fun", "mochy-module-feed.mochyy.workers.dev",
)

internal fun protectedSignInHosts(): Set<String> = ProtectedSignInHosts

internal fun signInOriginHost(raw: String): String? =
    runCatching { URI(raw.trim()).host?.lowercase()?.trimEnd('.') }.getOrNull()?.takeIf { it.isNotBlank() }

private fun normalizeDomain(raw: String): String =
    raw.trim().lowercase().trimEnd('.').removePrefix("*.").removePrefix(".")

private fun hostMatchesDomain(host: String, domain: String): Boolean {
    val clean = normalizeDomain(domain)
    return clean.isNotEmpty() && (host == clean || host.endsWith(".$clean"))
}

private fun normalizeDomains(domains: Set<String>): Set<String> =
    domains.map(::normalizeDomain).filter { it.isNotEmpty() }.toSet()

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
internal fun validateSignInSpec(
    spec: SignInSpec,
    trusted: Boolean,
    allowedDomains: Set<String> = emptySet(),
    reservedHosts: Set<String> = emptySet(),
): SignInSpec? {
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
    if (!trusted) {
        val allowed = normalizeDomains(allowedDomains)
        if (allowed.isEmpty()) return null
        val hosts = declared.mapNotNull(::signInOriginHost)
        if (hosts.size != declared.size) return null
        if (hosts.any { host -> allowed.none { hostMatchesDomain(host, it) } }) return null
        val reserved = normalizeDomains(reservedHosts)
        if (hosts.any { host ->
                reserved.any { blocked -> hostMatchesDomain(host, blocked) || hostMatchesDomain(blocked, host) }
            }) return null
    }
    return spec
}

/** only cookie origins from a fully validated, explicitly consented untrusted sign-in may be read from the shared WebView */
internal fun validatedCookieOrigins(
    spec: SignInSpec,
    trusted: Boolean,
    allowedDomains: Set<String> = emptySet(),
    reservedHosts: Set<String> = emptySet(),
    consented: Boolean,
): List<String>? {
    if (!trusted && !consented) return null
    return validateSignInSpec(spec, trusted, allowedDomains, reservedHosts)?.cookieOrigins
}

/** canonical set of origins the person must approve before an untrusted module's sign-in browser opens */
internal fun signInConsentKey(origins: List<String>): Set<String> =
    origins.mapNotNull(::signInOriginKey).toSet()

internal fun signInConsentMatches(approved: Set<String>?, origins: List<String>): Boolean {
    val wanted = signInConsentKey(origins)
    val stored = approved?.mapNotNull(::signInOriginKey)?.toSet()
    return wanted.isNotEmpty() && stored == wanted
}
