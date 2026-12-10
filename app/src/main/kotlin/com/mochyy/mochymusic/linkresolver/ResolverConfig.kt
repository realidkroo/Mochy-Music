// ResolverConfig.kt

package com.mochyy.mochymusic.linkresolver

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** One entry in the user's resolver list; list order is priority. Every entry is a Kurl-compatible endpoint. */
@Serializable
data class ResolverConfig(
    val id: String,
    val name: String,
    val endpoint: String,
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
)

object ResolverConfigs {
    const val KURL_ID = "kurl"

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    fun defaults(): List<ResolverConfig> =
        listOf(ResolverConfig(KURL_ID, "Kurl", KurlResolver.PUBLIC_ENDPOINT, builtIn = true))

    // blank or corrupt storage falls back to the defaults instead of leaving the feature unusable
    fun decode(stored: String): List<ResolverConfig> {
        if (stored.isBlank()) return defaults()
        val list = runCatching { json.decodeFromString<List<ResolverConfig>>(stored) }.getOrNull()
        return list?.filter { it.id.isNotBlank() && KurlResolver.normalizeEndpoint(it.endpoint) != null }
            ?.takeIf { it.isNotEmpty() }
            ?: defaults()
    }

    fun encode(list: List<ResolverConfig>): String = json.encodeToString(list)

    /** A new custom resolver, or null when [endpoint] isn't a usable https address. */
    fun custom(endpoint: String): ResolverConfig? {
        val normalized = KurlResolver.normalizeEndpoint(endpoint) ?: return null
        val name = runCatching { java.net.URI(normalized).host }.getOrNull() ?: "Custom"
        return ResolverConfig("custom-${UUID.randomUUID()}", name, normalized)
    }

    fun build(config: ResolverConfig, http: HttpTransport): LinkResolver =
        KurlResolver(config.name, config.endpoint, http)
}
