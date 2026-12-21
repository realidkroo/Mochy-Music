// AccountHttp.kt

package com.mochyy.mochymusic.importer.account

import com.mochyy.mochymusic.App
import com.mochyy.mochymusic.R
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal object AccountHttp {

    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client by lazy {
        HttpClient(OkHttp) {
            engine {
                // derived from the shared client so account imports share dispatcher and connection pools
                preconfigured = com.mochyy.mochymusic.utils.AppProxy.sharedClient.newBuilder()
                    .followSslRedirects(false)
                    .build()
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                requestTimeoutMillis = 30_000
                socketTimeoutMillis = 30_000
            }
            expectSuccess = false
        }
    }

    class Response(val status: Int, val body: String, val retryAfterSeconds: Long?)

    suspend fun get(url: String, headers: Map<String, String>, service: String): Response = try {
        val response = client.get(url) { headers.forEach { (name, value) -> header(name, value) } }
        Response(response.status.value, response.bodyAsText(), response.headers["Retry-After"]?.trim()?.toLongOrNull())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw AccountImportException(App.string(R.string.s3_account_cant_reach, service))
    }

    suspend fun post(url: String, headers: Map<String, String>, body: String, service: String): Response = try {
        val response = client.post(url) {
            headers.forEach { (name, value) -> header(name, value) }
            setBody(TextContent(body, ContentType.Application.Json))
        }
        Response(response.status.value, response.bodyAsText(), response.headers["Retry-After"]?.trim()?.toLongOrNull())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw AccountImportException(App.string(R.string.s3_account_cant_reach, service))
    }

    fun parse(body: String): JsonObject? = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()

    // a library read that waits out rate limits and turns failures into messages a user can act on, returns null for a 404 when not found as null is set wich some services use for an empty list
    suspend fun getJson(
        url: String,
        headers: Map<String, String>,
        service: String,
        notFoundAsNull: Boolean = false,
    ): JsonObject? {
        repeat(MAX_ATTEMPTS) { attempt ->
            val response = get(url, headers, service)
            when {
                response.status in 200..299 ->
                    return parse(response.body) ?: throw AccountImportException(App.string(R.string.s3_account_unreadable, service))
                response.status == 429 || response.status == 502 || response.status == 503 -> {
                    val waitSeconds = (response.retryAfterSeconds ?: (2L shl attempt)).coerceIn(1, 30)
                    delay(waitSeconds * 1000)
                }
                response.status == 401 ->
                    throw AccountImportException(App.string(R.string.s3_account_signed_out, service), signedOut = true)
                response.status == 404 && notFoundAsNull -> return null
                response.status == 403 ->
                    throw AccountImportException(App.string(R.string.s3_account_forbidden, service))
                else -> throw AccountImportException(App.string(R.string.s3_account_error, service, response.status))
            }
        }
        throw AccountImportException(App.string(R.string.s3_account_busy, service))
    }

    private const val MAX_ATTEMPTS = 5
}
