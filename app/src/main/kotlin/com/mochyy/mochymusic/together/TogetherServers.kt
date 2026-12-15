// the listen 2gather servers this phone knows: mochy's own plus any you add, and whether each one answers

package com.mochyy.mochymusic.together

import android.content.Context
import androidx.core.content.edit
import com.mochyy.mochymusic.social.OfficialApp
import com.mochyy.mochymusic.social.SocialServer
import com.mochyy.mochymusic.utils.AppProxy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class ServerHealth(
    val name: String = "",
    val protocol: Int = 0,
    val mode: String = "rooms",
    val needsPassword: Boolean = false,
    val maxRoomSize: Int = 6,
    val officialOnly: Boolean = false,
    val appVerified: Boolean = true,
)

sealed interface ServerCheck {
    data class Ready(val health: ServerHealth) : ServerCheck

    data object Blocked : ServerCheck

    data object Unreachable : ServerCheck
}

@Singleton
class TogetherServers @Inject constructor(@ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences("together", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    // the pill's health check gives up after three seconds, so a dead server turns red quickly
    private val client by lazy {
        OkHttpClient.Builder()
            .dispatcher(AppProxy.dispatcher)
            .connectionPool(AppProxy.connectionPool)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    private val _servers = MutableStateFlow(listOf(Official) + saved())
    val servers: StateFlow<List<String>> = _servers.asStateFlow()

    private val _selected = MutableStateFlow(prefs.getString(SelectedKey, null)?.takeIf { it in _servers.value } ?: Official)
    val selected: StateFlow<String> = _selected.asStateFlow()

    fun select(url: String) {
        _selected.value = url
        prefs.edit { putString(SelectedKey, url) }
    }

    /** Adds a server from what was typed (with or without https:// and /l2g) and picks it; null when it isn't an address. */
    fun add(typed: String): String? {
        val url = normalize(typed) ?: return null
        if (url !in _servers.value) {
            _servers.value = _servers.value + url
            prefs.edit { putString(ServersKey, JSONArray(_servers.value.drop(1)).toString()) }
        }
        select(url)
        return url
    }

    fun remove(url: String) {
        if (url == Official) return
        _servers.value = _servers.value - url
        prefs.edit { putString(ServersKey, JSONArray(_servers.value.drop(1)).toString()) }
        if (_selected.value == url) select(Official)
    }

    // checks reachability and official-app verification so forks show a warning sign on mochy's official server
    suspend fun check(url: String): ServerCheck = withContext(Dispatchers.IO) {
        val official = url == Official
        val builder = Request.Builder().url("$url/l2g/health")
        val request = if (official) {
            OfficialApp.signRequest(context, builder, "GET", "/l2g/health", "") ?: return@withContext ServerCheck.Blocked
        } else {
            builder.build()
        }
        runCatching {
            client.newCall(request).execute().use { response ->
                if (response.code == 403) return@use ServerCheck.Blocked
                if (!response.isSuccessful) return@use ServerCheck.Unreachable
                val parsed = json.decodeFromString<ServerHealth>(response.body.string())
                if (parsed.protocol != ProtocolVersion) return@use ServerCheck.Unreachable
                if (official && parsed.officialOnly && !parsed.appVerified) return@use ServerCheck.Blocked
                ServerCheck.Ready(parsed)
            }
        }.getOrElse { ServerCheck.Unreachable }
    }

    /** Null when the server can't be reached, blocks forks, or speaks a different protocol. */
    suspend fun health(url: String): ServerHealth? = (check(url) as? ServerCheck.Ready)?.health

    private fun saved(): List<String> = runCatching {
        val array = JSONArray(prefs.getString(ServersKey, "[]"))
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())

    companion object {
        const val Official = SocialServer.Official
        const val ProtocolVersion = 1
        private const val ServersKey = "servers"
        private const val SelectedKey = "selected"

        /** How the pill shows a server: its address with /l2g, like the mockup. */
        fun label(url: String) = "$url/l2g"

        fun normalize(typed: String): String? {
            var text = typed.trim().removeSuffix("/").removeSuffix("/l2g").removeSuffix("/")
            if (text.isEmpty() || text.any(Char::isWhitespace)) return null
            if (!text.startsWith("http://") && !text.startsWith("https://")) text = "https://$text"
            return runCatching { java.net.URI(text) }.getOrNull()?.takeIf { !it.host.isNullOrBlank() }?.let { text }
        }
    }
}
