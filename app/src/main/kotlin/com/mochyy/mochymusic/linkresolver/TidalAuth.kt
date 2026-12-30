package com.mochyy.mochymusic.linkresolver

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.constants.NativeTidalCachedTokenKey
import com.mochyy.mochymusic.constants.NativeTidalClientIdKey
import com.mochyy.mochymusic.constants.NativeTidalClientSecretKey
import com.mochyy.mochymusic.constants.NativeTidalTokenExpiryKey
import com.mochyy.mochymusic.modules.security.SecretGuard
import com.mochyy.mochymusic.utils.AppProxy
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject

suspend fun tidalAccessToken(context: Context): String? = withContext(Dispatchers.IO) {
    val store = context.dataStore
    val id = store.get(NativeTidalClientIdKey, "")
    val secret = store.get(NativeTidalClientSecretKey, "")
    if (id.isBlank() || secret.isBlank()) return@withContext null
    val now = System.currentTimeMillis()
    val cached = store.get(NativeTidalCachedTokenKey, "")
    val expiry = store.get(NativeTidalTokenExpiryKey, "").toLongOrNull() ?: 0L
    if (cached.isNotBlank() && expiry > now + 60_000L) return@withContext cached.also { SecretGuard.tidalCatalogToken = it }
    val request = Request.Builder()
        .url("https://auth.tidal.com/v1/oauth2/token")
        .header("Authorization", Credentials.basic(id, secret))
        .post(FormBody.Builder().add("grant_type", "client_credentials").build())
        .build()
    val json = runCatching {
        AppProxy.sharedClient.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
            .newCall(request).execute().use { if (it.isSuccessful) JSONObject(it.body?.string().orEmpty()) else null }
    }.getOrNull() ?: return@withContext null
    val token = json.optString("access_token").takeIf { it.isNotBlank() } ?: return@withContext null
    store.edit {
        it[NativeTidalCachedTokenKey] = token
        it[NativeTidalTokenExpiryKey] = (now + json.optLong("expires_in", 3600L) * 1000L).toString()
    }
    SecretGuard.tidalCatalogToken = token
    token
}
