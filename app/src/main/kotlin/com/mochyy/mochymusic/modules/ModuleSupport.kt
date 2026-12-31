package com.mochyy.mochymusic.modules

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mochyy.mochymusic.module.MochyModule
import com.mochyy.mochymusic.modules.local.LocalModule
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import com.mochyy.mochymusic.modules.web.WebModule
import com.mochyy.mochymusic.modules.web.WebModuleManifest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.WeakHashMap

internal object ModuleSupport {
    private val packed = WeakHashMap<MochyModule, WebModuleManifest.Support>()
    private val shown = stringPreferencesKey("module_reminder_times")
    private fun muted(id: String) = booleanPreferencesKey("module_reminder_off_$id")
    private fun day(id: String) = longPreferencesKey("module_listen_day_$id")
    private fun songs(id: String) = intPreferencesKey("module_listens_$id")

    data class Request(val module: MochyModule, val manual: Boolean, val day: Long)
    val pending = MutableStateFlow<Request?>(null)

    @Synchronized fun register(module: MochyModule, text: String) {
        runCatching { Json { ignoreUnknownKeys = true }.decodeFromString(WebModuleManifest.Support.serializer(), text) }
            .getOrNull()?.let { packed[module] = it }
    }

    @Synchronized fun details(module: MochyModule): WebModuleManifest.Support? {
        val config = when (module) {
            is WebModule -> module.manifest.support
            is LocalModule -> module.manifest.support
            else -> packed[module]
        } ?: return null
        val url = config.url.toHttpUrlOrNull() ?: return null
        if (!url.isHttps || !ModuleUrlGuard.isSafeRemoteUrl(config.url)) return null
        return config.copy(url = url.toString(), afterStreams = config.afterStreams.filter { it > 0 }.distinct().sorted().take(4))
    }

    fun open(module: MochyModule) {
        pending.value = Request(module, true, MonochromeSupport.today())
    }

    suspend fun count(store: DataStore<Preferences>, module: MochyModule) {
        val targets = details(module)?.afterStreams?.takeIf { it.isNotEmpty() } ?: return
        val id = module.info.id
        val today = MonochromeSupport.today()
        var due = false
        store.edit { prefs ->
            if (prefs[muted(id)] == true) return@edit
            val total = if (prefs[day(id)] == today) (prefs[songs(id)] ?: 0) + 1 else 1
            prefs[day(id)] = today
            prefs[songs(id)] = total
            due = total in targets
        }
        if (due) pending.compareAndSet(null, Request(module, false, today))
    }

    suspend fun mute(store: DataStore<Preferences>, id: String) {
        store.edit { it[muted(id)] = true }
    }

    // a single budget across providers prevents multiple modules from stacking prompts
    suspend fun claim(store: DataStore<Preferences>, request: Request): Boolean {
        if (request.manual) return true
        val now = System.currentTimeMillis()
        val today = MonochromeSupport.today(now)
        if (request.day != today) return false
        var accepted = false
        store.edit { prefs ->
            if (prefs[muted(request.module.info.id)] == true) return@edit
            val week = prefs[shown].orEmpty().split(',').mapNotNull(String::toLongOrNull)
                .filter { now - it < 7L * 86400000L }
            if (week.size >= 20 || week.count { MonochromeSupport.today(it) == today } >= 4) return@edit
            prefs[shown] = (week + now).joinToString(",")
            accepted = true
        }
        return accepted
    }
}
