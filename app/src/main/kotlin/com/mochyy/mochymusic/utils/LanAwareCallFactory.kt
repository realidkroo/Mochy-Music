// routes plain-http LAN / Tailscale image requests (e.g. Navidrome getCoverArt on a home server) through LanHttpClient when Allow HTTP is on, while delegating everything else to OkHttp

package com.mochyy.mochymusic.utils

import android.net.Uri
import com.mochyy.mochymusic.link.LanHttpDataSource
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Callback
import okhttp3.EventListener
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.reflect.KClass

internal class LanAwareCallFactory(
    private val delegate: Call.Factory,
) : Call.Factory {

    override fun newCall(request: Request): Call {
        val url = request.url.toString()
        val isLanHttp = runCatching { LanHttpDataSource.isModuleLanHttp(Uri.parse(url)) }.getOrDefault(false)
        return if (isLanHttp) LanCall(request) else delegate.newCall(request)
    }

    private class LanCall(private val request: Request) : Call {
        private val executed = AtomicBoolean(false)
        private val cancelled = AtomicBoolean(false)
        private val tags = ConcurrentHashMap<Any, Any>()

        override fun request(): Request = request

        override fun execute(): Response {
            check(executed.compareAndSet(false, true)) { "Already Executed" }
            if (cancelled.get()) throw IOException("Canceled")
            // The LAN transport has no HTTP cache. A Coil disk-only miss must never reach the server.
            if (request.cacheControl.onlyIfCached) {
                return Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(504)
                    .message("Unsatisfiable Request (only-if-cached)")
                    .body(ByteArray(0).toResponseBody())
                    .build()
            }
            val headers = buildMap {
                for (i in 0 until request.headers.size) {
                    put(request.headers.name(i), request.headers.value(i))
                }
            }
            val lanResp = LanHttpClient.execute(
                method = request.method,
                url = request.url.toString(),
                headers = headers,
                connectTimeoutMs = 5_000,
                readTimeoutMs = 15_000,
                allowAddress = ModuleUrlGuard::isLanTarget,
            )
            return lanResp.use { resp ->
                if (cancelled.get()) throw IOException("Canceled")
                val bytes = resp.body.bytes(maxBytes = 12 * 1024 * 1024)
                val contentType = resp.header("content-type")?.toMediaTypeOrNull()
                val builder = Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(resp.code)
                    .message(if (resp.isSuccessful) "OK" else "HTTP ${resp.code}")
                    .body(bytes.toResponseBody(contentType))
                resp.headers.forEach { (k, v) -> builder.header(k, v) }
                builder.build()
            }
        }

        override fun enqueue(responseCallback: Callback) {
            scope.launch {
                try {
                    val response = execute()
                    responseCallback.onResponse(this@LanCall, response)
                } catch (e: IOException) {
                    responseCallback.onFailure(this@LanCall, e)
                } catch (t: Throwable) {
                    responseCallback.onFailure(this@LanCall, IOException(t.message ?: "LAN image request failed", t))
                }
            }
        }

        override fun cancel() {
            cancelled.set(true)
        }

        override fun isExecuted(): Boolean = executed.get()

        override fun isCanceled(): Boolean = cancelled.get()

        override fun timeout(): Timeout = Timeout.NONE

        override fun clone(): Call = LanCall(request)

        override fun addEventListener(eventListener: EventListener) {}

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> tag(type: KClass<T>): T? = tags[type] as? T

        @Suppress("UNCHECKED_CAST")
        override fun <T> tag(type: Class<out T>): T? = tags[type] as? T

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> tag(type: KClass<T>, computeIfAbsent: () -> T): T =
            tags.computeIfAbsent(type) { computeIfAbsent() } as T

        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T =
            tags.computeIfAbsent(type) { computeIfAbsent() } as T
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
