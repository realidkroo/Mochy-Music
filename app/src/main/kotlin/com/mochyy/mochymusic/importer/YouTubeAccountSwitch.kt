// YouTubeAccountSwitch.kt

package com.mochyy.mochymusic.importer

import android.content.Context
import androidx.datastore.preferences.core.edit
import com.mochyy.mochymusic.App
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.constants.AccountChannelHandleKey
import com.mochyy.mochymusic.constants.AccountEmailKey
import com.mochyy.mochymusic.constants.AccountNameKey
import com.mochyy.mochymusic.constants.AuthUserKey
import com.mochyy.mochymusic.constants.DataSyncIdKey
import com.mochyy.mochymusic.constants.PageIdKey
import com.mochyy.mochymusic.constants.YtAccountIsPremiumKey
import com.mochyy.mochymusic.module.catalog.CatalogAccount
import com.mochyy.mochymusic.module.catalog.extractBrandPageId
import com.mochyy.mochymusic.module.catalog.normalizeDataSyncId
import com.mochyy.mochymusic.utils.dataStore

// moves the youtube session onto another channel the same login can act as, saved the way sign in saves it
object YouTubeAccountSwitch {
    suspend fun switchTo(context: Context, account: CatalogAccount) {
        val authUser = account.authUser?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        val pageId = extractBrandPageId(account.pageId, account.dataSyncId)

        // the backend first, so the account details asked for below already come from the new channel
        authUser?.let { CatalogBackend.authUser = it }
        CatalogBackend.pageId = pageId
        CatalogBackend.dataSyncId = pageId ?: normalizeDataSyncId(account.dataSyncId)
        val info = CatalogBackend.accountInfo().getOrNull()

        context.dataStore.edit { settings ->
            authUser?.let { settings[AuthUserKey] = it }
            if (pageId != null) settings[PageIdKey] = pageId else settings.remove(PageIdKey)
            account.dataSyncId?.let { settings[DataSyncIdKey] = it } ?: settings.remove(DataSyncIdKey)
            settings[AccountNameKey] = info?.name ?: account.name
            settings[AccountEmailKey] = info?.email ?: account.email.orEmpty()
            settings[AccountChannelHandleKey] = info?.channelHandle ?: account.handle.orEmpty()
            info?.isPremium?.let { settings[YtAccountIsPremiumKey] = it } ?: settings.remove(YtAccountIsPremiumKey)
        }
        App.forgetYouTubeSyncState(context)
    }
}
