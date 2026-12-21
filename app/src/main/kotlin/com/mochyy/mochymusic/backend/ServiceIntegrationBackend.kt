// host gateway for separate .mochypck and built-in ServiceIntegrationModule instances (Spotify, Apple Music, etc.)

package com.mochyy.mochymusic.backend

import android.content.Context
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.IntegrationCapability
import com.mochyy.mochymusic.module.IntegrationCategory
import com.mochyy.mochymusic.module.IntegrationSearchResult
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.module.IntegrationTopStats
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ResolvedLinkResult
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.module.SignInSpec
import com.mochyy.mochymusic.modules.security.AuthorizedSignIn
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import com.mochyy.mochymusic.modules.security.SignInAuthority
import com.mochyy.mochymusic.modules.security.SignInConsent
import com.mochyy.mochymusic.modules.security.SignInGrant
import com.mochyy.mochymusic.modules.security.protectedSignInHosts
import com.mochyy.mochymusic.modules.security.signInGrantMatches
import com.mochyy.mochymusic.modules.security.signInOriginHost
import com.mochyy.mochymusic.modules.security.validateSignInForAuthority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** tracks loaded ServiceIntegrationModule instances and routes search, recommendations, link matching & memory trimming */
object ServiceIntegrationBackend {

    private data class Snapshot(
        val modules: List<ServiceIntegrationModule> = emptyList(),
        val byId: Map<String, ServiceIntegrationModule> = emptyMap(),
        val icons: Map<String, String> = emptyMap(),
        val domainsById: Map<String, Set<String>> = emptyMap(),
        val authoritiesById: Map<String, SignInAuthority> = emptyMap(),
    )

    // one immutable snapshot, swapped atomically after every map is built; readers never see a half-updated registry
    @Volatile
    private var snapshot = Snapshot()

    private val _modules = MutableStateFlow<List<ServiceIntegrationModule>>(emptyList())
    val modules: StateFlow<List<ServiceIntegrationModule>> = _modules.asStateFlow()

    /** monotonically incremented whenever packs load or a service signs in/out, so Home & Search react live */
    private val _stateVersion = MutableStateFlow(0)
    val stateVersion: StateFlow<Int> = _stateVersion.asStateFlow()

    @Synchronized
    fun setModules(
        list: List<ServiceIntegrationModule>,
        moduleIcons: Map<String, String?> = emptyMap(),
        moduleDomains: Map<String, Set<String>> = emptyMap(),
        moduleAuthorities: Map<String, SignInAuthority> = emptyMap(),
    ) {
        val copiedModules = list.toList()
        val copiedIcons = buildMap<String, String> {
            moduleIcons.forEach { (id, art) ->
                art?.trim()?.takeIf { it.isNotEmpty() }?.let { put(id, it) }
            }
        }
        val copiedDomains = moduleDomains.mapValues { (_, hosts) ->
            hosts.map { it.trim().lowercase().trimEnd('.') }.filter { it.isNotEmpty() }.toSet()
        }
        val copiedAuthorities = moduleAuthorities.toMap()
        val next = Snapshot(
            modules = copiedModules,
            byId = copiedModules.associateBy { it.serviceId },
            icons = copiedIcons,
            domainsById = copiedDomains,
            authoritiesById = copiedAuthorities,
        )
        // publish the complete snapshot first; flows observe only fully-resolved modules
        snapshot = next
        _modules.value = next.modules
        _stateVersion.update { it + 1 }
    }

    fun signInDomainsOf(serviceId: String): Set<String> = snapshot.domainsById[serviceId].orEmpty()

    fun signInReservedHosts(serviceId: String): Set<String> = buildSet {
        val current = snapshot
        addAll(protectedSignInHosts())
        current.domainsById.filterKeys { it != serviceId }.values.forEach(::addAll)
        current.modules.filter { it.serviceId != serviceId }.forEach { mod ->
            mod.signIn?.origins.orEmpty().forEach { origin ->
                signInOriginHost(origin)?.let(::add)
            }
        }
    }

    // an unknown/missing authority is denied; never silently promote a module to Mochy's legacy trust
    private fun authorityOf(serviceId: String): SignInAuthority? = snapshot.authoritiesById[serviceId]

    fun validateSignIn(serviceId: String, spec: SignInSpec, trusted: Boolean = false): SignInSpec? {
        val authority = authorityOf(serviceId) ?: return null
        val reserved = if (authority is SignInAuthority.CommunityPack) signInReservedHosts(serviceId) else emptySet()
        return validateSignInForAuthority(spec, trusted, authority, reserved)
    }

    fun validateSignIn(module: ServiceIntegrationModule, trusted: Boolean = false): SignInSpec? =
        validateSignIn(module.serviceId, module.signIn ?: return null, trusted)

    fun authorizeSignIn(context: Context, serviceId: String, spec: SignInSpec?, trusted: Boolean = false): AuthorizedSignIn? {
        val authority = authorityOf(serviceId) ?: return null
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
        approval: SignInGrant?,
    ): AuthorizedSignIn? {
        val authority = authorityOf(serviceId) ?: return null
        val reserved = if (authority is SignInAuthority.CommunityPack) signInReservedHosts(serviceId) else emptySet()
        val validated = spec?.let { validateSignInForAuthority(it, trusted, authority, reserved) } ?: return null
        if (!trusted && authority is SignInAuthority.CommunityPack && !signInGrantMatches(approval, authority, validated)) return null
        return AuthorizedSignIn(validated, authority, trusted)
    }

    /** the icon an installed integration module or its pack brought, for the existing provider surfaces */
    fun iconOf(serviceId: String?): String? = serviceId?.let { snapshot.icons[it] }

    fun notifyAccountChanged() {
        _stateVersion.update { it + 1 }
    }

    fun module(serviceId: String): ServiceIntegrationModule? = snapshot.byId[serviceId]

    fun all(): List<ServiceIntegrationModule> = snapshot.modules

    fun isInstalled(serviceId: String): Boolean = snapshot.byId.containsKey(serviceId)

    fun isSignedIn(serviceId: String): Boolean =
        snapshot.byId[serviceId]?.accountState() is AccountState.SignedIn

    suspend fun resolveLink(serviceId: String, url: String): ResolvedLinkResult? {
        val module = snapshot.byId[serviceId] ?: return null
        return runCatching { module.resolveLink(url) }.getOrNull()
    }

    /** asks installed modules whose declared exact host matches this link, in graph order; modules with no hosts are never asked */
    suspend fun resolveLinkByUrl(url: String): Pair<String, ResolvedLinkResult>? {
        val text = url.trim()
        if (!ModuleUrlGuard.isSafeRemoteUrl(text)) return null
        val uri = runCatching { java.net.URI(text) }.getOrNull() ?: return null
        if (uri.rawUserInfo != null) return null
        val host = uri.host?.lowercase()?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        val current = snapshot
        for (module in current.modules) {
            if (IntegrationCapability.LinkResolve !in module.integrationCapabilities) continue
            val hosts = module.linkHosts.map { it.trim().lowercase().trimEnd('.') }.filter { it.isNotEmpty() }.toSet()
            if (host !in hosts) continue
            val resolved = runCatching { module.resolveLink(text) }.getOrNull()?.takeIf { it.tracks.isNotEmpty() } ?: continue
            return module.serviceId to resolved
        }
        return null
    }

    suspend fun search(serviceId: String, query: String, limit: Int = 20): IntegrationSearchResult {
        val module = snapshot.byId[serviceId] ?: return IntegrationSearchResult()
        return runCatching { module.search(query, limit) }.getOrDefault(IntegrationSearchResult())
    }

    suspend fun personalizedShelves(serviceId: String): List<IntegrationShelf> {
        val module = snapshot.byId[serviceId] ?: return emptyList()
        return runCatching { module.personalizedShelves() }.getOrDefault(emptyList())
    }

    suspend fun categories(serviceId: String): List<IntegrationCategory> {
        val module = snapshot.byId[serviceId] ?: return emptyList()
        return runCatching { module.categories() }.getOrDefault(emptyList())
    }

    suspend fun recommendations(
        serviceId: String,
        seedTracks: List<String> = emptyList(),
        seedArtists: List<String> = emptyList(),
        limit: Int = 25,
    ): List<IntegrationTrack> {
        val module = snapshot.byId[serviceId] ?: return emptyList()
        return runCatching { module.recommendations(seedTracks, seedArtists, limit) }.getOrDefault(emptyList())
    }

    suspend fun topStats(serviceId: String, timeRange: String = "short_term", limit: Int = 25): IntegrationTopStats {
        val module = snapshot.byId[serviceId] ?: return IntegrationTopStats(timeRange)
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
        val module = snapshot.byId[serviceId] ?: return null
        return runCatching { module.matchTrackLink(title, artists, album, durationMs, isrc) }.getOrNull()
    }

    fun trimMemory() {
        snapshot.modules.forEach { runCatching { it.trimMemory() } }
        ServiceLinkResolver.trimMemory()
    }
}
