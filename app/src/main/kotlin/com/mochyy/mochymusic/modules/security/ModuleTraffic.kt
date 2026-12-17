package com.mochyy.mochymusic.modules.security

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

internal object ModuleTraffic {
    private val grants = ConcurrentHashMap<String, Set<String>>()
    private val history = LinkedHashMap<String, List<String>>()
    private val deadlines = LinkedHashMap<Pair<String, String>, Long>()

    fun domains(names: List<String>): Set<String> = names.take(64).mapNotNull { name ->
        val host = name.trim().lowercase()
        "https://$host".toHttpUrlOrNull()?.host?.takeIf { it == host && '*' !in it }
    }.toSet()

    fun restrict(id: String, hosts: Set<String>) {
        grants[id] = hosts
    }

    fun restricted(id: String) = id in grants.keys || id.startsWith("web.")

    fun permits(id: String, url: HttpUrl): Boolean =
        (grants[id]?.contains(url.host) ?: !id.startsWith("web.")) && !SecretGuard.containsSecret(url.toString()) &&
            ModuleUrlGuard.isSafeRemoteUrl(url.toString(), reach = ModuleNetworkAccess.reachOf(id))

    @Synchronized fun recent(id: String): List<String> = history[id].orEmpty()

    @Synchronized fun cooling(id: String, host: String): Boolean {
        val key = id to host
        val until = deadlines[key] ?: return false
        if (until > System.currentTimeMillis()) return true
        deadlines.remove(key)
        return false
    }

    @Synchronized fun record(id: String, host: String, code: Int, retry: String? = null) {
        val entry = "$host  ·  $code"
        val previous = history[id].orEmpty()
        if (previous.firstOrNull() != entry) history[id] = listOf(entry) + previous.take(7)
        if (history.size > 128) history.remove(history.keys.first())
        if (code != 429) return
        val now = System.currentTimeMillis()
        val delay = retry?.trim()?.toLongOrNull()?.coerceIn(1, 86400)?.times(1000)
            ?: runCatching { ZonedDateTime.parse(retry, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - now }.getOrDefault(60000L)
        val key = id to host
        deadlines[key] = maxOf(deadlines[key] ?: 0L, now + delay.coerceIn(1000L, 86400000L))
        if (deadlines.size > 256) deadlines.remove(deadlines.keys.first())
    }
}
