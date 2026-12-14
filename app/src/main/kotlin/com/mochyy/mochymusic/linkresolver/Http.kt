// Http.kt

package com.mochyy.mochymusic.linkresolver

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class HttpRequest(
    val method: String,
    val url: String,
    val body: String? = null,
    val headers: Map<String, String> = emptyMap(),
)

data class HttpResponse(val code: Int, val body: String)

/** The one seam the resolvers talk through, so tests can swap the network out. Throws [IOException] on failure. */
fun interface HttpTransport {
    suspend fun execute(request: HttpRequest): HttpResponse
}

private const val MAX_BODY_BYTES = 2L * 1024 * 1024

// shares the app proxy connection pool so link resolution skips creating a duplicate okhttp pool and threads
class OkHttpTransport(
    private val client: OkHttpClient = com.mochyy.mochymusic.utils.AppProxy.sharedClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build(),
) : HttpTransport {
    override suspend fun execute(request: HttpRequest): HttpResponse = suspendCancellableCoroutine { cont ->
        val builder = try {
            Request.Builder().url(request.url)
        } catch (e: IllegalArgumentException) {
            cont.resumeWithException(IOException("Invalid URL", e))
            return@suspendCancellableCoroutine
        }
        request.headers.forEach { (k, v) -> builder.header(k, v) }
        val body = request.body?.toRequestBody("application/json; charset=utf-8".toMediaType())
        builder.method(request.method, body)
        val call = client.newCall(builder.build())
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val responseBody = it.body
                    if (responseBody != null && responseBody.contentLength() > MAX_BODY_BYTES) {
                        if (cont.isActive) cont.resumeWithException(IOException("Response too large"))
                        return
                    }
                    val text = try {
                        responseBody?.string().orEmpty()
                    } catch (e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                        return
                    }
                    if (cont.isActive) cont.resume(HttpResponse(it.code, text))
                }
            }
        })
    }
}

/** Runs [request] and maps transport failures onto [ResolveException] kinds. */
internal suspend fun HttpTransport.call(request: HttpRequest): HttpResponse = try {
    execute(request)
} catch (e: SocketTimeoutException) {
    throw ResolveException(ResolveException.Kind.TIMEOUT, "The request timed out", e)
} catch (e: IOException) {
    throw ResolveException(ResolveException.Kind.NETWORK, e.message ?: "Network error", e)
}
