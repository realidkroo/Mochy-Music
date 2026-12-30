// where songs play and download from: the provider order and the download order over youtube and the modules that add audio, and the walk down each

package com.mochyy.mochymusic.modules

import android.content.Context
import android.media.AudioDeviceInfo
import com.mochyy.mochymusic.module.CatalogTrack
import com.mochyy.mochymusic.crossmix.CrossmixEngine
import com.mochyy.mochymusic.module.bridge.BridgedModule
import com.mochyy.mochymusic.module.jiosaavn.JioSaavnModule
import com.mochyy.mochymusic.modules.web.ProviderRow
import com.mochyy.mochymusic.modules.web.WebModule
import com.mochyy.mochymusic.modules.web.ProviderCatalog
import androidx.core.content.edit
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.ModuleFeature
import com.mochyy.mochymusic.module.ResolveResult
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.SourceModule
import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.StreamFormat
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.monochrome.MonochromeModule
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.ProviderStats
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.security.ModuleUrlGuard
import com.mochyy.mochymusic.utils.DataSaver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SourceModules @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registry: ModuleRegistry,
) {
    private val prefs = context.getSharedPreferences("source_modules", Context.MODE_PRIVATE)

    // where modules look songs up, apart from whoever asked, so a call that won't stop never keeps a song waiting
    private val resolveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // provider order, the order songs are looked for in across the modules and youtube music, each song plays from the first switched on provider that has it, youtube is on unless the user turns it off and then a song none of the modules have is skipped rather than quietly played from youtube

    private val _order = MutableStateFlow(readOrder())

    val order: StateFlow<List<String>> = _order.asStateFlow()

    private fun readOrder(): List<String> {
        var saved = prefs.getString("provider_order", null)?.split(',')?.filter { it.isNotBlank() }.orEmpty()
        // monochrome is preferred when it has the song since its lossless, first by default and moved to the top once for orders saved before it was
        if (!prefs.getBoolean("order_monochrome_first", false)) {
            saved = listOf(MonochromeModule.Id) + saved.filter { it != MonochromeModule.Id }
            prefs.edit {
                putString("provider_order", (saved + KnownOrder).distinct().joinToString(","))
                putBoolean("order_monochrome_first", true)
            }
        }
        return (saved + KnownOrder).distinct()
    }

    fun setOrder(ids: List<String>) {
        val full = (ids + _order.value).distinct()
        prefs.edit { putString("provider_order", full.joinToString(",")) }
        _order.value = full
        // keep the modules screen in step so opening or sorting there never snaps the streaming order back
        val moduleIds = full.filter { it != YouTubeId }
        if (moduleIds.isNotEmpty()) registry.setOrder(moduleIds)
    }

    /** a new order for the providers a page shows; the ones it hides (modules switched off) keep their places */
    fun setVisibleOrder(visible: List<String>) = setOrder(reorderVisible(_order.value, visible))

    // downloads walk their own order, started as a copy of the playback one, since a kept file may want another source than what plays
    private val _downloadOrder = MutableStateFlow(readDownloadOrder())

    val downloadOrder: StateFlow<List<String>> = _downloadOrder.asStateFlow()

    private fun readDownloadOrder(): List<String> {
        val saved = prefs.getString("download_order", null)?.split(',')?.filter { it.isNotBlank() }
        if (saved != null) return (saved + KnownOrder).distinct()
        val copy = _order.value
        prefs.edit { putString("download_order", copy.joinToString(",")) }
        return copy
    }

    fun setDownloadOrder(ids: List<String>) {
        val full = (ids + _downloadOrder.value).distinct()
        prefs.edit { putString("download_order", full.joinToString(",")) }
        _downloadOrder.value = full
    }

    fun setVisibleDownloadOrder(visible: List<String>) = setDownloadOrder(reorderVisible(_downloadOrder.value, visible))

    private fun reorderVisible(current: List<String>, visible: List<String>): List<String> {
        val shown = visible.toSet()
        val reordered = ArrayDeque(visible)
        return current.map { if (it in shown && reordered.isNotEmpty()) reordered.removeFirst() else it } + reordered
    }

    /** whether [id] can play anything now: catalog backend when a pack is active, a module when on and signed in, and a module that can't even answer is passed over */
    fun isUsable(id: String): Boolean = isEnabled(id) &&
        ((id == YouTubeId && CatalogBackend.isAvailable.value) || runCatching { module(id)?.accountState() }.getOrNull() is AccountState.SignedIn)

    /** whether [id] can play now and isn't paused in the app graph's stream stack */
    fun isUsableForStream(id: String): Boolean = isUsable(id) && !AppRoutes.isPaused(Slot.Stream, id)

    /** whether [id] can give a download: active catalog pack when available, or a module when on and signed in */
    fun isUsableForDownload(id: String): Boolean = (id == YouTubeId && CatalogBackend.isAvailable.value) ||
        ((module(id) as? WebModule)?.manifest?.allowDownloads != false && isUsable(id))

    internal fun searchable(): List<Pair<String, String>> {
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn || !AppRoutes.isLive(Slot.Search)) return emptyList()
        if (!AppRoutes.isLive(Slot.Stream)) return emptyList()
        return entries.value.mapNotNull { entry ->
            val source = entry.module
            val catalog = source is MonochromeModule || source is JioSaavnModule || (source is WebModule && source.manifest.playsSongs)
            if (entry.enabled && catalog && !AppRoutes.isPaused(Slot.Search, entry.id) &&
                !AppRoutes.isPaused(Slot.Stream, entry.id)) entry.id to source.info.name else null
        }
    }

    internal suspend fun searchCatalog(id: String, query: String, page: Pair<String, String>? = null): List<ProviderRow> {
        check(searchable().any { it.first == id })
        val request = resolveScope.async { searchRows(id, query, page) }
        return try {
            withTimeoutOrNull(ProviderWait.ms) { request.await() }
                ?: throw java.io.IOException("Provider search timed out")
        } finally {
            request.cancel()
        }
    }

    private suspend fun searchRows(id: String, query: String, page: Pair<String, String>?): List<ProviderRow> {
        val source = module(id) ?: return emptyList()
        val tracks = when (source) {
            is WebModule -> return source.search(query, playbackPicks(id, source), page)
            is MonochromeModule -> source.searchCatalog(query)
            is JioSaavnModule -> source.searchCatalog(query)
            else -> return emptyList()
        }
        return tracks.map { ProviderRow(it, if (source is MonochromeModule) "FLAC" else "AAC", null, null, false) }
    }

    internal suspend fun exact(mediaId: String, track: TrackQuery, download: Boolean = false): Route.Module? {
        val (id, row) = ProviderCatalog.parse(mediaId) ?: return null
        val source = module(id) ?: return null
        if (download) {
            if (!isUsableForDownload(id) || AppRoutes.isPaused(Slot.Download, id)) return null
        } else if (!isUsableForStream(id)) return null
        val picks = if (download) downloadPicks(id) else playbackPicks(id, source)
        val request = resolveScope.async {
            when (source) {
                is WebModule -> source.exact(row, track, picks)
                is MonochromeModule -> source.catalogStream(CatalogTrack(row, track.title, track.artists.joinToString(),
                    track.album, track.durationMs, track.isrc), track)
                is JioSaavnModule -> source.catalogStream(row, track, picks)
                else -> null
            }
        }
        val stream = try {
            withTimeoutOrNull(ProviderWait.ms) { request.await() }
        } finally {
            request.cancel()
        } ?: return null
        val safe = ModuleUrlGuard.sanitizeStream(stream, reachOf(id)) ?: return null
        if (!DeviceDecoders.canPlay(safe) || (download && (safe.drm != null || safe.format != StreamFormat.Progressive))) return null
        return Route.Module(source, safe)
    }

    private fun losslessOutput(): Boolean {
        val audio = context.getSystemService(android.media.AudioManager::class.java) ?: return false
        val devices = audio.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
        if (devices.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER }) return false
        return devices.any {
            when (it.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_ACCESSORY,
                AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC, AudioDeviceInfo.TYPE_LINE_DIGITAL -> true
                else -> false
            }
        }
    }

    fun nameOf(id: String): String = if (id == YouTubeId) {
        CatalogBackend.activeProviderName.value ?: "Catalog source"
    } else {
        module(id)?.info?.name ?: id
    }

    /** where a song plays from */
    sealed interface Route {
        data class Module(val module: SourceModule, val stream: SourceStream) : Route
        /** hand it to YouTube, by its video id */
        data object YouTube : Route
        /** every provider in [skip] or without it */
        data object Exhausted : Route
    }

    /** what one provider said during a walk, for stream info's preload card */
    sealed interface Answer {
        data class Found(val quality: String) : Answer
        data object NotFound : Answer
        data object Unavailable : Answer
        /** it had the song, but not in a form this phone can play */
        data object Unplayable : Answer
        /** it failed or didn't answer in time */
        data object NoAnswer : Answer
    }

    // walks the provider order for a track passing over the providers that already failed on this song, youtube in the order means play it from youtube now, and on undecodable hears of each stream passed over because this phone has no decoder for it
    suspend fun route(
        track: TrackQuery?,
        skip: Set<String>,
        startAtCd: Boolean = false,
        // before onUndecodable, so a block after the call still lands there
        onAnswer: (id: String, answer: Answer) -> Unit = { _, _ -> },
        onUndecodable: (id: String, stream: SourceStream) -> Unit = { _, _ -> },
    ): Route = if (!AppRoutes.isLive(Slot.Stream)) Route.Exhausted else walk(Slot.Stream, _order.value, track, skip, ::isUsableForStream, { id, module ->
        val selected = playbackPicks(id, module)
        if (startAtCd && module is WebModule && selected[QualityChoice] == "hires")
            selected + (QualityChoice to "lossless") else selected
    }, onAnswer) { id, stream ->
        // a stream this phone has no decoder for would play in silence: the next provider has it
        DeviceDecoders.canPlay(stream).also { playable ->
            if (!playable) {
                android.util.Log.i(Tag, "$id: ${track?.title}: this phone can't decode ${stream.codec} at ${stream.sampleRateHz} Hz, passing over")
                onUndecodable(id, stream)
            }
        }
    }

    /** the download order's walk: the first provider that gives one whole file this phone can play, else youtube */
    suspend fun downloadRoute(track: TrackQuery?, skip: Set<String>): Route =
        if (!AppRoutes.isLive(Slot.Download)) Route.Exhausted
        else walk(Slot.Download, _downloadOrder.value, track, skip, { isUsableForDownload(it) && !AppRoutes.isPaused(Slot.Download, it) }, { id, _ -> downloadPicks(id) }) { id, stream ->
            // a download is saved as one file, so a stream in pieces or one only a cdm can open can't be kept
            (stream.format == StreamFormat.Progressive && stream.drm == null && DeviceDecoders.canPlay(stream)).also { savable ->
                if (!savable) android.util.Log.i(Tag, "$id: ${track?.title}: can't download a ${stream.format} ${stream.codec} stream, passing over")
            }
        }

    private suspend fun walk(
        slot: Slot,
        order: List<String>,
        track: TrackQuery?,
        skip: Set<String>,
        usable: (String) -> Boolean,
        picksFor: (id: String, module: SourceModule) -> Map<String, String>,
        onAnswer: (id: String, answer: Answer) -> Unit = { _, _ -> },
        accept: (id: String, stream: SourceStream) -> Boolean,
    ): Route = withContext(Dispatchers.IO) {
        // the providers worth asking, in order, up to the catalog slot which routes through CatalogBackend
        val activeCatalogId = CatalogBackend.activeModuleId
        val asked = mutableListOf<String>()
        for (id in order) {
            if (id in skip || !usable(id)) continue
            // the active catalog pack plays through the catalog slot, so it's tried where it sits in the list rather than being passed over until that slot
            if (id == activeCatalogId && YouTubeId in order && YouTubeId !in skip && usable(YouTubeId)) {
                asked += YouTubeId
                break
            }
            asked += id
            if (id == YouTubeId) break
        }
        val answers = if (track == null) emptyMap() else asked.mapNotNull { id ->
            val module = module(id) ?: return@mapNotNull null
            id to resolveScope.async {
                runCatching { module.resolve(track, picksFor(id, module)) }
                    .onFailure { if (it !is CancellationException) android.util.Log.w(Tag, "$id failed for ${track.title}", it) }
                    .getOrNull()
            }
        }.toMap()
        try {
            val budget = ProviderWait.ms
            // fast lower modules still fall back at deadline, while higher modules keep the full wait budget
            val winner = firstPlayable(answers, budget, budget) { id, result ->
                val module = module(id) ?: return@firstPlayable null
                val safe = (result as? ResolveResult.Found)?.let {
                    ModuleUrlGuard.sanitizeStream(it.stream, registry.reachOf(id))
                }?.takeIf { accept(id, it) }
                ProviderStats.record(slot, id, safe != null)
                onAnswer(id, answerOf(result, safe))
                safe?.let { Route.Module(module, it) }
            }
            winner ?: if (YouTubeId in asked) Route.YouTube else Route.Exhausted
        } finally {
            // the ones further down the order aren't needed once one has the song
            answers.values.forEach { it.cancel() }
        }
    }

    // what one provider said in the race, for stream info's preload card; one cut off before it answered says nothing
    private fun answerOf(result: ResolveResult?, safe: SourceStream?): Answer = when {
        safe != null -> Answer.Found(safe.qualityLabel)
        result is ResolveResult.Found -> Answer.Unplayable
        result is ResolveResult.NotFound -> Answer.NotFound
        result is ResolveResult.Unavailable -> Answer.Unavailable
        else -> Answer.NoAnswer
    }

    /** every module, whatever it adds; playback only looks at the ones that add audio */
    val entries: StateFlow<List<ModuleEntry>> = registry.entries

    internal fun reachOf(id: String): com.mochyy.mochymusic.modules.security.ModuleUrlGuard.Reach = registry.reachOf(id)

    /** a module songs can play from; null for youtube and for modules that only add lyrics or a look */
    fun module(id: String): SourceModule? =
        (registry.module(id) as? SourceModule)?.takeIf { ModuleFeature.AudioSource in it.adds }

    /** the crossmix pack with this id, null when it's gone, switched off or signed out; may load the modules, so call it off the main thread */
    fun crossmixEngine(id: String): CrossmixEngine? {
        val module = (registry.module(id) as? BridgedModule)?.takeIf { it.supportsCrossmix } ?: return null
        if (!isEnabled(id) || module.accountState() !is AccountState.SignedIn) return null
        return CrossmixEngine(id, module.info.version, module::listen)
    }

    fun isEnabled(id: String): Boolean = registry.isEnabled(id)

    private val _youTubeEnabled = MutableStateFlow(isEnabled(YouTubeId))

    /** youtube music isn't a module, so it has no entry: the settings watch its switch here */
    val youTubeEnabled: StateFlow<Boolean> = _youTubeEnabled.asStateFlow()

    fun setEnabled(id: String, enabled: Boolean) {
        registry.setEnabled(id, enabled)
        if (id == YouTubeId) _youTubeEnabled.value = enabled
        refresh()
    }

    fun picks(id: String): Map<String, String> = registry.picks(id)

    // the picks a song plays with, with data saver on a module's stream quality steps down to its high option or one below its best when it has none, and a lighter pick stays as it is
    fun playbackPicks(id: String, module: SourceModule): Map<String, String> {
        // its quality node unplugged on a split stream: the module plays at its own default
        val picks = picks(id).let { if (AppRoutes.usesQuality(Slot.Stream, id)) it else it - QualityChoice }
        if (module is WebModule && module.manifest.checkValidLossless && !losslessOutput()) {
            return picks + (QualityChoice to if (picks[QualityChoice] == "low") "low" else "high") + ("mix" to "stereo")
        }
        if (!DataSaver.isActive(context)) return picks
        val quality = module.choices.firstOrNull { it.id == QualityChoice }?.options ?: return picks
        val cap = quality.indexOfFirst { it.id == SaverOption }.takeIf { it >= 0 } ?: 1
        val picked = quality.indexOfFirst { it.id == picks[QualityChoice] }.takeIf { it >= 0 } ?: 0
        if (picked >= cap || cap >= quality.size) return picks
        return picks + (QualityChoice to quality[cap].id)
    }

    // a download saves at the quality picked on its download node, else at what the module streams, else at its own default when that node is unplugged
    fun downloadPicks(id: String): Map<String, String> {
        val picks = picks(id)
        if (!AppRoutes.usesQuality(Slot.Download, id)) return picks - QualityChoice
        val picked = AppRoutes.downloadPick(id) ?: return picks
        val offered = module(id)?.choices?.firstOrNull { it.id == QualityChoice }?.options.orEmpty()
        return if (offered.any { it.id == picked }) picks + (QualityChoice to picked) else picks
    }

    fun setPick(id: String, choiceId: String, optionId: String) = registry.setPick(id, choiceId, optionId)

    fun refresh() {
        registry.refresh()
        val installed = registry.all().filter { ModuleFeature.AudioSource in it.adds }.map { it.info.id }
        slotIn(installed, _order.value, ::setOrder)
        slotIn(installed, _downloadOrder.value, ::setDownloadOrder)
    }

    // a module installed since goes into an order just ahead of youtube
    private fun slotIn(installed: List<String>, current: List<String>, save: (List<String>) -> Unit) {
        val missing = installed.filter { it !in current }
        if (missing.isEmpty()) return
        val at = current.indexOf(YouTubeId).let { if (it < 0) current.size else it }
        save(current.take(at) + missing + current.drop(at))
    }

    companion object {
        private const val Tag = "SourceModules"
        // how long a module may take to find a song before the next provider in the order plays it
        // the choice every module names its stream quality with, and the option data saver steps down to
        const val QualityChoice = "quality"
        private const val SaverOption = "high"
        /** youtube music in the provider order: not a module, and needs no account */
        const val YouTubeId = "youtube"
        // modules added later (jiosaavn, link modules) aren't listed: refresh slots them in just ahead of youtube, where they get asked
        private val KnownOrder = listOf(MonochromeModule.Id, ServiceIds.NAVIDROME, ServiceIds.APPLE_MUSIC, YouTubeId)
    }
}
