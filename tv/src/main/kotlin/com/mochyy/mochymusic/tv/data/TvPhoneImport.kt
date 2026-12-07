package com.mochyy.mochymusic.tv.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.music.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.TimeUnit

private val playlistHosts = setOf("music.youtube.com", "www.youtube.com", "youtube.com", "m.youtube.com", "youtu.be")
private val playlistIdPattern = Regex("[A-Za-z0-9_-]{10,128}")

internal fun youtubePlaylistId(link: String): String? {
    val uri = runCatching { URI(link.trim()) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.host?.lowercase() !in playlistHosts ||
        uri.userInfo != null || uri.port != -1
    ) return null
    return uri.rawQuery.orEmpty().split('&')
        .singleOrNull { it.substringBefore('=') == "list" }
        ?.substringAfter('=', "")
        ?.takeIf(playlistIdPattern::matches)
}

internal enum class PhoneImportResult { SAVED, NO_NETWORK, EXPIRED }

internal suspend fun receivePhonePlaylist(
    context: Context,
    store: TvStore,
    onAddress: suspend (String) -> Unit,
): PhoneImportResult = withContext(Dispatchers.IO) {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    val network = connectivity?.activeNetwork ?: return@withContext PhoneImportResult.NO_NETWORK
    val capabilities = connectivity.getNetworkCapabilities(network)
    if (capabilities == null || (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
    ) return@withContext PhoneImportResult.NO_NETWORK
    val address = connectivity.getLinkProperties(network)?.linkAddresses
        ?.map { it.address }?.filterIsInstance<Inet4Address>()?.firstOrNull { !it.isLoopbackAddress }
        ?: return@withContext PhoneImportResult.NO_NETWORK
    val route = "/${UUID.randomUUID()}/"
    val form = context.assets.open("phone-import.html").bufferedReader().use { it.readText() }
    val deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(3)
    ServerSocket().use { server ->
        server.bind(InetSocketAddress(address, 0))
        server.soTimeout = 500
        onAddress("http://${address.hostAddress}:${server.localPort}$route")
        while (System.nanoTime() < deadline) {
            currentCoroutineContext().ensureActive()
            val client = try {
                server.accept()
            } catch (_: SocketTimeoutException) {
                continue
            }
            client.use {
                try {
                    if (client.handleImport(route, form, store, deadline)) return@withContext PhoneImportResult.SAVED
                } catch (_: IOException) {
                    // A disconnected phone can retry while the session is open.
                }
            }
        }
    }
    PhoneImportResult.EXPIRED
}

private suspend fun Socket.handleImport(route: String, form: String, store: TvStore, sessionDeadline: Long): Boolean {
    soTimeout = 1000
    val deadline = minOf(sessionDeadline, System.nanoTime() + TimeUnit.SECONDS.toNanos(3))
    val input = getInputStream().buffered()
    val request = input.readHttpLine(deadline).split(' ')
    if (request.size != 3 || request[1] != route || request[2] !in setOf("HTTP/1.0", "HTTP/1.1")) {
        reply("404 Not Found", "Import session unavailable.")
        return false
    }
    val headers = mutableMapOf<String, String>()
    repeat(32) {
        val line = input.readHttpLine(deadline)
        if (line.isEmpty()) {
            if (request[0] == "GET") {
                reply("200 OK", form)
                return false
            }
            val length = headers["content-length"]?.toIntOrNull()
            if (request[0] != "POST" || length == null || length !in 1..2048 ||
                "transfer-encoding" in headers ||
                headers["content-type"]?.substringBefore(';') != "application/x-www-form-urlencoded"
            ) {
                reply("400 Bad Request", "Invalid import request.")
                return false
            }
            val body = ByteArray(length) { input.readHttpByte(deadline).toByte() }.decodeToString()
            val link = body.takeIf { it.startsWith("playlist=") && '&' !in it }
                ?.substringAfter('=')?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            val id = link?.let(::youtubePlaylistId)
            if (id == null) {
                reply("400 Bad Request", form.replace("<!--status-->", "<p role=\"alert\">Paste a YouTube playlist link.</p>"))
                return false
            }

            val page = withTimeoutOrNull(15_000) { YouTube.playlist(id).getOrNull() }
            currentCoroutineContext().ensureActive()
            if (System.nanoTime() >= sessionDeadline) {
                reply("410 Gone", "Import session expired. Reopen the import screen on your TV.")
                return false
            }
            if (page == null || page.songs.isEmpty()) {
                reply("422 Unprocessable Content", form.replace("<!--status-->", "<p role=\"alert\">Playlist unavailable. Use a public or unlisted playlist with songs.</p>"))
                return false
            }
            val saved = store.saveImportedPlaylist(
                TvSavedCollection(id, page.playlist.title, page.playlist.author?.name.orEmpty(), page.playlist.thumbnail, false),
            )
            if (!saved) {
                reply("409 Conflict", form.replace("<!--status-->", "<p role=\"alert\">TV library is full.</p>"))
                return false
            }
            // The save is complete even if the phone disconnects before receiving confirmation.
            runCatching { reply("200 OK", "<h1>Playlist saved</h1><p>Your playlist is in Library on Mochy TV.</p>") }
            return true
        }
        val name = line.substringBefore(':').lowercase()
        if (':' !in line || headers.put(name, line.substringAfter(':').trim()) != null) return false
    }
    return false
}

private fun InputStream.readHttpByte(deadline: Long): Int {
    if (System.nanoTime() >= deadline) throw SocketTimeoutException()
    return read().takeIf { it >= 0 } ?: throw IOException("Incomplete request")
}

private fun InputStream.readHttpLine(deadline: Long): String = buildString {
    repeat(2048) {
        val byte = readHttpByte(deadline)
        if (byte == '\r'.code && readHttpByte(deadline) == '\n'.code) return@buildString
        if (byte !in 32..126) throw IOException("Invalid request line")
        append(byte.toChar())
    }
    throw IOException("Request line too long")
}

private fun Socket.reply(status: String, html: String) {
    val body = html.encodeToByteArray()
    getOutputStream().apply {
        write(
            ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nX-Content-Type-Options: nosniff\r\n" +
                "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'\r\n" +
                "Connection: close\r\n\r\n").encodeToByteArray(),
        )
        write(body)
        flush()
    }
}
