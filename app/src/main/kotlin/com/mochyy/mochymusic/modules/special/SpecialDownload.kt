// fetches a special pack's file: only from mochy's own hosts, only the exact size and only the exact bytes the signed list promised

package com.mochyy.mochymusic.modules.special

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal object SpecialDownload {
    const val MaxBytes = 24L * 1024 * 1024

    private val Hosts = setOf("cdn.mochy.fun")

    /** https on one of mochy's own hosts, nothing else in the link that could send it elsewhere */
    fun allowed(url: String): Boolean {
        val link = url.toHttpUrlOrNull() ?: return false
        return link.isHttps && link.host in Hosts && link.port == 443 && link.username.isEmpty() && link.password.isEmpty()
    }

    class Changed : IOException("the file isn't the one the list promised")

    /** downloads into [into], [progress] hears 0 to 1; throws [Changed] when even one byte is different */
    fun fetch(client: OkHttpClient, pack: SpecialPack, into: File, progress: (Float) -> Unit) {
        if (!allowed(pack.url)) throw Changed()
        // a redirect could lead off to any host, so there are none
        val strict = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
        strict.newCall(Request.Builder().url(pack.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val length = response.body.contentLength()
            if (length != -1L && length != pack.bytes) throw Changed()
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            into.outputStream().use { out ->
                response.body.byteStream().use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > pack.bytes) throw Changed()
                        digest.update(buffer, 0, read)
                        out.write(buffer, 0, read)
                        progress(total.toFloat() / pack.bytes)
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (total != pack.bytes || hash != pack.sha256) throw Changed()
        }
    }
}
