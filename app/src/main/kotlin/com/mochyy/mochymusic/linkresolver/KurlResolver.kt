// KurlResolver.kt

package com.mochyy.mochymusic.linkresolver

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Talks to a Kurl API (https://github.com/johnshields/kurl, MIT): `POST {base}/api/kurl` with
 * `{url, target_platform}`. Works with the public instance or a self-hosted Cloudflare Worker.
 */
class KurlResolver(
    override val name: String,
    endpoint: String,
    private val http: HttpTransport,
) : LinkResolver {
    private val kurlUrl = kurlUrl(endpoint)

    override suspend fun resolve(sourceUrl: String, target: StreamingPlatform): ResolvedLink {
        val body = buildJsonObject {
            put("url", sourceUrl)
            put("target_platform", target.id)
        }.toString()
        val response = http.call(
            HttpRequest(
                method = "POST",
                url = kurlUrl,
                body = body,
                headers = mapOf("Accept" to "application/json"),
            ),
        )
        val json = parseObject(response.body)
        if (response.code == 404) {
            throw ResolveException(ResolveException.Kind.NOT_FOUND, json?.str("message") ?: "Track not found")
        }
        if (response.code !in 200..299) {
            throw ResolveException(ResolveException.Kind.HTTP, "Kurl answered with HTTP ${response.code}")
        }
        if (json == null) throw ResolveException(ResolveException.Kind.INVALID_RESPONSE, "Kurl returned invalid JSON")
        if (json.str("status") != "success") {
            throw ResolveException(ResolveException.Kind.NOT_FOUND, json.str("message") ?: "No match found")
        }
        val data = runCatching { json["data"]?.jsonObject }.getOrNull()
            ?: throw ResolveException(ResolveException.Kind.INVALID_RESPONSE, "Kurl returned no track data")
        val url = data.str("resolved_url")
        if (url == null || !isSafeLink(url)) {
            throw ResolveException(ResolveException.Kind.INVALID_RESPONSE, "Kurl returned an unusable link")
        }
        val via = data.str("via")
        return ResolvedLink(
            platform = target,
            url = url,
            title = data.str("title"),
            artist = data.str("artist"),
            exact = via != "search",
            via = via,
            resolver = name,
        )
    }

    companion object {
        const val PUBLIC_ENDPOINT = "https://kurl-api.fromlost.com"
        private const val PATH = "/api/kurl"

        /** Turns what a user pastes (a base URL or the full /api/kurl URL) into the request URL, or null if unusable. */
        fun normalizeEndpoint(raw: String): String? {
            val trimmed = raw.trim().trimEnd('/')
            if (!trimmed.startsWith("https://", ignoreCase = true)) return null
            val host = runCatching { java.net.URI(trimmed).host }.getOrNull()
            if (host.isNullOrBlank()) return null
            return if (trimmed.endsWith(PATH)) trimmed.removeSuffix(PATH) else trimmed
        }

        private fun kurlUrl(endpoint: String): String =
            (normalizeEndpoint(endpoint) ?: throw IllegalArgumentException("Invalid Kurl endpoint")) + PATH
    }
}

internal val lenientJson = Json { ignoreUnknownKeys = true }

internal fun parseObject(text: String): JsonObject? =
    runCatching { lenientJson.parseToJsonElement(text).jsonObject }.getOrNull()

internal fun JsonObject.str(key: String): String? =
    runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()
        ?.takeIf { it.isNotBlank() && it != "null" }
