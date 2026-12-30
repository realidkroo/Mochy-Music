package com.mochyy.mochymusic.linkresolver

import java.io.IOException
import java.net.SocketTimeoutException

data class HttpRequest(
    val method: String,
    val url: String,
    val body: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val contentType: String = "application/json; charset=utf-8",
)

data class HttpResponse(val code: Int, val body: String)

/** The one seam the resolvers talk through, so tests can swap the network out. Throws [IOException] on failure. */
fun interface HttpTransport {
    suspend fun execute(request: HttpRequest): HttpResponse
}

/** Runs [request] and maps transport failures onto [ResolveException] kinds. */
suspend fun HttpTransport.call(request: HttpRequest): HttpResponse = try {
    execute(request)
} catch (e: SocketTimeoutException) {
    throw ResolveException(ResolveException.Kind.TIMEOUT, "The request timed out", e)
} catch (e: IOException) {
    throw ResolveException(ResolveException.Kind.NETWORK, e.message ?: "Network error", e)
}
