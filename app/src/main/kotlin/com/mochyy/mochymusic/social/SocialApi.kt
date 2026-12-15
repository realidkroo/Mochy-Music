// talking to mochy's server over https; every answer is either what was asked for, a refusal with the server's reason, or no connection

package com.mochyy.mochymusic.social

import android.content.Context
import com.mochyy.mochymusic.utils.AppProxy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SocialReply<out T> {
    data class Ok<T>(val value: T) : SocialReply<T>

    /** the server said no; [code] is its reason, like "handle_taken" or "signed_out" */
    data class Refused(val status: Int, val code: String) : SocialReply<Nothing>

    data object Offline : SocialReply<Nothing>
}

inline fun <T, R> SocialReply<T>.map(block: (T) -> R): SocialReply<R> = when (this) {
    is SocialReply.Ok -> runCatching { SocialReply.Ok(block(value)) }.getOrElse { SocialReply.Refused(500, "bad_reply") }
    is SocialReply.Refused -> this
    SocialReply.Offline -> SocialReply.Offline
}

@Singleton
class SocialApi @Inject constructor(@ApplicationContext private val context: Context) {
    private val client by lazy {
        OkHttpClient.Builder()
            .dispatcher(AppProxy.dispatcher)
            .connectionPool(AppProxy.connectionPool)
            .followRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    suspend fun signIn(accessToken: String, session: String?): SocialReply<SignInReply> =
        call("POST", "/auth/discord", session, buildJsonObject { put("accessToken", accessToken) }).map { json.decodeFromString<SignInReply>(it) }

    suspend fun signOut(session: String): SocialReply<Unit> = call("POST", "/auth/logout", session).map { }

    suspend fun me(session: String): SocialReply<SocialProfile> = call("GET", "/me", session).map { json.decodeFromString<SocialProfile>(it) }

    suspend fun editMe(session: String, changes: JsonObject): SocialReply<SocialProfile> =
        call("PATCH", "/me", session, changes).map { json.decodeFromString<SocialProfile>(it) }

    suspend fun deleteMe(session: String): SocialReply<Unit> = call("DELETE", "/me", session).map { }

    suspend fun setListeningTime(
        session: String,
        allMs: Long,
        yearMs: Long,
        year: Int,
        weekMs: Long = 0L,
        monthMs: Long = 0L,
        years: Map<String, Long> = emptyMap(),
        hideAvatar: Boolean? = null,
    ): SocialReply<Unit> =
        call("PUT", "/me/time", session, buildJsonObject {
            put("allMs", allMs)
            put("yearMs", yearMs)
            put("year", year)
            if (weekMs > 0) put("weekMs", weekMs)
            if (monthMs > 0) put("monthMs", monthMs)
            if (years.isNotEmpty()) {
                put("years", buildJsonObject { years.forEach { (k, v) -> put(k, v) } })
            }
            if (hideAvatar != null) put("hideAvatar", hideAvatar)
        }).map { }

    suspend fun user(session: String?, handle: String): SocialReply<SocialProfile> =
        call("GET", "/users/${handle.encoded()}", session).map { json.decodeFromString<SocialProfile>(it) }

    suspend fun follow(session: String, handle: String, on: Boolean): SocialReply<Unit> =
        call(if (on) "POST" else "DELETE", "/users/${handle.encoded()}/follow", session).map { }

    suspend fun search(session: String, query: String): SocialReply<List<SocialPerson>> =
        call("GET", "/users", session, query = mapOf("q" to query)).map { json.decodeFromString<PeopleList>(it).people }

    suspend fun follows(session: String?, handle: String, list: PeopleKind, before: Long?): SocialReply<PeoplePage> =
        call(
            "GET",
            "/users/${handle.encoded()}/${list.wire}",
            session,
            query = before?.let { mapOf("before" to it.toString()) }.orEmpty(),
        ).map { json.decodeFromString<PeoplePage>(it) }

    suspend fun createPlaylist(session: String, name: String, visibility: String, tracks: JsonArray): SocialReply<SharedPlaylist> =
        call("POST", "/playlists", session, buildJsonObject {
            put("name", name)
            put("visibility", visibility)
            put("tracks", tracks)
        }).map { json.decodeFromString<SharedPlaylist>(it) }

    suspend fun playlist(session: String?, id: String): SocialReply<SharedPlaylist> =
        call("GET", "/playlists/${id.encoded()}", session).map { json.decodeFromString<SharedPlaylist>(it) }

    suspend fun myPlaylists(session: String): SocialReply<List<SharedPlaylistSummary>> =
        call("GET", "/me/playlists", session).map { json.decodeFromString<MyPlaylistsReply>(it).playlists }

    suspend fun changes(session: String?, id: String, since: Int): SocialReply<ChangesReply> =
        call("GET", "/playlists/${id.encoded()}/changes", session, query = mapOf("since" to since.toString())).map { json.decodeFromString<ChangesReply>(it) }

    // checks playlist changes using etag so unchanged polls return an empty 304 from cloudflare
    suspend fun changesConditional(session: String?, id: String, since: Int, etag: String?): SocialReply<ChangesCheck> = withContext(Dispatchers.IO) {
        val url = "${SocialServer.Official}${SocialServer.Base}/playlists/${id.encoded()}/changes".toHttpUrl().newBuilder()
            .addQueryParameter("since", since.toString())
            .build()
        val builder = Request.Builder().url(url).get()
            .apply {
                if (session != null) header("Authorization", "Bearer $session")
                if (etag != null) header("If-None-Match", etag)
            }
        val request = OfficialApp.signRequest(context, builder, "GET", url.encodedPath, session ?: "")
            ?: return@withContext SocialReply.Refused(403, OfficialApp.UnofficialCode)
        try {
            client.newCall(request).execute().use { response ->
                val nextTag = response.header("ETag") ?: etag
                if (response.code == 304) return@use SocialReply.Ok(ChangesCheck(etag = nextTag, notModified = true))
                val text = response.body.string()
                if (response.isSuccessful) {
                    runCatching { json.decodeFromString<ChangesReply>(text) }
                        .fold(
                            onSuccess = { SocialReply.Ok(ChangesCheck(reply = it, etag = nextTag)) },
                            onFailure = { SocialReply.Refused(500, "bad_reply") },
                        )
                } else {
                    SocialReply.Refused(response.code, runCatching { json.decodeFromString<ServerError>(text).error }.getOrDefault("server"))
                }
            }
        } catch (e: IOException) {
            SocialReply.Offline
        }
    }

    suspend fun pushChanges(session: String, id: String, ops: JsonArray): SocialReply<ChangesReply> =
        call("POST", "/playlists/${id.encoded()}/changes", session, buildJsonObject { put("ops", ops) }).map { json.decodeFromString<ChangesReply>(it) }

    suspend fun editPlaylist(session: String, id: String, changes: JsonObject): SocialReply<SharedPlaylist> =
        call("PATCH", "/playlists/${id.encoded()}", session, changes).map { json.decodeFromString<SharedPlaylist>(it) }

    suspend fun invite(session: String, id: String): SocialReply<InviteReply> =
        call("POST", "/playlists/${id.encoded()}/invites", session).map { json.decodeFromString<InviteReply>(it) }

    suspend fun join(session: String, id: String, invite: String): SocialReply<SharedPlaylist> =
        call("POST", "/playlists/${id.encoded()}/join", session, buildJsonObject { put("invite", invite) }).map { json.decodeFromString<SharedPlaylist>(it) }

    suspend fun leave(session: String, id: String): SocialReply<Unit> = call("POST", "/playlists/${id.encoded()}/leave", session).map { }

    suspend fun deletePlaylist(session: String, id: String): SocialReply<Unit> = call("DELETE", "/playlists/${id.encoded()}", session).map { }

    suspend fun setShares(session: String, items: JsonArray): SocialReply<SocialProfile> =
        call("PUT", "/me/shares", session, buildJsonObject { put("items", items) }).map { json.decodeFromString<SocialProfile>(it) }

    // single-item share endpoints avoid rewriting the entire shelf in cloudflare d1 on every toggle
    suspend fun upsertShare(session: String, item: SocialShare): SocialReply<Unit> =
        call("POST", "/me/shares/item", session, buildJsonObject {
            put("kind", item.kind)
            put("ref", item.ref)
            put("title", item.title)
            if (item.subtitle != null) put("subtitle", item.subtitle)
            if (item.cover != null) put("cover", item.cover)
        }).map { }

    suspend fun removeShare(session: String, kind: String, ref: String): SocialReply<Unit> =
        call("DELETE", "/me/shares/item", session, query = mapOf("kind" to kind, "ref" to ref)).map { }

    // one request, run off the main thread; the body text comes back on success
    suspend fun call(
        method: String,
        path: String,
        session: String?,
        body: JsonObject? = null,
        query: Map<String, String> = emptyMap(),
    ): SocialReply<String> = withContext(Dispatchers.IO) {
        val url = "${SocialServer.Official}${SocialServer.Base}$path".toHttpUrl().newBuilder()
            .apply { query.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build()
        val payload = when {
            body != null -> body.toString().toRequestBody(JsonType)
            method == "GET" || method == "DELETE" -> null
            else -> ByteArray(0).toRequestBody(JsonType)
        }
        val builder = Request.Builder().url(url).method(method, payload)
            .apply { if (session != null) header("Authorization", "Bearer $session") }
        val request = OfficialApp.signRequest(context, builder, method, url.encodedPath, session ?: "")
            ?: return@withContext SocialReply.Refused(403, OfficialApp.UnofficialCode)
        try {
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                if (response.isSuccessful) SocialReply.Ok(text)
                else SocialReply.Refused(response.code, runCatching { json.decodeFromString<ServerError>(text).error }.getOrDefault("server"))
            }
        } catch (e: IOException) {
            SocialReply.Offline
        }
    }

    private fun String.encoded(): String = android.net.Uri.encode(this)

    private companion object {
        val JsonType = "application/json; charset=utf-8".toMediaType()
    }
}
