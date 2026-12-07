// Mochy TV — lightweight Android TV edition of Mochy Music (https://github.com/realidkroo/Mochy-Music), GPL-3.0.
// Built on the work of Mochy Music, ViviMusic, Metrolist, InnerTube, and LRCLIB.

package com.mochyy.mochymusic.tv

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.crossfade
import com.mochyy.mochymusic.tv.data.TvStore
import com.mochyy.mochymusic.tv.link.TvMochyLinkManager
import com.mochyy.mochymusic.tv.playback.TvPlaybackController
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeLocale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.Locale

class MochyTvApp : Application(), SingletonImageLoader.Factory {

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var store: TvStore
        private set
    lateinit var playback: TvPlaybackController
        private set
    lateinit var link: TvMochyLinkManager
        private set

    override fun onCreate() {
        super.onCreate()
        store = TvStore(this)
        playback = TvPlaybackController(this, store, appScope)
        link = TvMochyLinkManager(this, store, playback, appScope)

        val locale = Locale.getDefault()
        YouTube.locale = YouTubeLocale(
            gl = locale.country.ifBlank { "US" },
            hl = locale.language.ifBlank { "en" },
        )
        YouTube.useLoginForBrowse = false

        appScope.launch(Dispatchers.IO) {
            if (YouTube.visitorData == null) {
                YouTube.visitorData().getOrNull()?.let { YouTube.visitorData = it }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val lowRam = isLowRamDevice()
        val diskCacheMb = runCatching {
            runBlocking(Dispatchers.IO) { store.settings.first().diskCacheMb }
        }.getOrDefault(128)

        return ImageLoader.Builder(this)
            .components {
                add(OkHttpNetworkFetcherFactory())
            }
            .crossfade(if (lowRam) 0 else 200)
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, if (lowRam) 0.08 else 0.12)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil"))
                    .maxSizeBytes(diskCacheMb.coerceIn(32, 512) * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val cache = SingletonImageLoader.get(this).memoryCache ?: return
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.clear()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(cache.size / 2)
        }
    }

    fun trimUiMemory() {
        SingletonImageLoader.get(this).memoryCache?.let { it.trimToSize(it.size / 4) }
    }
}

fun Context.isLowRamDevice(): Boolean =
    (getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
