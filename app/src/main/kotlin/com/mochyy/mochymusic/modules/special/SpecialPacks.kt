// the packs mochy offers for a few days only: which one is due, what the person said about it, and getting it onto the phone (docs/notes/special-packs.md)

package com.mochyy.mochymusic.modules.special

import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.modules.ModuleRegistry
import com.mochyy.mochymusic.modules.SignedList
import com.mochyy.mochymusic.utils.AppProxy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SpecialInstall {
    data object Done : SpecialInstall
    data class Failed(@StringRes val message: Int) : SpecialInstall
}

@Singleton
class SpecialPacks @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registry: ModuleRegistry,
) {
    private val prefs by lazy { context.getSharedPreferences("special_packs", Context.MODE_PRIVATE) }
    private val list by lazy { SignedList(context, folder = "specials", format = Format, url = ListUrl, asset = Asset) }
    private val client by lazy {
        OkHttpClient.Builder()
            .dispatcher(AppProxy.dispatcher)
            .connectionPool(AppProxy.connectionPool)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val installing = Mutex()

    private val _offered = MutableStateFlow<List<SpecialPack>>(emptyList())

    /** what's on offer today, for the module manager's own shelf; "never" only silences the sheet, not the shelf */
    val offered: StateFlow<List<SpecialPack>> = _offered.asStateFlow()

    /** the pack to ask about before the app shows, from what's already on the phone so the launch never waits for the network */
    suspend fun due(): SpecialPack? = withContext(Dispatchers.IO) {
        val today = SpecialPack.today()
        val packs = list.local()?.let { SpecialPack.parse(it, today) }.orEmpty().filter { it.offeredOn(today) }
        _offered.value = packs
        if (packs.isEmpty()) return@withContext null
        packs.firstOrNull { !saidNever(it) && prefs.getString(LaterKey + it.id, null) != today && !had(it) }
    }

    /** fetches the newest list in the background, what it brings is asked about on the next launch */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val today = SpecialPack.today()
        if (prefs.getString(CheckedKey, null) == today && _offered.value.isNotEmpty()) return@withContext
        val bytes = list.refresh(client) ?: return@withContext
        prefs.edit { putString(CheckedKey, today) }
        _offered.value = SpecialPack.parse(bytes, today).filter { it.offeredOn(today) }
    }

    /** not today, it asks again another day while the pack is still on offer */
    fun later(pack: SpecialPack) = prefs.edit { putString(LaterKey + pack.id, SpecialPack.today()) }

    fun never(pack: SpecialPack) = prefs.edit { putBoolean(NeverKey + pack.id, true) }

    private fun saidNever(pack: SpecialPack) = prefs.getBoolean(NeverKey + pack.id, false)

    // someone who had it and took it off again said enough
    private fun had(pack: SpecialPack) = prefs.getBoolean(HadKey + pack.id, false) || registry.module(pack.moduleId) != null

    /** downloads the pack, checks it's the very file the signed list names and only a look, then switches it on */
    suspend fun install(pack: SpecialPack, progress: (Float) -> Unit): SpecialInstall = installing.withLock {
        withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "special-${pack.id}.zip")
            try {
                SpecialDownload.fetch(client, pack, file, progress)
                val id = add(pack, file) ?: return@withContext SpecialInstall.Failed(R.string.special_failed_changed)
                registry.setEnabled(id, true)
                prefs.edit { putBoolean(HadKey + pack.id, true) }
                SpecialInstall.Done
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpecialDownload.Changed) {
                Timber.w(e, "Special pack %s was refused", pack.id)
                SpecialInstall.Failed(R.string.special_failed_changed)
            } catch (e: IOException) {
                Timber.w(e, "Couldn't download special pack %s", pack.id)
                SpecialInstall.Failed(R.string.special_failed_offline)
            } finally {
                file.delete()
            }
        }
    }

    // even with the right bytes it has to be the module the list named, and only pictures: no code, no service, no audio
    private suspend fun add(pack: SpecialPack, file: File): String? {
        registry.awaitStartup()
        val ready = registry.checkZip(Uri.fromFile(file)) as? ModuleRegistry.LinkCheck.Ready ?: return null
        val onlyLook = ready.code == null && ready.base == null && ready.phonePort == null && ready.adds == setOf(ModuleFeature.Look)
        if (!onlyLook || registry.idOf(ready) != pack.moduleId) {
            Timber.w("Special pack %s isn't what the list says", pack.id)
            return null
        }
        return registry.install(ready)
    }

    private companion object {
        const val ListUrl = "https://raw.githubusercontent.com/realidkroo/Mochy-Music/main/modules/specials.json"
        const val Asset = "specials/list.json"
        const val Format = "mochy-specials"
        const val LaterKey = "later_"
        const val NeverKey = "never_"
        const val HadKey = "had_"
        const val CheckedKey = "checked"
    }
}
