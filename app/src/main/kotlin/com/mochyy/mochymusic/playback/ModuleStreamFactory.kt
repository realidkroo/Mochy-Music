package com.mochyy.mochymusic.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.mochyy.mochymusic.link.LanHttpDataSource
import com.mochyy.mochymusic.modules.security.ModuleNetworkAccess
import com.mochyy.mochymusic.modules.security.ModuleTraffic
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.IOException

// the same factory opens the manifest, keys and every adaptive segment
@UnstableApi
internal class ModuleStreamFactory(
    private val id: String,
    url: String,
    private val headers: Map<String, String>,
) : DataSource.Factory {
    private val origin = url.toHttpUrlOrNull()
    private val reach = ModuleNetworkAccess.reachOf(id)

    private fun checkUrl(url: HttpUrl) {
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) throw IOException("Offline")
        if (reach != ModuleNetworkAccess.reachOf(id) || !ModuleTraffic.permits(id, url)) {
            ModuleTraffic.record(id, url.host, 403)
            throw IOException("Module destination blocked")
        }
        if (ModuleTraffic.cooling(id, url.host)) throw IOException("HTTP 429")
    }

    private fun sameOrigin(url: HttpUrl) = origin != null && url.host == origin.host &&
        url.port == origin.port && url.scheme == origin.scheme

    private val client = when (val access = reach) {
        ModuleUrlGuard.Reach.Public -> publicClient
        ModuleUrlGuard.Reach.LocalNetwork -> localClient
        is ModuleUrlGuard.Reach.ThisPhone -> ModuleUrlGuard.buildPhoneClient(base, access.port)
    }.newBuilder().callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS).addInterceptor { chain ->
        var request = chain.request()
        for (hop in 0..5) {
            val url = request.url
            checkUrl(url)
            if (!url.isHttps && reach == ModuleUrlGuard.Reach.LocalNetwork) throw IOException("Use LAN transport")
            val response = chain.proceed(request)
            ModuleTraffic.record(id, url.host, response.code, response.header("Retry-After"))
            val location = response.header("Location")
            if (!response.isRedirect || location == null) return@addInterceptor response
            response.close()
            val next = url.resolve(location) ?: throw IOException("Invalid redirect")
            if (url.isHttps && !next.isHttps) throw IOException("Insecure redirect")
            val builder = request.newBuilder().url(next)
            if (next.host != url.host || next.port != url.port || next.scheme != url.scheme) {
                for (key in request.headers.names()) {
                    if (key.lowercase() !in safeHeaders) builder.removeHeader(key)
                }
            }
            request = builder.build()
        }
        throw IOException("Too many redirects")
    }.build()

    override fun createDataSource(): DataSource {
        val http = OkHttpDataSource.Factory(client)
        val factory = if (reach == ModuleUrlGuard.Reach.LocalNetwork) LanHttpDataSource.Factory(http) else http
        return ResolvingDataSource(factory.createDataSource()) { spec ->
            val url = spec.uri.toString().toHttpUrlOrNull() ?: throw IOException("Invalid stream URL")
            checkUrl(url)
            val allowed = if (sameOrigin(url)) headers + spec.httpRequestHeaders
                else spec.httpRequestHeaders.filterKeys { it.lowercase() in safeHeaders }
            spec.withRequestHeaders(allowed)
        }
    }

    companion object {
        private val safeHeaders = setOf("accept", "range", "user-agent", "accept-encoding", "if-range")
        private val base by lazy { OkHttpClient() }
        private val publicClient by lazy { ModuleUrlGuard.buildSandboxedClient(base) }
        private val localClient by lazy { ModuleUrlGuard.buildLocalClient(base) }

        fun downloads(normal: DataSource.Factory) = DataSource.Factory {
            object : DataSource {
                private val listeners = mutableListOf<androidx.media3.datasource.TransferListener>()
                private var active: DataSource? = null
                override fun addTransferListener(listener: androidx.media3.datasource.TransferListener) {
                    listeners += listener
                    active?.addTransferListener(listener)
                }
                override fun open(dataSpec: DataSpec): Long {
                    val factory = dataSpec.customData as? ModuleStreamFactory ?: normal
                    val source = factory.createDataSource()
                    active = source
                    listeners.forEach(source::addTransferListener)
                    return source.open(dataSpec)
                }
                override fun read(buffer: ByteArray, offset: Int, length: Int) = checkNotNull(active).read(buffer, offset, length)
                override fun getUri() = active?.uri
                override fun getResponseHeaders() = active?.responseHeaders.orEmpty()
                override fun close() { active?.close(); active = null }
            }
        }
    }
}
