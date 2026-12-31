// a small list mochy reads from the web that only counts when it carries the maintainer's signature: the essential packs and the special ones

package com.mochyy.mochymusic.modules

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

internal class SignedList(
    private val context: Context,
    /** its folder on the phone, and the "format" the list has to say it is, so one list can't be passed off as the other */
    folder: String,
    private val format: String,
    private val url: String,
    /** a copy that came with the app, for the first launch and for being offline */
    private val asset: String? = null,
) {
    // the last list that passed, kept out of backups so a restore can't bring an old one back
    private val savedList = File(context.noBackupFilesDir, "$folder/list.json")
    private val savedSignature = File(context.noBackupFilesDir, "$folder/list.json.sig")

    /** the newest copy on the phone that still passes, without touching the network */
    fun local(): ByteArray? = listOfNotNull(saved(), shipped()).maxByOrNull(::sequenceOf)

    /** the list from the web when it's signed and not older than what's here, else what's here */
    fun refresh(client: OkHttpClient): ByteArray? {
        val local = local()
        val fresh = runCatching { fetch(client, url) to fetch(client, "$url.sig").toString(Charsets.UTF_8) }
            .onFailure { if (it is CancellationException) throw it else Timber.w(it, "Couldn't fetch the %s list", format) }
            .getOrNull() ?: return local
        val (bytes, signature) = fresh
        if (!passes(bytes, signature)) {
            Timber.w("The %s list isn't signed with mochy's key, ignoring it", format)
            return local
        }
        // an older signed list could be replayed to bring back something that was taken off, so the number only goes up
        if (sequenceOf(bytes) < (local?.let(::sequenceOf) ?: 0)) return local
        save(bytes, signature)
        return bytes
    }

    private fun passes(bytes: ByteArray, signature: String) = verify(bytes, signature) && formatOf(bytes) == format

    private fun saved(): ByteArray? = runCatching {
        if (!savedList.isFile || !savedSignature.isFile) return null
        val bytes = savedList.readBytes()
        // checked again on the way out, a file on the phone can be changed too
        bytes.takeIf { passes(it, savedSignature.readText()) }
    }.getOrNull()

    private fun shipped(): ByteArray? = asset?.let { path ->
        runCatching {
            val bytes = context.assets.open(path).use { it.readBytes() }
            val signature = context.assets.open("$path.sig").use { it.readBytes() }.toString(Charsets.UTF_8)
            bytes.takeIf { passes(it, signature) }
        }.getOrNull()
    }

    private fun save(bytes: ByteArray, signature: String) {
        runCatching {
            savedList.parentFile?.mkdirs()
            savedList.writeBytes(bytes)
            savedSignature.writeText(signature)
        }.onFailure { Timber.w(it, "Couldn't keep the %s list", format) }
    }

    companion object {
        // the public half of the key tools/essentials/sign.sh signs with; the private half never goes in the repo
        private const val PublicKey =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEkp5JCrk5Y7NyMHJ0/0monvPD77Q31XSKZJ4qmKew+ucLFLGY6BzKmM6kPZDy89GnZosb0LL35F3zCdWu9vz1lA=="

        private const val MaxListBytes = 128 * 1024

        /** true when [signature] (base64, der) is the maintainer's ecdsa p-256 signature over exactly these bytes */
        fun verify(bytes: ByteArray, signature: String): Boolean = runCatching {
            val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(PublicKey, Base64.DEFAULT)))
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(key)
                update(bytes)
                verify(Base64.decode(signature.trim(), Base64.DEFAULT))
            }
        }.getOrDefault(false)

        private fun sequenceOf(bytes: ByteArray): Int = runCatching { JSONObject(bytes.toString(Charsets.UTF_8)).optInt("sequence") }.getOrDefault(0)

        private fun formatOf(bytes: ByteArray): String? = runCatching { JSONObject(bytes.toString(Charsets.UTF_8)).optString("format") }.getOrNull()

        private fun fetch(client: OkHttpClient, url: String): ByteArray = client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.byteStream().use { it.readCapped(MaxListBytes) } ?: throw IOException("too big")
        }

        // reads up to [limit] bytes, null when there's more than that
        private fun InputStream.readCapped(limit: Int): ByteArray? {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = read(buffer)
                if (read < 0) return out.toByteArray()
                out.write(buffer, 0, read)
                if (out.size() > limit) return null
            }
        }
    }
}
