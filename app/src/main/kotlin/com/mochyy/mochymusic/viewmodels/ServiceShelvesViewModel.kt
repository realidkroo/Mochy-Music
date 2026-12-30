// the shelves of whichever module picks home's music, for pages that show them as covers and not only as songs

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.importer.ImportMatches
import com.mochyy.mochymusic.importer.ImportSource
import com.mochyy.mochymusic.importer.TrackMatcher
import com.mochyy.mochymusic.module.IntegrationAlbum
import com.mochyy.mochymusic.module.IntegrationPlaylist
import com.mochyy.mochymusic.module.IntegrationShelf
import com.mochyy.mochymusic.module.IntegrationTrack
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.ServiceIntegrationModule
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.playback.queues.ListQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** what the module brought, and which module it was; null [name] means nobody but the catalog picks right now */
data class ServiceShelves(val name: String? = null, val shelves: List<IntegrationShelf> = emptyList(), val isLoading: Boolean = false)

@HiltViewModel
class ServiceShelvesViewModel @Inject constructor(@ApplicationContext private val context: Context) : ViewModel() {
    val state = MutableStateFlow(ServiceShelves())

    /** the cover that's being turned into songs, so it can show it's working */
    val busy = MutableStateFlow<String?>(null)
    private var starting: Job? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            combine(AppRoutes.plan.map { AppRoutes.homeServiceId() }, ServiceIntegrationBackend.stateVersion) { id, version -> id to version }
                .distinctUntilChanged()
                .collect { (id, _) -> load(id?.let(ServiceIntegrationBackend::module)) }
        }
    }

    private suspend fun load(module: ServiceIntegrationModule?) {
        if (module == null) {
            state.value = ServiceShelves()
            return
        }
        val kept = Kept[module.serviceId]?.takeIf { SystemClock.elapsedRealtime() - it.first < KeepMs }
        if (kept != null) {
            state.value = ServiceShelves(module.info.name, kept.second)
            return
        }
        state.value = ServiceShelves(module.info.name, isLoading = true)
        val found = try {
            module.personalizedShelves().filter { it.tracks.isNotEmpty() || it.albums.isNotEmpty() || it.playlists.isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        if (found.isNotEmpty()) Kept[module.serviceId] = SystemClock.elapsedRealtime() to found
        state.value = ServiceShelves(module.info.name, found)
    }

    fun play(album: IntegrationAlbum, connection: PlayerConnection) = start(album.id, album.name, connection) { it.albumTracks(album) }

    fun play(playlist: IntegrationPlaylist, connection: PlayerConnection) = start(playlist.id, playlist.name, connection) { it.playlistTracks(playlist) }

    fun play(shelf: IntegrationShelf, from: Int, connection: PlayerConnection) =
        start("${shelf.id}:$from", shelf.title, connection) { shelf.tracks.drop(from) + shelf.tracks.take(from) }

    // the first song starts at once, the rest are found while it's already playing
    private fun start(key: String, title: String, connection: PlayerConnection, tracks: suspend (ServiceIntegrationModule) -> List<IntegrationTrack>) {
        val module = ServiceHomeProvider.activeHomeModule() ?: return
        starting?.cancel()
        starting = viewModelScope.launch(Dispatchers.IO) {
            busy.value = key
            val matcher = if (CatalogBackend.isAvailable.value) TrackMatcher(ImportMatches.get(context), sourceOf(module.serviceId)) else null
            try {
                val list = tracks(module).take(MostSongs)
                val unknown = context.getString(R.string.unknown)
                suspend fun playable(track: IntegrationTrack) = ServiceHomeProvider.toPlayableSongItem(track, module.serviceId, matcher, unknown).toMediaItem()
                val first = playable(list.firstOrNull() ?: return@launch)
                withContext(Dispatchers.Main) { connection.playQueue(ListQueue(title = title, items = listOf(first))) }
                busy.value = null
                val gate = Semaphore(3)
                val rest = coroutineScope { list.drop(1).map { track -> async { gate.withPermit { playable(track) } } }.awaitAll() }
                if (rest.isNotEmpty()) withContext(Dispatchers.Main) { connection.addToQueue(rest) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.mochyy.mochymusic.utils.reportException(e)
            } finally {
                matcher?.flush()
                if (busy.value == key) busy.value = null
            }
        }
    }

    private fun sourceOf(serviceId: String): ImportSource = when (serviceId) {
        ServiceIds.SPOTIFY -> ImportSource.SPOTIFY
        ServiceIds.APPLE_MUSIC -> ImportSource.APPLE_MUSIC
        ServiceIds.NAVIDROME -> ImportSource.NAVIDROME
        else -> ImportSource.OTHER
    }

    private companion object {
        // the same shelves for a while, so opening the page again doesn't ask the service again
        val Kept = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<IntegrationShelf>>>()
        const val KeepMs = 20 * 60_000L
        const val MostSongs = 40
    }
}
