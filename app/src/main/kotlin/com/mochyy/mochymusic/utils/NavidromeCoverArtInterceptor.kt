package com.mochyy.mochymusic.utils

import coil3.decode.DataSource
import coil3.imageLoader
import coil3.intercept.Interceptor
import coil3.network.CacheStrategy
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.Options
import coil3.request.SuccessResult
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private const val CoverPath = "/rest/getCoverArt.view"

// Navidrome can return a valid placeholder image with HTTP 200 and Cache-Control: no-store
// when a library is inaccessible. Coil's default disk strategy also accepts those old entries.
@OptIn(coil3.annotation.ExperimentalCoilApi::class)
internal object NavidromeCoverCacheStrategy : CacheStrategy {
    internal fun skip(url: String, response: NetworkResponse): Boolean {
        if (!url.substringBefore('?').endsWith(CoverPath)) return false
        val type = response.headers["Content-Type"]?.substringBefore(';')?.trim()?.lowercase()
        return response.code !in 200..299 ||
            type in setOf("application/json", "text/html", "application/xml", "text/xml") ||
            response.headers.getAll("Cache-Control").any { header ->
                header.split(',').any { it.trim().equals("no-store", ignoreCase = true) }
            }
    }

    override suspend fun read(
        cacheResponse: NetworkResponse,
        networkRequest: NetworkRequest,
        options: Options,
    ): CacheStrategy.ReadResult =
        if (skip(networkRequest.url, cacheResponse)) CacheStrategy.ReadResult(networkRequest)
        else CacheStrategy.DEFAULT.read(cacheResponse, networkRequest, options)

    override suspend fun write(
        cacheResponse: NetworkResponse?,
        networkRequest: NetworkRequest,
        networkResponse: NetworkResponse,
        options: Options,
    ): CacheStrategy.WriteResult =
        if (skip(networkRequest.url, networkResponse)) CacheStrategy.WriteResult.DISABLED
        else CacheStrategy.DEFAULT.write(cacheResponse, networkRequest, networkResponse, options)
}

/** Use only the current login for network requests, even when the saved link predates a switch. */
object NavidromeCoverArtInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val rawUrl = when (val data = chain.request.data) {
            is String, is android.net.Uri, is coil3.Uri -> data.toString()
            else -> return chain.proceed()
        }
        if (!rawUrl.substringBefore('?').endsWith(CoverPath)) return chain.proceed()

        if (ServiceIntegrationBackend.stateVersion.value == 0) {
            withTimeoutOrNull(3_000L) { ServiceIntegrationBackend.stateVersion.first { it > 0 } }
        }
        val nav = ServiceIntegrationBackend.module(ServiceIds.NAVIDROME) as? NavidromeModule
        val freshUrl = nav?.refreshCoverArtUrl(rawUrl)
        val builder = chain.request.newBuilder()
            .memoryCacheKey(null as String?)
            .diskCacheKey(null)
        if (freshUrl == null) {
            // Never send credentials embedded in an old link after sign-out.
            return chain.withRequest(builder.networkCachePolicy(CachePolicy.DISABLED).build()).proceed()
        }

        val result = chain.withRequest(builder.data(freshUrl).build()).proceed()
        if (result is SuccessResult && result.dataSource == DataSource.NETWORK && result.diskCacheKey == null) {
            // A non-storable response must not stick in memory until the next process restart.
            result.memoryCacheKey?.let { chain.request.context.imageLoader.memoryCache?.remove(it) }
        }
        if (result is ErrorResult && rawUrl != freshUrl && chain.request.diskCachePolicy.readEnabled &&
            sameCoverUser(rawUrl, freshUrl)
        ) {
            // Preserve offline artwork across password and address changes for the same user.
            val legacy = builder.data(rawUrl)
                .networkCachePolicy(CachePolicy.DISABLED)
                .diskCachePolicy(CachePolicy.READ_ONLY)
                .build()
            val cached = chain.withRequest(legacy).proceed()
            if (cached is SuccessResult) return cached
        }
        return result
    }

    internal fun sameCoverUser(old: String, fresh: String): Boolean {
        val user = old.toHttpUrlOrNull()?.queryParameter("u")?.takeIf { it.isNotBlank() } ?: return false
        return user == fresh.toHttpUrlOrNull()?.queryParameter("u")
    }
}
