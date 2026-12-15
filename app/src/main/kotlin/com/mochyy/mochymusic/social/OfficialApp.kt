// proves to mochy's official server that this is an official build using the same native pass as the module store

package com.mochyy.mochymusic.social

import android.content.Context
import com.mochyy.mochymusic.constants.SimulateForkKey
import com.mochyy.mochymusic.modules.browser.StoreSignature
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import okhttp3.Request

internal object OfficialApp {
    const val UnofficialCode = "unofficial_build"

    fun isAllowed(context: Context): Boolean =
        StoreSignature.isOfficial(context) && !context.dataStore.get(SimulateForkKey, false)

    fun sign(context: Context, method: String, path: String, extra: String = ""): Pair<String, String>? {
        if (!isAllowed(context)) return null
        return StoreSignature.sign(context, method, path, extra)
    }

    // attaches the native time and hmac signature headers, or returns null when this build isn't official
    fun signRequest(context: Context, builder: Request.Builder, method: String, path: String, extra: String = ""): Request? {
        val (time, sig) = sign(context, method, path, extra) ?: return null
        return builder
            .header("X-Mochy-Time", time)
            .header("X-Mochy-Sign", sig)
            .build()
    }
}
