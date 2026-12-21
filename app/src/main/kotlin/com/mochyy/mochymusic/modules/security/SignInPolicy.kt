// validates every browser sign-in contract before a module's origin, session or cookie is used
package com.mochyy.mochymusic.modules.security

import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.module.SignInSpec
import java.net.URI

// domains belonging to mochy's own logins that an untrusted third-party module can't hijack via shared webview cookies
private val ProtectedSignInHosts = setOf(
    "google.com", "youtube.com", "googleapis.com", "discord.com", "discordapp.com",
    "spotify.com", "apple.com", "tidal.com", "dropbox.com", "onedrive.live.com", "live.com", "microsoftonline.com",
    "last.fm", "libre.fm", "listenbrainz.org", "musicbrainz.org", "feed.mochy.fun", "mochy-module-feed.mochyy.workers.dev",
)

/** who is allowed to use a sign-in contract: Mochy-signed legacy modules keep the old policy until they move to a consented pack */
sealed interface SignInAuthority {
    data object Legacy : SignInAuthority
    data class CommunityPack(
        val packId: String,
        val signerSha256: String?,
        val hosts: Set<String>,
    ) : SignInAuthority
}

data class AuthorizedSignIn(
    val spec: SignInSpec,
    val authority: SignInAuthority,
    val trusted: Boolean,
    /** exact reserved hosts captured with this authorization, never re-read from a later snapshot */
    val reservedHosts: Set<String> = emptySet(),
)

/** binds a sign-in surface to the exact live module instance and a fresh authorization from current approval */
data class LiveSignInBinding(
    val module: MochyModule,
    val authorization: AuthorizedSignIn,
)

internal fun bindLiveSignIn(
    expected: MochyModule,
    expectedSpec: SignInSpec?,
    live: MochyModule?,
    authorize: (MochyModule) -> AuthorizedSignIn?,
): LiveSignInBinding? {
    val current = live ?: return null
    if (current !== expected) return null
    val expectedSignIn = expectedSpec ?: expected.signIn ?: return null
    val authorized = authorize(current) ?: return null
    if (current.signIn != expectedSignIn || authorized.spec != expectedSignIn) return null
    return LiveSignInBinding(current, authorized)
}

data class SignInGrant(
    val packId: String,
    val signer: String,
    val hosts: Set<String>,
)

internal fun protectedSignInHosts(): Set<String> = ProtectedSignInHosts

internal fun normalizeSignInHost(raw: String): String =
    raw.trim().lowercase().trimEnd('.').removePrefix("*.").removePrefix(".")

internal fun signInOriginHost(raw: String): String? =
    runCatching { URI(raw.trim()).host?.lowercase()?.trimEnd('.') }.getOrNull()?.takeIf { it.isNotBlank() }

private fun normalizeDomains(domains: Set<String>): Set<String> =
    domains.map(::normalizeSignInHost).filter { it.isNotEmpty() }.toSet()

// exact host only: an approved host never implies its subdomains or siblings
private fun hostIsGranted(host: String, domain: String): Boolean = host == normalizeSignInHost(domain)

private fun hostsOverlap(first: String, second: String): Boolean =
    first == second || first.endsWith(".$second") || second.endsWith(".$first")

internal fun isAllowedSignInUrl(url: String, trusted: Boolean): Boolean {
    if (!url.startsWith("https://", ignoreCase = true)) return false
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    if (uri.port == 0) return false
    if (!trusted && uri.port != -1 && uri.port != 443) return false
    if (!ModuleUrlGuard.isSafeRemoteUrl(url)) return false
    if (trusted) return true
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    return ProtectedSignInHosts.none { blocked -> host == blocked || host.endsWith(".$blocked") }
}

/** scheme://host[:port] for a URL, or null when it isn't a clean https URL */
internal fun signInOriginKey(raw: String): String? {
    val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "https") return null
    if (!uri.rawUserInfo.isNullOrEmpty()) return null
    // community sign-in only uses default HTTPS (443); alternate HTTPS ports would bypass host-only grants
    if (uri.port != -1 && uri.port != 443) return null
    val host = uri.host?.lowercase()?.trimEnd('.')?.takeIf { it.isNotBlank() } ?: return null
    return "https://$host"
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
 * [requireDeclaredHosts] requires every declared host to appear exactly in [allowedDomains]; legacy Mochy-signed
 * standalone modules keep the old protected-host-only policy and skip that pack-domain restriction.
 */
internal fun validateSignInSpec(
    spec: SignInSpec,
    trusted: Boolean,
    allowedDomains: Set<String> = emptySet(),
    reservedHosts: Set<String> = emptySet(),
    requireDeclaredHosts: Boolean = true,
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
        val hosts = declared.mapNotNull(::signInOriginHost)
        if (hosts.size != declared.size) return null
        if (requireDeclaredHosts) {
            val allowed = normalizeDomains(allowedDomains)
            if (allowed.isEmpty()) return null
            if (hosts.any { host -> allowed.none { hostIsGranted(host, it) } }) return null
        }
        val reserved = normalizeDomains(reservedHosts)
        if (hosts.any { host -> reserved.any { blocked -> hostsOverlap(host, blocked) } }) return null
    }
    return spec
}

internal fun validateSignInForAuthority(
    spec: SignInSpec,
    trusted: Boolean,
    authority: SignInAuthority,
    reservedHosts: Set<String> = emptySet(),
): SignInSpec? = when {
    trusted -> validateSignInSpec(spec, trusted = true)
    authority is SignInAuthority.CommunityPack ->
        validateSignInSpec(spec, trusted = false, allowedDomains = authority.hosts, reservedHosts = reservedHosts, requireDeclaredHosts = true)
    else -> validateSignInSpec(spec, trusted = false, requireDeclaredHosts = false)
}

/** every exact host a validated sign-in may touch; no host implies another */
internal fun signInRequiredHosts(spec: SignInSpec): Set<String> = buildSet {
    (spec.origins + spec.sessionOrigins + spec.cookieOrigins).forEach { origin ->
        signInOriginHost(origin)?.let(::add)
    }
}

/** consent is bound to the exact pack, signer key and exact host set granted at install; any change fails closed */
internal fun signInGrantMatches(
    grant: SignInGrant?,
    authority: SignInAuthority.CommunityPack,
    spec: SignInSpec,
): Boolean {
    grant ?: return false
    val signer = authority.signerSha256?.trim().orEmpty()
    if (signer.isEmpty() || authority.packId.isBlank()) return false
    if (grant.packId != authority.packId || grant.signer != signer) return false
    val grantedHosts = normalizeDomains(authority.hosts)
    if (grantedHosts.isEmpty() || grant.hosts != grantedHosts) return false
    val required = signInRequiredHosts(spec)
    return required.isNotEmpty() && required.all { it in grantedHosts }
}

internal fun authorizeSignIn(
    spec: SignInSpec?,
    trusted: Boolean,
    authority: SignInAuthority,
    approval: SignInGrant?,
    reservedHosts: Set<String> = emptySet(),
): AuthorizedSignIn? {
    spec ?: return null
    val validated = validateSignInForAuthority(spec, trusted, authority, reservedHosts) ?: return null
    if (!trusted && authority is SignInAuthority.CommunityPack && !signInGrantMatches(approval, authority, validated)) return null
    return AuthorizedSignIn(
        validated,
        authority,
        trusted,
        java.util.Collections.unmodifiableSet(LinkedHashSet(reservedHosts)),
    )
}

/** only cookie origins from a fully validated, explicitly consented untrusted sign-in may be read from the shared WebView */
internal fun validatedCookieOrigins(
    spec: SignInSpec,
    trusted: Boolean,
    allowedDomains: Set<String> = emptySet(),
    reservedHosts: Set<String> = emptySet(),
    consented: Boolean,
    requireDeclaredHosts: Boolean = true,
): List<String>? {
    if (!trusted && !consented) return null
    return validateSignInSpec(spec, trusted, allowedDomains, reservedHosts, requireDeclaredHosts)?.cookieOrigins
}
