// ProviderSwitch.kt

package com.mochyy.mochymusic.playback

import com.mochyy.mochymusic.module.SourceStream
import com.mochyy.mochymusic.module.TrackQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/** where a song is playing from right now, for stream info's provider row */
data class PlayingFrom(
    /** a module id, "youtube", or one of [Device] and [Downloads] */
    val providerId: String,
    val name: String,
    /** the module's own words for the stream ("flac 24-bit"), when it said */
    val quality: String? = null,
    /** what the module matched the song to, when it's a module */
    val matchedId: String? = null,
) {
    companion object {
        const val Device = "device"
        const val Downloads = "downloads"
    }
}

/** a provider picked by hand for one song, and (once) the stream it already found */
class ForcedRoute(
    val providerId: String,
    @Volatile var freshStream: SourceStream?,
    /** explicit query when the user manually searched & picked a track on a provider */
    val overrideQuery: TrackQuery? = null,
    /** explicit YouTube videoId when the user manually picked a YouTube search match */
    val forcedVideoId: String? = null,
    @Volatile var freshYouTubeUrl: String? = null,
    val freshYouTubeQuality: String? = null,
)

/** what "force change" in stream info is doing */
sealed interface ProviderSwitchState {
    data object Idle : ProviderSwitchState
    data class Working(val providerId: String, val attempt: Int, val of: Int) : ProviderSwitchState
    data class Failed(val providerId: String) : ProviderSwitchState
    data class Done(val providerId: String) : ProviderSwitchState
}

/** Resolve in the background and sample playback intent only when committing a switch. */
class ProviderSwitch(private val scope: () -> CoroutineScope, private val host: Host) {

    interface Host {
        /** the song playing, null when there's nothing to move */
        fun currentMediaId(): String?

        fun wantsPlayback(): Boolean

        /** one try at the provider; null when it didn't have the song or didn't answer */
        suspend fun resolve(providerId: String, mediaId: String): ForcedRoute?

        /** one try at the provider using an explicit user-selected track query (works for local files too) */
        suspend fun resolveWithQuery(
            providerId: String,
            mediaId: String,
            query: TrackQuery,
            videoId: String? = null,
        ): ForcedRoute? = resolve(providerId, mediaId)

        /** the provider answered: remember it for the song and reload it from there */
        fun switchTo(mediaId: String, route: ForcedRoute, play: Boolean, fromStart: Boolean = false)
    }

    private val _state = MutableStateFlow<ProviderSwitchState>(ProviderSwitchState.Idle)
    val state: StateFlow<ProviderSwitchState> = _state.asStateFlow()

    private var job: Job? = null

    fun force(providerId: String) = change(providerId, false) { host.resolve(providerId, it) }

    fun forceWithQuery(
        providerId: String,
        query: TrackQuery,
        videoId: String? = null,
        fromStart: Boolean = true,
    ) = change(providerId, fromStart) { host.resolveWithQuery(providerId, it, query, videoId) }

    private fun change(providerId: String, fromStart: Boolean, resolve: suspend (String) -> ForcedRoute?) {
        val mediaId = host.currentMediaId() ?: return
        job?.cancel()
        val service = scope()
        job = service.launch {
            for (attempt in 1..MaxTries) {
                if (host.currentMediaId() != mediaId) break
                _state.value = ProviderSwitchState.Working(providerId, attempt, MaxTries)
                // Bound the wait even for modules whose network calls ignore cancellation.
                val request = service.async {
                    try {
                        resolve(mediaId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(Tag).w(e, "Provider %s failed on attempt %d", providerId, attempt)
                        null
                    }
                }
                val route = try {
                    withTimeoutOrNull(6_000L) { request.await() }
                } catch (e: CancellationException) {
                    ensureActive()
                    null
                } finally {
                    request.cancel()
                }
                if (host.currentMediaId() != mediaId) break
                ensureActive()
                if (route != null) {
                    host.switchTo(mediaId, route, host.wantsPlayback(), fromStart)
                    _state.value = ProviderSwitchState.Done(providerId)
                    return@launch
                }
                if (attempt < MaxTries) delay(350L)
            }
            _state.value = if (host.currentMediaId() == mediaId) ProviderSwitchState.Failed(providerId)
                else ProviderSwitchState.Idle
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = ProviderSwitchState.Idle
    }

    /** the sheet closed: a finished or failed switch has said what it had to */
    fun acknowledge() {
        if (_state.value !is ProviderSwitchState.Working) _state.value = ProviderSwitchState.Idle
    }

    companion object {
        private const val Tag = "ProviderSwitch"
        const val MaxTries = 2
        const val SearchMaxTries = MaxTries
    }
}
