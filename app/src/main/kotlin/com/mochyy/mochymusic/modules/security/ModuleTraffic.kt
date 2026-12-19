package com.mochyy.mochymusic.modules.security

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

internal object ModuleTraffic {
    private data class Policy(
        val declared: Set<String>,
        val key: String,
        val legacy: Boolean,
        val script: Boolean,
        val denied: Set<String>,
        val extra: Set<String>,
    )
    private val grants = ConcurrentHashMap<String, Policy>()
    private val pending = ConcurrentHashMap<String, Set<String>>()
    private var prefs: android.content.SharedPreferences? = null

    fun initialize(context: android.content.Context) {
        prefs = context.getSharedPreferences("provider_domains", android.content.Context.MODE_PRIVATE)
    }
    private val history = LinkedHashMap<String, List<String>>()
    private val deadlines = LinkedHashMap<Pair<String, String>, Long>()

    fun domains(names: List<String>): Set<String> = names.take(64).mapNotNull { name ->
        val host = name.trim().lowercase()
        "https://$host".toHttpUrlOrNull()?.host?.takeIf { it == host && '*' !in it }
    }.toSet()

    @Synchronized fun restrict(id: String, hosts: Set<String>, owner: String = id, legacy: Boolean = false, script: Boolean = false) {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(owner.toByteArray())
        val key = "$id:" + digest.joinToString("") { "%02x".format(it) }
        val denied = prefs?.getStringSet("deny:$key", null).orEmpty().toSet()
        val extra = if (legacy) prefs?.getStringSet("allow:$key", null).orEmpty().toSet() else emptySet()
        if (grants[id]?.key != key) history.remove(id)
        grants[id] = Policy(hosts, key, legacy, script, denied, extra)
        pending.remove(id)
    }

    @Synchronized fun forget(id: String) {
        val key = grants[id]?.key ?: return
        grants[id] = Policy(emptySet(), key, false, false, emptySet(), emptySet())
        pending.remove(id)
        history.remove(id)
        prefs?.edit()?.remove("deny:$key")?.remove("allow:$key")?.apply()
    }

    fun hosts(id: String): Map<String, Boolean> {
        val policy = grants[id] ?: return emptyMap()
        return (policy.declared + policy.extra + pending[id].orEmpty()).sorted().associateWith {
            (it in policy.declared || it in policy.extra) && it !in policy.denied
        }
    }

    fun policyKey(id: String) = grants[id]?.key

    @Synchronized fun setAllowed(id: String, host: String, allowed: Boolean, expectedKey: String? = policyKey(id)) {
        val current = grants[id] ?: return
        if (current.key != expectedKey) return
        if (host !in current.declared && host !in current.extra && !(current.legacy && host in pending[id].orEmpty())) return
        val extra = if (allowed && host !in current.declared) current.extra + host else current.extra
        val denied = if (allowed) current.denied - host else current.denied + host
        if (extra.size > 64) return
        prefs?.edit()?.putStringSet("deny:${current.key}", denied)?.putStringSet("allow:${current.key}", extra)?.apply()
        grants[id] = current.copy(denied = denied, extra = extra)
    }

    fun restricted(id: String) = id in grants.keys || id.startsWith("web.")

    fun permits(id: String, url: HttpUrl): Boolean {
        val host = url.host
        val policy = grants[id]
        if (policy?.script == true && !UnverifiedCode.active()) return false
        if (SecretGuard.containsSecret(url.toString()) ||
            !ModuleUrlGuard.isSafeRemoteUrl(url.toString(), reach = ModuleNetworkAccess.reachOf(id))) return false
        if (policy == null) return !id.startsWith("web.")
        if (host !in policy.denied && (host in policy.declared || (url.isHttps && host in policy.extra))) return true
        if (policy.legacy && url.isHttps && host !in policy.declared && host !in policy.extra &&
            ModuleUrlGuard.isSafeRemoteUrl(url.toString()) && host.length <= 253) {
            synchronized(this) {
                if (grants[id] === policy) pending[id] = (listOf(host) + pending[id].orEmpty()).distinct().take(8).toSet()
            }
        }
        record(id, host, 403)
        return false
    }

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
