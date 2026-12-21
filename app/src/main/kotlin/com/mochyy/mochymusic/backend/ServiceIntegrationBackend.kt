// host gateway for separate .mochypck and built-in ServiceIntegrationModule instances (Spotify, Apple Music, etc.)

package com.mochyy.mochymusic.backend

import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationCategory
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.module.IntegrationTopStats
import com.mochyy.mochymusic.module.IntegrationTrack
import android.content.Context
import com.mochyy.mochymusic.module.ResolvedLinkResult
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.modules.security.AuthorizedSignIn
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import com.mochyy.mochymusic.modules.security.SignInAuthority
import com.mochyy.mochymusic.modules.security.SignInConsent
import com.mochyy.mochymusic.modules.security.protectedSignInHosts
import com.mochyy.mochymusic.modules.security.signInOriginHost
import com.mochyy.mochymusic.modules.security.validateSignInForAuthority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** tracks loaded ServiceIntegrationModule instances and routes search, recommendations, link matching & memory trimming */
object ServiceIntegrationBackend {

    private val byId = ConcurrentHashMap<String, ServiceIntegrationModule>()
    private val icons = ConcurrentHashMap<String, String>()
    private val domainsById = ConcurrentHashMap<String, Set<String>>()
    private val authoritiesById = ConcurrentHashMap<String, SignInAuthority>()

    private val _modules = MutableStateFlow<List<ServiceIntegrationModule>>(emptyList())
    val modules: StateFlow<List<ServiceIntegrationModule>> = _modules.asStateFlow()

    /** monotonically incremented whenever packs load or a service signs in/out, so Home & Search react live */
    private val _stateVersion = MutableStateFlow(0)
    val stateVersion: StateFlow<Int> = _stateVersion.asStateFlow()

    fun setModules(
        list: List<ServiceIntegrationModule>,
        moduleIcons: Map<String, String?> = emptyMap(),
        moduleDomains: Map<String, Set<String>> = emptyMap(),
        moduleAuthorities: Map<String, SignInAuthority> = emptyMap(),
    ) {
        byId.clear()
        icons.clear()
        domainsById.clear()
        authoritiesById.clear()
        list.forEach { byId[it.serviceId] = it }
        moduleIcons.forEach { (id, art) ->
            art?.trim()?.takeIf { it.isNotEmpty() }?.let { icons[id] = it }
        }
        moduleDomains.forEach { (id, hosts) ->
            domainsById[id] = hosts.map { it.trim().lowercase().trimEnd('.') }.filter { it.isNotEmpty() }.toSet()
        }
        authoritiesById.putAll(moduleAuthorities)
        _modules.value = list
        _stateVersion.value++
    }

    fun signInDomainsOf(serviceId: String): Set<String> = domainsById[serviceId].orEmpty()

    fun signInReservedHosts(serviceId: String): Set<String> = buildSet {
        addAll(protectedSignInHosts())
        domainsById.filterKeys { it != serviceId }.values.forEach(::addAll)
        _modules.value.filter { it.serviceId != serviceId }.forEach { mod ->
            mod.signIn?.origins.orEmpty().forEach { origin ->
                signInOriginHost(origin)?.let(::add)
            }
        }
    }

    private fun authorityOf(serviceId: String): SignInAuthority =
        authoritiesById[serviceId] ?: if (domainsById[serviceId].isNullOrEmpty()) {
            SignInAuthority.Legacy
        } else {
            SignInAuthority.CommunityPack(packId = "", signerSha256 = null, hosts = domainsById[serviceId].orEmpty())
        }

    fun validateSignIn(serviceId: String, spec: SignInSpec, trusted: Boolean = false): SignInSpec? {
        val authority = authorityOf(serviceId)
        val reserved = if (authority is SignInAuthority.CommunityPack) signInReservedHosts(serviceId) else emptySet()
        return validateSignInForAuthority(spec, trusted, authority, reserved)
    }

    fun validateSignIn(module: ServiceIntegrationModule, trusted: Boolean = false): SignInSpec? =
        validateSignIn(module.serviceId, module.signIn ?: return null, trusted)

    fun authorizeSignIn(context: Context, serviceId: String, spec: SignInSpec?, trusted: Boolean = false): AuthorizedSignIn? {
        val authority = authorityOf(serviceId)
        val reserved = if (authority is SignInAuthority.CommunityPack) signInReservedHosts(serviceId) else emptySet()
        return SignInConsent.authorize(context, serviceId, spec, trusted, authority, reserved)
    }

    fun authorizeSignIn(context: Context, module: ServiceIntegrationModule, trusted: Boolean = false): AuthorizedSignIn? =
        authorizeSignIn(context, module.serviceId, module.signIn, trusted)

    /** pure authorization check used by tests without an Android context */
    internal fun authorizationFor(
        serviceId: String,
        spec: SignInSpec?,
        trusted: Boolean,
        approval: com.mochyy.mochymusic.modules.security.SignInGrant?,
    ): AuthorizedSignIn? {
        val authority = authorityOf(serviceId)
        val reserved = if (authority is SignInAuthority.CommunityPack) signInReservedHosts(serviceId) else emptySet()
        val validated = spec?.let { validateSignInForAuthority(it, trusted, authority, reserved) } ?: return null
        if (!trusted && authority is SignInAuthority.CommunityPack &&
            !com.mochyy.mochymusic.modules.security.signInGrantMatches(approval, authority, validated)) return null
        return AuthorizedSignIn(validated, authority, trusted)
    }

    /** the icon an installed integration module or its pack brought, for the existing provider surfaces */
    fun iconOf(serviceId: String?): String? = serviceId?.let(icons::get)

    fun notifyAccountChanged() {
        _stateVersion.value++
    }

    fun module(serviceId: String): ServiceIntegrationModule? = byId[serviceId]

    fun all(): List<ServiceIntegrationModule> = _modules.value

    fun isInstalled(serviceId: String): Boolean = byId.containsKey(serviceId)

    fun isSignedIn(serviceId: String): Boolean =
        byId[serviceId]?.accountState() is AccountState.SignedIn

    suspend fun resolveLink(serviceId: String, url: String): ResolvedLinkResult? {
        val module = byId[serviceId] ?: return null
        return runCatching { module.resolveLink(url) }.getOrNull()
    }

    /** asks installed modules whose declared exact host matches this link, in graph order; modules with no hosts are never asked */
    suspend fun resolveLinkByUrl(url: String): Pair<String, ResolvedLinkResult>? {
        val text = url.trim()
        if (!ModuleUrlGuard.isSafeRemoteUrl(text)) return null
        val uri = runCatching { java.net.URI(text) }.getOrNull() ?: return null
        if (uri.rawUserInfo != null) return null
        val host = uri.host?.lowercase()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        for (module in _modules.value) {
            if (IntegrationCapability.LinkResolve !in module.integrationCapabilities) continue
            val hosts = module.linkHosts.map { it.trim().lowercase().trimEnd('.') }.filter { it.isNotEmpty() }.toSet()
            if (host !in hosts) continue
            val resolved = runCatching { module.resolveLink(text) }.getOrNull()?.takeIf { it.tracks.isNotEmpty() } ?: continue
            return module.serviceId to resolved
        }
        return null
    }

    suspend fun search(serviceId: String, query: String, limit: Int = 20): IntegrationSearchResult {
        val module = byId[serviceId] ?: return IntegrationSearchResult()
        return runCatching { module.search(query, limit) }.getOrDefault(IntegrationSearchResult())
    }

    suspend fun personalizedShelves(serviceId: String): List<IntegrationShelf> {
        val module = byId[serviceId] ?: return emptyList()
        return runCatching { module.personalizedShelves() }.getOrDefault(emptyList())
    }

    suspend fun categories(serviceId: String): List<IntegrationCategory> {
        val module = byId[serviceId] ?: return emptyList()
        return runCatching { module.categories() }.getOrDefault(emptyList())
    }

    suspend fun recommendations(
        serviceId: String,
        seedTracks: List<String> = emptyList(),
        seedArtists: List<String> = emptyList(),
        limit: Int = 25,
    ): List<IntegrationTrack> {
        val module = byId[serviceId] ?: return emptyList()
        return runCatching { module.recommendations(seedTracks, seedArtists, limit) }.getOrDefault(emptyList())
    }

    suspend fun topStats(serviceId: String, timeRange: String = "short_term", limit: Int = 25): IntegrationTopStats {
        val module = byId[serviceId] ?: return IntegrationTopStats(timeRange)
        return runCatching { module.topStats(timeRange, limit) }.getOrDefault(IntegrationTopStats(timeRange))
    }

    suspend fun matchTrackLink(
        serviceId: String,
        title: String,
        artists: List<String>,
        album: String? = null,
        durationMs: Long? = null,
        isrc: String? = null,
    ): String? {
        val module = byId[serviceId] ?: return null
        return runCatching { module.matchTrackLink(title, artists, album, durationMs, isrc) }.getOrNull()
    }

    fun trimMemory() {
        _modules.value.forEach { runCatching { it.trimMemory() } }
        ServiceLinkResolver.trimMemory()
    }
}
