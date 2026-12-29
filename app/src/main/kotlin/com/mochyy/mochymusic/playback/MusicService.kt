// MusicService.kt

@file:Suppress("DEPRECATION")

package com.mochyy.mochymusic.playback

import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.decoder.ffmpeg.FfmpegFallbackRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.mochyy.mochymusic.importer.LocalSongRemoval
import com.mochyy.mochymusic.utils.followAppProxy
import com.mochyy.mochymusic.utils.hasOriginIsland
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.MainActivity
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.car.CarLyrics
import com.mochyy.mochymusic.car.CarLyricsPlayer
import com.mochyy.mochymusic.car.CarLyricsSource
import com.mochyy.mochymusic.widget.WidgetLyricTracker
import com.mochyy.mochymusic.constants.AudioNormalizationKey
import com.mochyy.mochymusic.constants.AudioOffload
import com.mochyy.mochymusic.constants.AudioQualityKey
import com.mochyy.mochymusic.constants.AutoDownloadOnLikeKey
import com.mochyy.mochymusic.constants.AutoLoadMoreKey
import com.mochyy.mochymusic.constants.AutoSkipNextOnErrorKey
import com.mochyy.mochymusic.constants.DontSkipOnFailureKey
import com.mochyy.mochymusic.constants.StreamFailureTimeoutKey
import com.mochyy.mochymusic.constants.CrossfadeDurationKey
import com.mochyy.mochymusic.constants.TransportEffect
import com.mochyy.mochymusic.constants.TransportEffectKey
import com.mochyy.mochymusic.constants.TransportFadeDefaultSeconds
import com.mochyy.mochymusic.constants.TransportFadeEnabledKey
import com.mochyy.mochymusic.constants.TransportFadeMaxSeconds
import com.mochyy.mochymusic.constants.TransportFadeMinSeconds
import com.mochyy.mochymusic.constants.TransportFadeSecondsKey
import com.mochyy.mochymusic.constants.CrossfadeGaplessKey
import com.mochyy.mochymusic.constants.SkipBlendKey
import com.mochyy.mochymusic.constants.SkipBlendAheadKey
import com.mochyy.mochymusic.constants.SkipBlendAheadMax
import com.mochyy.mochymusic.constants.StudioForVideosKey
import com.mochyy.mochymusic.constants.FastStartUpgradeKey
import com.mochyy.mochymusic.constants.ProviderWaitDefaultSeconds
import com.mochyy.mochymusic.constants.ProviderWaitKey
import com.mochyy.mochymusic.constants.ProviderWaitMaxSeconds
import com.mochyy.mochymusic.constants.ProviderWaitMinSeconds
import com.mochyy.mochymusic.constants.CrossmixMode
import com.mochyy.mochymusic.constants.HiFiResamplerKey
import com.mochyy.mochymusic.constants.HiResOutputKey
import com.mochyy.mochymusic.constants.PreferUsbDacKey
import com.mochyy.mochymusic.constants.UsbPassthroughKey
import com.mochyy.mochymusic.constants.AudioPassMode
import com.mochyy.mochymusic.constants.AudioPassModeKey
import com.mochyy.mochymusic.constants.AudioPassFixedVolumeKey
import com.mochyy.mochymusic.constants.AudioPassEveryRateKey
import com.mochyy.mochymusic.constants.UsbDriverKey
import com.mochyy.mochymusic.constants.AudioPassRestoreKey
import com.mochyy.mochymusic.constants.CrossmixEngineKey
import com.mochyy.mochymusic.constants.CrossmixLength
import com.mochyy.mochymusic.constants.CrossmixLengthKey
import com.mochyy.mochymusic.constants.CrossmixStartLatencyKey
import com.mochyy.mochymusic.constants.CrossmixStuntsKey
import com.mochyy.mochymusic.constants.CrossmixStyleAuto
import com.mochyy.mochymusic.constants.CrossmixStyleKey
import com.mochyy.mochymusic.constants.CrossmixTempoMatch
import com.mochyy.mochymusic.constants.CrossmixTempoMatchKey
import com.mochyy.mochymusic.crossmix.CrossmixAnalysisRepository
import com.mochyy.mochymusic.crossmix.CrossmixEngine
import com.mochyy.mochymusic.crossmix.CrossmixRole
import com.mochyy.mochymusic.crossmix.CrossmixSettings
import com.mochyy.mochymusic.crossmix.CrossmixStyle
import com.mochyy.mochymusic.constants.DisableLoadMoreWhenRepeatAllKey
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.HideVideoSongsKey
import com.mochyy.mochymusic.constants.HistoryDuration
import com.mochyy.mochymusic.constants.MediaSessionConstants.CommandToggleLike
import com.mochyy.mochymusic.constants.MediaSessionConstants.CommandToggleRepeatMode
import com.mochyy.mochymusic.constants.MediaSessionConstants.CommandToggleShuffle
import com.mochyy.mochymusic.constants.MediaSessionConstants.CommandToggleStartRadio
import com.mochyy.mochymusic.constants.OfflineModeKey
import com.mochyy.mochymusic.constants.PauseListenHistoryKey
import com.mochyy.mochymusic.constants.MixWithOtherAppsKey
import com.mochyy.mochymusic.constants.PauseOnMute
import com.mochyy.mochymusic.constants.PersistentQueueKey
import com.mochyy.mochymusic.constants.InfiniteQueueKey
import com.mochyy.mochymusic.constants.PersistentShuffleAcrossQueuesKey
import com.mochyy.mochymusic.constants.PlayerVolumeKey
import com.mochyy.mochymusic.constants.BlockAudioCaptureKey
import com.mochyy.mochymusic.constants.RememberShuffleAndRepeatKey
import com.mochyy.mochymusic.constants.RepeatModeKey
import com.mochyy.mochymusic.constants.ResumeOnBluetoothConnectKey
import com.mochyy.mochymusic.constants.ScrobbleDelayPercentKey
import com.mochyy.mochymusic.constants.ScrobbleDelaySecondsKey
import com.mochyy.mochymusic.constants.ScrobbleMinSongDurationKey
import com.mochyy.mochymusic.constants.ShowLyricsKey
import com.mochyy.mochymusic.constants.ShuffleModeKey
import com.mochyy.mochymusic.constants.ShuffleStyleKey
import com.mochyy.mochymusic.constants.ShufflePlaylistFirstKey
import com.mochyy.mochymusic.constants.SimilarContent
import com.mochyy.mochymusic.constants.SkipSilenceInstantKey
import com.mochyy.mochymusic.constants.SkipSilenceKey
import com.mochyy.mochymusic.constants.StopPlaybackOnTaskRemovedKey
import com.mochyy.mochymusic.constants.IpVersionKey
import com.mochyy.mochymusic.module.catalog.IpVersion
import okhttp3.Dns
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Event
import com.mochyy.mochymusic.db.entities.FormatEntity
import com.mochyy.mochymusic.db.entities.LyricsEntity
import com.mochyy.mochymusic.db.entities.RelatedSongMap
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.di.DownloadCache
import com.mochyy.mochymusic.di.PlayerCache
import com.mochyy.mochymusic.eq.AudioFxService
import com.mochyy.mochymusic.eq.AudioLabStore
import com.mochyy.mochymusic.eq.EqualizerService
import com.mochyy.mochymusic.eq.audio.CustomEqualizerAudioProcessor
import com.mochyy.mochymusic.eq.audio.LoudnessAudioProcessor
import com.mochyy.mochymusic.eq.audio.ReverbAudioProcessor
import com.mochyy.mochymusic.eq.audio.EightDAudioProcessor
import com.mochyy.mochymusic.eq.audio.SpatialAudioProcessor
import com.mochyy.mochymusic.extensions.SilentHandler
import com.mochyy.mochymusic.extensions.collect
import com.mochyy.mochymusic.extensions.collectLatest
import com.mochyy.mochymusic.extensions.currentMetadata
import com.mochyy.mochymusic.extensions.findNextMediaItemById
import com.mochyy.mochymusic.extensions.isAutoplay
import com.mochyy.mochymusic.extensions.isManualQueued
import com.mochyy.mochymusic.extensions.isSuggested
import com.mochyy.mochymusic.extensions.withAutoplay
import com.mochyy.mochymusic.extensions.withManualQueued
import com.mochyy.mochymusic.extensions.withSuggested
import com.mochyy.mochymusic.extensions.mediaItems
import com.mochyy.mochymusic.extensions.metadata
import com.mochyy.mochymusic.extensions.setOffloadEnabled
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.extensions.toPersistQueue
import com.mochyy.mochymusic.extensions.toQueue
import com.mochyy.mochymusic.link.LinkPlayer
import com.mochyy.mochymusic.link.isTelevision
import com.mochyy.mochymusic.link.phone.PhoneLinkHost
import com.mochyy.mochymusic.lyrics.LyricsHelper
import com.mochyy.mochymusic.models.PersistPlayerState
import com.mochyy.mochymusic.models.PersistQueue
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.playback.audio.SilenceDetectorAudioProcessor
import com.mochyy.mochymusic.playback.audio.HapticAudioProcessor
import com.mochyy.mochymusic.playback.audio.CrossmixClockSink
import com.mochyy.mochymusic.playback.audio.CrossmixTransitionAudioProcessor
import com.mochyy.mochymusic.playback.audio.pass.LabSound
import com.mochyy.mochymusic.playback.audio.pass.AudioPass
import com.mochyy.mochymusic.playback.audio.pass.PassRouterSink
import com.mochyy.mochymusic.playback.audio.pass.PassSink
import com.mochyy.mochymusic.playback.audio.pass.PassBlocker
import com.mochyy.mochymusic.playback.audio.pass.clearPassBlockers
import com.mochyy.mochymusic.playback.audio.pass.PassBlockersBefore
import com.mochyy.mochymusic.playback.audio.pass.restorePassBlockers
import com.mochyy.mochymusic.playback.audio.pass.passBlockersOf
import com.mochyy.mochymusic.constants.MusicHapticsEnabledKey
import com.mochyy.mochymusic.constants.MusicHapticsSensitivityKey
import com.mochyy.mochymusic.constants.HapticSensitivity
import android.os.Vibrator
import android.os.VibratorManager
import android.os.VibrationEffect
import com.mochyy.mochymusic.playback.queues.EmptyQueue
import com.mochyy.mochymusic.playback.queues.ListQueue
import kotlinx.coroutines.cancel
import com.mochyy.mochymusic.playback.queues.Queue
import com.mochyy.mochymusic.playback.queues.ShuffleStyle
import com.mochyy.mochymusic.playback.queues.UpcomingKind
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.playback.queues.filterExplicit
import com.mochyy.mochymusic.playback.queues.filterVideoSongs
import com.mochyy.mochymusic.playback.queues.spreadArtists
import com.mochyy.mochymusic.playback.queues.suggestionSlots
import com.mochyy.mochymusic.utils.AiMusicFilter
import com.mochyy.mochymusic.utils.RecommendationFilter
import com.mochyy.mochymusic.utils.withoutAi
import com.mochyy.mochymusic.utils.CoilBitmapLoader
import com.mochyy.mochymusic.utils.NetworkConnectivityObserver
import com.mochyy.mochymusic.scrobble.ScrobbleTimer
import com.mochyy.mochymusic.scrobble.Scrobbler
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.module.catalog.BackendAudioStream
import com.mochyy.mochymusic.constants.ShowStreamSourceToastKey
import com.mochyy.mochymusic.constants.YtReportPlaysKey
import com.mochyy.mochymusic.constants.ForcePlaybackKey
import com.mochyy.mochymusic.constants.transitionModeOf
import com.mochyy.mochymusic.constants.CrossmixAlwaysMixKey
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.utils.reportException
import com.mochyy.mochymusic.widget.MochyWidgetManager
import com.mochyy.mochymusic.widget.WidgetActions
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.math.pow
import kotlin.time.Duration.Companion.seconds

private const val INSTANT_SILENCE_SKIP_STEP_MS = 15_000L

/** A saved volume below this is taken as one saved while muted or mid-fade, not the user's own. */
private const val MinRestoredVolume = 0.02f
private const val INSTANT_SILENCE_SKIP_SETTLE_MS = 350L

// how often at most a speed or pitch being dragged reaches the player; quick enough to feel live
private const val SpeedApplyGapMs = 60L

// the longest the playback loop may sleep while playing; the position the lyrics, seek bar and video sync read only moves when it wakes
private const val PositionWakeUs = 100_000L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@androidx.annotation.OptIn(UnstableApi::class)
/** A stream that failed at [startedAt] (elapsedRealtime) and skips to the next track [timeoutMs] later. */
data class StreamFailure(val startedAt: Long, val timeoutMs: Long)

@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var lyricsHelper: LyricsHelper

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    lateinit var equalizerService: EqualizerService

    /** Audio Lab: owns the equalizer and Audio FX settings and pushes them to the processors live */
    @Inject
    lateinit var audioLab: AudioLabStore

    @Inject
    lateinit var audioFx: AudioFxService

    // speed and pitch kept for single songs, over audio lab's for everything else
    @Inject
    lateinit var songTuning: SongTuning

    @Inject
    lateinit var scrobbler: Scrobbler

    /** the Discord status; it does nothing until the user signs in on the Discord page */
    @Inject
    lateinit var discordPresence: com.mochyy.mochymusic.discord.DiscordPresence

    /** source modules (Apple Music): asked for a stream before YouTube */
    @Inject
    lateinit var sourceModules: com.mochyy.mochymusic.modules.SourceModules

    @Inject
    lateinit var widgetManager: MochyWidgetManager

    @Inject
    lateinit var serviceSyncEngine: com.mochyy.mochymusic.importer.ServiceSyncEngine

    // lazy so nobody without a paired device brings up the link
    @Inject
    lateinit var phoneLink: dagger.Lazy<PhoneLinkHost>

    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var legacyFocusListener: AudioManager.OnAudioFocusChangeListener? = null
    private var lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
    private var wasPlayingBeforeAudioFocusLoss = false
    // on while we pause for focus ourselves, so that pause isn't taken as you pausing
    private var pausingForFocus = false
    private var hasAudioFocus = false
    private var reentrantFocusGain = false
    private var mixWithOtherApps = false
    private var wasPlayingBeforeCall = false
    private val callWatcher by lazy { CallWatcher(this, ::onCallChanged) }
    private var wasPlayingBeforeVolumeMute = false
    private var isPausedByVolumeMute = false
    var preferredDeviceId: Int? = null
        private set

    /** the outputs, the one picked in the player, the usb dac's mixer, and whether 32-bit float may pass */
    val audioOutputs by lazy { com.mochyy.mochymusic.playback.audio.AudioOutputs(this) }

    /** the exclusive output every player shares: bit-perfect, aaudio exclusive and the direct usb driver */
    val audioPass by lazy {
        AudioPass(this, audioOutputs) {
            scope.launch {
                player.pause()
                player.stop()
                Toast.makeText(this@MusicService, R.string.audiopass_volume_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private val _passBlockers = MutableStateFlow<Set<PassBlocker>>(emptySet())
    val passBlockers: StateFlow<Set<PassBlocker>> = _passBlockers.asStateFlow()
    // each player's stats for nerds; weak like the spectra, so a released player takes its own along
    private val playerInspectors = java.util.WeakHashMap<Player, StreamInspector>()
    // pindahin prabowo belah jadi dua
    private var chyLogPlayers = 0

    /** what [player]'s song really is on its way out, for stream info */
    fun inspectorOf(player: Player): StreamInspector? = playerInspectors[player]

    private var crossfadeEnabled = false
    private var crossfadeDuration = 5000f
    private var crossfadeGapless = true
    private var crossmixMode = CrossmixMode.OFF
    private var crossmixSettings = CrossmixSettings.Default
    private var crossfadeTriggerJob: Job? = null

    private val secondaryPlayerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            Timber.tag(TAG).e(error, "Secondary player error")
            discardSecondary()
        }
    }

    private fun discardSecondary() {
        val old = secondaryPlayer ?: return
        secondaryPlayer = null
        old.removeListener(secondaryPlayerListener)
        playerCrossmixProcessors.remove(old)
        playerSilenceProcessors.remove(old)
        playerReplayGain.remove(old)
        playerTrackLevels.remove(old)
        playerSpectra.remove(old)
        playerInspectors.remove(old)
        unregisterEqualizer(old)
        old.release()
    }

    private var scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val binder = MusicBinder()

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection = MutableStateFlow(false)

    /** A stream that failed and is counting down to a skip; null when nothing has failed. */
    val streamFailure = MutableStateFlow<StreamFailure?>(null)
    private var failureJob: Job? = null
    private val isNetworkConnected = MutableStateFlow(false)
    // tracks live playback so background timers rest completely while paused
    private val isPlayingFlow = MutableStateFlow(false)

    private lateinit var audioQuality: com.mochyy.mochymusic.constants.AudioQuality

    // respects Data Saver first, then the app graph's quality node, falling back to AUTO if unplugged
    private val streamQuality: com.mochyy.mochymusic.constants.AudioQuality
        get() = when {
            com.mochyy.mochymusic.utils.DataSaver.isActive(this) -> com.mochyy.mochymusic.constants.AudioQuality.LOW
            com.mochyy.mochymusic.modules.graph.AppRoutes.usesQuality(com.mochyy.mochymusic.modules.graph.Slot.Stream, com.mochyy.mochymusic.modules.SourceModules.YouTubeId) -> audioQuality
            else -> com.mochyy.mochymusic.constants.AudioQuality.AUTO
        }
    private lateinit var ipVersion: IpVersion

    private var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null

    // Bumped whenever the queue is replaced, so in-flight loads for an old queue don't append to the new one.
    private var queueGeneration = 0
    private var pausedRestore: Queue? = null
    private var initialQueueLoading = false

    /** How this queue is shuffled while shuffle is on; back to plain with a new queue or once shuffle goes off. */
    val shuffleStyle = MutableStateFlow(ShuffleStyle.NORMAL)
    // a style held for on a page's shuffle button, for the queue that button is about to start
    private var nextShuffle: Pair<ShuffleStyle, Long>? = null
    private var pickedShuffle: Pair<Queue, ShuffleStyle>? = null
    private var smartJob: Job? = null
    private var smartRetryAt = 0L
    private var runwayJob: Job? = null

    // Radio source used to keep the queue going once the current queue runs out (infinite queue).
    private var infiniteSource: Queue? = null
    private val usedInfiniteSeeds = HashSet<String>()
    // Seeds whose radio couldn't be loaded (usually a network error), given another go on a retry.
    private val failedInfiniteSeeds = HashSet<String>()

    // retry the runway with a growing delay so a dry queue doesn't stay stuck on one song
    private var runwayRetryJob: Job? = null
    private var runwayRetries = 0

    // the settings cache lags a moment behind a write, so the service trusts what was just set until it catches up
    private var pendingInfiniteQueue: Boolean? = null
    // the queue is a radio someone asked for with Start radio, so it never runs dry with autoplay off
    private var radioByChoice = false

    // after autoplay finds nothing, wait a while before trying again instead of retrying on every song change
    private var autoplayPreviewRetryAt = 0L

    val currentMediaMetadata = MutableStateFlow<com.mochyy.mochymusic.models.MediaMetadata?>(null)
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    lateinit var playerVolume: MutableStateFlow<Float>
    val isMuted = MutableStateFlow(false)

    fun toggleMute() {
        val newMutedState = !isMuted.value
        isMuted.value = newMutedState

        player.volume = if (newMutedState) 0f else playerVolume.value
    }

    fun setMuted(muted: Boolean) {
        isMuted.value = muted

        player.volume = if (muted) 0f else playerVolume.value
    }

    /** audio pass's "turn these off": every setting that keeps songs off the exclusive output goes back to neutral, remembering how it was */
    fun clearPassBlockers() {
        // audio lab and the volume are read before anything changes; the preferences inside the same edit that clears them
        val lab = audioLab
        val volume = playerVolume.value
        scope.launch {
            dataStore.edit { prefs ->
                prefs[AudioPassRestoreKey] = passJson.encodeToString(PassBlockersBefore.of(prefs, lab, volume))
                prefs.clearPassBlockers()
            }
        }
        audioLab.clearPassBlockers()
        playerVolume.value = 1f
    }

    /** "turn these back on": everything "turn these off" switched off goes back to how it was */
    fun restorePassBlockers() {
        scope.launch {
            var before: PassBlockersBefore? = null
            dataStore.edit { prefs ->
                before = prefs[AudioPassRestoreKey]?.let { runCatching { passJson.decodeFromString<PassBlockersBefore>(it) }.getOrNull() }
                before?.let(prefs::restorePassBlockers)
                prefs.remove(AudioPassRestoreKey)
            }
            before?.let {
                audioLab.restorePassBlockers(it)
                playerVolume.value = it.playerVolume
            }
        }
    }

    /** whether there's a "turn these back on" waiting */
    val canRestorePassBlockers: Flow<Boolean> by lazy { dataStore.data.map { it[AudioPassRestoreKey] != null }.distinctUntilChanged() }

    fun setPreferredAudioDevice(deviceId: Int?) {
        preferredDeviceId = deviceId
        audioOutputs.select(deviceId)
    }

    // every player follows the picked output: crossmix and crossfade make new ones, which used to fall back to the default
    private fun applyOutputRoute(device: AudioDeviceInfo?) {
        playerCrossmixProcessors.keys.forEach { (it as? ExoPlayer)?.setPreferredAudioDevice(device) }
        if (::player.isInitialized) player.setPreferredAudioDevice(device)
        secondaryPlayer?.setPreferredAudioDevice(device)
        fadingPlayer?.setPreferredAudioDevice(device)
    }

    lateinit var sleepTimer: SleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: SimpleCache

    // The limit belongs to this cache instance and changes on restart.
    @Inject
    @PlayerCache
    @JvmField
    var playerCacheLimit: Int = 0

    @Inject
    @DownloadCache
    lateinit var downloadCache: SimpleCache
    private val resolvedStreamSources = java.util.concurrent.ConcurrentHashMap<String, String>()
    // Force playback: for each song, the providers that already failed on it, passed over next time
    private val failedSources = java.util.concurrent.ConcurrentHashMap<String, MutableSet<String>>()
    // when each song's first failure above was, so they're forgotten after FailedSourceMemoryMs
    private val failedSourcesAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** the request headers each source module stream needs, by its cache key */
    private val moduleStreamHeaders = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
    // which provider each song was last handed to (a module id, or "youtube")
    private val resolvedSourceIds = java.util.concurrent.ConcurrentHashMap<String, String>()
    // the providers picked by hand in stream info, by song; they win over the order until they stop having it
    private val forcedRoutes = java.util.concurrent.ConcurrentHashMap<String, ForcedRoute>()
    private val _playingFrom = MutableStateFlow<Map<String, PlayingFrom>>(emptyMap())
    /** where each song played from, for stream info's provider row */
    val playingFrom = _playingFrom.asStateFlow()
    /** stream info's "force change": stops, asks the picked provider up to 20 times, then reloads from it */
    val providerSwitch by lazy { ProviderSwitch({ scope }, ProviderSwitchHost()) }
    /** what each song is playing as, by media id, for the player's format badge */
    val streamFacts = MutableStateFlow<Map<String, StreamFacts>>(emptyMap())
    // songs this phone had no decoder for, and which provider's stream they were, for the toast
    private data class DecoderNotice(val text: String, val from: String?)
    private val decoderNotices = java.util.concurrent.ConcurrentHashMap<String, DecoderNotice>()
    private var lastAnnouncedSourceMediaId: String? = null
    lateinit var player: ExoPlayer
        private set
    private var secondaryPlayer: ExoPlayer? = null
    private var fadingPlayer: ExoPlayer? = null
    private var isCrossfading = false
    private var crossfadeJob: Job? = null

    // "blend skips": skips and backs cross over on two players, the neighbours' first seconds fetched ahead
    @Volatile private var skipBlend = false
    // how many songs coming up get their start fetched, so a few skips in a row still blend
    @Volatile private var blendAhead = 1
    /** gets the next songs ready while this one plays; how it works is at the top of Preloader.kt */
    val preloader by lazy { Preloader(this, sourceModules, playerCache, connectivityManager, PreloadHost()) }
    // when the song now loading took over, so the playback log can say how long it took to be ready
    private var songLoadingSince = 0L

    // "studio version for music videos": a music video plays its song's studio upload when there is one
    @Volatile private var studioForVideos = false
    // fast start: youtube starts a song at once while a lossless provider ahead of it is asked, and the lossless copy is faded in once it's loaded
    @Volatile private var fastStartUpgrade = true
    private val qualityUpgrader by lazy { QualityUpgradeDirector({ scope }, QualityUpgradeHost()) }
    /** the note the player shows while a song moves over to its better copy */
    val qualityUpgrade: StateFlow<QualityUpgradeNotice?> get() = qualityUpgrader.notice
    private class UpgradedStream(val providerId: String, val stream: com.mochyy.mochymusic.module.SourceStream, val at: Long = System.currentTimeMillis())
    // copies found lately, so the song coming round again plays its copy at once, and songs no provider ahead of youtube had
    private val upgradedStreams = java.util.concurrent.ConcurrentHashMap<String, UpgradedStream>()
    private val upgradeMissedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    // each player's listening time, so a song swapped onto its better copy counts as one listen with both parts added up
    private val playerStats = java.util.WeakHashMap<Player, PlaybackStatsListener>()
    private val carriedPlayTimeMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    // the outgoing song keeps its own normalisation until it's let go, a shared one got the next song's gain mid-fade
    private var fadingLoudnessEnhancer: LoudnessEnhancer? = null
    private var loudnessEnhancerSessionId = C.AUDIO_SESSION_ID_UNSET
    // set while Crossmix replays the song-change hooks for the song it just handed over to
    private var promotingCrossmix = false
    // the crossmix pack listening to songs, null for the built-in network
    @Volatile private var crossmixEngine: CrossmixEngine? = null
    /** which listener is on, so the transition editor can hear its two songs again when it changes; blank for the built-in one */
    val crossmixEngineKey = MutableStateFlow("")
    private var crossmixAnalysisInit = false
    private val crossmixAnalysisRepository by lazy {
        crossmixAnalysisInit = true
        CrossmixAnalysisRepository(applicationContext, engine = { crossmixEngine }) { createDataSourceFactory() }
    }
    // the stream info sheet's audio analysis; nothing is made until someone opens it
    private var audioAnalysisInit = false
    val audioAnalysis by lazy {
        audioAnalysisInit = true
        com.mochyy.mochymusic.playback.analysis.AudioAnalysisRepository(
            context = applicationContext,
            crossmix = crossmixAnalysisRepository,
            dataSourceFactory = { createDataSourceFactory() },
            playingStream = { mediaId -> playingStreams[mediaId] },
            mediaSourceFactory = ::analysisMediaSourceFactory,
        )
    }
    private var crossmixDirectorInit = false
    private val crossmixDirector by lazy {
        crossmixDirectorInit = true
        CrossmixDirector(scope, CrossmixHost(), crossmixAnalysisRepository)
    }
    private var mixItPreviewInit = false
    private val mixItPreview by lazy {
        mixItPreviewInit = true
        MixItPreviewController(scope, MixItPreviewHost())
    }
    /** live preview playhead & playback state for the Mix It Transition Editor */
    val mixItPreviewState: kotlinx.coroutines.flow.StateFlow<MixItPreviewState>
        get() = mixItPreview.state

    // active playlist's Mix It configuration, kept hot in memory from Room so schedule() never blocks
    private var activePlaylistId: String? = null
    private val activePlaylistIdFlow = MutableStateFlow<String?>(null)
    val activePlaylistIdState: kotlinx.coroutines.flow.StateFlow<String?> get() = activePlaylistIdFlow
    private val activePlaylistMixItEnabledFlow = MutableStateFlow(false)
    private val mixItPreviewActiveFlow = MutableStateFlow(false)
    private var mixItObserverJob: kotlinx.coroutines.Job? = null
    @Volatile private var activePlaylistMixItEnabled = false
    @Volatile private var activePlaylistFallback = com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT
    @Volatile private var activePlaylistTransitions: Map<Pair<String, String>, com.mochyy.mochymusic.db.entities.PlaylistTransition> = emptyMap()

    private fun observeActivePlaylistMixIt(playlistId: String?) {
        if (activePlaylistId == playlistId && (playlistId == null || mixItObserverJob?.isActive == true)) return
        activePlaylistId = playlistId
        activePlaylistIdFlow.value = playlistId
        mixItObserverJob?.cancel()
        mixItObserverJob = null
        activePlaylistMixItEnabled = false
        activePlaylistMixItEnabledFlow.value = false
        activePlaylistFallback = com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT
        activePlaylistTransitions = emptyMap()
        if (playlistId == null) return
        mixItObserverJob = scope.launch {
            kotlinx.coroutines.flow.combine(
                database.playlist(playlistId),
                database.playlistTransitions(playlistId),
            ) { playlist, transitions ->
                Triple(
                    playlist?.playlist?.mixItEnabled == true,
                    com.mochyy.mochymusic.mixit.MixItFallbackMode.fromName(playlist?.playlist?.mixItFallback),
                    transitions.associateBy { it.fromSongId to it.toSongId },
                )
            }.collect { (enabled, fallback, map) ->
                activePlaylistMixItEnabled = enabled
                activePlaylistMixItEnabledFlow.value = enabled
                activePlaylistFallback = fallback
                activePlaylistTransitions = map
                // Custom DSP transitions require offload disabled so the audio processor receives PCM
                if (enabled) runCatching { player.setOffloadEnabled(false) }
                crossmixDirector.onSettingsChanged()
                scheduleCrossfade()
            }
        }
    }

    private fun useCrossmixEngine(engine: CrossmixEngine?) {
        val key = engine?.key.orEmpty()
        crossmixEngine = engine
        if (crossmixEngineKey.value == key) return
        if (crossmixAnalysisInit) crossmixAnalysisRepository.forgetHeard()
        crossmixEngineKey.value = key
        crossmixDirector.onSettingsChanged()
    }

    fun startMixItPreview(
        outItem: MediaItem,
        inItem: MediaItem,
        transition: com.mochyy.mochymusic.db.entities.PlaylistTransition,
        outDurationMs: Long,
        inDurationMs: Long,
        outAnalysis: com.mochyy.mochymusic.crossmix.TrackAnalysis?,
        inAnalysis: com.mochyy.mochymusic.crossmix.TrackAnalysis?,
    ) {
        mixItPreview.start(outItem, inItem, transition, outDurationMs, inDurationMs, outAnalysis, inAnalysis)
    }

    fun stopMixItPreview() {
        if (mixItPreviewInit) mixItPreview.stop()
    }

    suspend fun analyzeTrackForMixIt(
        item: MediaItem,
        onPartial: ((com.mochyy.mochymusic.crossmix.TrackAnalysis) -> Unit)? = null,
    ): com.mochyy.mochymusic.crossmix.TrackAnalysis? =
        crossmixAnalysisRepository.analyze(item, wholeTrack = true, forEditor = true, onPartial = onPartial)

    fun cachedTrackAnalysis(mediaId: String): com.mochyy.mochymusic.crossmix.TrackAnalysis? =
        crossmixAnalysisRepository.cachedFromDisk(mediaId)

    fun cachedTrackBpm(mediaId: String): Int? =
        crossmixAnalysisRepository.cachedReliableBpm(mediaId)

    suspend fun fetchLyricsForMixIt(item: MediaItem): String? = withContext(Dispatchers.IO) {
        val stored = runCatching { database.lyrics(item.mediaId).first() }.getOrNull()?.takeIf { it.stillStands() }
        if (stored != null) return@withContext stored.lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
        val metadata = item.metadata ?: return@withContext null
        val found = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
            runCatching { lyricsHelper.getLyrics(metadata) }.getOrNull()
        } ?: return@withContext null
        if (!com.mochyy.mochymusic.lyrics.LyricsHelper.shouldCache(found)) return@withContext null
        runCatching {
            database.query { upsert(LyricsEntity.fromLookup(metadata.id, found.lyrics, found.provider)) }
        }
        found.lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
    }

    fun notifyMixItChanged(playlistId: String) {
        if (activePlaylistId == playlistId) {
            crossmixDirector.onSettingsChanged()
            scheduleCrossfade()
            return
        }
        // attach the playlist id to a live queue that came from it withot a tag, like a restored one
        if (activePlaylistId == null && player.mediaItemCount >= 2) {
            val currentTitle = queueTitle
            val currentId = player.currentMediaItem?.mediaId
            val nextIdx = player.nextMediaItemIndex
            val nextId = if (nextIdx != C.INDEX_UNSET) player.getMediaItemAt(nextIdx).mediaId else null
            scope.launch {
                val matches = withContext(Dispatchers.IO) {
                    val entity = database.playlistEntityBlocking(playlistId) ?: return@withContext false
                    val songIds = database.playlistSongs(playlistId).first().mapTo(HashSet()) { it.song.id }
                    val currentInPlaylist = currentId != null && currentId in songIds
                    val nextInPlaylist = nextId != null && nextId in songIds
                    (currentTitle != null && currentTitle == entity.name && currentInPlaylist) ||
                        (currentInPlaylist && nextInPlaylist)
                }
                if (matches && activePlaylistId == null) {
                    observeActivePlaylistMixIt(playlistId)
                    if (dataStore.get(PersistentQueueKey, true)) saveQueueToDisk(onlyChanges = true)
                }
            }
        }
    }
    // fades and layered effects for pause, play and skips; the app's buttons and the media session both go through it
    val transport by lazy { TransportTransitions({ scope }, TransportHost()) }
    /** Crossmix is playing two songs together right now, for the player's "Mixing…" note */
    val crossmixMixing = MutableStateFlow(false)
    // every line Crossmix decides, sent out as it happens so a test can pop each one up as a notification
    val crossmixStatus = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** plans this song's Crossmix hand-over, then jumps to just before it: for trying mixes out */
    fun testCrossmix() = crossmixDirector.testMix()

    /** the stream each song was handed to the player as, when it wasn't the plain YouTube one */
    private val playingStreams = java.util.concurrent.ConcurrentHashMap<String, com.mochyy.mochymusic.playback.custom.CustomStreamResult>()

    // streams opened only to be listened to (a music video matched against its song); a failure there isn't the user's playback failing
    private val listeningOnlyStreams: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    // matches a song's recording against its music video's, for the video background and for a music video's lyrics
    private var videoAudioSyncInit = false
    private val videoAudioSync by lazy {
        videoAudioSyncInit = true
        com.mochyy.mochymusic.lyrics.VideoAudioSync({ createDataSourceFactory() }, listeningOnlyStreams)
    }

    // where songId's recording sits inside videoId's, found by listening to both; null when they don't share it
    suspend fun matchSongToVideo(songId: String, videoId: String): com.mochyy.mochymusic.lyrics.SongVideoMap? {
        val current = withContext(Dispatchers.Main) { player.currentMediaItem }
        fun sourceOf(id: String): com.mochyy.mochymusic.lyrics.VideoAudioSync.Source {
            if (current != null && current.mediaId == id) {
                val (uri, key) = lyricsAudioSource(current)
                return com.mochyy.mochymusic.lyrics.VideoAudioSync.Source(uri, key, listeningOnly = false)
            }
            return com.mochyy.mochymusic.lyrics.VideoAudioSync.Source(id.toUri(), id, listeningOnly = true)
        }
        return videoAudioSync.match(sourceOf(songId), sourceOf(videoId))
    }

    /** Lyrics auto offset; the lyrics offset sheet starts it and shows how it's going. */
    private var lyricsAutoSyncInit = false
    val lyricsAutoSync by lazy {
        lyricsAutoSyncInit = true
        com.mochyy.mochymusic.lyrics.LyricsAutoSync(
            context = this,
            dataSourceFactory = { createDataSourceFactory() },
            saveOffset = { songId, offsetMs -> database.query { updateLyricsOffset(songId, offsetMs) } },
            onUnwatchedResult = ::announceLyricsSync,
        )
    }

    /** Lines the playing song's lyrics up with its singing: see [com.mochyy.mochymusic.lyrics.LyricsAutoSync]. */
    fun autoSyncLyrics(lines: List<com.mochyy.mochymusic.lyrics.LyricsEntry>, currentOffsetMs: Int) {
        val item = player.currentMediaItem ?: return
        val (uri, key) = lyricsAudioSource(item)
        val durationMs = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            ?: player.currentMetadata?.duration?.times(1_000L) ?: 0L
        lyricsAutoSync.start(item.mediaId, uri, key, durationMs, lines, currentOffsetMs)
    }

    // auto offset listens to the stream that's really playing, or the youtube one when that stream can't be read as one file
    private fun lyricsAudioSource(item: androidx.media3.common.MediaItem): Pair<android.net.Uri, String> {
        val stream = playingStreams[item.mediaId]
        if (stream != null && !stream.isHls && !stream.isDash && stream.widevineLicense == null && stream.decryptionKey == null) {
            return stream.streamUrl.toUri() to (stream.cacheKey ?: item.mediaId)
        }
        return (item.localConfiguration?.uri ?: item.mediaId.toUri()) to item.mediaId
    }

    /** A sync that finished with its sheet closed says how it went in the banner. */
    private fun announceLyricsSync(state: com.mochyy.mochymusic.lyrics.LyricsAutoSync.State) {
        val text = when (state) {
            is com.mochyy.mochymusic.lyrics.LyricsAutoSync.State.Synced -> getString(R.string.s3_lyrics_synced_banner)
            is com.mochyy.mochymusic.lyrics.LyricsAutoSync.State.Failed -> state.message
            else -> return
        }
        Handler(Looper.getMainLooper()).post { showBanner(text) }
    }

    private data class CrossfadeConfig(
        val mode: CrossmixMode,
        val enabled: Boolean,
        val durationSeconds: Float,
        val disableForGaplessAlbums: Boolean,
    )

    private lateinit var mediaSession: MediaLibrarySession

    // the line being sung on android auto's own player while a car is connected
    private var carLyrics: CarLyrics? = null

    // the line being sung floating over other apps, when it's turned on
    private var floatingLyrics: com.mochyy.mochymusic.floating.FloatingLyrics? = null

    // the line being sung as a live update, what hyperos shows on its island; android 16+ only, vivo's island gets it through carLyrics
    private var islandLyrics: IslandLyrics? = null

    // what android auto's templated player reads, handed over by the car app
    val platformSessionToken: android.media.session.MediaSession.Token
        get() = mediaSession.platformToken

    private val playerInitialized = MutableStateFlow(false)
    val isPlayerReady: kotlinx.coroutines.flow.StateFlow<Boolean> = playerInitialized.asStateFlow()

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow = _playerFlow.asStateFlow()

    private val playerSilenceProcessors = HashMap<Player, SilenceDetectorAudioProcessor>()
    private val playerReplayGain = HashMap<Player, com.mochyy.mochymusic.eq.audio.ReplayGainTags>()
    private val playerTrackLevels = HashMap<Player, com.mochyy.mochymusic.eq.audio.TrackLevel>()
    // each player's equaliser, so it's unregistered when that player goes (crossfades make many)
    private val playerEqProcessors = HashMap<Player, CustomEqualizerAudioProcessor>()
    private val playerCrossmixProcessors = HashMap<Player, CrossmixTransitionAudioProcessor>()
    // each player's ear for the visualizer; weak, so a player let go takes its own with it
    private val playerSpectra = java.util.WeakHashMap<Player, com.mochyy.mochymusic.playback.audio.AudioSpectrum>()

    /** what [player] is playing, as bands for the visualizer (the main thread's) */
    fun spectrumOf(player: Player): com.mochyy.mochymusic.playback.audio.AudioSpectrum? = playerSpectra[player]


    private val instantSilenceSkipEnabled = MutableStateFlow(false)

    private var isAudioEffectSessionOpened = false
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var eightDReverb: PresetReverb? = null
    private var eightDReverbSessionId = C.AUDIO_SESSION_ID_UNSET
    private lateinit var hapticAudioProcessor: HapticAudioProcessor

    /** When a play counts for Last.fm and Libre.fm; the scrobbler skips services that aren't signed in. */
    private val scrobbleTimer by lazy { ScrobbleTimer({ scope }, scrobbler) }

    // counts each youtube song people really listen to as a play on youtube, unless app behaviour turns it off
    private val playReporter by lazy { YouTubePlayReporter({ scope }, { player.currentPosition }) }

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val queueMoodChips = MutableStateFlow<List<com.mochyy.mochymusic.module.catalog.QueueChip>>(emptyList())
    val queueMoodLoading = MutableStateFlow(false)
    private var queueMoodSeedId: String? = null
    private var queueMoodJob: Job? = null

    private var originalQueueSize: Int = 0

    private var consecutivePlaybackErr = 0
    private var retryJob: Job? = null
    private var retryCount = 0
    private var silenceSkipJob: Job? = null

    // The signed URL, request headers and length must all describe the same stream.
    private class CachedSongUrl(
        val url: String,
        val expiresAtMs: Long,
        val tierKey: String,
        val headers: Map<String, String>,
        val contentLength: Long?,
    ) {
        fun resolve(spec: DataSpec): DataSpec = spec.buildUpon()
            .setUri(url)
            .setHttpRequestHeaders(spec.httpRequestHeaders + headers)
            .apply {
                if (spec.customData == null && contentLength != null && contentLength > 0) {
                    setCustomData(ChunkedStreamDataSource.ResolvedLength(contentLength))
                }
            }
            .build()
    }

    private val songUrlCache = java.util.concurrent.ConcurrentHashMap<String, CachedSongUrl>()

    // music video id to its studio upload id for this session, empty string when no studio upload exists
    private val studioIds = java.util.concurrent.ConcurrentHashMap<String, String>()

    // songs youtube refused that play their music video's sound instead, said once each time one starts
    private val musicVideoAudioSongs = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var lastMusicVideoNoticeId: String? = null

    private val bypassCacheForQualityChange = mutableSetOf<String>()

    private var currentMediaIdRetryCount = mutableMapOf<String, Int>()
    private val MAX_RETRY_PER_SONG = 3
    private val RETRY_DELAY_MS = 1000L
    private val STREAM_RETRY_INTERVAL_MS = 5000L

    private val recentlyFailedSongs = mutableSetOf<String>()
    private var failedSongsClearJob: Job? = null

    var castConnectionHandler: CastConnectionHandler? = null
        private set

    private val playerCard by lazy { PlayerCard(this) { mediaSession } }
    private var selfControllerFuture: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null
    private var unregisterMemoryTrim: (() -> Unit)? = null
    private var activeCardPlayer: OriginCardPlayer? = null
    private var crossfadePairListener: Pair<ExoPlayer, Player.Listener>? = null
    private var crossmixPairListener: Pair<ExoPlayer, Player.Listener>? = null
    private val appInForegroundFlow = MutableStateFlow(
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED),
    )
    @Volatile
    private var needsFinePositionWake = true

    /** true while in a listen 2gather room: the position is read finely and silence is never skipped, since either would pull this phone off the room's time */
    val roomMode = MutableStateFlow(false)

    /** true while following a host as a guest in a listen 2gather room: disables local autoplay, crossfade/crossmix, skip-on-failure, and deferred transport transitions so the guest stays locked to the room's single track */
    val roomGuestMode = MutableStateFlow(false)

    /** a tiny speed change (0.985 to 1.015) that pulls this phone back in step with the room; 1 outside a room */
    val roomSpeedNudge = MutableStateFlow(1f)
    // lyrics in the notification rest while nobody can see them
    private val screenOnFlow = MutableStateFlow(true)
    private var screenReceiverRegistered = false
    private val queueSaveMutex = kotlinx.coroutines.sync.Mutex()

    private val appLifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, _ ->
        val visible = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        val cameBack = visible && !appInForegroundFlow.value
        appInForegroundFlow.value = visible
        updateFinePositionWake()
        // the discord preview in settings skipped updates while hidden, so catch it up on the way back
        if (cameBack) publishPresence()
    }

    private val screenStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOnFlow.value = false
                    stopWidgetUpdates()
                    updateFinePositionWake()
                    com.mochyy.mochymusic.ui.player.lockscreen.LockScreenController.onScreenOff(this@MusicService, player.isPlaying)
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOnFlow.value = true
                    updateFinePositionWake()
                    if (player.isPlaying && widgetManager.hasTickingWidgets && widgetUpdateJob == null) {
                        startWidgetUpdates()
                    }
                    com.mochyy.mochymusic.ui.player.lockscreen.LockScreenController.onScreenOn(this@MusicService, player.isPlaying)
                }
                Intent.ACTION_USER_PRESENT -> {
                    com.mochyy.mochymusic.ui.player.lockscreen.LockScreenController.onUserPresent()
                }
            }
        }
    }

    // keeps the 100 ms position wake on only while the app, a lyric widget or a mix is following the position
    private fun updateFinePositionWake() {
        val screenInteractive = powerManager?.isInteractive != false
        val crossmixActive = crossmixDirectorInit && crossmixDirector.isArmingOrRunning
        needsFinePositionWake = appInForegroundFlow.value ||
            isCrossfading ||
            crossmixMixing.value ||
            crossmixActive ||
            (screenInteractive && widgetManager.hasTickingWidgets)
    }

    // floating, car, island lyrics and lock screen player follow the song after the app hides, so the playback thread reads their flags live
    private fun wantsFinePosition(): Boolean =
        needsFinePositionWake || roomMode.value || floatingLyrics?.isOpen == true || carLyrics?.isActive == true || islandLyrics?.isActive == true ||
            com.mochyy.mochymusic.ui.player.lockscreen.LockScreenController.isVisible

    // the session's new wrapper, with the old one let go so it can't keep a finished player alive
    private fun wrapSessionPlayer(base: ExoPlayer): OriginCardPlayer {
        activeCardPlayer?.detach()
        val wrapped = OriginCardPlayer(sessionPlayer(base)) { id ->
            currentSong.value?.takeIf { it.id == id }?.song?.liked == true
        }
        activeCardPlayer = wrapped
        return wrapped
    }

    private fun trimServiceCaches() {
        val now = System.currentTimeMillis()
        val keepIds = HashSet<String>(4)
        runCatching {
            player.currentMediaItem?.mediaId?.let(keepIds::add)
            val next = player.nextMediaItemIndex
            if (next in 0 until player.mediaItemCount) {
                keepIds.add(player.getMediaItemAt(next).mediaId)
            }
        }
        songUrlCache.entries.removeIf { (id, entry) -> id !in keepIds && entry.expiresAtMs <= now }
        if (songUrlCache.size > 64) {
            songUrlCache.keys.retainAll(keepIds)
        }
        moduleStreamHeaders.keys.removeIf { key -> keepIds.none { key.endsWith("|$it") || key == it } }
        resolvedStreamSources.keys.retainAll(keepIds)
        resolvedSourceIds.keys.retainAll(keepIds)
        failedSources.keys.retainAll(keepIds)
        failedSourcesAt.keys.retainAll(keepIds)
        decoderNotices.keys.retainAll(keepIds)
        playingStreams.keys.retainAll(keepIds)
        preloader.keepOnly(keepIds)
        recoveredSongs.retainAll(keepIds)
        musicVideoAudioSongs.retainAll(keepIds)
        forcedRoutes.keys.retainAll(keepIds)
        upgradedStreams.keys.retainAll(keepIds)
        upgradeMissedAt.keys.retainAll(keepIds)
        currentMediaIdRetryCount.keys.retainAll(keepIds)
        if (artistPhotos.size > 64) artistPhotos.clear()
        if (artistPhotoAsked.size > 128) artistPhotoAsked.clear()
        if (usedInfiniteSeeds.size > 64) usedInfiniteSeeds.clear()
        if (failedInfiniteSeeds.size > 64) failedInfiniteSeeds.clear()
        streamFacts.update { all -> all.filterKeys { it in keepIds } }
        _playingFrom.update { all -> all.filterKeys { it in keepIds } }
        playerCrossmixProcessors.values.forEach { it.releaseIdleBuffers() }
        if (crossmixAnalysisInit) crossmixAnalysisRepository.trimMemory()
        if (audioAnalysisInit) audioAnalysis.trimMemory()
        scope.launch { widgetManager.trimMemory(isPlaying = player.isPlaying) }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesAdded(addedDevices)
            // music comes over a2dp; sco is the call line, which some earbuds open on their own as they come out
            val hasBluetooth = addedDevices?.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } == true

            if (hasBluetooth) {
                if (dataStore.get(ResumeOnBluetoothConnectKey, false)) {
                    if (player.playbackState == Player.STATE_READY && !player.isPlaying) {
                        player.play()
                    }
                }
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesRemoved(removedDevices)
            if (removedDevices?.any { it.isSink } == true) forgetPendingResumes()
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true

        playerInitialized.value = false

        playerCard.start()
        setMediaNotificationProvider(playerCard.provider())
        audioOutputs.onRouteChanged = ::applyOutputRoute
        audioOutputs.preferUsb = dataStore.get(PreferUsbDacKey, false)
        audioOutputs.passthrough = dataStore.get(UsbPassthroughKey, false)
        audioOutputs.resampler = dataStore.get(HiFiResamplerKey, false)
        audioFx.normalize = dataStore.get(AudioNormalizationKey, true)
        audioOutputs.start()
        audioPass.start()
        player = createExoPlayer()
        player.addListener(this@MusicService)
        scope.launch {
            audioLab.eightD.collect(::updateEightDReverb)
        }
        observeOutputSettings()
        dropLocalSongCopies()
        serviceSyncEngine.syncConnectedInBackground()
        sleepTimer = SleepTimer(scope, player)
        player.addListener(sleepTimer)

        scope.launch {
            dataStore.data
                .map { prefs ->
                    Triple(
                        prefs[MusicHapticsEnabledKey] ?: false,
                        prefs[MusicHapticsSensitivityKey]?.toEnum(HapticSensitivity.MEDIUM) ?: HapticSensitivity.MEDIUM,
                        prefs[com.mochyy.mochymusic.constants.HapticFocusKey]?.toEnum(com.mochyy.mochymusic.constants.HapticFocus.VIBE)
                            ?: com.mochyy.mochymusic.constants.HapticFocus.VIBE,
                    )
                }
                .distinctUntilChanged()
                .collect { (enabled, sensitivity, focus) ->
                    hapticAudioProcessor.enabled = enabled
                    hapticAudioProcessor.sensitivity = sensitivity
                    hapticAudioProcessor.focus = focus
                }
        }

        playerInitialized.value = true
        Timber.tag(TAG).d("Player successfully initialized")

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            service = this@MusicService
            toggleLike = ::toggleLike
            setLiked = ::setLiked
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
        }
        val cardPlayer = wrapSessionPlayer(player)
        scope.launch {
            currentSong.map { it?.id to (it?.song?.liked == true) }.distinctUntilChanged().collect { activeCardPlayer?.refresh() }
        }
        mediaSession =
            MediaLibrarySession
                .Builder(this, cardPlayer, mediaLibrarySessionCallback)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                // the same cover comes back done at once, so a new car lyric line doesn't blank the picture while it loads again
                ).setBitmapLoader(CacheBitmapLoader(CoilBitmapLoader(this, scope)))
                .build()
        screenOnFlow.value = powerManager?.isInteractive != false
        val originIsland = hasOriginIsland(this)
        carLyrics = CarLyrics(
            this, CarLyricsSource(database, lyricsHelper), currentMediaMetadata, { player }, cardPlayer.wrappedPlayer as CarLyricsPlayer, scope, screenOnFlow,
            islandOnTitle = originIsland,
        ).also { it.start() }
        floatingLyrics = com.mochyy.mochymusic.floating.FloatingLyrics(
            this, database, CarLyricsSource(database, lyricsHelper), currentMediaMetadata, playerFlow, scope,
        ).also { it.start() }
        if (Build.VERSION.SDK_INT >= 36 && !originIsland) {
            islandLyrics = IslandLyrics(this, CarLyricsSource(database, lyricsHelper), currentMediaMetadata, { player }, scope, screenOnFlow)
                .also { it.start() }
        }
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(appLifecycleObserver)
        // a paired computer or phone keeps seeing and steering the music here after mochy's screen is gone, like spotify's devices
        LinkPlayer.musicStarted {
            PlayerConnection(this, binder, database, scope).also { it.isUiVisible.value = false }
        }
        if (!isTelevision() && PhoneLinkHost.hasPairedDevices(this)) phoneLink.get().musicStarted()
        if (!screenReceiverRegistered) {
            val screenFilter = android.content.IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                screenStateReceiver,
                screenFilter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenReceiverRegistered = true
        }
        updateFinePositionWake()
        player.repeatMode = dataStore.get(RepeatModeKey, REPEAT_MODE_OFF)

        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            player.shuffleModeEnabled = dataStore.get(ShuffleModeKey, false)
            if (player.shuffleModeEnabled) shuffleStyle.value = dataStore.get(ShuffleStyleKey).toEnum(ShuffleStyle.NORMAL)
        }

        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        selfControllerFuture = controllerFuture
        controllerFuture.addListener({ runCatching { controllerFuture.get() } }, MoreExecutors.directExecutor())

        // prune unbounded per-track caches when the ui hides while leaving playback and dac intact
        unregisterMemoryTrim = com.mochyy.mochymusic.utils.AppMemory.register { level ->
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                scope.launch { trimServiceCaches() }
            }
        }

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)

        audioQuality = dataStore.get(AudioQualityKey).toEnum(com.mochyy.mochymusic.constants.AudioQuality.AUTO)
        ipVersion = dataStore.get(IpVersionKey).toEnum(IpVersion.AUTO)
        // a saved volume near zero is left over from an old bug and started the app silent, so it resets to the default
        playerVolume = MutableStateFlow(
            dataStore.get(PlayerVolumeKey, 1f).coerceIn(0f, 1f).let { if (it < MinRestoredVolume) 1f else it },
        )

        initializeCast()

        // audio fx speed and pitch go on the playing player, the equalizer and effects update live without a reload
        scope.launch {
            // a song with its own speed and pitch plays at those, every other song at audio lab's
            combine(audioLab.playback, songTuning.all, currentMediaMetadata, roomSpeedNudge) { settings, tunings, metadata, nudge ->
                val base = tunings[metadata?.id]?.let { PlaybackParameters(it.speed, it.pitch) }
                    ?: PlaybackParameters(settings.speed, settings.pitch)
                // the room's nudge rides on top; pitch stays, so it can't be heard
                if (nudge == 1f) base else PlaybackParameters(base.speed * nudge, base.pitch)
            }
                .distinctUntilChanged()
                // a dragged slider sends dozens of steps a second; the player takes the latest one at most every SpeedApplyGapMs
                .conflate()
                .collect { params ->
                    if (player.playbackParameters != params) player.playbackParameters = params
                    delay(SpeedApplyGapMs)
                }
        }

        // a song given its own eq preset in its edit sheet plays through it, every other song through audio lab's curve
        scope.launch {
            combine(songTuning.eqPresets, audioLab.presets, currentMediaMetadata) { picks, _, metadata ->
                picks[metadata?.id]?.let(audioLab::presetById)
            }
                .distinctUntilChanged()
                .collect { audioLab.useSongPreset(it) }
        }

        // the hand edits from the song edit sheet, kept in memory for building queue items and the player
        com.mochyy.mochymusic.songedit.SongEdits.follow(database, scope)
        scope.launch {
            com.mochyy.mochymusic.songedit.SongEdits.all.collect {
                val raw = player.currentMetadata ?: return@collect
                val applied = com.mochyy.mochymusic.songedit.SongEdits.applyTo(raw)
                if (currentMediaMetadata.value != applied) {
                    currentMediaMetadata.value = applied
                    publishPresence()
                }
            }
        }

        scope.launch {
            connectivityObserver.networkStatus.collect { isConnected ->
                isNetworkConnected.value = isConnected
                if (isConnected && waitingForNetworkConnection.value) {
                    triggerRetry()
                }

                // a status that didn't go through while offline goes now, not at the next song
                if (isConnected) discordPresence.nudge()
            }
        }

        var isFirstQualityEmit = true
        scope.launch {
            dataStore.data
                .map { it[AudioQualityKey]?.let { value ->
                    com.mochyy.mochymusic.constants.AudioQuality.entries.find { it.name == value }
                } ?: com.mochyy.mochymusic.constants.AudioQuality.AUTO }
                .distinctUntilChanged()
                .collect { newQuality ->
                    val oldQuality = audioQuality
                    audioQuality = newQuality

                    if (isFirstQualityEmit) {
                        isFirstQualityEmit = false
                        Timber.tag("MusicService").i("QUALITY INIT: $newQuality")
                        return@collect
                    }

                    Timber.tag("MusicService").i("QUALITY CHANGED: $oldQuality -> $newQuality")

                    // drop every cached URL from the previous quality tier so queued tracks also fetch at the new tier
                    songUrlCache.clear()

                    val mediaId = player.currentMediaItem?.mediaId ?: return@collect
                    // a downloaded song plays its own file, so the new quality only applies to what streams from now on
                    if (isFullyDownloaded(mediaId)) return@collect
                    val currentPosition = player.currentPosition
                    val wasPlaying = player.playWhenReady
                    val currentIndex = player.currentMediaItemIndex

                    Timber.tag("MusicService").i("RELOADING STREAM: $mediaId at position ${currentPosition}ms")

                    bypassCacheForQualityChange.add(mediaId)

                    // stop first, dropping the spans under a running loader blocked the main thread
                    player.stop()
                    withContext(Dispatchers.IO) {
                        runCatching { playerCache.removeResource(mediaId) }
                            .onFailure { Timber.tag("MusicService").e(it, "Failed to clear cache for $mediaId") }
                    }
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()
                    player.playWhenReady = wasPlaying
                }
        }

        var isFirstIpVersionEmit = true
        scope.launch {
            dataStore.data
                .map { it[IpVersionKey]?.toEnum(IpVersion.AUTO) ?: IpVersion.AUTO }
                .distinctUntilChanged()
                .collect { newIpVersion ->
                    val oldIpVersion = ipVersion
                    ipVersion = newIpVersion

                    if (isFirstIpVersionEmit) {
                        isFirstIpVersionEmit = false
                        return@collect
                    }

                    Timber.tag("MusicService").i("IP VERSION CHANGED: $oldIpVersion -> $newIpVersion")

                    val mediaId = player.currentMediaItem?.mediaId ?: return@collect
                    val currentPosition = player.currentPosition
                    val currentIndex = player.currentMediaItemIndex
                    val wasPlaying = player.isPlaying

                    songUrlCache.remove(mediaId)

                    player.stop()
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()
                    if (wasPlaying) {
                        player.play()
                    }
                }
        }

        combine(playerVolume, isMuted) { volume, muted ->
            if (muted) 0f else volume
        }.collectLatest(scope) {
            // fades set the volume themselves each frame scaled by this, setting it mid-blend made the new song jump to full
            if (!transport.isFading && !isCrossfading) player.volume = it
            // guard with crossmixDirectorInit so startup doesn't eagerly boot crossmix when unused
            if (crossmixDirectorInit && crossmixDirector.isTransitioning) fadingPlayer?.volume = it
        }

        // block audio recording in security & privacy: app-wide for every player made from now on, and the playing one is moved over straight away
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            dataStore.data.map { it[BlockAudioCaptureKey] ?: false }.distinctUntilChanged().collect(scope) { block ->
                audioManager.setAllowedCapturePolicy(if (block) android.media.AudioAttributes.ALLOW_CAPTURE_BY_SYSTEM else android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL)
                val attributes = musicAttributes(block)
                if (player.audioAttributes != attributes) player.setAudioAttributes(attributes, false)
            }
        }

        playerVolume.debounce(1000).collect(scope) { volume ->
            dataStore.edit { settings ->
                settings[PlayerVolumeKey] = volume
            }
        }

        val labSound = combine(
            combine(audioLab.eq, audioLab.reverb, audioLab.loudness, ::Triple),
            audioLab.spatial,
            audioLab.playback,
            audioLab.volume,
            audioLab.stage,
        ) { (eq, reverb, loudness), spatial, playback, volume, stage ->
            LabSound(eq, reverb, loudness, spatial, playback, volume, stage.enabled)
        }.combine(audioLab.mixer.state) { lab, mixer -> lab.copy(mixer = mixer.enabled) }
        combine(dataStore.data, labSound, playerVolume, activePlaylistMixItEnabledFlow) { prefs, lab, volume, mixIt ->
            val blockers = passBlockersOf(prefs, lab, volume)
            // its own reason: the crossfade switch can't turn a playlist's mix it off, so naming it crossfade left people stuck
            if (mixIt) blockers + com.mochyy.mochymusic.playback.audio.pass.PassBlocker.PLAYLIST_MIX_IT else blockers
        }
            .distinctUntilChanged()
            .collect(scope) { _passBlockers.value = it }

        combine(dataStore.data, passBlockers) { prefs, blockers ->
            PassSettings(
                enabled = prefs[UsbPassthroughKey] ?: false,
                mode = prefs[AudioPassModeKey].toEnum(AudioPassMode.Default),
                blocked = blockers.isNotEmpty(),
                fixedVolume = prefs[AudioPassFixedVolumeKey] ?: false,
                driver = prefs[UsbDriverKey].toEnum(com.mochyy.mochymusic.playback.audio.pass.UsbDriver.MOCHY),
                everyRate = prefs[AudioPassEveryRateKey] ?: false,
            )
        }.distinctUntilChanged().collect(scope) { audioPass.update(it.enabled, it.mode, it.blocked, it.fixedVolume, it.driver, it.everyRate) }

        currentSong.debounce(1000).collect(scope) { song ->
            updateNotification()
            updateWidgetUI(player.isPlaying)
        }

        combine(
            currentMediaMetadata.distinctUntilChangedBy { it?.id },
            dataStore.data.map { it[ShowLyricsKey] ?: false }.distinctUntilChanged(),
            appInForegroundFlow,
        ) { mediaMetadata, showLyrics, visible ->
            Triple(mediaMetadata, showLyrics, visible)
        }.collectLatest(scope) { (mediaMetadata, showLyrics, visible) ->
            // skip background lyrics fetches when the ui is hidden so track changes don't wake every lyrics provider
            if (visible && showLyrics && mediaMetadata != null && database.lyrics(mediaMetadata.id)
                    .first()?.stillStands() != true
            ) {
                // brief debounce so rapid track skips cancel before hitting any lyrics server
                delay(350)
                val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata)
                // offline or packs still loading: nothing was asked; try again once ready
                if (com.mochyy.mochymusic.lyrics.LyricsHelper.shouldCache(lyricsWithProvider)) {
                    database.query {
                        upsert(LyricsEntity.fromLookup(mediaMetadata.id, lyricsWithProvider.lyrics, lyricsWithProvider.provider))
                    }
                }
            }
        }

        dataStore.data
            .map { prefs ->
                Triple(
                    prefs[TransportFadeEnabledKey] ?: true,
                    prefs[TransportFadeSecondsKey] ?: TransportFadeDefaultSeconds,
                    prefs[TransportEffectKey].toEnum(TransportEffect.OFF),
                )
            }
            .distinctUntilChanged()
            .collect(scope) { (enabled, seconds, effect) ->
                transport.enabled = enabled
                transport.lengthMs = seconds.coerceIn(TransportFadeMinSeconds, TransportFadeMaxSeconds) * 1_000f
                transport.effect = effect
            }

        combine(dataStore.data, roomMode) { prefs, inRoom -> ((prefs[SkipSilenceKey] ?: false) && !inRoom) to (prefs[SkipSilenceInstantKey] ?: false) }
            .distinctUntilChanged()
            .collectLatest(scope) { (skipSilence, instantSkip) ->
                player.skipSilenceEnabled = skipSilence
                secondaryPlayer?.skipSilenceEnabled = skipSilence

                val enableInstant = skipSilence && instantSkip
                instantSilenceSkipEnabled.value = enableInstant

                playerSilenceProcessors.values.forEach { processor ->
                    processor.instantModeEnabled = enableInstant
                    if (!enableInstant) {
                        processor.resetTracking()
                    }
                }

                if (!enableInstant) {
                    silenceSkipJob?.cancel()
                }
            }

        dataStore.data
            .map { it[MixWithOtherAppsKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) { mix ->
                mixWithOtherApps = mix
                if (mix) startMixingWithOtherApps() else stopMixingWithOtherApps()
            }

        combine(
            currentFormat,
            dataStore.data
                .map { it[AudioNormalizationKey] ?: true }
                .distinctUntilChanged(),
        ) { format, normalizeAudio ->
            format to normalizeAudio
        }.collectLatest(scope) { (format, normalizeAudio) ->
            audioFx.normalize = normalizeAudio
            setupLoudnessEnhancer()
        }

        // offload skips the app's own audio processing, so the equalizer and effects would go silent
        combine(
            dataStore.data.map { it[AudioOffload] ?: false },
            dataStore.data.map { transitionModeOf(it) != CrossmixMode.OFF },
            audioLab.shapesSound,
            activePlaylistMixItEnabledFlow,
        ) { offloadPref, transitions, shapesSound, mixIt ->
             offloadPref && !transitions && !shapesSound && !mixIt
        }.distinctUntilChanged()
        .collectLatest(scope) { useOffload ->
             player.setOffloadEnabled(useOffload)
             secondaryPlayer?.setOffloadEnabled(useOffload)
        }

        // the artist picture and codec turn up a moment after the song starts, so discord waits for them
        currentSong.collect(scope) { publishPresence() }
        streamFacts.map { facts -> player.currentMediaItem?.mediaId?.let { facts[it] } }
            .distinctUntilChanged()
            .collect(scope) { publishPresence() }

        dataStore.data
            .map { prefs ->
                Triple(
                    prefs[ScrobbleDelayPercentKey] ?: ScrobbleTimer.DEFAULT_PLAYED_FRACTION,
                    prefs[ScrobbleMinSongDurationKey] ?: ScrobbleTimer.DEFAULT_MIN_SONG_SECONDS,
                    prefs[ScrobbleDelaySecondsKey] ?: ScrobbleTimer.DEFAULT_MAX_WAIT_SECONDS,
                )
            }
            .distinctUntilChanged()
            .collect(scope) { (playedFraction, minSongSeconds, maxWaitSeconds) ->
                scrobbleTimer.playedFraction = playedFraction
                scrobbleTimer.minSongSeconds = minSongSeconds
                scrobbleTimer.maxWaitSeconds = maxWaitSeconds
            }

        dataStore.data
            .map { prefs ->
                // offline mode keeps every play on the phone too
                val enabled = (prefs[YtReportPlaysKey] ?: true) && prefs[OfflineModeKey] != true
                enabled to ((prefs[HistoryDuration] ?: 30f) * 1000).toLong()
            }
            .distinctUntilChanged()
            .collect(scope) { (enabled, countAfterMs) ->
                playReporter.isEnabled = enabled
                playReporter.countAfterMs = countAfterMs
            }

        dataStore.data.map { prefs ->
            val mode = transitionModeOf(prefs)
            val enabled = mode != CrossmixMode.OFF
            val duration = when (mode) {
                CrossmixMode.AUTO_CROSSFADE -> 5f
                CrossmixMode.MANUAL_CROSSFADE -> (prefs[CrossfadeDurationKey] ?: 5f).coerceIn(1f, 30f)
                CrossmixMode.CROSSMIX -> (prefs[CrossfadeDurationKey] ?: 12f).coerceIn(8f, 20f)
                CrossmixMode.OFF -> prefs[CrossfadeDurationKey] ?: 5f
            }
            CrossfadeConfig(mode, enabled, duration, prefs[CrossfadeGaplessKey] ?: true)
        }
            .distinctUntilChanged()
            .collect(scope) { config ->
                val changed = crossmixMode != config.mode ||
                    crossfadeEnabled != config.enabled ||
                    crossfadeDuration != config.durationSeconds * 1000f ||
                    crossfadeGapless != config.disableForGaplessAlbums
                crossmixMode = config.mode
                crossfadeEnabled = config.enabled
                crossfadeDuration = config.durationSeconds * 1000f
                crossfadeGapless = config.disableForGaplessAlbums
                if (changed) {
                    crossmixDirector.onSettingsChanged()
                    scheduleCrossfade()
                }
            }

        // how crossmix mixes; a change re-plans the mix coming up the new way
        dataStore.data.map { prefs ->
            CrossmixSettings(
                length = prefs[CrossmixLengthKey].toEnum(CrossmixLength.MEDIUM),
                tempoMatch = prefs[CrossmixTempoMatchKey].toEnum(CrossmixTempoMatch.FULL),
                style = prefs[CrossmixStyleKey]?.takeIf { it != CrossmixStyleAuto }?.let { name -> CrossmixStyle.entries.firstOrNull { it.name == name } },
                stunts = prefs[CrossmixStuntsKey] ?: true,
                alwaysMix = prefs[CrossmixAlwaysMixKey] ?: true,
            )
        }
            .distinctUntilChanged()
            .collect(scope) { settings ->
                val changed = crossmixSettings != settings
                crossmixSettings = settings
                if (changed) crossmixDirector.onSettingsChanged()
            }

        // the picked listener; a pack switched off, removed or updated changes it just like a new pick
        combine(
            dataStore.data.map { it[CrossmixEngineKey].orEmpty() }.distinctUntilChanged(),
            sourceModules.entries,
        ) { id, _ -> if (id.isBlank()) null else sourceModules.crossmixEngine(id) }
            .flowOn(Dispatchers.IO)
            .collect(scope, ::useCrossmixEngine)

        dataStore.data
            .map { Triple(it[SkipBlendKey] ?: false, it[StudioForVideosKey] ?: false, it[SkipBlendAheadKey] ?: 1) }
            .distinctUntilChanged()
            .collect(scope) { (blend, studio, ahead) ->
                val studioChanged = studioForVideos != studio
                skipBlend = blend
                studioForVideos = studio
                blendAhead = ahead.coerceIn(1, SkipBlendAheadMax)
                if (studioChanged) {
                    songUrlCache.clear()
                }
                preloader.refresh()
            }

        dataStore.data
            .map { (it[ProviderWaitKey] ?: ProviderWaitDefaultSeconds).coerceIn(ProviderWaitMinSeconds, ProviderWaitMaxSeconds) }
            .distinctUntilChanged()
            .collect(scope) { seconds -> com.mochyy.mochymusic.modules.ProviderWait.ms = seconds * 1000L }

        dataStore.data
            .map { it[FastStartUpgradeKey] ?: true }
            .distinctUntilChanged()
            .collect(scope) { enabled ->
                val changed = fastStartUpgrade != enabled
                fastStartUpgrade = enabled
                if (!enabled) {
                    cancelQualityUpgrade()
                } else if (changed && isPlayerReady.value) {
                    player.currentMediaItem?.mediaId?.let { maybeStartQualityUpgrade(it) }
                }
            }

        dataStore.data
            .map(PreloadSettings::from)
            .distinctUntilChanged()
            .collect(scope, preloader::onSettingsChanged)

        // restore persisted queue files off the main thread and apply player state right after queue load without a racy delay
        if (dataStore.get(PersistentQueueKey, true)) {
            scope.launch(Dispatchers.IO) {
                val restoredQueue = filesDir.resolve(PERSISTENT_QUEUE_FILE)
                    .takeIf { it.exists() }
                    ?.let { queueFile ->
                        runCatching {
                            queueFile.inputStream().use { fis ->
                                ObjectInputStream(fis).use { oos ->
                                    (oos.readObject() as PersistQueue).toQueue().withRestoredManualSongs()
                                }
                            }
                        }.onFailure { error ->
                            Timber.tag(TAG).w(error, "Failed to restore persisted queue, clearing data")
                            clearPersistedQueueFiles()
                        }.getOrNull()
                    }

                val restoredAutomix = filesDir.resolve(PERSISTENT_AUTOMIX_FILE)
                    .takeIf { it.exists() }
                    ?.let { automixFile ->
                        runCatching {
                            automixFile.inputStream().use { fis ->
                                ObjectInputStream(fis).use { oos ->
                                    (oos.readObject() as PersistQueue).items.map { it.toMediaItem() }
                                }
                            }
                        }.onFailure { error ->
                            Timber.tag(TAG).w(error, "Failed to restore automix queue, clearing data")
                            clearPersistedQueueFiles()
                        }.getOrNull()
                    }

                val restoredPlayerState = filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE)
                    .takeIf { it.exists() }
                    ?.let { playerStateFile ->
                        runCatching {
                            playerStateFile.inputStream().use { fis ->
                                ObjectInputStream(fis).use { oos ->
                                    oos.readObject() as PersistPlayerState
                                }
                            }
                        }.onFailure { error ->
                            Timber.tag(TAG).w(error, "Failed to read player state, clearing data")
                            clearPersistedQueueFiles()
                        }.getOrNull()
                    }

                if (restoredAutomix != null) {
                    automixItems.value = restoredAutomix
                }

                if (restoredQueue != null || restoredPlayerState != null) {
                    playerInitialized.first { it }
                    withContext(Dispatchers.Main) {
                        if (!isActive) return@withContext
                        if (restoredQueue != null) {
                            // play tapped on a widget or an old card before the queue was back, so it starts now
                            val playTapped = player.mediaItemCount == 0 && player.playWhenReady
                            if (player.mediaItemCount == 0 && !player.playWhenReady) pausedRestore = restoredQueue
                            playQueue(
                                queue = restoredQueue,
                                playWhenReady = playTapped,
                            )
                        }
                        if (restoredPlayerState != null) {
                            if (restoredPlayerState.volume >= MinRestoredVolume) {
                                playerVolume.value = restoredPlayerState.volume
                            }
                            if (restoredPlayerState.currentMediaItemIndex in 0 until player.mediaItemCount) {
                                player.seekTo(restoredPlayerState.currentMediaItemIndex, restoredPlayerState.currentPosition)
                            }
                        }
                    }
                }
            }
        }

        // save playback position only while playing, so a paused service causes zero background wakeups
        scope.launch {
            while (isActive) {
                isPlayingFlow.first { it }
                delay(30.seconds)
                if (dataStore.get(PersistentQueueKey, true) && player.isPlaying) {
                    saveQueueToDisk(onlyChanges = true)
                }
            }
        }
    }

    private fun createExoPlayer(
        publish: Boolean = true,
        mediaSourceFactory: androidx.media3.exoplayer.source.MediaSource.Factory? = null,
        upgradeProvider: String? = null,
    ): ExoPlayer {
        val eqProcessor = CustomEqualizerAudioProcessor()
        equalizerService.addAudioProcessor(eqProcessor)
        // this player's song's ReplayGain, read from its file's tags when its tracks change
        val replayGain = com.mochyy.mochymusic.eq.audio.ReplayGainTags()
        // and its own "even out songs" level: one shared level let a mix's next song play at the old song's
        val trackLevel = com.mochyy.mochymusic.eq.audio.TrackLevel()
        // the mixer comes first of the effects, so it still sees a surround song's own channels before the room folds them
        val mixerProcessor = com.mochyy.mochymusic.eq.mixer.MixerAudioProcessor(audioLab.mixer)
        val stageProcessor = com.mochyy.mochymusic.eq.audio.StageAudioProcessor(audioFx)
        val spatialProcessor = SpatialAudioProcessor(audioFx)
        val reverbProcessor = ReverbAudioProcessor(audioFx)
        val loudnessProcessor = LoudnessAudioProcessor(audioFx, trackLevel)
        val eightDProcessor = EightDAudioProcessor(audioFx)

        val silenceProcessor = SilenceDetectorAudioProcessor { handleLongSilenceDetected() }
        val crossmixProcessor = CrossmixTransitionAudioProcessor()
        val spectrum = com.mochyy.mochymusic.playback.audio.AudioSpectrum()
        val inspector = StreamInspector()

        val hapticVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

        hapticAudioProcessor = HapticAudioProcessor { amplitude, isBassKick ->
            scope.launch(Dispatchers.Default) {
                delay(150)
                try {
                    if (hapticVibrator.hasVibrator()) {
                        val scale = (amplitude / 255f).coerceIn(0.01f, 1f)

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            if (isBassKick && hapticVibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {

                                val effect = VibrationEffect.startComposition()
                                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, scale)
                                    .compose()
                                hapticVibrator.vibrate(effect)
                            } else if (hapticVibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {

                                val effect = VibrationEffect.startComposition()
                                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, scale)
                                    .compose()
                                hapticVibrator.vibrate(effect)
                            } else if (hapticVibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
                                val effect = VibrationEffect.startComposition()
                                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, scale)
                                    .compose()
                                hapticVibrator.vibrate(effect)
                            } else if (hapticVibrator.hasAmplitudeControl()) {
                                hapticVibrator.vibrate(VibrationEffect.createOneShot(20, amplitude))
                            }
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hapticVibrator.hasAmplitudeControl()) {
                            hapticVibrator.vibrate(VibrationEffect.createOneShot(20, amplitude))
                        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && isBassKick) {
                            // android 7 has no vibration effect so it gets a plain buzz on the kick, newer phones withot amplitude control stay silent
                            @Suppress("DEPRECATION")
                            hapticVibrator.vibrate(20)
                        }
                    }
                } catch (e: Exception) {
                    Timber.e(e, "Error processing haptics")
                }
            }
        }

        val skipSilence = dataStore.get(SkipSilenceKey, false)
        val instantSkip = dataStore.get(SkipSilenceInstantKey, false)
        silenceProcessor.instantModeEnabled = skipSilence && instantSkip

        // 15 s always, so a 24/192 dac stream keeps it even past the 6 mb cap, then up to 60 s while it fits under the cap so a weak signal doesn't stall the song
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
            .setTargetBufferBytes(6 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val chainProcessor = com.mochyy.mochymusic.playback.audio.AudioFxChainProcessor(
            eq = eqProcessor,
            mixer = mixerProcessor,
            stage = stageProcessor,
            spatial = spatialProcessor,
            reverb = reverbProcessor,
            loudness = loudnessProcessor,
            eightD = eightDProcessor,
            seatPan = com.mochyy.mochymusic.eq.audio.SeatPanAudioProcessor(),
            silence = silenceProcessor,
            haptic = hapticAudioProcessor,
            crossmix = crossmixProcessor,
        )

        val player = ExoPlayer.Builder(this)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory ?: createMediaSourceFactory())
            .setRenderersFactory(createRenderersFactory(chainProcessor, crossmixProcessor, replayGain, trackLevel, spectrum, inspector, mixerProcessor))
            .setHandleAudioBecomingNoisy(true)
            // local wake lock keeps background audio smooth without locking the wifi radio out of power-save mode
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setAudioAttributes(musicAttributes(), false)
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .setDeviceVolumeControlEnabled(true)
            // wake the playback loop when the audio buffer needs more, not every 10 ms: it was a third of a core in the background
            .experimentalSetDynamicSchedulingEnabled(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                replayGain.update(tracks)
                // a mix's next song gets its level before it's heard, not when it takes over
                if (player !== this@MusicService.player) updateTrackLevel(player)
                val mediaId = player.currentMediaItem?.mediaId
                chainProcessor.providerId = if (player === qualityUpgrader.standby) {
                    upgradeProvider
                } else mediaId?.let { playingFrom.value[it]?.providerId }
                val format = StreamFacts.selectedAudio(tracks)
                // a better copy still loading stays out of the badge until it's heard
                if (player === qualityUpgrader.standby) return
                if (mediaId != null && format != null) recordDecodedFormat(mediaId, format)
                // audio no decoder takes plays on in silence, so only the main player's song is checked and a crossmix's next one waits
                if (mediaId != null && player === this@MusicService.player &&
                    tracks.containsType(C.TRACK_TYPE_AUDIO) &&
                    !tracks.isTypeSupported(C.TRACK_TYPE_AUDIO, true)
                ) {
                    onUndecodableAudio(mediaId, tracks)
                } else if (mediaId != null && format != null && tracks.isTypeSupported(C.TRACK_TYPE_AUDIO, true)) {
                    announceDecoderNotice(mediaId)
                }
                if (player === this@MusicService.player) updateEightDReverb(audioLab.eightD.value)
            }
        })
        playerReplayGain[player] = replayGain
        playerTrackLevels[player] = trackLevel
        playerSilenceProcessors[player] = silenceProcessor
        playerCrossmixProcessors[player] = crossmixProcessor
        playerSpectra[player] = spectrum
        playerEqProcessors[player] = eqProcessor
        playerInspectors[player] = inspector
        player.addAnalyticsListener(inspector)
        // chy'logs' playback log, only built for a launch it was turned on for
        com.mochyy.mochymusic.utils.chylog.ChyLog.playbackListener("player ${++chyLogPlayers}")?.let(player::addAnalyticsListener)
        player.setPreferredAudioDevice(audioOutputs.preferredDevice())

        player.apply {
                val prefs = com.mochyy.mochymusic.utils.PreferencesCache.current(dataStore)
                val offload = prefs[AudioOffload] ?: false
                val transitions = transitionModeOf(prefs) != CrossmixMode.OFF || activePlaylistMixItEnabled
                setOffloadEnabled(if (transitions) false else offload)
                skipSilenceEnabled = (prefs[SkipSilenceKey] ?: false) && !roomMode.value
                addAnalyticsListener(PlaybackStatsListener(false, this@MusicService).also { playerStats[this] = it })

            }
        if (publish) _playerFlow.value = player
        return player
    }

    // the usb dac switches, and when 32-bit float may pass: media3's float path skips every audio processor
    private fun observeOutputSettings() {
        dataStore.data
            .map { Triple(it[PreferUsbDacKey] ?: false, it[UsbPassthroughKey] ?: false, it[HiFiResamplerKey] ?: false) }
            .distinctUntilChanged()
            .collect(scope) { (preferUsb, passthrough, resampler) ->
                audioOutputs.preferUsb = preferUsb
                audioOutputs.passthrough = passthrough
                audioOutputs.resampler = resampler
            }
        val wantsFloat = dataStore.data.map { prefs ->
            (prefs[HiResOutputKey] ?: false) &&
                !(prefs[SkipSilenceKey] ?: false) &&
                !(prefs[MusicHapticsEnabledKey] ?: false) &&
                prefs[TransportEffectKey].toEnum(TransportEffect.OFF) == TransportEffect.OFF &&
                transitionModeOf(prefs) != CrossmixMode.CROSSMIX
        }
        combine(
            wantsFloat,
            audioLab.shapesSound,
            audioLab.playback,
            activePlaylistMixItEnabledFlow,
            mixItPreviewActiveFlow,
        ) { wants, shapesSound, playback, mixIt, previewing ->
            wants && !shapesSound && playback.speed == 1f && playback.pitch == 1f && !mixIt && !previewing
        }.distinctUntilChanged().collect(scope) { audioOutputs.floatAllowed = it }

        // 3d sims plays differently on headphones and on a speaker, so it follows wherever the music goes
        audioOutputs.devices.collect(scope) {
            audioLab.setStageOutput(com.mochyy.mochymusic.eq.stage.StageOutput.of(this, audioOutputs.activeDevice()))
        }
        // the room and the mixer render at 48 khz at most: at 192 khz they'd cost four to sixteen times the work for nothing anyone hears
        combine(audioLab.stage.map { it.enabled }, audioLab.mixer.state.map { it.enabled }) { stage, mixer -> stage || mixer }.distinctUntilChanged().collect(scope) { on ->
            audioOutputs.effectRateCap = if (on) 48_000 else null
        }
    }

    // screen recorders and other apps get silence when recording is blocked; the system's own live captions still hear it
    private fun musicAttributes(blockCapture: Boolean = dataStore[BlockAudioCaptureKey] == true): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setAllowedCapturePolicy(if (blockCapture) C.ALLOW_CAPTURE_BY_SYSTEM else C.ALLOW_CAPTURE_BY_ALL)
            .build()

    private fun setupAudioFocusRequest() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    android.media.AudioAttributes.Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener { focusChange ->
                    handleAudioFocusChange(focusChange)
                }
                .setAcceptsDelayedFocusGain(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            legacyFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
                handleAudioFocusChange(focusChange)
            }
        }
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        // a callback still on its way after mixing let go of focus, it would pause us for the other app
        if (mixWithOtherApps) return
        when (focusChange) {

            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> {
                hasAudioFocus = true

                if (wasPlayingBeforeAudioFocusLoss && !player.isPlaying && !reentrantFocusGain) {
                    reentrantFocusGain = true
                    scope.launch {
                        delay(300)
                        if (hasAudioFocus && wasPlayingBeforeAudioFocusLoss && !player.isPlaying) {

                            if (castConnectionHandler?.isCasting?.value != true) {
                                player.play()
                            }
                            wasPlayingBeforeAudioFocusLoss = false
                        }
                        reentrantFocusGain = false
                    }
                }

                player.volume = if (isMuted.value) 0f else playerVolume.value
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = false
                if (player.playWhenReady) pauseForFocus()
                abandonAudioFocus()
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                // Repeated transient losses can arrive while already paused for focus.
                // Keep the original intent, including a song that was buffering.
                if (player.playWhenReady) {
                    wasPlayingBeforeAudioFocusLoss = true
                    pauseForFocus()
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = false
                if (player.playWhenReady) {
                    player.volume = if (isMuted.value) 0f else (playerVolume.value * 0.2f)
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true
                player.volume = if (isMuted.value) 0f else playerVolume.value
                lastAudioFocusState = focusChange
            }
        }
    }

    private fun pauseForFocus() {
        pausingForFocus = true
        try {
            player.pause()
        } finally {
            pausingForFocus = false
        }
    }

    // headphones or a speaker went away, so nothing waiting to come back (after a call, a short focus loss, a mute) may start the song on the phone's own speaker
    private fun forgetPendingResumes() {
        wasPlayingBeforeAudioFocusLoss = false
        wasPlayingBeforeCall = false
        wasPlayingBeforeVolumeMute = false
        isPausedByVolumeMute = false
    }

    /** the volume the playing song should be at now: the user's, nothing while muted, a fifth while ducked */
    private fun targetVolume(): Float = when {
        isMuted.value -> 0f
        !hasAudioFocus && lastAudioFocusState == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> playerVolume.value * 0.2f
        else -> playerVolume.value
    }

    private fun requestAudioFocus(): Boolean {
        // mixing never asks, holding focus is exactly what lets android pause or fade us for another app
        if (mixWithOtherApps) return true
        if (hasAudioFocus) return true

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = audioFocusRequest ?: return false
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                legacyFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        // focus granted straight back after a duck sends no gain callback, the player stayed at a fifth of its volume for good
        if (hasAudioFocus && lastAudioFocusState == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            player.volume = if (isMuted.value) 0f else playerVolume.value
            lastAudioFocusState = AudioManager.AUDIOFOCUS_GAIN
        }
        return hasAudioFocus
    }

    private fun abandonAudioFocus() {
        // let go even after a short loss, or the request stays queued and android hands focus back later
        if (!::audioManager.isInitialized) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            legacyFocusListener?.let { audioManager.abandonAudioFocus(it) }
        }
        hasAudioFocus = false
    }

    // holding focus while mixing would get us faded out on android 12+ the moment another app starts
    private fun startMixingWithOtherApps() {
        abandonAudioFocus()
        wasPlayingBeforeAudioFocusLoss = false
        if (lastAudioFocusState == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            player.volume = if (isMuted.value) 0f else playerVolume.value
        }
        lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
        callWatcher.start()
    }

    private fun stopMixingWithOtherApps() {
        callWatcher.stop()
        wasPlayingBeforeCall = false
        if (player.playWhenReady) requestAudioFocus()
    }

    // while mixing nothing else pauses us for a call, so do it here and pick the song back up after
    private fun onCallChanged(inCall: Boolean) {
        if (inCall) {
            wasPlayingBeforeCall = player.playWhenReady
            if (wasPlayingBeforeCall) player.pause()
            return
        }
        if (!wasPlayingBeforeCall) return
        wasPlayingBeforeCall = false
        if (castConnectionHandler?.isCasting?.value != true) player.play()
    }

    /** Marks the songs the user had queued by hand when the queue was saved, and reattaches the playlist id for Mix It, so a restart doesn't lose either. */
    private fun Queue.withRestoredManualSongs(): Queue {
        if (this !is ListQueue) return this
        val manual = runCatching {
            val file = filesDir.resolve(PERSISTENT_MANUAL_QUEUE_FILE)
            if (!file.exists()) return@runCatching emptySet<Int>()
            file.inputStream().use { fis ->
                ObjectInputStream(fis).use { ois -> (ois.readObject() as IntArray).toSet() }
            }
        }.getOrDefault(emptySet())
        val savedPlaylistId = playlistId ?: runCatching {
            val file = filesDir.resolve(PERSISTENT_PLAYLIST_ID_FILE)
            if (!file.exists()) return@runCatching null
            file.readText().trim().ifBlank { null }
        }.getOrNull()
        if (manual.isEmpty() && savedPlaylistId == playlistId) return this
        return ListQueue(
            title = title,
            items = if (manual.isEmpty()) items else items.mapIndexed { i, item -> if (i in manual) item.withManualQueued(true) else item },
            startIndex = startIndex,
            position = position,
            playlistId = savedPlaylistId,
        )
    }

    private fun clearPersistedQueueFiles() {
        runCatching { filesDir.resolve(PERSISTENT_QUEUE_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_AUTOMIX_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_MANUAL_QUEUE_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_PLAYLIST_ID_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).delete() }
    }

    fun hasAudioFocusForPlayback(): Boolean {
        return hasAudioFocus
    }

    private fun waitOnNetworkError() {
        if (waitingForNetworkConnection.value) return

        if (retryCount >= MAX_RETRY_COUNT) {
            Timber.tag(TAG).w("Max retry count ($MAX_RETRY_COUNT) reached, stopping playback")
            stopOnError()
            retryCount = 0
            return
        }

        waitingForNetworkConnection.value = true
        com.mochyy.mochymusic.ui.component.TopToaster.error(
            getString(R.string.s3_stream_failed_reason, getString(R.string.s3_stream_reason_no_internet)),
        )

        retryJob?.cancel()
        retryJob = scope.launch {

            val delayMs = minOf(3000L * (1 shl retryCount), 30000L)
            Timber.tag(TAG).d("Waiting ${delayMs}ms before retry attempt ${retryCount + 1}/$MAX_RETRY_COUNT")
            delay(delayMs)

            if (waitingForNetworkConnection.value && (isNetworkConnected.value || connectivityObserver.isCurrentlyConnected())) {
                retryCount++
                triggerRetry()
            }
        }
    }

    private fun triggerRetry() {
        waitingForNetworkConnection.value = false
        retryJob?.cancel()

        if (player.currentMediaItem != null) {

            if (retryCount > 3) {
                Timber.tag(TAG).d("Retry count > 3, attempting to refresh stream URL")
                val currentPosition = player.currentPosition
                player.seekTo(player.currentMediaItemIndex, currentPosition)
            }
            player.prepare()

        }
    }

    /** Moves past a stream that never came back, unless it has failed too many times in a row. */
    private fun skipAfterFailure() {
        if (roomGuestMode.value) {
            player.pause()
            return
        }
        consecutivePlaybackErr += 2
        val nextWindowIndex = player.nextMediaItemIndex

        if (consecutivePlaybackErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()

            if (castConnectionHandler?.isCasting?.value != true) {
                player.play()
            }
            return
        }

        player.pause()
        consecutivePlaybackErr = 0
    }

    // the song's format has no decoder on this phone, so a module's stream gives way to the next provider and anything else fails with the reason
    private fun onUndecodableAudio(mediaId: String, tracks: androidx.media3.common.Tracks) {
        val audio = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }?.takeIf { it.length > 0 }?.getTrackFormat(0)
        val what = listOfNotNull(
            audio?.sampleMimeType?.substringAfter('/'),
            audio?.sampleRate?.takeIf { it > 0 }?.let { "$it Hz" },
            audio?.channelCount?.takeIf { it > 0 }?.let { "$it ch" },
        ).joinToString(" ").ifBlank { getString(R.string.s3_audio_unknown_format) }
        Timber.tag(TAG).w("No decoder on this phone for $mediaId's audio ($what)")
        // not from inside the player's listener: the fallback stops and re-prepares the player
        scope.launch {
            if (player.currentMediaItem?.mediaId != mediaId) return@launch
            noteMissingDecoder(mediaId, StreamFacts.codecOf(audio?.sampleMimeType, audio?.codecs), audio?.sampleRate)
            if (forceFallBack(mediaId, announce = !decoderNotices.containsKey(mediaId))) return@launch
            lastPlaybackError = PlaybackException(
                getString(R.string.s3_audio_cant_decode_song, what),
                null,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            )
            failStream()
        }
    }

    /** a player error that's this phone's decoders turning the song's format down */
    private fun isDecoderError(e: PlaybackException) = e.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        e.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
        e.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ||
        e.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED

    // remembers the codec this phone couldn't decode from a provider, so the next stream's toast can say why
    private fun noteMissingDecoder(mediaId: String, codec: String?, sampleRate: Int?, from: String? = resolvedSourceIds[mediaId]) {
        codec ?: return
        val rate = sampleRate?.takeIf { it > 0 }
        val text = when {
            !com.mochyy.mochymusic.modules.DeviceDecoders.canPlay(codec) ->
                getString(R.string.s3_decoder_no_codec_available, codec)
            rate != null && !com.mochyy.mochymusic.modules.DeviceDecoders.canPlay(codec, rate) ->
                getString(
                    R.string.s3_decoder_no_codec_at_rate,
                    codec,
                    if (rate % 1000 == 0) "${rate / 1000}" else "%.1f".format(rate / 1000f),
                )
            else -> getString(R.string.s3_decoder_cant_decode_codec, codec)
        }
        decoderNotices[mediaId] = DecoderNotice(text, from)
    }

    // builds the toast saying what couldn't be decoded and what plays instead
    private fun announceDecoderNotice(mediaId: String) {
        val notice = decoderNotices.remove(mediaId) ?: return
        val source = resolvedSourceIds[mediaId] ?: return
        if (source == notice.from) return
        val codec = streamFacts.value[mediaId]?.codec
        val text = if (codec != null) {
            getString(R.string.s3_decoder_playing_codec, notice.text, codec, sourceModules.nameOf(source))
        } else {
            getString(R.string.s3_decoder_playing, notice.text, sourceModules.nameOf(source))
        }
        showBanner(text)
    }

    /** A failed stream the player has given up on: says so, and skips after the timeout unless that's turned off. */
    private fun failStream() {
        player.pause()
        announceStreamFailure()
        clearStreamFailure()
        if (dataStore.get(DontSkipOnFailureKey, false)) {
            // staying on it retries every few seconds until it plays, loading it again ends this job and a failure starts the next wait
            failureJob = scope.launch {
                delay(STREAM_RETRY_INTERVAL_MS)
                Timber.tag(TAG).d("Retrying the failed stream")
                player.prepare()
                player.play()
            }
            return
        }
        if (roomGuestMode.value) return
        if (player.nextMediaItemIndex == C.INDEX_UNSET) return

        val timeoutMs = dataStore.get(StreamFailureTimeoutKey, 6).coerceIn(5, 20) * 1000L
        streamFailure.value = StreamFailure(android.os.SystemClock.elapsedRealtime(), timeoutMs)
        failureJob = scope.launch {
            delay(timeoutMs)
            streamFailure.value = null
            Timber.tag(TAG).d("Stream failure timed out, skipping to next track")
            skipAfterFailure()
        }
    }

    private fun clearStreamFailure() {
        failureJob?.cancel()
        failureJob = null
        streamFailure.value = null
    }

    private fun stopOnError() = failStream()

    private var lastPlaybackError: PlaybackException? = null

    // set when a song on the phone failed for a reason worth saying plainly (the file's gone, its access was lost), for the next failure toast
    private var localFileProblem: LocalFileProblem? = null

    /** The top toast for a stream that couldn't be played, with a plain reason. */
    private fun announceStreamFailure() {
        localFileProblem?.let { problem ->
            localFileProblem = null
            com.mochyy.mochymusic.ui.component.TopToaster.error(getString(problem.message))
            return
        }
        val e = lastPlaybackError
        // no decoder for it here, and nowhere else had it: that's the whole reason
        val notice = player.currentMediaItem?.mediaId?.let { decoderNotices.remove(it) }
        if (notice != null && e != null && isDecoderError(e)) {
            com.mochyy.mochymusic.ui.component.TopToaster.error(notice.text)
            return
        }
        // a provider turning the song down fails every song after it too, so the toast says how to fix it
        val refusedBy = e?.let(::refusingProvider)
        if (refusedBy != null && isNetworkConnected.value) {
            com.mochyy.mochymusic.ui.component.TopToaster.error(getString(R.string.error_provider_refused, sourceModules.nameOf(refusedBy)))
            return
        }
        val reason = when {
            // a file on the phone failing has nothing to do with the connection
            (!isNetworkConnected.value && player.currentMediaItem?.let(::playsOffline) != true) ||
                (e != null && isNetworkRelatedError(e)) -> getString(R.string.s3_stream_reason_no_internet)
            e != null && getHttpResponseCode(e) != null -> getString(R.string.s3_stream_reason_server_error, getHttpResponseCode(e))
            e != null -> plainReason(e)
            else -> getString(R.string.s3_stream_reason_unknown)
        }
        com.mochyy.mochymusic.ui.component.TopToaster.error(getString(R.string.s3_stream_failed_reason, reason))
    }

    // the module the failed song streamed from, when it refused it with its license or a 401/403, which a stale sign in does
    private fun refusingProvider(e: PlaybackException): String? {
        val id = player.currentMediaItem?.mediaId?.let { resolvedSourceIds[it] } ?: return null
        if (id == com.mochyy.mochymusic.modules.SourceModules.YouTubeId) return null
        val code = getHttpResponseCode(e)
        val refused = e.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ||
            e.errorCode == PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION ||
            e.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED ||
            code == 401 || code == 403
        return id.takeIf { refused }
    }

    /** A readable reason from the root cause, since IO_UNSPECIFIED alone says nothing. */
    private fun plainReason(e: PlaybackException): String {
        val causes = generateSequence<Throwable>(e) { it.cause }.toList()
        val noProvider = causes.firstOrNull { it is com.mochyy.mochymusic.playback.custom.NoProviderException }
        // the stream lookup's own reason, which media3 wraps in a plain io error on the way out
        val lookupReason = causes.drop(1).firstOrNull { it is PlaybackException && it.errorCode == PlaybackException.ERROR_CODE_REMOTE_ERROR }
            ?.message?.takeIf { it.isNotBlank() }
        return when {
            noProvider != null -> noProvider.message.orEmpty()
            lookupReason != null -> lookupReason
            causes.any { it is java.net.SocketTimeoutException } -> getString(R.string.s3_stream_reason_timeout)
            causes.any { it is java.net.SocketException || it is java.io.EOFException } -> getString(R.string.s3_stream_reason_interrupted)
            causes.any { it is javax.net.ssl.SSLException } -> getString(R.string.s3_stream_reason_ssl)
            causes.any { it is java.io.FileNotFoundException } -> getString(R.string.s3_stream_reason_not_found)
            causes.any { it is androidx.media3.datasource.cache.Cache.CacheException } -> getString(R.string.s3_stream_reason_cache)
            e.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> getString(R.string.s3_stream_reason_stream_interrupted)
            isContainerParseError(e) -> getString(R.string.s3_stream_reason_broken_file)
            else -> e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')
        }
    }

    private fun updateNotification() {
        // the extra buttons stay in the overflow, as a custom layout the heart slid into next's spot whenever next was missing for a moment and a tap meant to skip liked the song
        mediaSession.setMediaButtonPreferences(
            listOf(
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            if (currentSong.value?.song?.liked ==
                                true
                            ) {
                                R.string.action_remove_like
                            } else {
                                R.string.action_like
                            },
                        ),
                    )
                    .setIconResId(if (currentSong.value?.song?.liked == true) R.drawable.ic_heart else R.drawable.ic_heart_outline)
                    .setSessionCommand(CommandToggleLike)
                    .setEnabled(currentSong.value != null)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> throw IllegalStateException()
                            },
                        ),
                    ).setIconResId(
                        when (player.repeatMode) {
                            // The player artwork is 95 x 77 dp; notifications need a 24 dp icon.
                            REPEAT_MODE_OFF -> R.drawable.notification_repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> throw IllegalStateException()
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build(),
                CommandButton.Builder()
                    .setDisplayName(getString(R.string.start_radio))
                    .setIconResId(R.drawable.radio)
                    .setSessionCommand(CommandToggleStartRadio)
                    .setEnabled(currentSong.value != null)
                    .setSlots(CommandButton.SLOT_OVERFLOW)
                    .build(),
            ),
        )
    }

    // each song only needs its duration and related tracks recovered once per session, not on every chunk read
    private val recoveredSongs = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private suspend fun recoverSong(
        mediaId: String,
        playbackData: BackendAudioStream? = null
    ) {
        if (!recoveredSongs.add(mediaId)) return
        val song = database.song(mediaId).first()
        val mediaMetadata = withContext(Dispatchers.Main) {
            player.findNextMediaItemById(mediaId)?.metadata
        } ?: return
        val duration = song?.song?.duration?.takeIf { it != -1 }
            ?: mediaMetadata.duration.takeIf { it != -1 }
            ?: playbackData?.durationSec
            ?: -1
        database.query {
            if (song == null) insert(mediaMetadata.copy(duration = duration))
            else {
                var updatedSong = song.song
                if (song.song.duration == -1) {
                    updatedSong = updatedSong.copy(duration = duration)
                }

                if (song.song.isVideo != mediaMetadata.isVideoSong) {
                    updatedSong = updatedSong.copy(isVideo = mediaMetadata.isVideoSong)
                }
                if (updatedSong != song.song) {
                    update(updatedSong)
                }
            }
        }
        if (mediaId.startsWith(com.mochyy.mochymusic.modules.web.ProviderCatalog.prefix)) return
        if (!database.hasRelatedSongs(mediaId)) {
            val relatedEndpoint =
                CatalogBackend.next(WatchEndpoint(videoId = mediaId)).getOrNull()?.relatedEndpoint
                    ?: return
            val relatedPage = CatalogBackend.related(relatedEndpoint).getOrNull() ?: return
            database.query {
                relatedPage.songs
                    .map(SongItem::toMediaMetadata)
                    .onEach(::insert)
                    .map {
                        RelatedSongMap(
                            songId = mediaId,
                            relatedSongId = it.id
                        )
                    }
                    .forEach(::insert)
            }
        }
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
    ) {
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("playQueue called before player initialization, queuing request")
            scope.launch {
                playerInitialized.first { it }
                playQueue(queue, playWhenReady)
            }
            return
        }

        nextShuffle?.let { (style, until) ->
            if (android.os.SystemClock.elapsedRealtime() < until) pickedShuffle = queue to style
        }
        nextShuffle = null

        // guests in a listen 2gather room load immediately on a single-track queue without deferred transport fades or blend skips
        val isExactRoomLoad = roomGuestMode.value || (queue as? ListQueue)?.exactHandoff == true
        if (playWhenReady && !isExactRoomLoad) {
            var status: Queue.Status? = null
            transport.startQueue(
                song = queue.firstSongId,
                ready = { status = readyQueue(queue) },
                blend = { blendIntoQueue(queue) },
            ) { startQueue(queue, playWhenReady = true, read = status) }
        } else {
            transport.cancel()
            crossfadeTriggerJob?.cancel()
            crossfadeJob?.cancel()
            if (crossmixDirectorInit) crossmixDirector.onItemChanged()
            cancelQualityUpgrade()
            startQueue(queue, playWhenReady = playWhenReady)
        }
    }

    // gets a picked queue going while the old song still plays: a queue that only knows its first song once it's read is read now, and that song's start is fetched
    private suspend fun readyQueue(queue: Queue): Queue.Status? {
        val status = if (queue.firstSongId == null) {
            try {
                readQueue(queue)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).d(e, "Couldn't read the picked queue ahead, it's read again when it starts")
                null
            }
        } else {
            null
        }
        val first = queue.firstSongId ?: status?.items?.getOrNull(status.mediaItemIndex)?.mediaId
        if (first != null) preloader.preloadPicked(first)
        return status
    }

    // a queue's songs, with the ones the listener hides already taken out unless that would leave the queue empty
    private suspend fun readQueue(queue: Queue): Queue.Status =
        withContext(Dispatchers.IO) {
            val status = queue.getInitialStatus()
            if ((queue as? ListQueue)?.exactHandoff == true) return@withContext status
            val raw = status.filterExplicit(dataStore.get(HideExplicitKey, false))
            val filtered = raw.filterVideoSongs(dataStore.get(HideVideoSongsKey, false))
            if (filtered.items.isEmpty() && raw.items.isNotEmpty()) raw else filtered
        }

    // blend means the old song still plays, read is the queue already read, and manual is the user's queue carried over
    private fun startQueue(
        queue: Queue,
        playWhenReady: Boolean,
        blend: Boolean = false,
        read: Queue.Status? = null,
        manual: List<MediaItem> = upcomingManualItems(),
    ) {
        val restoring = queue === pausedRestore
        if (!restoring || playWhenReady) pausedRestore = null
        currentQueue = queue
        radioByChoice = false
        val listQueue = queue as? ListQueue
        if (listQueue?.playlistId != null) {
            // Keep offload off while loading a playlist that may have Mix It enabled so PCM reaches the transition renderer
            runCatching { player.setOffloadEnabled(false) }
        }
        observeActivePlaylistMixIt(listQueue?.playlistId)
        queueTitle = null
        resetQueueRunway()
        val generation = queueGeneration
        initialQueueLoading = true
        // shuffle stays on for a new playlist like spotify, except a mix it playlist played in order so track pairs stay together
        val persistShuffleAcrossQueues = dataStore.get(PersistentShuffleAcrossQueuesKey, true)
        if (!persistShuffleAcrossQueues || listQueue?.disableShuffle == true || listQueue?.exactHandoff == true) {
            player.shuffleModeEnabled = false
        }
        val picked = pickedShuffle?.takeIf { it.first === queue }?.second
        pickedShuffle = null
        if (!restoring) setShuffleStyle(picked ?: ShuffleStyle.NORMAL)
        if (picked != null && !roomGuestMode.value) player.shuffleModeEnabled = true

        originalQueueSize = 0
        if (queue.preloadItem != null && !blend) {
            // the songs the user queued stay: they follow the song picked, and the rest of its queue lands behind them
            player.setMediaItems(listOf(queue.preloadItem!!.toMediaItem()) + manual)
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        scope.launch(SilentHandler) {
            try {
                loadInitialQueue(queue, generation, playWhenReady, blend, read, if (listQueue?.exactHandoff == true || roomGuestMode.value) emptyList() else manual)
            } finally {
                if (generation == queueGeneration) {
                    initialQueueLoading = false
                    // Even if the initial load failed or came back short, make sure there's something next.
                    if (!roomGuestMode.value) ensureQueueRunway()
                }
            }
        }
    }

    private suspend fun loadInitialQueue(
        queue: Queue,
        generation: Int,
        playWhenReady: Boolean,
        blend: Boolean = false,
        read: Queue.Status? = null,
        manual: List<MediaItem> = emptyList(),
    ) {
        // read once only: a youtube queue moves on to its next page if it's asked twice
        val initialStatus = read ?: readQueue(queue)
        if (generation != queueGeneration) return

        val preloadId = queue.preloadItem?.id
        // only drop the result if the user moved on from the preloaded song, a fresh install's first stream often errors once and retries
        if (preloadId != null && player.currentMediaItem?.mediaId != preloadId) return

        if (initialStatus.title != null) {
            queueTitle = initialStatus.title
        }
        if (initialStatus.items.isEmpty()) return

        originalQueueSize = initialStatus.items.size + manual.size
        if (preloadId != null) {
            val items = initialStatus.items
            val preloadIndex = items.indexOfFirst { it.mediaId == preloadId }
            if (preloadIndex >= 0) {
                player.addMediaItems(0, items.subList(0, preloadIndex))
                player.addMediaItems(items.subList(preloadIndex + 1, items.size))
            } else {
                // the result doesn't have the playing song, like a radio mix, so all of it queues after the current song
                player.addMediaItems(items)
            }
        } else {
            val startIndex = initialStatus.mediaItemIndex.coerceAtLeast(0)
            // the songs the user queued play right after the one the queue starts on, ahead of the rest of it
            val items = if (manual.isEmpty()) {
                initialStatus.items
            } else {
                initialStatus.items.toMutableList().apply {
                    addAll((startIndex + 1).coerceAtMost(size), manual)
                }
            }
            // the old song played on while the queue was read; if nothing has stopped it since, the two cross over now
            if (blend && canBlendSkip()) {
                val shuffle = player.shuffleModeEnabled
                crossfadeInto(blendLengthMs(), skipCurve = true) { next ->
                    next.setMediaItems(items, startIndex, initialStatus.position)
                }
                player.shuffleModeEnabled = shuffle
            } else {
                player.setMediaItems(items, startIndex, initialStatus.position)
                // showing a saved song shouldn't start a network stream and chromium before the listener presses play
                val saved = player.currentMetadata
                if (queue === pausedRestore && player.playbackState == STATE_IDLE && !player.playWhenReady &&
                    saved != null && saved.localUri == null && saved.duration > 0
                ) {
                    songLoadingSince = 0L
                } else {
                    pausedRestore = null
                    player.prepare()
                }
                player.playWhenReady = playWhenReady
            }
        }

        if (player.shuffleModeEnabled) {
            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
        }
    }

    private fun resetQueueRunway() {
        queueGeneration++
        runwayJob?.cancel()
        runwayJob = null
        smartJob?.cancel()
        smartRetryAt = 0L
        resetInfiniteSource()
    }

    /** Forgets the infinite queue's radio and seeds, so the next runway seeds afresh from the queue's tail. */
    private fun resetInfiniteSource() {
        runwayRetryJob?.cancel()
        runwayRetryJob = null
        runwayRetries = 0
        infiniteSource = null
        usedInfiniteSeeds.clear()
        failedInfiniteSeeds.clear()
        autoplayPreviewRetryAt = 0L
    }

    // autoplay after a playlist or an album ends is the switch's to say; a song's radio, tapped or started by hand, always carries on, and switching autoplay off for a playlist used to stop those too
    private fun keepsFindingMore(): Boolean =
        isInfiniteQueueEnabled() || (!com.mochyy.mochymusic.utils.OfflineMode.isOn && (radioByChoice || currentQueue.isSongRadio))

    private fun isInfiniteQueueEnabled(): Boolean {
        if (roomGuestMode.value) return false
        // its songs come from the app graph's queue stack, which is empty when it's unplugged
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return false
        if (!com.mochyy.mochymusic.modules.graph.AppRoutes.isLive(com.mochyy.mochymusic.modules.graph.Slot.Queue)) return false
        val stored = dataStore.get(InfiniteQueueKey, true)
        val pending = pendingInfiniteQueue ?: return stored
        if (pending == stored) pendingInfiniteQueue = null
        return pending
    }

    // try the runway again later when it came back empty on a dry queue, waiting twice as long each time
    private fun scheduleRunwayRetry(generation: Int) {
        if (runwayRetries >= MAX_RUNWAY_RETRIES || com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        val canGrow = currentQueue.hasOwnNextPage() ||
            (keepsFindingMore() && player.repeatMode == REPEAT_MODE_OFF)
        if (!canGrow) return
        val delayMs = RUNWAY_RETRY_BASE_MS shl runwayRetries
        runwayRetries++
        runwayRetryJob?.cancel()
        runwayRetryJob = scope.launch(SilentHandler) {
            delay(delayMs)
            if (generation != queueGeneration) return@launch
            usedInfiniteSeeds -= failedInfiniteSeeds
            failedInfiniteSeeds.clear()
            ensureQueueRunway()
        }
    }

    // songs the user queued by hand that are still to come in play order, carried over so playing something else never drops them
    private fun upcomingManualItems(): List<MediaItem> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val shuffle = player.shuffleModeEnabled
        val found = ArrayList<MediaItem>()
        var index = player.currentMediaItemIndex
        var steps = 0
        while (steps++ < timeline.windowCount) {
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, shuffle)
            if (index == C.INDEX_UNSET) break
            val item = player.getMediaItemAt(index)
            if (item.isManualQueued && !item.isAutoplay) found += item
        }
        return found
    }

    // index of the last hand queued song right after the current one, so a new play next goes straight behind it
    private fun manualQueueAnchor(): Int {
        val timeline = player.currentTimeline
        var anchor = player.currentMediaItemIndex
        if (timeline.isEmpty) return anchor
        val shuffle = player.shuffleModeEnabled
        var index = anchor
        var steps = 0
        while (steps++ < timeline.windowCount) {
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, shuffle)
            if (index == C.INDEX_UNSET) break
            val item = player.getMediaItemAt(index)
            if (!item.isManualQueued || item.isAutoplay) break
            anchor = index
        }
        return anchor
    }

    // where the upcoming autoplay songs start, they're only appended so they sit at the tail and user songs go in front
    private fun upcomingAutoplayStart(): Int {
        val count = player.mediaItemCount
        for (i in player.currentMediaItemIndex + 1 until count) {
            if (player.getMediaItemAt(i).isAutoplay) return i
        }
        return count
    }

    // lien up autoplay early so the queue page can show what's next, but only once the queue itself is finite
    private fun wantsAutoplayPreview(): Boolean {
        if (!isInfiniteQueueEnabled() || player.repeatMode != REPEAT_MODE_OFF) return false
        if (android.os.SystemClock.elapsedRealtime() < autoplayPreviewRetryAt) return false
        if (currentQueue.hasOwnNextPage()) return false
        return upcomingAutoplayStart() == player.mediaItemCount
    }

    // more of what you picked, not an album's radio, which is autoplay and waits for its switch
    private fun Queue.hasOwnNextPage(): Boolean =
        !continuesAsRadio && hasNextPage() && dataStore.get(AutoLoadMoreKey, true)

    /** Drops the Autoplay songs still to come, e.g. when infinite queue is switched off. */
    private fun removeUpcomingAutoplay() {
        runwayJob?.cancel()
        runwayRetryJob?.cancel()
        val current = player.currentMediaItemIndex
        var end = player.mediaItemCount - 1
        // Back to front in runs, one timeline change per run rather than per song.
        while (end > current) {
            if (!player.getMediaItemAt(end).isAutoplay) {
                end--
                continue
            }
            var start = end
            while (start - 1 > current && player.getMediaItemAt(start - 1).isAutoplay) start--
            player.removeMediaItems(start, end + 1)
            end = start - 1
        }
    }

    /** Drops everything still to come except the songs the user queued by hand. */
    private fun removeUpcomingExceptManual() {
        // a station takes over from here, and it's nothing but suggestions already
        setShuffleStyle(ShuffleStyle.NORMAL)
        val current = player.currentMediaItemIndex
        var end = player.mediaItemCount - 1
        // Back to front in runs, one timeline change per run rather than per song.
        while (end > current) {
            if (player.getMediaItemAt(end).isManualQueued) {
                end--
                continue
            }
            var start = end
            while (start - 1 > current && !player.getMediaItemAt(start - 1).isManualQueued) start--
            player.removeMediaItems(start, end + 1)
            end = start - 1
        }
    }

    /** How many items the player will play after the current one (respecting shuffle), capped at [limit]. */
    private fun upcomingItemCount(limit: Int): Int {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return 0
        var index = player.currentMediaItemIndex
        var count = 0
        while (count < limit) {
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            count++
        }
        return count
    }

    // keeps a few songs queued ahead, from the queue's own pages first then from a radio, and resumes if playback already ended
    private fun ensureQueueRunway() {
        ensureSmartSuggestions()
        if (!playerInitialized.value) return
        if (roomGuestMode.value) return
        if (initialQueueLoading || runwayJob?.isActive == true) return
        if (player.mediaItemCount == 0) return
        if ((currentQueue as? ListQueue)?.exactHandoff == true && player.playbackState != Player.STATE_ENDED) return
        if (dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL) return
        val lowOnSongs = upcomingItemCount(QUEUE_RUNWAY_SIZE + 1) <= QUEUE_RUNWAY_SIZE
        val previewOnly = !lowOnSongs && wantsAutoplayPreview()
        if (!lowOnSongs && !previewOnly) return

        val generation = queueGeneration
        runwayJob = scope.launch(SilentHandler) {
            repeat(MAX_RUNWAY_ATTEMPTS) {
                val (candidates, fromInfinite) = loadMoreQueueItems() ?: run {
                    if (previewOnly) {
                        autoplayPreviewRetryAt = android.os.SystemClock.elapsedRealtime() + AUTOPLAY_PREVIEW_RETRY_MS
                    } else if (generation == queueGeneration) {
                        scheduleRunwayRetry(generation)
                    }
                    return@launch
                }
                if (generation != queueGeneration || player.mediaItemCount == 0) return@launch

                if (fromInfinite && player.repeatMode != REPEAT_MODE_OFF) return@launch
                val newItems = if (fromInfinite) {
                    // Radio mixes repeat songs that are already queued (including their own seed).
                    val queued = HashSet<String>()
                    for (i in 0 until player.mediaItemCount) queued += player.getMediaItemAt(i).mediaId
                    candidates.filter { queued.add(it.mediaId) }.map { it.withAutoplay(true) }
                } else {
                    candidates
                }
                if (newItems.isEmpty()) return@repeat

                val endedWithNothingNext = player.playbackState == Player.STATE_ENDED
                // autoplay goes on the end and the queue's own pages go in front so the user's picks play first
                val insertAt = if (fromInfinite) player.mediaItemCount else upcomingAutoplayStart()
                player.addMediaItems(insertAt, newItems)
                runwayRetries = 0
                if (player.shuffleModeEnabled) {
                    // A new page of the queue is shuffled in itself; Autoplay keeps the radio's order.
                    placeAddedInShuffleOrder(insertAt until insertAt + newItems.size, shuffleThem = !fromInfinite)
                }
                if (endedWithNothingNext && player.playWhenReady) {
                    val nextIndex = player.nextMediaItemIndex
                    if (nextIndex != C.INDEX_UNSET) {
                        player.seekTo(nextIndex, 0)
                        player.prepare()
                        player.play()
                    }
                }
                // That may have been the queue's last page, which is when Autoplay lines up.
                if (!fromInfinite) scope.launch(SilentHandler) { ensureQueueRunway() }
                return@launch
            }
            if (previewOnly) {
                autoplayPreviewRetryAt = android.os.SystemClock.elapsedRealtime() + AUTOPLAY_PREVIEW_RETRY_MS
            } else if (generation == queueGeneration) {
                scheduleRunwayRetry(generation)
            }
        }
    }

    /** Returns the next batch of songs and whether they came from the infinite queue, or null if there's nothing to add. */
    private suspend fun loadMoreQueueItems(): Pair<List<MediaItem>, Boolean>? {
        // a queue's next page and the infinite queue are both online
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return null
        val hideExplicit = dataStore.get(HideExplicitKey, false)
        val hideVideos = dataStore.get(HideVideoSongsKey, false)

        val queue = currentQueue
        if (queue.hasOwnNextPage()) {
            val rawPage = runCatching { withContext(Dispatchers.IO) { queue.nextPage() } }
                .onFailure { Timber.tag(TAG).w(it, "Failed to load next queue page") }
                .getOrDefault(emptyList())
                .filterExplicit(hideExplicit)
            val page = rawPage.filterVideoSongs(hideVideos).ifEmpty { rawPage }
            if (page.isNotEmpty()) return page to false
        }

        if (!keepsFindingMore() || player.repeatMode != REPEAT_MODE_OFF) return null

        val rawInfinite = loadInfiniteQueueItems()
            .filterExplicit(hideExplicit)
        val infiniteItems = rawInfinite.filterVideoSongs(hideVideos).ifEmpty { rawInfinite }
        return infiniteItems.takeIf { it.isNotEmpty() }?.let { it to true }
    }

    // up next comes from the app graph's queue stack; the catalog's radio below is one of the sources it can ask
    private suspend fun loadInfiniteQueueItems(): List<MediaItem> {
        val queued = HashSet<String>()
        for (i in 0 until player.mediaItemCount) queued += player.getMediaItemAt(i).mediaId
        val hideAi = AiMusicFilter.isOn
        return com.mochyy.mochymusic.playback.queues.QueueRecommendations.next(
            context = this,
            database = database,
            seed = player.currentMetadata,
            keep = { items -> items.filter { it.mediaId !in queued && !RecommendationFilter.unwanted(it) && !(hideAi && AiMusicFilter.looksAi(it)) } },
            catalog = ::loadCatalogRadio,
        )
    }

    private suspend fun loadCatalogRadio(): List<MediaItem> {
        // only songs not queued yet count, a radio that repeats the queue has to fall through to the next source
        val queued = HashSet<String>()
        for (i in 0 until player.mediaItemCount) queued += player.getMediaItemAt(i).mediaId
        // the songs you said not to recommend again and blocked artists never get lined up, and neither does ai-made music while that filter is on
        val hideAi = AiMusicFilter.isOn
        fun MediaItem.unwanted() = RecommendationFilter.unwanted(this) || (hideAi && AiMusicFilter.looksAi(this))
        fun List<MediaItem>.fresh() = filter { it.mediaId !in queued && !it.unwanted() }

        // an album's own radio goes first, it follows the whole album better than a radio of its last song
        (infiniteSource ?: currentQueue.takeIf { it.continuesAsRadio })?.takeIf { it.hasNextPage() }?.let { source ->
            runCatching { withContext(Dispatchers.IO) { source.nextPage() } }
                .onFailure { Timber.tag(TAG).w(it, "Failed to load next infinite queue page") }
                .getOrNull()
                ?.fresh()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }

        // seed a fresh radio from the latest online song not seeded yet, so the queue keeps moving forward
        val seedItem = (player.mediaItemCount - 1 downTo 0)
            .asSequence()
            .map { player.getMediaItemAt(it) }
            .firstOrNull { !it.mediaId.startsWith("LOCAL_") && it.mediaId !in usedInfiniteSeeds && !it.unwanted() }
            ?: return emptyList()
        val seed = seedItem.mediaId
        usedInfiniteSeeds += seed

        val radio = YouTubeQueue(WatchEndpoint(videoId = seed, playlistId = "RDAMVM$seed"))
        val radioItems = runCatching { withContext(Dispatchers.IO) { radio.getInitialStatus().items } }
            .onFailure { Timber.tag(TAG).w(it, "Failed to start infinite queue radio for $seed") }
            .getOrDefault(emptyList())
            .fresh()
        infiniteSource = radio
        if (radioItems.isNotEmpty()) return radioItems

        val relatedItems = runCatching {
            withContext(Dispatchers.IO) {
                val relatedEndpoint = CatalogBackend.next(WatchEndpoint(videoId = seed)).getOrNull()?.relatedEndpoint
                    ?: return@withContext emptyList()
                CatalogBackend.related(relatedEndpoint).getOrNull()?.songs.orEmpty().map { it.toMediaItem() }
            }
        }.getOrDefault(emptyList()).fresh()
        if (relatedItems.isNotEmpty()) return relatedItems

        // last resort when a signed out session gets no radio or related songs, use the seed artist's own songs
        val artistItems = runCatching {
            withContext(Dispatchers.IO) {
                val artistId = seedItem.metadata?.artists?.firstNotNullOfOrNull { it.id }
                    ?: return@withContext emptyList()
                CatalogBackend.artist(artistId).getOrNull()?.sections.orEmpty()
                    .flatMap { it.items }
                    .filterIsInstance<SongItem>()
                    .map { it.toMediaItem() }
            }
        }.getOrDefault(emptyList()).fresh().distinctBy { it.mediaId }
        if (artistItems.isNotEmpty()) return artistItems

        // nothing came back for this seed, so skip it this round but let a retry use it again
        failedInfiniteSeeds += seed
        return emptyList()
    }

    fun setInfiniteQueueEnabled(enabled: Boolean) {
        pendingInfiniteQueue = enabled
        scope.launch {
            dataStore.edit { settings ->
                settings[InfiniteQueueKey] = enabled
            }
        }
        if (enabled) {
            // start over from the queue's tail, switching it off dropped the radio's songs and spent its seeds so nothing new would be found
            resetInfiniteSource()
            ensureQueueRunway()
        } else {
            removeUpcomingAutoplay()
        }
    }

    // "start radio", like spotify's song radio or apple music's station: the song keeps playing where it is, and everything after it becomes an endless run of songs like it
    fun startRadioSeamlessly() {

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player initialization")
            return
        }

        val currentMediaMetadata = player.currentMetadata ?: return
        val currentMediaId = currentMediaMetadata.id

        resetQueueRunway()
        val generation = queueGeneration
        initialQueueLoading = true

        scope.launch(SilentHandler) {
            try {
                loadSeamlessRadio(currentMediaId, currentMediaMetadata.title, generation)
            } finally {
                if (generation == queueGeneration) {
                    initialQueueLoading = false
                    ensureQueueRunway()
                }
            }
        }
    }

    private suspend fun loadSeamlessRadio(
        currentMediaId: String,
        title: String,
        generation: Int,
    ) {
        if (currentMediaId.startsWith("LOCAL_")) {
            showBanner(getString(R.string.radio_failed))
            return
        }
        val currentArtistId = withContext(Dispatchers.Main) {
            player.currentMetadata?.artists?.firstNotNullOfOrNull { it.id }
        }
        // the song's own station, the same one youtube music's "start radio" plays, not whatever "up next" happened to be
        val radioQueue = YouTubeQueue(WatchEndpoint(videoId = currentMediaId, playlistId = "RDAMVM$currentMediaId"))
        val hideExplicit = dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
        var moreFrom: Queue = radioQueue
        fun List<MediaItem>.cleanRadio(): List<MediaItem> {
            val noSelf = filter { it.mediaId != currentMediaId && !RecommendationFilter.unwanted(it) }.withoutAi()
            val noExplicit = noSelf.filterExplicit(hideExplicit)
            val noVideo = noExplicit.filterVideoSongs(hideVideoSongs)
            return noVideo.ifEmpty { noExplicit }.distinctBy { it.mediaId }
        }

        var radioItems = runCatching {
            withContext(Dispatchers.IO) { radioQueue.getInitialStatus().items }
        }.onFailure {
            Timber.tag(TAG).w(it, "The radio for $currentMediaId didn't load, trying its related songs")
        }.getOrDefault(emptyList()).cleanRadio()

        // the radio can succeed with just the seed song, so fall through to related songs and then artist songs
        if (radioItems.isEmpty()) {
            moreFrom = EmptyQueue
            radioItems = relatedSongs(currentMediaId, hideExplicit, hideVideoSongs).cleanRadio()
        }
        if (radioItems.isEmpty() && currentArtistId != null) {
            moreFrom = EmptyQueue
            radioItems = runCatching {
                withContext(Dispatchers.IO) {
                    CatalogBackend.artist(currentArtistId).getOrNull()?.sections.orEmpty()
                        .flatMap { it.items }
                        .filterIsInstance<SongItem>()
                        .map { it.toMediaItem() }
                }
            }.getOrDefault(emptyList()).cleanRadio()
        }

        if (generation != queueGeneration) return
        // the song moved on while the station loaded, so this isn't its radio any more
        if (player.currentMediaItem?.mediaId != currentMediaId) return
        if (radioItems.isEmpty()) {
            showBanner(getString(R.string.radio_failed))
            return
        }

        // what came with the queue makes way for the station while history and hand queued songs stay where they are
        removeUpcomingExceptManual()
        player.addMediaItems(player.mediaItemCount, radioItems)
        if (player.shuffleModeEnabled) {
            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
        }
        currentQueue = moreFrom
        radioByChoice = true
        queueTitle = getString(R.string.radio_queue_title, title)
        showBanner(getString(R.string.radio_started, title))
        if (CatalogBackend.queueMoodsEnabled.value && radioQueue.lastQueueChips.isNotEmpty()) {
            queueMoodSeedId = currentMediaId
            queueMoodChips.value = radioQueue.lastQueueChips
        }
        if (dataStore.get(PersistentQueueKey, true)) saveQueueToDisk()
    }

    /** Lazily loads pack-provided Up Next mood chips (e.g. All, Familiar, Discover, Chill) when enabled in the active pack. */
    fun refreshQueueMoods() {
        if (!CatalogBackend.queueMoodsEnabled.value) {
            queueMoodChips.value = emptyList()
            queueMoodSeedId = null
            return
        }
        if (!playerInitialized.value) return
        val currentId = player.currentMediaItem?.mediaId ?: return
        if (currentId.startsWith("LOCAL_")) {
            queueMoodChips.value = emptyList()
            queueMoodSeedId = null
            return
        }
        if (queueMoodSeedId == currentId && queueMoodChips.value.isNotEmpty()) return
        val fromCurrentQueue = (currentQueue as? YouTubeQueue)?.lastQueueChips.orEmpty()
        if (fromCurrentQueue.isNotEmpty()) {
            queueMoodSeedId = currentId
            queueMoodChips.value = fromCurrentQueue
            return
        }
        queueMoodJob?.cancel()
        queueMoodJob = scope.launch(SilentHandler) {
            val chips = withContext(Dispatchers.IO) {
                CatalogBackend.next(WatchEndpoint(videoId = currentId, playlistId = "RDAMVM$currentId"))
                    .getOrNull()?.chips.orEmpty()
            }
            if (player.currentMediaItem?.mediaId == currentId && CatalogBackend.queueMoodsEnabled.value) {
                queueMoodSeedId = currentId
                queueMoodChips.value = chips
            }
        }
    }

    /** Switches upcoming non-manual queue tracks to a pack-provided mood chip while keeping the current song & manual queue intact. */
    fun selectQueueMood(chip: com.mochyy.mochymusic.module.catalog.QueueChip) {
        if (!CatalogBackend.queueMoodsEnabled.value || !playerInitialized.value) return
        val endpoint = chip.endpoint ?: return
        val currentId = player.currentMediaItem?.mediaId ?: return
        if (currentId.startsWith("LOCAL_")) return
        queueMoodJob?.cancel()
        // Optimistically reflect selected pill immediately for instant feedback
        queueMoodChips.value = queueMoodChips.value.map { it.copy(isSelected = it.title == chip.title) }
        queueMoodLoading.value = true
        val generation = queueGeneration
        queueMoodJob = scope.launch(SilentHandler) {
            try {
                val hideExplicit = dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
                val result = withContext(Dispatchers.IO) {
                    CatalogBackend.next(endpoint).getOrNull()
                } ?: return@launch
                if (generation != queueGeneration || player.currentMediaItem?.mediaId != currentId) return@launch
                val filtered = result.items
                    .map { it.toMediaItem() }
                    .filter { it.mediaId != currentId && !RecommendationFilter.unwanted(it) }
                    .withoutAi()
                    .let { list ->
                        val noExplicit = list.filterExplicit(hideExplicit)
                        val noVideo = noExplicit.filterVideoSongs(hideVideoSongs)
                        noVideo.ifEmpty { noExplicit }.distinctBy { it.mediaId }
                    }
                if (filtered.isNotEmpty()) {
                    removeUpcomingExceptManual()
                    player.addMediaItems(player.mediaItemCount, filtered)
                    if (player.shuffleModeEnabled) {
                        val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                    }
                    currentQueue = YouTubeQueue(result.endpoint)
                    radioByChoice = true
                    if (dataStore.get(PersistentQueueKey, true)) saveQueueToDisk()
                }
                if (result.chips.isNotEmpty()) {
                    queueMoodChips.value = result.chips
                }
            } finally {
                queueMoodLoading.value = false
            }
        }
    }

    // the songs youtube lists as related to [songId], for when its station won't load
    private suspend fun relatedSongs(songId: String, hideExplicit: Boolean, hideVideoSongs: Boolean): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val related = CatalogBackend.next(WatchEndpoint(videoId = songId)).getOrNull()?.relatedEndpoint
                ?: return@withContext emptyList()
            val raw = CatalogBackend.related(related).getOrNull()?.songs.orEmpty()
                .map { it.toMediaItem() }
                .filterExplicit(hideExplicit)
            raw.filterVideoSongs(hideVideoSongs).ifEmpty { raw }
        }

    fun getAutomixAlbum(albumId: String) {
        scope.launch(SilentHandler) {
            CatalogBackend
                .album(albumId)
                .onSuccess {
                    getAutomix(it.album.playlistId)
                }
        }
    }

    fun getAutomix(playlistId: String) {
        if (dataStore.get(SimilarContent, true) &&
            !(dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL)) {
            scope.launch(SilentHandler) {
                try {

                    CatalogBackend.next(WatchEndpoint(playlistId = playlistId))
                        .onSuccess { firstResult ->
                            CatalogBackend.next(WatchEndpoint(playlistId = firstResult.endpoint.playlistId))
                                .onSuccess { secondResult ->
                                    automixItems.value = secondResult.items.map { song ->
                                        song.toMediaItem()
                                    }
                                }
                                .onFailure {

                                    if (firstResult.items.isNotEmpty()) {
                                        automixItems.value = firstResult.items.map { song ->
                                            song.toMediaItem()
                                        }
                                    }
                                }
                        }
                        .onFailure {

                            val currentSong = player.currentMetadata
                            if (currentSong != null) {

                                CatalogBackend.next(WatchEndpoint(
                                    videoId = currentSong.id
                                )).onSuccess { radioResult ->
                                    val filteredItems = radioResult.items
                                        .filter { it.id != currentSong.id }
                                        .map { it.toMediaItem() }
                                    if (filteredItems.isNotEmpty()) {
                                        automixItems.value = filteredItems
                                    }
                                }.onFailure {

                                    CatalogBackend.next(WatchEndpoint(videoId = currentSong.id)).getOrNull()?.relatedEndpoint?.let { relatedEndpoint ->
                                        CatalogBackend.related(relatedEndpoint).onSuccess { relatedPage ->
                                            val relatedItems = relatedPage.songs
                                                .filter { it.id != currentSong.id }
                                                .map { it.toMediaItem() }
                                            if (relatedItems.isNotEmpty()) {
                                                automixItems.value = relatedItems

                                            }
                                        }
                                    }
                                }
                            }
                        }
                } catch (_: Exception) {

                }
            }
        }
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixItems.value = emptyList()
    }

    // play next goes right after the playing sogn, ahead of everything, and never skips or moves a song already in the queue
    fun playNext(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val queued = items.asManualQueue()
        // a stopped player starts fresh with these, like before
        if (player.mediaItemCount == 0 || player.playbackState == STATE_IDLE) {
            player.setMediaItems(queued)
            player.prepare()

            if (castConnectionHandler?.isCasting?.value != true) {
                player.play()
            }
            return
        }
        insertManualQueued(queued, afterIndex = player.currentMediaItemIndex)
    }

    // add to queue joins the end of the hand queued songs, first in first out, and every call is a new entry
    fun addToQueue(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val queued = items.asManualQueue()
        if (player.mediaItemCount == 0) {
            player.addMediaItems(queued)
            player.prepare()
            return
        }
        insertManualQueued(queued, afterIndex = manualQueueAnchor())
    }

    private fun List<MediaItem>.asManualQueue() = map { it.withAutoplay(false).withSuggested(false).withManualQueued(true) }

    private fun insertManualQueued(queued: List<MediaItem>, afterIndex: Int) {
        val insertAt = (afterIndex + 1).coerceIn(0, player.mediaItemCount)
        player.addMediaItems(insertAt, queued)
        if (player.shuffleModeEnabled) {
            placeManualInShuffleOrder(insertAt until insertAt + queued.size, afterIndex)
        }
        player.prepare()
    }

    // when shuffled, put the just queued songs right after the given index in the shuffle order and leave the rest alone
    private fun placeManualInShuffleOrder(added: IntRange, afterIndex: Int) {
        val timeline = player.currentTimeline
        if (timeline.isEmpty || added.isEmpty()) return
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            if (index !in added) order += index
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, true)
        }
        // the songs added come after [afterIndex], so its index is the same as before they went in
        order.addAll(order.indexOf(afterIndex) + 1, added.toList())
        if (order.size != timeline.windowCount) return
        player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()))
    }

    // slot new songs into the shuffle order withot reshuffling the rest, after the user's songs and before autoplay
    private fun placeAddedInShuffleOrder(added: IntRange, shuffleThem: Boolean) {
        val timeline = player.currentTimeline
        if (timeline.isEmpty || added.isEmpty()) return
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            if (index !in added) order += index
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, true)
        }
        val block = added.toMutableList()
        if (shuffleThem) {
            block.shuffle()
            if (shuffleStyle.value != ShuffleStyle.NORMAL) {
                val spread = spreadArtists(block.toList(), after = null, ::artistKeyAt)
                block.clear()
                block += spread
            }
        }
        val insertAt = if (player.getMediaItemAt(block.first()).isAutoplay) {
            order.size
        } else {
            val currentPos = order.indexOf(player.currentMediaItemIndex)
            (currentPos + 1 until order.size).firstOrNull { player.getMediaItemAt(order[it]).isAutoplay } ?: order.size
        }
        order.addAll(insertAt, block)
        if (order.size != timeline.windowCount) return
        player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()))
    }

    fun toggleLibrary() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val isInLibrary = it.song.inLibrary != null
                // a file from the phone stays in the local list while its row is there, so taking it out of the library removes it the way the song menu's remove from list does
                if (isInLibrary && LocalSongRemoval.isPhoneFile(it.id)) {
                    LocalSongRemoval.remove(this@MusicService, listOf(it.id))
                    return@let
                }
                val token = if (isInLibrary) it.song.libraryRemoveToken else it.song.libraryAddToken

                token?.let { feedbackToken ->
                    CatalogBackend.feedback(listOf(feedbackToken))
                }

                database.query {
                    update(it.song.toggleLibrary())
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleLike() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val song = it.song.toggleLike()
                database.query {
                    update(song)
                    syncUtils.likeSong(song)

                    if (dataStore.get(AutoDownloadOnLikeKey, false) && song.liked) {

                        val downloadRequest =
                            androidx.media3.exoplayer.offline.DownloadRequest
                                .Builder(song.id, song.id.toUri())
                                .setCustomCacheKey(song.id)
                                .setData(song.title.toByteArray())
                                .build()
                        androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                            this@MusicService,
                            ExoDownloadService::class.java,
                            downloadRequest,
                            false
                        )
                    }
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    // a heart that says which way it wants the song (vivo's music card) only flips it when it isn't that way yet
    fun setLiked(liked: Boolean) {
        scope.launch {
            if (currentSong.first()?.song?.let { it.liked != liked } == true) toggleLike()
        }
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    private fun setupLoudnessEnhancer() {
        // release any old loudness enhancer, attaching one made some android 11 phones ignore the accessibility audio balance
        if (loudnessEnhancer != null) releaseLoudnessEnhancer()
        updateTrackLevel(player)
        secondaryPlayer?.let(::updateTrackLevel)
        fadingPlayer?.let(::updateTrackLevel)
    }

    // even out this player's own song, the main one or a mix's next one, without touching the other
    private fun updateTrackLevel(target: ExoPlayer) {
        val level = playerTrackLevels[target] ?: return
        scope.launch {
            try {
                val currentMediaId = withContext(Dispatchers.Main) {
                    target.currentMediaItem?.mediaId
                }

                val normalizeAudio = withContext(Dispatchers.IO) {
                    com.mochyy.mochymusic.utils.PreferencesCache.current(dataStore)[AudioNormalizationKey] ?: true
                }
                audioFx.normalize = normalizeAudio

                // youtube's loudness numbers are for youtube's stream, a module song is another master and uses its own replaygain
                val fromModule = currentMediaId != null &&
                    resolvedSourceIds[currentMediaId].let { it != null && it != com.mochyy.mochymusic.modules.SourceModules.YouTubeId }
                // multichannel dolby tracks keep their own mastering gain
                val multichannel = withContext(Dispatchers.Main) { (target.audioFormat?.channelCount ?: 2) > 2 }
                if (normalizeAudio && currentMediaId != null && !fromModule && !multichannel) {
                    val format = withContext(Dispatchers.IO) {
                        database.format(currentMediaId).first()
                    }
                    val loudness = format?.loudnessDb ?: format?.perceptualLoudnessDb

                    withContext(Dispatchers.Main) {
                        // Ignore stale lookup if track changed while querying DB
                        if (target.currentMediaItem?.mediaId != currentMediaId) return@withContext
                        if (loudness != null) {
                            val clampedDb = (-loudness.toFloat()).coerceIn(MIN_GAIN_MB / 100f, MAX_GAIN_MB / 100f)
                            level.set(clampedDb)
                            Timber.tag(TAG).i("In-app track normalization applied: $clampedDb dB (from loudness: $loudness)")
                        } else {
                            level.set(0f)
                            Timber.tag(TAG).w("Normalization enabled but no loudness data available - no normalization applied")
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) { level.set(0f) }
                }
            } catch (e: Exception) {
                reportException(e)
                level.set(0f)
            }
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.release()
            Timber.tag(TAG).d("LoudnessEnhancer released")
        } catch (e: Exception) {
            reportException(e)
            Timber.tag(TAG).e(e, "Error releasing LoudnessEnhancer: ${e.message}")
        } finally {
            loudnessEnhancer = null
        }
    }

    private fun updateEightDReverb(settings: com.mochyy.mochymusic.eq.EightDSettings) {
        val level = settings.reverbLevel.coerceIn(0f, 1f)
        val sessionId = player.audioSessionId
        if (!settings.enabled || level <= 0f || player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED || sessionId <= 0 || sessionId == C.AUDIO_SESSION_ID_UNSET
        ) {
            releaseEightDReverb()
            return
        }

        try {
            if (eightDReverb != null && eightDReverbSessionId != sessionId) releaseEightDReverb()
            val effect = eightDReverb ?: PresetReverb(0, sessionId).also {
                eightDReverb = it
                eightDReverbSessionId = sessionId
            }
            effect.preset = when {
                level < 0.4f -> PresetReverb.PRESET_SMALLROOM
                level < 0.75f -> PresetReverb.PRESET_MEDIUMROOM
                else -> PresetReverb.PRESET_LARGEHALL
            }.toShort()
            effect.enabled = true
        } catch (e: Exception) {
            reportException(e)
            Timber.tag(TAG).e(e, "Failed to configure 8D room reverb")
            releaseEightDReverb()
        }
    }

    private fun releaseEightDReverb() {
        try {
            eightDReverb?.release()
        } catch (e: Exception) {
            reportException(e)
            Timber.tag(TAG).e(e, "Failed to release 8D room reverb")
        } finally {
            eightDReverb = null
            eightDReverbSessionId = C.AUDIO_SESSION_ID_UNSET
        }
    }

    private fun openAudioEffectSession() {
        if (isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = true
        setupLoudnessEnhancer()
        updateEightDReverb(audioLab.eightD.value)
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        if (!isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = false
        releaseLoudnessEnhancer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    // system equalizers (dolby, the phone's own sound settings) follow one audio session: after a crossfade or mix the song plays from another player, so the new one is announced and the one let go is closed
    private fun announceEffectSession(sessionId: Int, open: Boolean) {
        if (!isAudioEffectSessionOpened || sessionId <= 0) return
        val action = if (open) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        sendBroadcast(
            Intent(action).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                if (open) putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private var previousMediaItemIndex = C.INDEX_UNSET

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        clearStreamFailure()
        // A delayed retry must never seek or restart the next item.
        retryJob?.cancel()
        waitingForNetworkConnection.value = false
        retryCount = 0
        cancelQualityUpgrade()
        // a quality swap's level trim was for the song it swapped
        playerTrackLevels[player]?.match = 1f
        // a gapless change is already playing, only a song that has to load gets timed
        songLoadingSince = if (player.playbackState == Player.STATE_READY) 0L else android.os.SystemClock.elapsedRealtime()
        if (!promotingCrossmix) crossmixDirector.onItemChanged()

        if (!promotingCrossmix && !isCrossfading) {
            // a mute or a low volume left by an aborted mix or fade must not carry into the next song until a seek
            playerCrossmixProcessors[player]?.clear()
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT || reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                transport.cancel()
                player.volume = targetVolume()
            }
        }
        // the next song gets its first seconds fetched so skipping to it starts at once, blend skips fetch the ones around it too
        preloader.refresh()

        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            val repeatMode = player.repeatMode
            if (repeatMode == REPEAT_MODE_ONE &&
                previousMediaItemIndex != C.INDEX_UNSET &&
                previousMediaItemIndex != player.currentMediaItemIndex) {

                player.seekTo(previousMediaItemIndex, 0)
            }
        }
        previousMediaItemIndex = player.currentMediaItemIndex

        mediaItem?.mediaId?.let { announceStreamSource(it) }
        mediaItem?.mediaId?.let { announceMusicVideoAudio(it) }

        setupLoudnessEnhancer()
        updateEightDReverb(audioLab.eightD.value)

        scrobbleTimer.onSongStop()
        playReporter.onSongStop()
        if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
            scrobbleTimer.onSongStart(player.currentMetadata, player.duration)
            playReporter.onSongStart(player.currentMetadata, player.duration)
        }

        if (castConnectionHandler?.isCasting?.value == true &&
            castConnectionHandler?.isSyncingFromCast != true &&
            mediaItem != null) {
            val metadata = mediaItem.metadata
            if (metadata != null) {

                val navigated = castConnectionHandler?.navigateToMediaIfInQueue(metadata.id) ?: false
                if (!navigated) {

                    castConnectionHandler?.loadMedia(metadata)
                }
            }
        }

        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            ensureQueueRunway()
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk(onlyChanges = false, surviveCancel = true)
        }
        if (player.playbackState == Player.STATE_READY) {
            mediaItem?.mediaId?.let { maybeStartQualityUpgrade(it) }
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        updateEightDReverb(audioLab.eightD.value)

        if (pausedRestore != null && playbackState != STATE_IDLE) {
            pausedRestore = null
            if (playbackState == Player.STATE_BUFFERING) songLoadingSince = android.os.SystemClock.elapsedRealtime()
        }

        // IDLE is where a failed stream sits; anything else means it's loading or playing again
        if (playbackState != Player.STATE_IDLE) clearStreamFailure()

        if (playbackState == Player.STATE_ENDED && !roomGuestMode.value) {
            val repeatMode = player.repeatMode
            if (repeatMode == REPEAT_MODE_ALL && player.mediaItemCount > 0 && !sleepTimer.pauseWhenSongEnd) {
                val first = player.currentTimeline.getFirstWindowIndex(player.shuffleModeEnabled)
                if (first != C.INDEX_UNSET) {
                    player.seekTo(first, 0)
                    player.prepare()
                }
            } else {
                // Ran out of songs (e.g. a page load failed earlier): try to extend and keep playing.
                ensureQueueRunway()
            }
        }

        if (dataStore.get(PersistentQueueKey, true) && !isSilenceSkipping) {
            saveQueueToDisk()
        }

        if (playbackState == Player.STATE_READY) {
            consecutivePlaybackErr = 0
            retryCount = 0
            waitingForNetworkConnection.value = false
            retryJob?.cancel()

            player.currentMediaItem?.mediaId?.let { mediaId ->
                resetRetryCount(mediaId)
                Timber.tag(TAG).d("Playback successful for $mediaId, reset retry count")
            }
            if (songLoadingSince > 0L) {
                val tookMs = android.os.SystemClock.elapsedRealtime() - songLoadingSince
                songLoadingSince = 0L
                com.mochyy.mochymusic.utils.PlaybackLogManager.log(com.mochyy.mochymusic.utils.PlaybackLogLevel.INFO, "Ready to play in $tookMs ms", player.currentMediaItem?.mediaId)
            }
            scheduleCrossfade()
            player.currentMediaItem?.mediaId?.let { maybeStartQualityUpgrade(it) }
        }

        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
            cancelQualityUpgrade()
            scrobbleTimer.onSongStop()
            playReporter.onSongStop()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) playerCard.played()

        if (playWhenReady && castConnectionHandler?.isCasting?.value == true) {
            player.pause()
            return
        }

        // any pause that isn't ours for focus (you, the headphones coming out, the sleep timer) means focus coming back mustn't start the song again; the chime of earbuds coming out ducked us and its end played the song out loud
        if (!playWhenReady && !pausingForFocus) wasPlayingBeforeAudioFocusLoss = false

        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            if (playWhenReady) {
                isPausedByVolumeMute = false
            }

            if (!playWhenReady && !isPausedByVolumeMute) {
                wasPlayingBeforeVolumeMute = false
            }
        }

        if (playWhenReady) {
            // direct play requests can bypass the transport's usual prepare step
            if (pausedRestore != null && player.playbackState == STATE_IDLE && player.currentMediaItem != null) {
                player.prepare()
            }
            setupLoudnessEnhancer()
        }
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        // songs added, removed or moved in the queue: what comes up next may have changed, so it's fetched ahead again
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) preloader.refresh(onlyIfChanged = true)
    }

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED
            )
        ) {
            scheduleCrossfade()
            val isBufferingOrReady =
                player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (isBufferingOrReady && player.playWhenReady) {
                val focusGranted = requestAudioFocus()
                if (focusGranted) {
                    openAudioEffectSession()
                }
            } else {
                closeAudioEffectSession()
            }
        }
        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
        }
        if (events.contains(EVENT_TIMELINE_CHANGED)) {
            scheduleCrossfade()
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            isPlayingFlow.value = player.isPlaying
            updateFinePositionWake()
            updateWidgetUI(player.isPlaying)
            if (player.isPlaying) {
                startWidgetUpdates()
            } else {
                stopWidgetUpdates()
            }
        }

        if (crossmixDirectorInit && events.containsAny(
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
            )
        ) {
            crossmixDirector.nudge()
            updateFinePositionWake()
        }

        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_POSITION_DISCONTINUITY,
            )
        ) {
            publishPresence()
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_STATE_CHANGED)) {
            scrobbleTimer.onPlayingChanged(player.isPlaying, player.currentMetadata, player.duration)
            playReporter.onPlayingChanged(player.isPlaying, player.currentMetadata, player.duration)
            // a pause is often the last thing before the app closes, so save the exact place now instead of waiting for the timed save
            if (!player.isPlaying && player.playbackState == Player.STATE_READY && dataStore.get(PersistentQueueKey, true)) {
                saveQueueToDisk()
            }
        }

    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        if (shuffleModeEnabled) {

            if (player.mediaItemCount == 0) return

            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            val currentIndex = player.currentMediaItemIndex
            val totalCount = player.mediaItemCount

            applyShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst, keepHistory = true)
        } else {
            setShuffleStyle(ShuffleStyle.NORMAL)
            dropSuggestions()
        }
        scheduleCrossfade()

        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            scope.launch {
                dataStore.edit { settings ->
                    settings[ShuffleModeKey] = shuffleModeEnabled
                }
            }
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk(onlyChanges = false, surviveCancel = true)
        }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        if (repeatMode == REPEAT_MODE_ALL) removeUpcomingAutoplay()
        // a crossfade or mix planned before repeat one went on would still swap players at the end, and the song came round silent
        scheduleCrossfade()
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk(onlyChanges = false, surviveCancel = true)
        }
    }

    private fun applyShuffleOrder(
        currentIndex: Int,
        totalCount: Int,
        shufflePlaylistFirst: Boolean,
        // keep songs before the current one as history when shuffle is switched on mid-queue, not when a queue starts shuffled
        keepHistory: Boolean = false,
    ) {
        if (totalCount == 0) return

        if (shufflePlaylistFirst && originalQueueSize > 0 && originalQueueSize < totalCount) {

            val originalIndices = (0 until originalQueueSize).filter { it != currentIndex }.toMutableList()
            val addedIndices = (originalQueueSize until totalCount).filter { it != currentIndex }.toMutableList()

            originalIndices.shuffle()
            addedIndices.shuffle()

            val shuffledIndices = IntArray(totalCount)
            var pos = 0
            shuffledIndices[pos++] = currentIndex

            if (currentIndex < originalQueueSize) {
                originalIndices.forEach { shuffledIndices[pos++] = it }
                addedIndices.forEach { shuffledIndices[pos++] = it }
            } else {
                (0 until originalQueueSize).shuffled().forEach { shuffledIndices[pos++] = it }
                addedIndices.forEach { shuffledIndices[pos++] = it }
            }
            player.setShuffleOrder(DefaultShuffleOrder(shapeShuffleOrder(shuffledIndices, currentIndex, keepHistory), System.currentTimeMillis()))
        } else {
            val shuffledIndices = IntArray(totalCount) { it }
            shuffledIndices.shuffle()

            val currentItemIndexInShuffled = shuffledIndices.indexOf(currentIndex)
            if (currentItemIndexInShuffled != -1) {
                val temp = shuffledIndices[0]
                shuffledIndices[0] = shuffledIndices[currentItemIndexInShuffled]
                shuffledIndices[currentItemIndexInShuffled] = temp
            }
            player.setShuffleOrder(DefaultShuffleOrder(shapeShuffleOrder(shuffledIndices, currentIndex, keepHistory), System.currentTimeMillis()))
        }
    }

    /** Autoplay to the back; with [keepHistory], the songs before [currentIndex] to the front, in order. */
    private fun shapeShuffleOrder(order: IntArray, currentIndex: Int, keepHistory: Boolean): IntArray {
        val shaped = pinQueuedSongs(order, currentIndex)
        if (!keepHistory || currentIndex <= 0) return spreadUpcoming(shaped, currentIndex)
        val result = IntArray(shaped.size)
        var pos = 0
        for (i in 0 until currentIndex) result[pos++] = i
        for (i in shaped) if (i >= currentIndex) result[pos++] = i
        return spreadUpcoming(result, currentIndex)
    }

    /** Keeps an artist's songs apart in what's to come after [currentIndex], between the hand queued songs and autoplay. */
    private fun spreadUpcoming(order: IntArray, currentIndex: Int): IntArray {
        if (shuffleStyle.value == ShuffleStyle.NORMAL) return order
        var from = order.indexOf(currentIndex) + 1
        if (from == 0) return order
        while (from < order.size && player.getMediaItemAt(order[from]).isManualQueued) from++
        var to = from
        while (to < order.size && !player.getMediaItemAt(order[to]).isAutoplay) to++
        spreadArtists(order.slice(from until to), after = artistKeyAt(order[from - 1]), ::artistKeyAt)
            .forEachIndexed { i, index -> order[from + i] = index }
        return order
    }

    private fun artistKeyAt(index: Int): String? =
        player.getMediaItemAt(index).metadata?.artists?.firstOrNull()?.let { it.id ?: it.name.lowercase() }

    private fun setShuffleStyle(style: ShuffleStyle) {
        if (shuffleStyle.value == style) return
        shuffleStyle.value = style
        scope.launch { dataStore.edit { it[ShuffleStyleKey] = style.name } }
    }

    /** Shuffles the queue that's playing the [style] way, turning shuffle on if it's off. */
    fun shuffleAs(style: ShuffleStyle) {
        if (!playerInitialized.value || roomGuestMode.value || player.mediaItemCount == 0) return
        if (!player.shuffleModeEnabled) {
            setShuffleStyle(style)
            player.shuffleModeEnabled = true
        } else if (shuffleStyle.value != style) {
            setShuffleStyle(style)
            dropSuggestions(upcomingOnly = true)
            reshuffleUpcoming()
        }
        ensureSmartSuggestions()
    }

    /** The next queue started in the coming seconds shuffles the [style] way. Some pages gather their songs first, so it can't be handed over directly. */
    fun shuffleNextQueueAs(style: ShuffleStyle) {
        nextShuffle = style to android.os.SystemClock.elapsedRealtime() + NEXT_SHUFFLE_MS
    }

    /** Every index in the order shuffle plays them. */
    private fun shuffledOrder(): List<Int> {
        val timeline = player.currentTimeline
        val order = ArrayList<Int>(timeline.windowCount)
        if (timeline.isEmpty) return order
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            order += index
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, true)
        }
        return order
    }

    /** A new order for what's to come; what already played, the hand queued songs and autoplay keep their places. */
    private fun reshuffleUpcoming() {
        val order = shuffledOrder()
        val current = player.currentMediaItemIndex
        val played = order.indexOf(current) + 1
        if (played == 0) return
        val (autoplay, rest) = order.drop(played).partition { player.getMediaItemAt(it).isAutoplay }
        val (manual, own) = rest.partition { player.getMediaItemAt(it).isManualQueued }
        val shuffled = (order.take(played) + manual + own.shuffled() + autoplay).toIntArray()
        player.setShuffleOrder(DefaultShuffleOrder(spreadUpcoming(shuffled, current), System.currentTimeMillis()))
    }

    /** Takes smart shuffle's songs back out, all but the one playing. */
    private fun dropSuggestions(upcomingOnly: Boolean = false) {
        smartJob?.cancel()
        val order = shuffledOrder()
        val from = if (upcomingOnly) order.indexOf(player.currentMediaItemIndex) + 1 else 0
        order.drop(from)
            .filter { it != player.currentMediaItemIndex && player.getMediaItemAt(it).isSuggested }
            .sortedDescending()
            .forEach(player::removeMediaItem)
        if (upcomingOnly) return
        // a suggestion sits behind the whole queue, so with shuffle off playback would skip what's left: it moves behind the song it followed
        val current = player.currentMediaItemIndex
        if (player.currentMediaItem?.isSuggested != true) return
        val left = shuffledOrder()
        val before = left.getOrNull(left.indexOf(current) - 1) ?: return
        player.moveMediaItem(current, if (before < current) before + 1 else before)
    }

    private fun suggestionSlotsNow(): List<Int> {
        val order = shuffledOrder()
        val upcoming = order.drop(order.indexOf(player.currentMediaItemIndex) + 1).map {
            val item = player.getMediaItemAt(it)
            when {
                item.isAutoplay -> UpcomingKind.Autoplay
                item.isManualQueued -> UpcomingKind.Manual
                item.isSuggested -> UpcomingKind.Suggested
                else -> UpcomingKind.Own
            }
        }
        if (upcoming.count { it == UpcomingKind.Suggested } >= SMART_LOW) return emptyList()
        return suggestionSlots(upcoming, SMART_GAP).take(SMART_BATCH)
    }

    // smart shuffle: a few songs that fit go in at a time, topped up as the queue plays on
    private fun ensureSmartSuggestions() {
        if (shuffleStyle.value != ShuffleStyle.SMART || !playerInitialized.value || !player.shuffleModeEnabled) return
        if (roomGuestMode.value || com.mochyy.mochymusic.utils.OfflineMode.isOn) return
        // the first one lands a few songs ahead, so a restored queue can wait until it plays
        if (initialQueueLoading || pausedRestore != null || smartJob?.isActive == true) return
        if (!com.mochyy.mochymusic.modules.graph.AppRoutes.isLive(com.mochyy.mochymusic.modules.graph.Slot.Queue)) return
        if (android.os.SystemClock.elapsedRealtime() < smartRetryAt || suggestionSlotsNow().isEmpty()) return
        val generation = queueGeneration
        smartJob = scope.launch(SilentHandler) {
            val found = findSuggestions()
            if (generation != queueGeneration || shuffleStyle.value != ShuffleStyle.SMART || !player.shuffleModeEnabled) return@launch
            if (found.isEmpty()) {
                smartRetryAt = android.os.SystemClock.elapsedRealtime() + SMART_RETRY_MS
            } else {
                placeSuggestions(found)
            }
        }
    }

    // up next's own sources, asked about a few of the queue's songs rather than one so the picks fit the whole of it
    private suspend fun findSuggestions(): List<MediaItem> {
        val hideAi = AiMusicFilter.isOn
        val hideExplicit = dataStore.get(HideExplicitKey, false)
        val hideVideos = dataStore.get(HideVideoSongsKey, false)
        fun nameOf(item: MediaItem) = "${item.mediaMetadata.title}|${item.metadata?.artists?.firstOrNull()?.name}".lowercase()
        val queue = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        val ids = queue.mapTo(HashSet()) { it.mediaId }
        // another upload of a song that's already in is still that song
        val names = queue.mapTo(HashSet(), ::nameOf)
        fun List<MediaItem>.fresh() = filter {
            it.mediaId !in ids && nameOf(it) !in names && !RecommendationFilter.unwanted(it) && !(hideAi && AiMusicFilter.looksAi(it))
        }.filterExplicit(hideExplicit).filterVideoSongs(hideVideos)

        val seeds = queue.filter { !it.isAutoplay && !it.isSuggested }.shuffled().take(SMART_SEEDS)
        val found = ArrayList<MediaItem>()
        for (seed in seeds) {
            com.mochyy.mochymusic.playback.queues.QueueRecommendations.next(
                context = this,
                database = database,
                seed = seed.metadata,
                keep = { it.fresh() },
                catalog = { songsLike(seed.mediaId).fresh() },
            )
                // the closest matches come first, a little luck among them keeps two shuffles from being the same
                .take(SMART_CLOSEST).shuffled().take(SMART_PER_SEED)
                .forEach {
                    ids += it.mediaId
                    names += nameOf(it)
                    found += it
                }
        }
        return found.shuffled()
    }

    private suspend fun songsLike(songId: String): List<MediaItem> {
        if (songId.startsWith("LOCAL_")) return emptyList()
        val radio = runCatching {
            withContext(Dispatchers.IO) { YouTubeQueue(WatchEndpoint(videoId = songId, playlistId = "RDAMVM$songId")).getInitialStatus().items }
        }.getOrDefault(emptyList()).filter { it.mediaId != songId }
        return radio.ifEmpty { relatedSongs(songId, hideExplicit = false, hideVideoSongs = false) }
    }

    private fun placeSuggestions(found: List<MediaItem>) {
        // the queue may have moved on while they were looked up
        val slots = suggestionSlotsNow()
        val songs = found.take(slots.size)
        if (songs.isEmpty()) return
        val order = shuffledOrder()
        val firstUpcoming = order.indexOf(player.currentMediaItemIndex) + 1
        val insertAt = upcomingAutoplayStart()
        player.addMediaItems(insertAt, songs.map { it.withSuggested(true) })
        val placed = order.mapTo(ArrayList()) { if (it >= insertAt) it + songs.size else it }
        for (i in songs.indices.reversed()) placed.add(firstUpcoming + slots[i], insertAt + i)
        player.setShuffleOrder(DefaultShuffleOrder(placed.toIntArray(), System.currentTimeMillis()))
    }

    // shuffle mixes only what came with the queue, hand queued songs go first, autoplay stays last, the playing song stays in front
    private fun pinQueuedSongs(order: IntArray, currentIndex: Int): IntArray {
        if (order.isEmpty()) return order
        val first = order[0]
        val manual = ArrayList<Int>()
        val autoplay = ArrayList<Int>()
        for (i in 0 until player.mediaItemCount) {
            if (i == first) continue
            val item = player.getMediaItemAt(i)
            if (item.isAutoplay) autoplay += i else if (i > currentIndex && item.isManualQueued) manual += i
        }
        if (manual.isEmpty() && autoplay.isEmpty()) return order
        val pinned = HashSet<Int>(manual.size + autoplay.size).apply { addAll(manual); addAll(autoplay) }
        val result = IntArray(order.size)
        var pos = 0
        result[pos++] = first
        for (index in manual) result[pos++] = index
        for (index in order) if (index != first && index !in pinned) result[pos++] = index
        for (index in autoplay) result[pos++] = index
        return result
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        super.onPlaybackParametersChanged(playbackParameters)
        if (!crossmixDirector.isTransitioning) scheduleCrossfade()
        // a faster song ends sooner: Discord's bar has to know
        publishPresence()
    }

    private fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    private fun isExpiredUrlError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 403
    }

    private fun isRangeNotSatisfiableError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 416
    }

    private fun isPageReloadError(error: PlaybackException): Boolean {
        val errorMessage = error.message?.lowercase() ?: ""
        val causeMessage = error.cause?.message?.lowercase() ?: ""
        val innerCauseMessage = error.cause?.cause?.message?.lowercase() ?: ""

        val reloadKeywords = listOf(
            "page needs to be reloaded",
            "pagina deve essere ricaricata",
            "la pagina deve essere ricaricata",
            "page must be reloaded",
            "reload",
            "ricaricata"
        )

        return reloadKeywords.any { keyword ->
            errorMessage.contains(keyword) ||
            causeMessage.contains(keyword) ||
            innerCauseMessage.contains(keyword)
        }
    }

    private fun isNetworkRelatedError(error: PlaybackException): Boolean {

        if (isExpiredUrlError(error) || isRangeNotSatisfiableError(error) || isPageReloadError(error)) {
            return false
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                error.cause is java.net.ConnectException ||
                error.cause is java.net.UnknownHostException ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
    }

    private fun isAudioRendererError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        if (!playerInitialized.value) {
            Timber.tag(TAG).e(error, "Player error occurred but player not initialized")
            return
        }

        // offline mode refused a song before anything went out, so there's nothing to retry, go on to the next song on the device
        if (!roomGuestMode.value && com.mochyy.mochymusic.utils.OfflineMode.isOn &&
            generateSequence<Throwable>(error) { it.cause }.any { it is com.mochyy.mochymusic.backend.OfflineModeException }
        ) {
            val next = nextOfflineIndex()
            if (next != C.INDEX_UNSET) {
                playOfflineSong(next)
            } else {
                player.pause()
                showBanner(getString(R.string.s3_offline_nothing_after))
            }
            return
        }

        lastPlaybackError = error
        val mediaId = player.currentMediaItem?.mediaId
        com.mochyy.mochymusic.utils.PlaybackLogManager.log(
            com.mochyy.mochymusic.utils.PlaybackLogLevel.WARNING,
            "${error.errorCodeName} at ${com.mochyy.mochymusic.utils.makeTimeString(player.currentPosition)}",
            mediaId,
        )
        // A device output error can happen even on a fully cached song. Retry
        // the renderer before dropping its only offline copy or changing providers.
        if (mediaId != null && isAudioRendererError(error) && !hasExceededRetryLimit(mediaId)) {
            handleAudioRendererError(mediaId)
            return
        }

        // read before the cache clear below, which can take a cached song off the phone
        val onPhone = player.currentMediaItem?.let(::playsOffline) == true
        // no internet and this song needs it: waiting stopped the queue for good, so go on to the next song that's on the phone
        if (!roomGuestMode.value && !onPhone && !connectivityObserver.isCurrentlyConnected()) {
            val next = nextOfflineIndex()
            if (next != C.INDEX_UNSET) {
                Timber.tag(TAG).i("No internet for ${player.currentMediaItem?.mediaId}, moving on to the next song on the phone")
                playOfflineSong(next)
                showBanner(getString(R.string.no_internet_next_on_phone))
                return
            }
        }

        // every provider was already asked so retrying would ask them all again, go on with the reason unless offline
        if (isNetworkConnected.value &&
            generateSequence<Throwable>(error) { it.cause }.any { it is com.mochyy.mochymusic.playback.custom.NoProviderException }
        ) {
            failStream()
            return
        }
        // a file on the phone that's gone, lost its access or isn't a kind the player reads: clearing the cache and retrying never changed that, so it says why and moves on
        LocalFileProblem.of(this, player.currentMediaItem, error)?.let { problem ->
            Timber.tag(TAG).w(error, "Couldn't play ${player.currentMediaItem?.mediaId} from the phone: $problem")
            localFileProblem = problem
            failStream()
            return
        }
        Timber.tag(TAG).w(error, "Player error occurred for $mediaId: errorCode=${error.errorCode}, message=${error.message}, causes=${generateSequence<Throwable>(error) { it.cause }.joinToString(" <- ") { it.javaClass.simpleName + ":" + it.message }}")
        reportException(error)

        // a decoder turning the format down: the next provider's toast says so
        if (mediaId != null && isDecoderError(error)) {
            val format = (error as? androidx.media3.exoplayer.ExoPlaybackException)?.rendererFormat
            noteMissingDecoder(
                mediaId,
                StreamFacts.codecOf(format?.sampleMimeType, format?.codecs) ?: streamFacts.value[mediaId]?.codec,
                format?.sampleRate,
            )
        }
        // a module's copy that won't parse would fail the same way every time that module is asked
        if (mediaId != null && isContainerParseError(error)) dropModuleCache(mediaId)
        if (mediaId != null && forceFallBack(mediaId, announce = !decoderNotices.containsKey(mediaId))) return

        if (mediaId != null && hasExceededRetryLimit(mediaId)) {
            Timber.tag(TAG).w("Song $mediaId has exceeded retry limit, skipping")
            markSongAsFailed(mediaId)
            handleFinalFailure()
            return
        }

        if (mediaId != null) {
            performAggressiveCacheClear(mediaId)
        }

        when {
            isRangeNotSatisfiableError(error) -> {
                Timber.tag(TAG).d("Range Not Satisfiable (416) detected, performing strict recovery")
                handleRangeNotSatisfiableError(mediaId)
                return
            }
            isPageReloadError(error) -> {
                Timber.tag(TAG).d("Page reload error detected, performing strict recovery")
                handlePageReloadError(mediaId)
                return
            }
            isExpiredUrlError(error) -> {
                Timber.tag(TAG).d("Expired URL (403) detected, refreshing stream URL")
                handleExpiredUrlError(mediaId)
                return
            }

            // a song on the phone gets the usual retry below, the internet coming back would never fix it
            isNetworkRelatedError(error) || (!isNetworkConnected.value && !onPhone) -> {
                Timber.tag(TAG).d("Network-related error detected, waiting for connection")
                waitOnNetworkError()
                return
            }
        }

        // a file that won't parse is usually two streams glued in the cache, which the clear above just dropped, so a fresh try plays
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            isContainerParseError(error)) {
            Timber.tag(TAG).d("IO error detected (${error.errorCode}), attempting recovery")
            handleGenericIOError(mediaId)
            return
        }

        Timber.tag(TAG).d("Unrecoverable error, failing the stream")
        failStream()
    }

    private fun performAggressiveCacheClear(mediaId: String) {
        Timber.tag(TAG).d("Performing aggressive cache clear for $mediaId")

        songUrlCache.remove(mediaId)

        try {
            playerCache.removeResource(mediaId)
            // custom module streams live under module|<id>|<mediaId>, so a bad cached stream stayed corrupt without this
            dropModuleCache(mediaId)
            Timber.tag(TAG).d("Cleared player cache for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear player cache for $mediaId")
        }

        if (!mediaId.startsWith("LOCAL_")) {
            try {
                CatalogBackend.forceRefreshStream(mediaId)
                Timber.tag(TAG).d("Cleared stream caches for $mediaId")
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to clear stream caches for $mediaId")
            }
        }
    }

    private fun isContainerParseError(error: PlaybackException) =
        error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

    // imported files used to be copied into the song cache as they played; they're read straight from the phone now, so the old copies only take up room
    private fun dropLocalSongCopies() {
        scope.launch(Dispatchers.IO) {
            playerCache.keys.filter { it.startsWith("LOCAL_") }
                .forEach { key -> runCatching { playerCache.removeResource(key) } }
        }
    }

    /** Every source module's cached copy of [mediaId], which lives under its own key. */
    private fun dropModuleCache(mediaId: String) {
        playerCache.keys
            .filter { it.startsWith(ModuleCacheKeyPrefix) && it.endsWith("|$mediaId") }
            .forEach { key -> runCatching { playerCache.removeResource(key) } }
    }

    private fun hasExceededRetryLimit(mediaId: String): Boolean {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        return currentRetries >= MAX_RETRY_PER_SONG
    }

    private fun incrementRetryCount(mediaId: String) {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        currentMediaIdRetryCount[mediaId] = currentRetries + 1
        Timber.tag(TAG).d("Retry count for $mediaId: ${currentRetries + 1}/$MAX_RETRY_PER_SONG")
    }

    private fun resetRetryCount(mediaId: String) {
        currentMediaIdRetryCount.remove(mediaId)
        recentlyFailedSongs.remove(mediaId)
    }

    private fun markSongAsFailed(mediaId: String) {
        recentlyFailedSongs.add(mediaId)
        currentMediaIdRetryCount.remove(mediaId)

        failedSongsClearJob?.cancel()
        failedSongsClearJob = scope.launch {
            delay(5 * 60 * 1000L)
            recentlyFailedSongs.clear()
            Timber.tag(TAG).d("Cleared recently failed songs list")
        }
    }

    private fun handleAudioRendererError(mediaId: String) {
        incrementRetryCount(mediaId)

        val failedPlayer = player
        retryJob?.cancel()
        retryJob = scope.launch {
            try {
                // Media3 already stopped on error. Keep playWhenReady intact so a user
                // pause during recovery wins and READY cannot cancel a pending play().
                audioOutputs.releaseMixer()
                delay(RETRY_DELAY_MS * 3)
                if (!playerInitialized.value || player !== failedPlayer ||
                    player.currentMediaItem?.mediaId != mediaId || player.playbackState != Player.STATE_IDLE
                ) return@launch

                player.prepare()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error during AudioTrack recovery")
                handleFinalFailure()
            }
        }
    }

    private fun handleRangeNotSatisfiableError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)
        // a restored song asks its old expired stream for its place and gets 416, so the first retry keeps the place and only a song that keeps failing starts over
        val fromStart = (currentMediaIdRetryCount[mediaId] ?: 0) > 1

        retryJob?.cancel()
        retryJob = scope.launch {

            performAggressiveCacheClear(mediaId)

            delay(RETRY_DELAY_MS)

            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, if (fromStart) 0 else player.currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after 416 error (${if (fromStart) "from the start" else "where it was"})")
        }
    }

    private fun handlePageReloadError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            Timber.tag(TAG).d("Handling page reload error for $mediaId")

            performAggressiveCacheClear(mediaId)

            delay(RETRY_DELAY_MS)

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after page reload error")
        }
    }

    private fun handleExpiredUrlError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        songUrlCache.remove(mediaId)
        Timber.tag(TAG).d("Cleared cached URL for $mediaId")

        try {
            CatalogBackend.forceRefreshStream(mediaId)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear stream caches")
        }

        retryJob?.cancel()
        retryJob = scope.launch {
            delay(RETRY_DELAY_MS)

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after 403 error")
        }
    }

    private fun handleGenericIOError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            performAggressiveCacheClear(mediaId)
            delay(RETRY_DELAY_MS)

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after generic IO error")
        }
    }

    private fun handleFinalFailure() {
        player.currentMediaItem?.mediaId?.let { if (forceFallBack(it, includeYouTube = true)) return }
        Timber.tag(TAG).d("All recovery attempts exhausted, failing the stream")
        failStream()
    }

    override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
        super.onDeviceVolumeChanged(volume, muted)
        val pauseOnMute = dataStore.get(PauseOnMute, false)

        if ((volume == 0 || muted) && pauseOnMute) {
            if (player.isPlaying) {
                wasPlayingBeforeVolumeMute = true
                isPausedByVolumeMute = true
                player.pause()
            }
        } else if (volume > 0 && !muted && pauseOnMute) {
            if (wasPlayingBeforeVolumeMute && !player.isPlaying && castConnectionHandler?.isCasting?.value != true) {
                wasPlayingBeforeVolumeMute = false
                isPausedByVolumeMute = false
                player.play()
            }
        }
    }

    // one shared okhttp client for every track, prefetch and analyzer instead of spawning a new pool per song
    private val streamHttpClient: OkHttpClient by lazy {
        com.mochyy.mochymusic.utils.AppProxy.sharedClient.newBuilder()
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val addresses = Dns.SYSTEM.lookup(hostname)
                    return when (this@MusicService.ipVersion) {
                        IpVersion.IPV4 -> addresses.filter { it is Inet4Address }.ifEmpty { addresses }
                        IpVersion.IPV6 -> addresses.filter { it is Inet6Address }.ifEmpty { addresses }
                        IpVersion.AUTO -> addresses
                    }
                }
            })
            .build()
    }

    private fun createCacheDataSource(): CacheDataSource.Factory {
        val network = DefaultDataSource.Factory(
            this,
            ModuleLanRouter.Factory(
                ChunkedStreamDataSource.Factory(OkHttpDataSource.Factory(streamHttpClient), CHUNK_LENGTH),
            ),
        )
        // With a zero-byte limit a write immediately evicts itself. Bypass that
        // cache entirely while still reading completed downloads as usual.
        val streams = if (playerCacheLimit == 0) network else {
            CacheDataSource.Factory().setCache(playerCache).setUpstreamDataSourceFactory(network)
                .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)
        }
        return CacheDataSource.Factory().setCache(downloadCache)
            .setUpstreamDataSourceFactory(streams)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private var isSilenceSkipping = false

    private fun handleLongSilenceDetected() {
        if (!instantSilenceSkipEnabled.value) return
        if (silenceSkipJob?.isActive == true) return

        silenceSkipJob = scope.launch {

            delay(200)
            performInstantSilenceSkip()
        }
    }

    private suspend fun performInstantSilenceSkip() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (duration <= INSTANT_SILENCE_SKIP_STEP_MS) return

        isSilenceSkipping = true
        try {
            var hops = 0
            val silenceProcessor = playerSilenceProcessors[player] ?: return
            while (coroutineContext.isActive && instantSilenceSkipEnabled.value && silenceProcessor.isCurrentlySilent()) {
                val current = player.currentPosition
                val target = (current + INSTANT_SILENCE_SKIP_STEP_MS).coerceAtMost(duration - 500)

                if (target <= current) break

                silenceProcessor.resetTracking()
                player.seekTo(target)
                hops++

                if (hops >= 80 || target >= duration - 500) break

                delay(INSTANT_SILENCE_SKIP_SETTLE_MS)
            }
            if (hops > 0) {
                Timber.tag(TAG).d("Silence skip: jumped $hops times")
            }
        } finally {
            isSilenceSkipping = false
        }
    }

    // artists the library has no picture for come from youtube once, so the artist artwork is not the song cover again
    private val artistPhotos = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val artistPhotoAsked = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun artistPhotoFor(artists: List<com.mochyy.mochymusic.db.entities.ArtistEntity>?): String? {
        val artist = artists?.firstOrNull { it.isYouTubeArtist } ?: return null
        artistPhotos[artist.id]?.let { return it }
        if (artistPhotoAsked.add(artist.id)) {
            scope.launch {
                val url = withContext(Dispatchers.IO) { CatalogBackend.artist(artist.id).getOrNull()?.artist?.thumbnail } ?: return@launch
                artistPhotos[artist.id] = url
                publishPresence()
            }
        }
        return null
    }

    /** Tells the Discord status what's playing; it ignores this when Discord isn't signed in or is off. */
    private fun publishPresence() {
        val presenceActive = discordPresence.isActive
        // skip presence work in the background when discord is off, while keeping the foreground preview current
        if (!presenceActive && !appInForegroundFlow.value) return
        val rawMetadata = player.currentMetadata
        val state = player.playbackState
        if (rawMetadata == null || state == Player.STATE_IDLE || state == Player.STATE_ENDED) {
            discordPresence.update(null)
            return
        }
        val metadata = com.mochyy.mochymusic.songedit.SongEdits.applyTo(rawMetadata)
        // the library's record lags a moment behind a song change; use it only once it's this song
        val song = currentSong.value?.takeIf { it.id == metadata.id }
        val facts = streamFacts.value[metadata.id]
        discordPresence.update(
            com.mochyy.mochymusic.discord.NowPlaying(
                mediaId = metadata.id,
                title = metadata.title,
                artist = metadata.artists.joinToString { it.name },
                album = metadata.album?.title?.takeIf { it.isNotBlank() } ?: song?.song?.albumName?.takeIf { it.isNotBlank() },
                artworkUrl = metadata.thumbnailUrl,
                artistArtworkUrl = song?.artists?.firstNotNullOfOrNull { it.thumbnailUrl }
                    ?: if (presenceActive) artistPhotoFor(song?.artists) else null,
                durationMs = player.duration.takeIf { it > 0 } ?: (metadata.duration * 1000L),
                positionMs = player.currentPosition,
                readAtMs = System.currentTimeMillis(),
                speed = player.playbackParameters.speed,
                // buffering with play pressed still counts as playing, so the status doesn't flicker
                isPlaying = player.playWhenReady,
                quality = facts?.describe(song?.format?.takeIf { !facts.fromModule }),
                isYouTube = song?.song?.isLocal != true && metadata.localUri == null,
            ),
        )
    }

    // true when the cache has every byte asked for, so a finished download plays offline instead of going online
    private fun holdsWhole(cache: SimpleCache, mediaId: String, dataSpec: DataSpec): Boolean {
        if (!cache.isCached(mediaId, dataSpec.position, 1L)) return false
        val length = requiredCachedBytes(dataSpec.position, dataSpec.length) {
            cachedSongLength(cache, mediaId) ?: runCatching { database.formatBlocking(mediaId)?.contentLength }.getOrNull()
        } ?: return false
        return cache.isCached(mediaId, dataSpec.position, length)
    }

    // the song's size as the cache has it; a stream that stopped early used to be kept as the song's end and cut it there on every replay, so a short one is dropped
    private fun cachedSongLength(cache: SimpleCache, mediaId: String): Long? {
        val cached = runCatching {
            androidx.media3.datasource.cache.ContentMetadata.getContentLength(cache.getContentMetadata(mediaId))
        }.getOrNull()?.takeIf { it > 0L } ?: return null
        if (cache !== playerCache) return cached
        val real = runCatching {
            database.formatBlocking(mediaId)?.contentLength
        }.getOrNull()?.takeIf { it > 0L }
        if (real == null || cached >= real) return cached
        Timber.tag(TAG).i("Cached copy of $mediaId stops at $cached of $real bytes, dropping it")
        runCatching { playerCache.removeResource(mediaId) }
        return null
    }

    // youtube can give a diffrent file for the same song, so old cached bytes from another stream are dropped before they get glued on
    private fun dropStaleCachedBytes(mediaId: String, itag: Int, contentLength: Long?) {
        if (playerCache.getCachedSpans(mediaId).isEmpty()) return
        val freshLength = contentLength ?: 0L
        val cachedLength = runCatching {
            androidx.media3.datasource.cache.ContentMetadata.getContentLength(playerCache.getContentMetadata(mediaId))
        }.getOrDefault(C.LENGTH_UNSET.toLong())
        val previous = runCatching { database.formatBlocking(mediaId) }.getOrNull()
        val sameFile = when {
            cachedLength > 0 && freshLength > 0 -> cachedLength == freshLength
            previous != null -> previous.itag == itag &&
                (previous.contentLength <= 0 || freshLength <= 0 || previous.contentLength == freshLength)
            // nothing to compare against: a bad splice is still caught by the parse-error retry
            else -> true
        }
        if (sameFile) return
        Timber.tag(TAG).i("Cached bytes for $mediaId are from another stream (itag ${previous?.itag} -> $itag), dropping them")
        runCatching { playerCache.removeResource(mediaId) }
            .onFailure { Timber.tag(TAG).w(it, "Couldn't drop stale cached bytes for $mediaId") }
    }

    // what the error says to the listener: plain words for known backend errors, the pack's own line for the rest
    private fun friendlyReason(throwable: Throwable): String {
        val msg = throwable.message.orEmpty()
        return when {
            // every way the pack knows came back empty, and a sign in gone stale is the usual cause while signed in
            throwable is com.mochyy.mochymusic.backend.NoPackAnswerException -> {
                val name = CatalogBackend.activeProviderName.value ?: "YouTube"
                getString(if (CatalogBackend.cookie == null) R.string.error_no_stream_from else R.string.error_no_stream_signed_in, name)
            }
            msg.contains("bot", ignoreCase = true) && msg.contains("sign in", ignoreCase = true) -> getString(R.string.error_bot_check)
            msg.contains("premium", ignoreCase = true) ->
                getString(if (CatalogBackend.cookie == null) R.string.error_premium_only_login else R.string.error_premium_only)
            msg.contains("429") || msg.contains("rate limit", ignoreCase = true) -> getString(R.string.error_rate_limited)
            else -> throwable.message ?: getString(R.string.error_unknown)
        }
    }

    // names the song that couldn't play, without it a song skipped or dropped from a playlist left no clue which one it was
    private fun failedSongTitle(mediaId: String): String {
        val title = currentMediaMetadata.value?.takeIf { it.id == mediaId }?.title
            ?: runCatching { runBlocking(Dispatchers.IO) { database.song(mediaId).first()?.song?.title } }.getOrNull()
        return if (title.isNullOrBlank()) {
            getString(R.string.error_stream_unavailable_title)
        } else {
            getString(R.string.error_stream_unavailable_song_title, title)
        }
    }

    private fun notifyPlaybackError(title: String, message: String) {
        runCatching {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    android.app.NotificationChannel(
                        ERROR_CHANNEL_ID,
                        getString(R.string.playback_error_channel_name),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ),
                )
            }
            val notification = NotificationCompat.Builder(this, ERROR_CHANNEL_ID)
                .setSmallIcon(R.drawable.mochy_notification)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setAutoCancel(true)
                .build()
            nm.notify(ERROR_NOTIFICATION_ID, notification)
        }.onFailure { Timber.tag(TAG).w(it, "Could not post playback error notification") }
    }

    // the song share's preview and video read the song through this, so they hit the same cache and get the same links playback does
    fun shareDataSourceFactory(): DataSource.Factory = createDataSourceFactory()

    private fun createDataSourceFactory(): DataSource.Factory {
        // songs already on the phone are read straight from their file; only what comes over the network goes through the caches
        val upstream = LocalBypassDataSource.Factory(DefaultDataSource.Factory(this), createCacheDataSource())
        return ResolvingDataSource.Factory(upstream) { dataSpec ->
            // a stream a module or backend resolved to a real url has no media id, so its fetched as it is
            val mediaId = dataSpec.key ?: run {
                val scheme = dataSpec.uri.scheme
                if (scheme == "https" || scheme == "http" || scheme == "data") return@Factory dataSpec
                error("No media id")
            }

            // dash segments are keyed by their own url, not the song's, so they're fetched as they are or the segment url went to youtube as a video id
            if (isResolvedUrlCacheKey(mediaId)) {
                if (com.mochyy.mochymusic.utils.OfflineMode.isOn) throw com.mochyy.mochymusic.backend.OfflineModeException()
                return@Factory dataSpec
            }

            // a module's stream goes out as the module gave it, a bare media id used to get swapped for youtube's stream
            if (mediaId.startsWith(ModuleCacheKeyPrefix)) {
                // offline mode switched on mid-song: the rest of it isn't fetched either
                if (com.mochyy.mochymusic.utils.OfflineMode.isOn) throw com.mochyy.mochymusic.backend.OfflineModeException()
                return@Factory dataSpec.withRequestHeaders(
                    dataSpec.httpRequestHeaders + moduleStreamHeaders[mediaId].orEmpty()
                )
            }

            // a song streamed from the linked phone goes to the phone's address as it is
            if (mediaId.startsWith(com.mochyy.mochymusic.link.PhoneFiles.CacheKeyPrefix)) return@Factory dataSpec

            val shouldBypassCache = bypassCacheForQualityChange.contains(mediaId)

            val scheme = dataSpec.uri.scheme
            if (scheme == "content" || scheme == "file") {
                return@Factory dataSpec
            }

            val metered = connectivityManager.isActiveNetworkMetered
            val dataSaverOn = com.mochyy.mochymusic.utils.DataSaver.isActive(this)
            val effectiveTier = StreamCacheQuality.effectiveTier(streamQuality, metered, dataSaverOn)
            val tierKey = StreamCacheQuality.urlTierKey(streamQuality, metered, dataSaverOn)

            if (!shouldBypassCache) {
                if (holdsWhole(downloadCache, mediaId, dataSpec)) {
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                    return@Factory dataSpec
                }
                if (playerCacheLimit != 0 && holdsWhole(playerCache, mediaId, dataSpec)) {
                    val offline = com.mochyy.mochymusic.utils.OfflineMode.isOn || !isNetworkConnected.value
                    val cachedFormat = if (offline || dataSpec.position > 0L) null else runCatching {
                        database.formatBlocking(mediaId)
                    }.getOrNull()
                    if (dataSpec.position > 0L || StreamCacheQuality.isAcceptableForTier(cachedFormat, effectiveTier, offline)) {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                        return@Factory dataSpec
                    }
                    Timber.tag("MusicService").i(
                        "Dropping lower-quality cached stream for $mediaId (itag=${cachedFormat?.itag}, br=${cachedFormat?.bitrate}) for tier $effectiveTier",
                    )
                    runCatching { playerCache.removeResource(mediaId) }
                }

                // offline mode doesn't fetch what isn't on the device, onplayererror moves on to the next song that is
                if (com.mochyy.mochymusic.utils.OfflineMode.isOn) throw com.mochyy.mochymusic.backend.OfflineModeException()

                songUrlCache[mediaId]?.takeIf { it.expiresAtMs > System.currentTimeMillis() && it.tierKey == tierKey }?.let { cached ->
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
                    return@Factory cached.resolve(dataSpec)
                }
            } else {
                Timber.tag("MusicService").i("BYPASSING CACHE for $mediaId due to quality change")
            }

            if (com.mochyy.mochymusic.utils.OfflineMode.isOn) throw java.io.IOException("Offline mode is enabled")

            Timber.tag("MusicService").i("FETCHING STREAM: $mediaId | quality=$streamQuality")
            val playbackData = runBlocking(Dispatchers.IO) {
                resolveAudioStreamWithStudio(mediaId)
            }.getOrElse { throwable ->
                when (throwable) {
                    is PlaybackException -> throw throwable

                    is java.net.ConnectException, is java.net.UnknownHostException -> {
                        throw PlaybackException(
                            getString(R.string.error_no_internet),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                        )
                    }

                    is java.net.SocketTimeoutException -> {
                        throw PlaybackException(
                            getString(R.string.error_timeout),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                        )
                    }

                    else -> {
                        val reason = friendlyReason(throwable)
                        if (mediaId !in listeningOnlyStreams) {
                            notifyPlaybackError(failedSongTitle(mediaId), reason)
                        }
                        throw PlaybackException(
                            reason,
                            throwable,
                            PlaybackException.ERROR_CODE_REMOTE_ERROR
                        )
                    }
                }
            }

            val nonNullPlayback = requireNotNull(playbackData) {
                getString(R.string.error_unknown)
            }
            run {
                val loudnessDb = nonNullPlayback.loudnessDb
                val perceptualLoudnessDb = nonNullPlayback.perceptualLoudnessDb

                dropStaleCachedBytes(mediaId, nonNullPlayback.itag, nonNullPlayback.contentLength)
                database.query {
                    upsert(
                        FormatEntity(
                            id = mediaId,
                            itag = nonNullPlayback.itag,
                            mimeType = nonNullPlayback.mimeType.split(";")[0],
                            codecs = nonNullPlayback.mimeType.substringAfter("codecs=", "").removeSurrounding("\""),
                            bitrate = nonNullPlayback.bitrate,
                            sampleRate = nonNullPlayback.sampleRate,
                            contentLength = nonNullPlayback.contentLength ?: 0L,
                            loudnessDb = loudnessDb,
                            perceptualLoudnessDb = perceptualLoudnessDb,
                            playbackUrl = nonNullPlayback.tracking?.playbackUrl
                        )
                    )
                }
                playReporter.offerTracking(mediaId, nonNullPlayback.tracking)
                scope.launch(Dispatchers.IO) { recoverSong(mediaId, nonNullPlayback) }

                if (bypassCacheForQualityChange.remove(mediaId)) {
                    Timber.tag("MusicService").d("Cleared bypass cache flag for $mediaId after fresh fetch")
                }

                val resolved = CachedSongUrl(
                    url = nonNullPlayback.streamUrl,
                    expiresAtMs = System.currentTimeMillis() + (nonNullPlayback.expiresInSeconds * 1000L),
                    tierKey = tierKey,
                    headers = nonNullPlayback.headers,
                    contentLength = nonNullPlayback.contentLength,
                )
                // do not pin emergency 360p progressive fallback (itag 18) in songUrlCache
                if (nonNullPlayback.itag != StreamCacheQuality.ProgressiveFallbackItag) {
                    songUrlCache[mediaId] = resolved
                } else {
                    songUrlCache.remove(mediaId)
                }
                if (nonNullPlayback.fromStudio) {
                    Handler(Looper.getMainLooper()).post {
                        if (player.currentMediaItem?.mediaId == mediaId) showBanner(getString(R.string.playing_studio_version))
                    }
                }
                if (nonNullPlayback.fromMusicVideo) {
                    musicVideoAudioSongs += mediaId
                    scope.launch { if (player.currentMediaItem?.mediaId == mediaId) announceMusicVideoAudio(mediaId) }
                } else {
                    musicVideoAudioSongs -= mediaId
                }

                return@Factory resolved.resolve(dataSpec)
            }
        }
    }

    // swaps a music video for its studio upload when the setting is on, even when the stream pack ignores preferStudio
    private suspend fun resolveAudioStreamWithStudio(mediaId: String): Result<com.mochyy.mochymusic.module.catalog.BackendAudioStream> {
        val metered = connectivityManager.isActiveNetworkMetered
        if (studioForVideos) {
            val meta = currentMediaMetadata.value?.takeIf { it.id == mediaId }
            val dbSong = if (meta?.isVideoSong == true) null else database.song(mediaId).first()
            val isVideo = meta?.isVideoSong == true || dbSong?.song?.isVideo == true
            if (isVideo) {
                val title = meta?.title ?: dbSong?.song?.title
                val artist = (meta?.artists?.firstOrNull()?.name ?: dbSong?.artists?.firstOrNull()?.name)?.removeSuffix(" - Topic")
                val studioId = if (!title.isNullOrBlank() && !artist.isNullOrBlank()) {
                    studioIds[mediaId]?.takeIf { it.isNotEmpty() } ?: run {
                        com.mochyy.mochymusic.utils.SongVersions.songVersionId(title, artist)
                            ?.takeIf { it != mediaId }
                            .also { studioIds[mediaId] = it.orEmpty() }
                    }
                } else {
                    null
                }
                if (studioId != null) {
                    val studio = CatalogBackend.resolveAudioStream(
                        videoId = studioId,
                        quality = streamQuality.name,
                        networkMetered = metered,
                    ).getOrNull()
                    if (studio != null) {
                        Timber.tag("MusicService").i("$mediaId is a music video, playing studio upload $studioId")
                        return Result.success(studio.copy(fromStudio = true, fromMusicVideo = false, tracking = null))
                    }
                }
            }
        }
        val first = CatalogBackend.resolveAudioStream(
            videoId = mediaId,
            quality = streamQuality.name,
            networkMetered = metered,
            preferStudio = studioForVideos,
        )
        val data = first.getOrNull() ?: return first
        if (!studioForVideos || data.fromStudio || !data.fromMusicVideo) return first
        val title = data.title?.takeIf { it.isNotBlank() } ?: return first
        val artist = data.author?.removeSuffix(" - Topic")?.takeIf { it.isNotBlank() } ?: return first
        val studioId = studioIds[mediaId]?.takeIf { it.isNotEmpty() } ?: run {
            com.mochyy.mochymusic.utils.SongVersions.songVersionId(title, artist)
                ?.takeIf { it != mediaId }
                .also { studioIds[mediaId] = it.orEmpty() }
        } ?: return first
        val studio = CatalogBackend.resolveAudioStream(
            videoId = studioId,
            quality = streamQuality.name,
            networkMetered = metered,
        ).getOrNull() ?: return first
        Timber.tag("MusicService").i("$mediaId is a music video, playing studio upload $studioId")
        return Result.success(studio.copy(fromStudio = true, fromMusicVideo = false, tracking = null))
    }

    private fun announceMusicVideoAudio(mediaId: String) {
        // any other song in between means the next time this one starts it's said again
        if (mediaId !in musicVideoAudioSongs) {
            lastMusicVideoNoticeId = null
            return
        }
        if (lastMusicVideoNoticeId == mediaId) return
        lastMusicVideoNoticeId = mediaId
        showBanner(getString(R.string.playing_music_video_audio))
    }

    private fun announceStreamSource(mediaId: String) {

        if (!dataStore.get(ShowStreamSourceToastKey, false)) return
        if (lastAnnouncedSourceMediaId == mediaId) return
        // its decoder toast names the source too, once the stream's format is known
        if (decoderNotices.containsKey(mediaId)) return
        val source = resolvedStreamSources[mediaId] ?: return
        lastAnnouncedSourceMediaId = mediaId
        showBanner(getString(R.string.s3_playing_from, source))
    }

    // the app's top banner with the song's cover, only shown while mochy is on screen so it doesn't greet the user late
    private fun showBanner(text: String) {
        val visible = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        if (!visible) return
        com.mochyy.mochymusic.ui.component.TopToaster.show(
            text = text,
            thumbnail = player.currentMediaItem?.mediaMetadata?.artworkUri?.toString(),
        )
    }

    // a song that failed from one provider starts again from the next one where it left off, youtube's own failures only come here after their recoveries are spent
    private fun forceFallBack(mediaId: String, includeYouTube: Boolean = false, announce: Boolean = true): Boolean {
        val failed = resolvedSourceIds[mediaId] ?: return false
        if (failed == com.mochyy.mochymusic.modules.SourceModules.YouTubeId &&
            (!includeYouTube || !dataStore.get(ForcePlaybackKey, false))
        ) {
            return false
        }
        recentFailures(mediaId)
        val skip = failedSources.getOrPut(mediaId) { java.util.concurrent.ConcurrentHashMap.newKeySet() }
        if (!skip.add(failed)) return false
        failedSourcesAt.putIfAbsent(mediaId, System.currentTimeMillis())
        val next = sourceModules.order.value.firstOrNull { it !in skip && sourceModules.isUsable(it) } ?: return false
        Timber.tag(TAG).i("Force playback: $mediaId failed from $failed, trying $next")
        android.util.Log.i("SourceModules", "Force playback: ${sourceModules.nameOf(failed)} failed on $mediaId, trying ${sourceModules.nameOf(next)}")
        resolvedStreamSources.remove(mediaId)
        songUrlCache.remove(mediaId)
        dropModuleCache(mediaId)
        val index = player.currentMediaItemIndex
        val position = player.currentPosition
        val wasPlaying = player.playWhenReady
        if (announce) {
            showBanner(getString(R.string.s3_fallback_trying_next, sourceModules.nameOf(failed), sourceModules.nameOf(next)))
        }
        player.stop()
        player.seekTo(index, position)
        player.prepare()
        player.playWhenReady = wasPlaying
        return true
    }

    // a stream found ahead for one song, handed to the first lookup of it and then forgotten, so a replay asks the usual way
    private class PreResolvedStream(val mediaId: String, val stream: com.mochyy.mochymusic.playback.custom.CustomStreamResult) {
        private val taken = java.util.concurrent.atomic.AtomicBoolean(false)

        fun take(id: String): com.mochyy.mochymusic.playback.custom.CustomStreamResult? =
            if (id == mediaId && taken.compareAndSet(false, true)) stream else null
    }

    private fun createMediaSourceFactory(preResolved: PreResolvedStream? = null): androidx.media3.exoplayer.source.MediaSource.Factory {
        val defaultFactory = DefaultMediaSourceFactory(
            createDataSourceFactory(),
            androidx.media3.extractor.DefaultExtractorsFactory(),
        )

        return object : androidx.media3.exoplayer.source.MediaSource.Factory by defaultFactory {
            override fun createMediaSource(mediaItem: androidx.media3.common.MediaItem): androidx.media3.exoplayer.source.MediaSource {
                return com.mochyy.mochymusic.playback.custom.DynamicResolvingMediaSource(
                    originalMediaItem = mediaItem,
                    mediaSourceFactoryProvider = { drmManager ->
                        val factory = DefaultMediaSourceFactory(
                            createDataSourceFactory(),
                            androidx.media3.extractor.DefaultExtractorsFactory(),
                        )
                        if (drmManager != null) {
                            factory.setDrmSessionManagerProvider { drmManager }
                        }
                        factory
                    },
                    fetcherAction = fetch@{ mediaId ->
                        // a better copy loads as it was found, and what plays where is only said once it's heard
                        preResolved?.take(mediaId)?.let { return@fetch it }
                        val forced = forcedRoutes.containsKey(mediaId)
                        ((if (forced) null else deviceStream(mediaItem) ?: preloader.takeStream(mediaId, onlySaved = fastStartAllowed() && canFastStart(recentFailures(mediaId)))?.let { moduleStream(mediaId, it.module, it.stream) }) ?: routeStream(mediaId)).also { stream ->
                            if (stream != null) playingStreams[mediaId] = stream else playingStreams.remove(mediaId)
                        }
                    },
                    onSourceResolved = resolved@{ mediaId, source ->
                        if (preResolved?.mediaId == mediaId && preResolved.stream.source == source) return@resolved
                        resolvedStreamSources[mediaId] = source
                        Handler(Looper.getMainLooper()).post {
                            if (player.currentMediaItem?.mediaId == mediaId) {
                                announceStreamSource(mediaId)
                            }
                        }
                    }
                )
            }
        }
    }

    // the analysis sheet's reader plays the very stream that's playing, through the sources playback uses, without asking any provider again
    private fun analysisMediaSourceFactory(
        stream: com.mochyy.mochymusic.playback.custom.CustomStreamResult?,
    ): androidx.media3.exoplayer.source.MediaSource.Factory {
        fun plain() = DefaultMediaSourceFactory(createDataSourceFactory(), androidx.media3.extractor.DefaultExtractorsFactory())
        if (stream == null) return plain()
        return object : androidx.media3.exoplayer.source.MediaSource.Factory by plain() {
            override fun createMediaSource(mediaItem: androidx.media3.common.MediaItem): androidx.media3.exoplayer.source.MediaSource =
                com.mochyy.mochymusic.playback.custom.DynamicResolvingMediaSource(
                    originalMediaItem = mediaItem,
                    mediaSourceFactoryProvider = { drmManager ->
                        plain().also { factory -> if (drmManager != null) factory.setDrmSessionManagerProvider { drmManager } }
                    },
                    fetcherAction = { stream },
                )
        }
    }

    private fun createRenderersFactory(
        chainProcessor: com.mochyy.mochymusic.playback.audio.AudioFxChainProcessor,
        crossmixProcessor: CrossmixTransitionAudioProcessor,
        replayGain: com.mochyy.mochymusic.eq.audio.ReplayGainTags,
        trackLevel: com.mochyy.mochymusic.eq.audio.TrackLevel,
        spectrum: com.mochyy.mochymusic.playback.audio.AudioSpectrum,
        inspector: StreamInspector,
        mixerProcessor: com.mochyy.mochymusic.eq.mixer.MixerAudioProcessor,
    ) =
        object : DefaultRenderersFactory(this) {
            // the renderer tells the router and precision sink which file each song is, so float is only asked for above 16 bit
            private var router: PassRouterSink? = null
            private var precision: com.mochyy.mochymusic.playback.audio.PrecisionSink? = null

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val precisionSink = com.mochyy.mochymusic.playback.audio.PrecisionSink(
                    DefaultAudioSink
                        .Builder(this@MusicService)
                        // float is only ever let through by PrecisionSink, while nothing it would skip is on
                        .setEnableFloatOutput(true)
                        // speed and pitch go to the audio track: through sonic, every change drained and flushed every processor in front of it (equalizer, effects, crossmix), a cut in the sound each time and a crash when a slider was dragged
                        .setEnableAudioTrackPlaybackParams(true)
                        .setAudioProcessorChain(
                            DefaultAudioSink.DefaultAudioProcessorChain(
                                arrayOf(chainProcessor),
                                SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
                                SonicAudioProcessor(),
                            ),
                        ).build(),
                    audioOutputs,
                    inspector,
                ).also { precision = it }
                val passRouter = PassRouterSink(precisionSink, PassSink(audioPass), audioPass, inspector).also { router = it }
                return CrossmixClockSink(passRouter, crossmixProcessor, audioFx, replayGain, trackLevel, spectrum)
            }

            // media3's own audio renderer, built the same way, that hands the router each song's file format before its decoder starts
            override fun buildAudioRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                audioSink: AudioSink,
                eventHandler: Handler,
                eventListener: AudioRendererEventListener,
                out: ArrayList<Renderer>,
            ) {
                val songs = router
                val prec = precision
                // prefer standard decoders over oem vendor ones for flac and alac so 16 and 24 bit files don't distort with float output
                val audioCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                    val decoders = mediaCodecSelector.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                    val ffmpegHandles = runCatching { FfmpegLibrary.isAvailable() && FfmpegLibrary.supportsFormat(mimeType) }.getOrDefault(false)
                    com.mochyy.mochymusic.playback.audio.AudioDecoderPolicy.selectDecoders(mimeType, decoders, ffmpegHandles)
                }
                // audio pass's native mode decodes flac with mochy's own libflac, so it goes first; any other time it steps aside
                out.add(object : com.mochyy.mochymusic.playback.audio.flac.NativeFlacRenderer(eventHandler, eventListener, audioSink, { audioPass.nativeDecoding }) {
                    override fun onSourceFormat(format: Format) {
                        songs?.sourceFormat = format
                        prec?.sourceFormat = format
                    }

                    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long): Long {
                        val base = super.getDurationToProgressUs(positionUs, elapsedRealtimeUs)
                        return if (wantsFinePosition()) minOf(base, PositionWakeUs) else base
                    }
                })
                out.add(object : MediaCodecAudioRenderer(
                    context, codecAdapterFactory, audioCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink,
                ) {
                    private var codecConfiguredFloat: Boolean? = null

                    override fun onDisabled() {
                        codecConfiguredFloat = null
                        super.onDisabled()
                    }

                    override fun onInputFormatChanged(formatHolder: FormatHolder): DecoderReuseEvaluation? {
                        songs?.sourceFormat = formatHolder.format
                        prec?.sourceFormat = formatHolder.format
                        return super.onInputFormatChanged(formatHolder)
                    }

                    override fun canReuseCodec(
                        codecInfo: androidx.media3.exoplayer.mediacodec.MediaCodecInfo,
                        oldFormat: Format,
                        newFormat: Format,
                    ): DecoderReuseEvaluation {
                        songs?.sourceFormat = newFormat
                        prec?.sourceFormat = newFormat
                        val evaluation = super.canReuseCodec(codecInfo, oldFormat, newFormat)
                        val wantFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            codecInfo.codecMimeType != androidx.media3.common.MimeTypes.AUDIO_RAW &&
                            newFormat.channelCount > 0 &&
                            newFormat.sampleRate > 0 &&
                            com.mochyy.mochymusic.playback.audio.AudioDecoderPolicy.shouldRequestFloatForMediaCodec(newFormat) &&
                            audioSink.getFormatSupport(
                                androidx.media3.common.util.Util.getPcmFormat(
                                    C.ENCODING_PCM_FLOAT,
                                    newFormat.channelCount,
                                    newFormat.sampleRate,
                                ),
                            ) == AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
                        if (codecConfiguredFloat != null && codecConfiguredFloat != wantFloat) {
                            return DecoderReuseEvaluation(
                                codecInfo.name,
                                oldFormat,
                                newFormat,
                                DecoderReuseEvaluation.REUSE_RESULT_NO,
                                evaluation.discardReasons or DecoderReuseEvaluation.DISCARD_REASON_AUDIO_ENCODING_CHANGED,
                            )
                        }
                        return evaluation
                    }

                    override fun getMediaFormat(
                        format: Format,
                        codecMimeType: String,
                        codecMaxInputSize: Int,
                        codecOperatingRate: Float,
                    ): android.media.MediaFormat {
                        // refresh sourceFormat right before MediaCodecAudioRenderer queries audioSink for float support
                        songs?.sourceFormat = format
                        prec?.sourceFormat = format
                        val mediaFormat = super.getMediaFormat(format, codecMimeType, codecMaxInputSize, codecOperatingRate)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && codecMimeType != androidx.media3.common.MimeTypes.AUDIO_RAW) {
                            val superRequestedFloat = mediaFormat.containsKey(android.media.MediaFormat.KEY_PCM_ENCODING) &&
                                mediaFormat.getInteger(android.media.MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                            val allowFloat = superRequestedFloat &&
                                com.mochyy.mochymusic.playback.audio.AudioDecoderPolicy.shouldRequestFloatForMediaCodec(format)
                            if (!allowFloat) {
                                // explicitly request 16-bit integer PCM so decoders never output float on 16-bit or unknown-depth audio
                                mediaFormat.setInteger(
                                    android.media.MediaFormat.KEY_PCM_ENCODING,
                                    android.media.AudioFormat.ENCODING_PCM_16BIT,
                                )
                            }
                            codecConfiguredFloat = allowFloat
                        } else {
                            codecConfiguredFloat = false
                        }
                        return mediaFormat
                    }

                    // the loop sleeps half the audio buffer, about a second with speed on the track, so it's held to 100 ms only while something follows the position
                    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long, isOnBufferAvailableListenerRegistered: Boolean): Long {
                        val base = super.getDurationToProgressUs(positionUs, elapsedRealtimeUs, isOnBufferAvailableListenerRegistered)
                        return if (wantsFinePosition()) minOf(base, PositionWakeUs) else base
                    }

                    // a mixer module that decodes the stream itself (atmos objects) reads each encoded frame just before the decoder does
                    override fun onQueueInputBuffer(buffer: androidx.media3.decoder.DecoderInputBuffer) {
                        buffer.data?.let { data -> mixerProcessor.encodedFrame(data.duplicate(), buffer.timeUs) }
                        super.onQueueInputBuffer(buffer)
                    }
                })
                // after the phone's own, so it only takes what the phone can't decode: alac on most phones, flac on old ones, 192 kHz masters
                out.add(object : FfmpegFallbackRenderer(eventHandler, eventListener, audioSink) {
                    override fun onSourceFormat(format: Format) {
                        songs?.sourceFormat = format
                        prec?.sourceFormat = format
                    }

                    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long): Long {
                        val base = super.getDurationToProgressUs(positionUs, elapsedRealtimeUs)
                        return if (wantsFinePosition()) minOf(base, PositionWakeUs) else base
                    }
                })
            }
        }.apply {
            // a first choice decoder failing to start, like a vendor flac decoder on 24 bit, moves on to the next one instead of failing the song
            setEnableDecoderFallback(true)
        }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        val mediaItem = eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem
        val historyDurationMs = dataStore[HistoryDuration]?.times(1000f) ?: 30000f
        // what the song played on its first copy before a quality swap took over
        val playTimeMs = playbackStats.totalPlayTimeMs + (carriedPlayTimeMs.remove(mediaItem.mediaId) ?: 0L)
        if (playTimeMs >= historyDurationMs) {
            val source = resolvedSourceIds[mediaItem.mediaId]
            if (source != null && source != com.mochyy.mochymusic.modules.SourceModules.YouTubeId) {
                scope.launch(Dispatchers.IO) {
                    sourceModules.module(source)?.let { com.mochyy.mochymusic.modules.ModuleSupport.count(dataStore, it) }
                }
            }
        }
        // a real listen streamed from monochrome counts toward the day's ask for support
        if (playTimeMs >= historyDurationMs && resolvedSourceIds[mediaItem.mediaId] == com.mochyy.mochymusic.module.monochrome.MonochromeModule.Id) {
            scope.launch(Dispatchers.IO) { com.mochyy.mochymusic.modules.MonochromeSupport.countSong(dataStore) }
        }

        if (playTimeMs >= historyDurationMs &&
            !dataStore.get(PauseListenHistoryKey, false)
        ) {
            database.query {
                incrementTotalPlayTime(mediaItem.mediaId, playTimeMs)
                try {
                    insert(
                        Event(
                            songId = mediaItem.mediaId,
                            timestamp = LocalDateTime.now(),
                            playTime = playTimeMs,
                        ),
                    )
                } catch (_: SQLException) {
                }
            }
            val meta = mediaItem.metadata
            if (meta != null) {
                serviceSyncEngine.recordLocalPlay(meta, playTimeMs)
            } else {
                scope.launch(Dispatchers.IO) {
                    database.song(mediaItem.mediaId).firstOrNull()?.toMediaMetadata()?.let { dbMeta ->
                        serviceSyncEngine.recordLocalPlay(dbMeta, playTimeMs)
                    }
                }
            }
        }
    }

    // independent io scope for final queue flush so service destroy cancellation never cuts off disk writes
    private val queuePersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var savedQueueKey: Int? = null
    private var savedPosition = -1L

    private fun saveQueueToDisk(onlyChanges: Boolean = true, surviveCancel: Boolean = false): Job? {
        val count = player.mediaItemCount
        if (count == 0) {
            Timber.tag(TAG).d("Skipping queue save - no media items")
            return null
        }

        // gather fingerprint, metadata list, and manual indices in a single pass over the player timeline
        val currentIdx = player.currentMediaItemIndex
        // smart shuffle's songs aren't saved, it finds new ones after a restart; only the one playing is kept
        val savedIdx = currentIdx - (0 until currentIdx).count { player.getMediaItemAt(it).isSuggested }
        val shuffleEnabled = player.shuffleModeEnabled
        val repeat = player.repeatMode
        val playReady = player.playWhenReady
        val vol = playerVolume.value
        val position = player.currentPosition
        var key = java.util.Objects.hash(queueTitle, activePlaylistId, currentIdx, shuffleEnabled, repeat, playReady, vol)
        val automixSnapshot = automixItems.value
        for (i in 0 until count) {
            val item = player.getMediaItemAt(i)
            key = 31 * key + item.mediaId.hashCode()
            if (item.isManualQueued) key = 31 * key + 1
        }
        automixSnapshot.forEach { key = 31 * key + it.mediaId.hashCode() }

        val queueChanged = key != savedQueueKey
        if (onlyChanges && !queueChanged && kotlin.math.abs(position - savedPosition) < PositionSaveStepMs) return null
        val writeQueue = !onlyChanges || queueChanged
        savedQueueKey = key
        savedPosition = position

        try {
            var persistQueue: PersistQueue? = null
            var manualIndices: IntArray? = null
            if (writeQueue) {
                val metadataList = ArrayList<com.mochyy.mochymusic.models.MediaMetadata>(count)
                val manualList = ArrayList<Int>()
                for (i in 0 until count) {
                    val item = player.getMediaItemAt(i)
                    if (item.isSuggested && i != currentIdx) continue
                    val meta = item.metadata ?: continue
                    if (item.isManualQueued) manualList.add(metadataList.size)
                    metadataList.add(meta)
                }
                persistQueue = currentQueue.toPersistQueue(
                    title = queueTitle,
                    items = metadataList,
                    mediaItemIndex = savedIdx,
                    position = position,
                )
                manualIndices = IntArray(manualList.size) { manualList[it] }
            }

            val persistAutomix = if (writeQueue) {
                PersistQueue(
                    title = "automix",
                    items = automixSnapshot.mapNotNull { it.metadata },
                    mediaItemIndex = 0,
                    position = 0,
                )
            } else null

            val persistPlayerState = PersistPlayerState(
                playWhenReady = playReady,
                repeatMode = repeat,
                shuffleModeEnabled = shuffleEnabled,
                volume = vol,
                currentPosition = position,
                currentMediaItemIndex = savedIdx,
                playbackState = player.playbackState,
            )

            val playlistIdToSave = if (writeQueue) activePlaylistId else null
            val writePlaylistId = writeQueue

            fun writeAtomicObject(fileName: String, obj: Any) {
                val target = filesDir.resolve(fileName)
                val temp = filesDir.resolve("$fileName.tmp")
                temp.outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos -> oos.writeObject(obj) }
                }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
            }

            val targetScope = if (surviveCancel) queuePersistScope else scope
            return targetScope.launch(Dispatchers.IO) {
                queueSaveMutex.withLock {
                    if (persistQueue != null) runCatching {
                        writeAtomicObject(PERSISTENT_QUEUE_FILE, persistQueue)
                        Timber.tag(TAG).d("Queue saved successfully")
                    }.onFailure {
                        Timber.tag(TAG).e(it, "Failed to save queue")
                        reportException(it)
                    }

                    if (writePlaylistId) runCatching {
                        val file = filesDir.resolve(PERSISTENT_PLAYLIST_ID_FILE)
                        if (playlistIdToSave != null) file.writeText(playlistIdToSave) else file.delete()
                    }.onFailure {
                        Timber.tag(TAG).e(it, "Failed to save active playlist id")
                    }

                    if (manualIndices != null) runCatching {
                        writeAtomicObject(PERSISTENT_MANUAL_QUEUE_FILE, manualIndices)
                    }.onFailure {
                        Timber.tag(TAG).e(it, "Failed to save manual queue marks")
                    }

                    if (persistAutomix != null) runCatching {
                        writeAtomicObject(PERSISTENT_AUTOMIX_FILE, persistAutomix)
                        Timber.tag(TAG).d("Automix saved successfully")
                    }.onFailure {
                        Timber.tag(TAG).e(it, "Failed to save automix")
                        reportException(it)
                    }

                    runCatching {
                        writeAtomicObject(PERSISTENT_PLAYER_STATE_FILE, persistPlayerState)
                        Timber.tag(TAG).d("Player state saved successfully")
                    }.onFailure {
                        Timber.tag(TAG).e(it, "Failed to save player state")
                        reportException(it)
                    }
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during queue save operation")
            reportException(e)
            return null
        }
    }

    suspend fun saveBeforeRestart() {
        val write = withContext(Dispatchers.Main) {
            player.pause()
            if (dataStore.get(PersistentQueueKey, true)) saveQueueToDisk(onlyChanges = false, surviveCancel = true) else null
        }
        write?.join()
    }

    override fun onDestroy() {
        isRunning = false
        runCatching {
            dagger.hilt.android.EntryPointAccessors
                .fromApplication(applicationContext, com.mochyy.mochymusic.di.SocialsEntryPoint::class.java)
                .together()
                .onAppClosing()
        }
        LinkPlayer.musicStopped()
        if (!isTelevision() && PhoneLinkHost.hasPairedDevices(this)) phoneLink.get().musicStopped()
        androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.removeObserver(appLifecycleObserver)
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenStateReceiver) }
            screenReceiverRegistered = false
        }
        unregisterMemoryTrim?.invoke()
        unregisterMemoryTrim = null
        selfControllerFuture?.let { MediaController.releaseFuture(it) }
        selfControllerFuture = null

        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        audioOutputs.release()
        audioPass.release()
        castConnectionHandler?.release()
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk(onlyChanges = false, surviveCancel = true)
        }
        discordPresence.update(null)
        // sends the last stretch of the song that was playing while the player can still say where it stopped
        playReporter.onSongStop()
        connectivityObserver.unregister()
        callWatcher.stop()
        abandonAudioFocus()
        releaseLoudnessEnhancer()
        releaseEightDReverb()
        if (mixItPreviewInit) mixItPreview.stop()
        mixItObserverJob?.cancel()
        if (crossmixDirectorInit) crossmixDirector.release()
        fadingLoudnessEnhancer?.runCatching { release() }
        fadingLoudnessEnhancer = null
        carLyrics?.stop()
        carLyrics = null
        floatingLyrics?.stop()
        floatingLyrics = null
        islandLyrics?.stop()
        islandLyrics = null
        crossfadePairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
        crossfadePairListener = null
        crossmixPairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
        crossmixPairListener = null
        activeCardPlayer?.detach()
        activeCardPlayer = null
        mediaSession.release()
        playerCard.stop()
        mediaLibrarySessionCallback.release()
        crossfadeTriggerJob?.cancel()
        discardSecondary()
        cancelQualityUpgrade()
        fadingPlayer?.let { fading ->
            unregisterEqualizer(fading)
            runCatching { fading.release() }
        }
        fadingPlayer = null
        player.removeListener(this)
        player.removeListener(sleepTimer)
        unregisterEqualizer(player)
        playerEqProcessors.values.toList().forEach { equalizerService.removeAudioProcessor(it) }
        playerSilenceProcessors.clear()
        playerReplayGain.clear()
        playerTrackLevels.clear()
        playerCrossmixProcessors.clear()
        playerEqProcessors.clear()
        playerSpectra.clear()
        if (crossmixAnalysisInit) crossmixAnalysisRepository.release()
        if (audioAnalysisInit) audioAnalysis.release()
        if (videoAudioSyncInit) videoAudioSync.release()
        if (lyricsAutoSyncInit) lyricsAutoSync.release()
        playReporter.release()
        scope.cancel()

        player.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = super.onBind(intent) ?: binder

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (dataStore.get(StopPlaybackOnTaskRemovedKey, false)) {
            runCatching {
                dagger.hilt.android.EntryPointAccessors
                    .fromApplication(applicationContext, com.mochyy.mochymusic.di.SocialsEntryPoint::class.java)
                    .together()
                    .onAppClosing()
            }
            player.stop()
            closeWithApp()
        } else if (!player.isPlaying) {
            runCatching {
                dagger.hilt.android.EntryPointAccessors
                    .fromApplication(applicationContext, com.mochyy.mochymusic.di.SocialsEntryPoint::class.java)
                    .together()
                    .onAppClosing()
            }
            floatingLyrics?.dismissFromTaskRemoval()
            closeWithApp()
        }
    }

    // media3's own way of closing also turns off its grace time after a pause for good, and the phone kills mochy sooner
    private fun closeWithApp() {
        player.pause()
        // the song is still playing on the tv or speaker, so its card stays
        if (castConnectionHandler?.isCasting?.value != true) playerCard.putAway()
        stopSelf()
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (session.player.playWhenReady || castConnectionHandler?.isCasting?.value == true) playerCard.played()
        if (playerCard.mayUpdate(startInForegroundRequired)) super.onUpdateNotification(session, startInForegroundRequired)
    }

    // every player the session is handed keeps the car's lyric wrapper, a crossfade's new player used to come without it and the lyrics left the car for good
    private fun sessionPlayer(base: ExoPlayer): CarLyricsPlayer =
        CarLyricsPlayer(TransportFadingPlayer(base, transport, audioPass)).also { carLyrics?.attach(it) }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val playButton = intent != null && PlayerCard.isPlayButton(intent)
        // play on a card the app didn't outlive: the saved queue is still being read, and it starts once it's in
        if (playButton && intent?.data != null && player.mediaItemCount == 0) {
            player.play()
            playerCard.answerStart(waitForSong = true)
            return START_NOT_STICKY
        }
        when (intent?.action) {
            WidgetActions.PLAY_PAUSE -> {
                // swiping the card away stops the player, and a stopped one ignores play until it's prepared again
                if (!player.isPlaying && player.playbackState == STATE_IDLE && player.mediaItemCount > 0) player.prepare()
                if (player.isPlaying) player.pause() else player.play()
                updateWidgetUI(player.isPlaying)
            }
            WidgetActions.LIKE -> {
                toggleLike()
            }
            WidgetActions.NEXT -> {
                player.seekToNext()
                updateWidgetUI(player.isPlaying)
            }
            WidgetActions.PREVIOUS -> {
                player.seekToPrevious()
                updateWidgetUI(player.isPlaying)
            }
            WidgetActions.UPDATE_WIDGET -> {
                updateWidgetUI(player.isPlaying)
            }
            WidgetActions.REPEAT -> {
                // off -> all -> one -> off, the same order as the repeat button in the player
                player.repeatMode = when (player.repeatMode) {
                    REPEAT_MODE_OFF -> REPEAT_MODE_ALL
                    REPEAT_MODE_ALL -> REPEAT_MODE_ONE
                    else -> REPEAT_MODE_OFF
                }
                updateWidgetUI(player.isPlaying)
            }
            WidgetActions.SHUFFLE -> {
                player.shuffleModeEnabled = !player.shuffleModeEnabled
                updateWidgetUI(player.isPlaying)
            }
        }

        super.onStartCommand(intent, flags, startId)
        when {
            intent == null -> Unit
            PlayerCard.isSwipedAway(intent) -> if (!player.playWhenReady) playerCard.putAway()
            playButton -> playerCard.answerStart(waitForSong = !player.playWhenReady && player.mediaItemCount > 0)
            WidgetActions.isOne(intent.action) -> playerCard.answerStart(waitForSong = player.playWhenReady && !player.isPlaying)
        }
        // sticky had android start mochy again by itself after the phone killed it, and a paused card came up out of nowhere
        return START_NOT_STICKY
    }

    private val powerManager by lazy { getSystemService(android.os.PowerManager::class.java) }

    // which lyric line the now playing widgets show; the scope is asked for each time because the service replaces it
    private val widgetLyrics by lazy {
        WidgetLyricTracker(this, CarLyricsSource(database, lyricsHelper), { scope }) { updateWidgetUI(player.isPlaying) }
    }

    private fun updateWidgetUI(isPlaying: Boolean, progressOnly: Boolean = false) {
        // without a lyric widget placed nobody sees the lines, and following them would fetch lyrics for every song
        val lyricsShown = widgetManager.hasLyricWidgets
        // looked up on the main thread the tracker expects, before the launch so the position is the moment of the tick
        val lyricCue = if (lyricsShown) widgetLyrics.cue(currentMediaMetadata.value, player.currentPosition) else NoLyricCue
        scope.launch {
            try {
                val songData = currentSong.value
                val song = songData?.song
                val songTitle = song?.title ?: getString(R.string.no_song_playing)
                val artistName = songData?.artists?.joinToString(", ") { it.name } ?: getString(R.string.tap_to_open)
                val isLiked = songData?.song?.liked == true
                val (currentLyric, nextLyric) = lyricCue

                widgetManager.updateWidgets(
                    title = songTitle,
                    artist = artistName,
                    artworkUri = song?.thumbnailUrl,
                    isPlaying = isPlaying,
                    isLiked = isLiked,
                    duration = if (player.duration != C.TIME_UNSET) player.duration else 0,
                    currentPosition = player.currentPosition,
                    currentLyric = currentLyric,
                    nextLyric = nextLyric,
                    progressOnly = progressOnly,
                    repeatMode = player.repeatMode,
                    shuffleEnabled = player.shuffleModeEnabled,
                )
                // a lyric widget was just placed, so draw once more now that its lines get looked up
                if (!lyricsShown && widgetManager.hasLyricWidgets) updateWidgetUI(isPlaying)
                if (isPlaying && widgetManager.hasTickingWidgets && widgetUpdateJob == null) startWidgetUpdates()
            } catch (e: Exception) {

            }
        }
    }

    private var widgetUpdateJob: Job? = null

    private fun startWidgetUpdates() {
        widgetUpdateJob?.cancel()
        // skip the once-a-second tick when no ticking widget is placed or the screen is off (ACTION_SCREEN_ON restarts it)
        if (!widgetManager.hasTickingWidgets || powerManager?.isInteractive == false) {
            widgetUpdateJob = null
            return
        }
        widgetUpdateJob = scope.launch {
            while (isActive) {
                if (!widgetManager.hasTickingWidgets) break
                // nobody sees a widget with the screen off, and redrawing it every second there was all cost
                var wait = WidgetProgressIntervalMs
                if (player.isPlaying && powerManager?.isInteractive != false) {
                    updateWidgetUI(true, progressOnly = true)
                    // wake early for the next lyric line so it changes on time, not up to a second late
                    if (widgetManager.hasLyricWidgets) wait = widgetLyrics.wakeInMs.coerceAtMost(WidgetProgressIntervalMs)
                }
                delay(wait)
            }
            widgetUpdateJob = null
        }
    }

    private fun stopWidgetUpdates() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = null
    }

    private fun shareSong() {
        val songData = currentSong.value ?: return
        val songId = songData.song.id
        scope.launch(Dispatchers.IO) {
            val resolved = com.mochyy.mochymusic.backend.ServiceLinkResolver.resolvePreferredSongLink(
                this@MusicService,
                songData.toMediaMetadata(),
            ) ?: "https://music.youtube.com/watch?v=$songId"
            withContext(Dispatchers.Main) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, resolved)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(Intent.createChooser(shareIntent, null).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
    }

    suspend fun getStreamUrl(mediaId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                CatalogBackend.resolveAudioStream(
                    videoId = mediaId,
                    quality = streamQuality.name,
                    networkMetered = connectivityManager.isActiveNetworkMetered,
                ).getOrNull()?.streamUrl
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to get stream URL for Cast")
                null
            }
        }
    }

    data class CastStream(
        val url: String,
        val mimeType: String,
        val headers: Map<String, String> = emptyMap(),
        val contentLength: Long = -1L,
        val client: String = "",
    )

    suspend fun getCastStream(mediaId: String, preferMp4: Boolean = true): CastStream? = withContext(Dispatchers.IO) {
        try {
            CatalogBackend.resolveAudioStream(
                videoId = mediaId,
                quality = streamQuality.name,
                networkMetered = connectivityManager.isActiveNetworkMetered,
                preferMp4 = preferMp4,
            ).getOrNull()?.let { data ->
                CastStream(
                    url = data.streamUrl,
                    mimeType = data.mimeType.substringBefore(';').trim().ifBlank { "audio/mp4" },
                    headers = data.headers,
                    contentLength = data.contentLength ?: -1L,
                    client = data.clientName,
                )
            }
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Failed to get a stream for casting")
            null
        }
    }

    private fun initializeCast() {
        if (dataStore.get(com.mochyy.mochymusic.constants.EnableGoogleCastKey, true)) {
            try {
                // defer heavy cast sdk setup until the output sheet starts discovery
                castConnectionHandler = CastConnectionHandler(this, scope, this)
                timber.log.Timber.d("Google Cast handler ready")
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to initialize Google Cast")
            }
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            crossmixDirector.onUserSeek()
            scheduleCrossfade()
        }
        // this comes before the song change itself, the last moment the old song's real end spot is known
        val sameSong = reason != Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
            oldPosition.mediaItemIndex == newPosition.mediaItemIndex
        playReporter.onJump(oldPosition.positionMs, newPosition.positionMs, sameSong)
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) noteEarlyEnd(oldPosition)
    }

    // a streamed song that moved on by itself well before its length is written to the playback log, so a cut short stream can be told from a real end
    private fun noteEarlyEnd(oldPosition: Player.PositionInfo) {
        val item = oldPosition.mediaItem ?: return
        val lengthMs = (item.metadata?.duration ?: 0) * 1000L
        if (lengthMs <= 0L || lengthMs - oldPosition.positionMs <= EARLY_END_SLACK_MS || playsOffline(item)) return
        com.mochyy.mochymusic.utils.PlaybackLogManager.log(
            com.mochyy.mochymusic.utils.PlaybackLogLevel.WARNING,
            "Ended early at ${com.mochyy.mochymusic.utils.makeTimeString(oldPosition.positionMs)} of ${com.mochyy.mochymusic.utils.makeTimeString(lengthMs)}",
            item.mediaId,
        )
    }

    private fun scheduleCrossfade() {
        if (roomGuestMode.value) {
            crossfadeTriggerJob?.cancel()
            crossfadeTriggerJob = null
            return
        }
        // crossmix plans its own hand-overs, but not mid-blend: standing down then wiped the new song's effect, so it's asked again once the blend is over
        if (!isCrossfading) crossmixDirector.schedule()
        crossfadeTriggerJob?.cancel()
        crossfadeTriggerJob = null
        // repeat one goes straight round on the same player; crossfaded into itself, the second time round played silent
        if (isCrossfading || player.repeatMode == REPEAT_MODE_ONE || !player.hasNextMediaItem() ||
            player.nextMediaItemIndex == player.currentMediaItemIndex || !player.playWhenReady) return
        val currentId = player.currentMediaItem?.mediaId
        val nextIdx = player.nextMediaItemIndex
        val nextId = if (nextIdx != C.INDEX_UNSET) player.getMediaItemAt(nextIdx).mediaId else null
        // If this pair has a custom Mix It transition, CrossmixDirector owns it exclusively
        if (activePlaylistMixItEnabled && currentId != null && nextId != null &&
            activePlaylistTransitions.containsKey(currentId to nextId)
        ) return
        val effectiveFallback = if (activePlaylistMixItEnabled) activePlaylistFallback else com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT
        val effectiveMode = when (effectiveFallback) {
            com.mochyy.mochymusic.mixit.MixItFallbackMode.CROSSMIX -> CrossmixMode.CROSSMIX
            com.mochyy.mochymusic.mixit.MixItFallbackMode.AUTO_CROSSFADE -> CrossmixMode.AUTO_CROSSFADE
            com.mochyy.mochymusic.mixit.MixItFallbackMode.OFF -> CrossmixMode.OFF
            com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT -> crossmixMode
        }
        if (effectiveMode == CrossmixMode.CROSSMIX || effectiveMode == CrossmixMode.OFF) return
        val effectiveDuration = if (effectiveMode == CrossmixMode.AUTO_CROSSFADE) 5_000f else crossfadeDuration
        if (effectiveFallback == com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT && !crossfadeEnabled) return
        if (player.duration == C.TIME_UNSET || player.duration <= effectiveDuration) return
        if (crossfadeGapless && isNextItemGapless()) return

        val outgoing = player
        val speed = outgoing.playbackParameters.speed.coerceAtLeast(0.1f)
        fun remainingMs() = ((outgoing.duration - outgoing.currentPosition) / speed).toLong()
        val fadeMs = effectiveDuration.toLong()
        if (fadeMs <= 0 || remainingMs() < 350L) return

        // Decode the incoming track while the current player still owns the session.
        // If it is late, leave Media3's already buffered automatic transition intact.
        crossfadeTriggerJob = scope.launch {
            delay((remainingMs() - fadeMs - 5_000L).coerceAtLeast(0L))
            fun valid() = player === outgoing && outgoing.isPlaying && outgoing.nextMediaItemIndex == nextIdx &&
                outgoing.currentMediaItem?.mediaId == currentId && outgoing.getMediaItemAt(nextIdx).mediaId == nextId &&
                !isCrossfading && !crossmixDirector.isTransitioning && !sleepTimer.pauseWhenSongEnd
            if (!valid() || secondaryPlayer != null) return@launch
            val incoming = createExoPlayer(publish = false)
            secondaryPlayer = incoming
            try {
                incoming.volume = 0f
                incoming.playWhenReady = false
                incoming.playbackParameters = outgoing.playbackParameters
                incoming.repeatMode = outgoing.repeatMode
                incoming.shuffleModeEnabled = outgoing.shuffleModeEnabled
                incoming.setMediaItems(List(outgoing.mediaItemCount) { outgoing.getMediaItemAt(it) }, nextIdx, 0L)
                copyPlayOrder(outgoing, incoming)
                incoming.prepare()
                while (isActive && valid() && incoming.playerError == null) {
                    val left = remainingMs()
                    if (left < 350L) break
                    if (left <= fadeMs && incoming.playbackState == Player.STATE_READY) {
                        crossfadeTriggerJob = null
                        incoming.play()
                        performCrossfadeSwap(minOf(left, fadeMs))
                        break
                    }
                    delay((left - fadeMs).coerceIn(25L, 500L))
                }
            } finally {
                if (secondaryPlayer === incoming) discardSecondary()
            }
        }
    }

    private fun isNextItemGapless(): Boolean {
        val current = player.currentMediaItem?.mediaMetadata ?: return false
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return false
        val next = player.getMediaItemAt(nextIndex).mediaMetadata
        return current.albumTitle != null && current.albumTitle == next.albumTitle
    }

    // "blend skips" can cross over right now: it's on, a song is really playing, and nothing else is mixing or casting; crossmix still gets the song endings
    private fun canBlendSkip(): Boolean =
        !roomGuestMode.value && skipBlend && !isCrossfading && !crossmixDirector.isTransitioning &&
            castConnectionHandler?.isCasting?.value != true && player.isPlaying

    // the blend lasts as long as the fade's Length slider says, not a fixed second and a half
    private fun blendLengthMs(): Long = transport.lengthMs.toLong().coerceAtLeast(SkipBlendMinMs)

    // "blend skips": the song asked for starts on a second player and the two cross over on the press, through the layered effect when one is picked
    private fun blendSkip(previous: Boolean): Boolean {
        if (!canBlendSkip()) return false
        val target = when {
            // back a few seconds in starts the song over, which stays a plain jump
            previous && (player.currentPosition > BlendRestartAfterMs || !player.hasPreviousMediaItem()) -> return false
            previous -> player.previousMediaItemIndex
            !player.hasNextMediaItem() -> return false
            else -> player.nextMediaItemIndex
        }
        if (target == C.INDEX_UNSET) return false
        crossfadeTriggerJob?.cancel()
        crossfadeTo(target, blendLengthMs(), skipCurve = true)
        return true
    }

    // a song tapped in the queue or swiped back to blends in the same way; it may not be fetched ahead, so the old song plays on until it starts
    private fun blendJump(index: Int): Boolean {
        if (!canBlendSkip() || index == C.INDEX_UNSET || index >= player.mediaItemCount || index == player.currentMediaItemIndex) return false
        crossfadeTriggerJob?.cancel()
        crossfadeTo(index, blendLengthMs(), skipCurve = true)
        return true
    }

    // a song picked from a list: one the queue starts with crosses over at once, the rest of its queue loading in behind it
    private fun blendIntoQueue(queue: Queue): Boolean {
        if (!canBlendSkip()) return false
        crossfadeTriggerJob?.cancel()
        // read before the players swap, so the user's queue comes across in the order it was in
        val manual = upcomingManualItems()
        val first = queue.preloadItem
        if (first != null) {
            crossfadeInto(blendLengthMs(), skipCurve = true) { it.setMediaItems(listOf(first.toMediaItem()) + manual) }
        }
        startQueue(queue, playWhenReady = true, blend = true, manual = manual)
        return true
    }

    // songs that start on youtube: the ones it plays, and with fast start the ones a module's copy fades into
    private fun startsOnYouTube(): Boolean =
        !com.mochyy.mochymusic.utils.OfflineMode.isOn &&
            (sourceModules.order.value.firstOrNull { sourceModules.isUsable(it) } == com.mochyy.mochymusic.modules.SourceModules.YouTubeId ||
                (fastStartAllowed() && canFastStart(emptySet())))

    // an imported file, a download or a song on the linked phone: it starts at once with nothing to fetch
    private fun onThePhone(mediaId: String): Boolean =
        mediaId.startsWith("LOCAL_") || isFullyDownloaded(mediaId) || com.mochyy.mochymusic.link.PhoneFiles.has(mediaId) ||
            com.mochyy.mochymusic.link.phone.ComputerFiles.has(mediaId)

    // starts targetIndex on a second player and crosses the two over in durationMs; the end-of-song crossfade and blended skips both come through here
    private fun crossfadeTo(targetIndex: Int, durationMs: Long, skipCurve: Boolean = false) {
        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        crossfadeInto(durationMs, skipCurve) { next ->
            next.setMediaItems(items)
            copyPlayOrder(from = player, to = next)
            next.seekTo(targetIndex, 0L)
        }
    }

    // starts a second player on whatever [load] gives it and crosses the two over in durationMs
    private fun crossfadeInto(durationMs: Long, skipCurve: Boolean, load: (ExoPlayer) -> Unit) {
        // a skip calls off what crossmix had lined up for the old song, its tempo ramp included, before the new one copies the speed
        if (skipCurve) crossmixDirector.onItemChanged()
        crossfadeTriggerJob?.cancel()
        discardSecondary()
        val savedRepeatMode = player.repeatMode
        val savedShuffleEnabled = player.shuffleModeEnabled

        // publish only during performCrossfadeSwap after load(secPlayer) has sought to targetIndex, so listeners never observe index 0 first
        secondaryPlayer = createExoPlayer(publish = false)
        val secPlayer = secondaryPlayer!!
        secPlayer.addListener(secondaryPlayerListener)

        load(secPlayer)
        secPlayer.playbackParameters = player.playbackParameters
        secPlayer.volume = 0f
        secPlayer.repeatMode = savedRepeatMode
        secPlayer.shuffleModeEnabled = savedShuffleEnabled
        // armed before it decodes a thing, so the new song's very first note already comes in through the effect
        val incomingFx = if (skipCurve) armBlend(secPlayer, CrossmixRole.Incoming, durationMs) else null
        secPlayer.prepare()
        secPlayer.playWhenReady = true

        performCrossfadeSwap(durationMs, skipCurve, incomingFx)
    }

    // gives the player taking over the same shuffle order so a crossfade doesn't reshuffle and bring played songs back
    private fun copyPlayOrder(from: Player, to: ExoPlayer) {
        val timeline = from.currentTimeline
        if (timeline.isEmpty || timeline.windowCount != to.mediaItemCount) return
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            order += index
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, true)
        }
        if (order.size != timeline.windowCount) return
        to.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()))
    }

    private fun performCrossfadeSwap(durationMs: Long, skipCurve: Boolean = false, incomingFx: CrossmixTransitionAudioProcessor? = null) {
        val nextPlayer = secondaryPlayer ?: return
        isCrossfading = true
        updateFinePositionWake()
        val currentPlayer = player

        fadingPlayer = currentPlayer
        player = nextPlayer
        _playerFlow.value = player
        secondaryPlayer = null
        announceEffectSession(nextPlayer.audioSessionId, open = true)

        fadingPlayer?.removeListener(this)
        fadingPlayer?.removeListener(sleepTimer)
        // the old player has the whole queue too, so a slow loading new song let it roll into the same song and play it twice
        fadingPlayer?.pauseAtEndOfMediaItems = true

        crossfadePairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
        val pairListener = object : Player.Listener {
            // only the listener's own pause and play move both songs together: the new song stalling while it loads used to pause the old one too, a cut or a hitch right as the fade began
            private fun follow() {
                val out = fadingPlayer
                if (!isCrossfading || out == null) {
                    nextPlayer.removeListener(this)
                    return
                }
                if (!nextPlayer.playWhenReady) {
                    out.pause()
                    return
                }
                // an old song that has played out stays put
                val finished = out.playbackState == Player.STATE_ENDED ||
                    (out.duration > 0 && out.currentPosition >= out.duration - 250)
                if (!finished && !out.playWhenReady) out.play()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) = follow()

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = follow()
        }
        nextPlayer.addListener(pairListener)
        crossfadePairListener = nextPlayer to pairListener

        nextPlayer.removeListener(secondaryPlayerListener)
        nextPlayer.addListener(this)
        nextPlayer.addListener(sleepTimer)

        sleepTimer.player = player
        // nextPlayer seeked to the new song before this listener attached, so tell the service and scrobbler now
        currentMediaMetadata.value = player.currentMetadata
        onMediaItemTransition(player.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)

        try {
            (mediaSession as MediaSession).player = wrapSessionPlayer(player)
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Failed to swap player in MediaSession")
            // release builds drop timber, and a failed swap leaves the notification on the old song while the new one plays
            com.mochyy.mochymusic.utils.PlaybackLogManager.log(com.mochyy.mochymusic.utils.PlaybackLogLevel.ERROR, "Notification didn't move to the crossfaded song", e.toString())
        }

        crossfadeJob = scope.launch {
            // however it ends the old player goes and the flag comes down, or crossmix thinks a plain crossfade is still running
            try {
                rampCrossfade(durationMs, skipCurve, incomingFx)
            } finally {
                runCatching {
                    fadingPlayer?.volume = 0f
                    player.volume = targetVolume()
                }
                runCatching { cleanupCrossfade() }
                // cleanup can stop partway on a player that's already gone; the flag still comes down
                isCrossfading = false
                // crossmix sat out the blend, so it plans the new song's ending now
                runCatching { scheduleCrossfade() }
            }
        }
    }

    // the two volume ramps of a crossfade, stepped every frame by the time the new song has really played; [incomingFx] is the new song's layered effect, armed before it started
    private suspend fun rampCrossfade(durationMs: Long, skipCurve: Boolean, incomingFx: CrossmixTransitionAudioProcessor?) {
        val startVolume = runCatching { fadingPlayer?.volume ?: 1f }.getOrDefault(1f)
        // the old song carries on until the new one is really heard, and a new song that never starts only gets so long
        val started = withTimeoutOrNull(CrossfadeStartWaitMs) {
            while (currentCoroutineContext().isActive && !player.isPlaying) delay(CrossfadeFrameMs)
            true
        }
        // still silent after the wait: the ramp below would sit at zero heard time forever, so the cleanup takes over now
        if (started == null) return
        // the new song in a format the renderer can't mix plays by untouched, so its volume brings it in instead
        val inFx = incomingFx?.takeIf { it.canRender && !it.idle }
        if (inFx == null) incomingFx?.clear()
        // the old song's effect starts the moment the new one is heard, so both sides move on one clock for the whole length
        val outFx = fadingPlayer?.takeIf { skipCurve }?.let { armBlend(it, CrossmixRole.Outgoing, durationMs) }
        // stepped every frame by the new song's own position, fixed steps sounded like the volume jumping and the wall clock started before audio did
        var heardMs = 0L
        var lastClock = android.os.SystemClock.elapsedRealtime()
        var lastPosition = player.currentPosition
        while (currentCoroutineContext().isActive && heardMs < durationMs) {
            if (!player.playWhenReady && !player.isPlaying) {
                // resume the ramp from the same gains even if the listener sought during a long pause
                isPlayingFlow.first { it && player.isPlaying }
                lastClock = android.os.SystemClock.elapsedRealtime()
                lastPosition = player.currentPosition
            }
            delay(CrossfadeFrameMs)
            val now = android.os.SystemClock.elapsedRealtime()
            val position = player.currentPosition
            val wallMs = now - lastClock
            val movedMs = position - lastPosition
            val speed = player.playbackParameters.speed.takeIf { it > 0f } ?: 1f
            heardMs += when {
                // the ordinary case: as far as the song really got, at the speed it plays at
                movedMs in 0..(wallMs * 4 + 250) -> (movedMs / speed).toLong()
                // a seek or another song picked mid-fade: the clock carries it on; a pause holds both songs where they are
                player.isPlaying -> wallMs
                else -> 0L
            }
            lastClock = now
            lastPosition = position
            val progress = (heardMs.toFloat() / durationMs).coerceIn(0f, 1f)
            val angle = progress * Math.PI / 2.0
            // a skip's own effect does the fading on its side; without one a skip eases on equal-gain s-curves, the end-of-song crossfade on equal-power ramps
            val inGain = when {
                inFx != null -> 1.0
                skipCurve -> kotlin.math.sin(angle).let { it * it }
                else -> kotlin.math.sin(angle)
            }
            val outGain = when {
                // held so the effect is heard, then the volume takes its last echoes away
                outFx != null -> tailFade(progress).toDouble()
                skipCurve -> kotlin.math.cos(angle).let { it * it }
                else -> kotlin.math.cos(angle)
            }
            try {
                // the new song fades up to the volume it should have now, starting from the old one's ended at 0 or a fifth when muted or ducked
                player.volume = targetVolume() * inGain.toFloat()
                fadingPlayer?.volume = startVolume * outGain.toFloat()
            } catch (e: Exception) {
                break
            }
        }
        // the new song steps out of its effect once the blend is over
        inFx?.finish()
    }

    // one side of a blended skip's layered effect; null with no effect picked or a renderer that can't mix this song
    private fun armBlend(player: ExoPlayer, role: CrossmixRole, durationMs: Long): CrossmixTransitionAudioProcessor? {
        val processor = playerCrossmixProcessors[player] ?: return null
        // the old song's renderer is set up already; the new one's only once it starts, so all it can say yet is a format it turned down
        val ready = if (role == CrossmixRole.Outgoing) processor.canRender else !processor.unsupported
        if (!ready) return null
        val calibrationNanos = if (player.isPlaying) System.nanoTime() else 0L
        val script = transport.blendScript(player, role, durationMs.toFloat(), calibrationNanos) ?: return null
        processor.arm(script)
        return processor
    }

    private fun cleanupCrossfade() {
        crossfadePairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
        crossfadePairListener = null
        fadingPlayer?.let { runCatching { announceEffectSession(it.audioSessionId, open = false) } }
        fadingPlayer?.stop()
        fadingPlayer?.clearMediaItems()
        fadingPlayer?.release()
        fadingPlayer?.let(playerCrossmixProcessors::remove)
        fadingPlayer?.let(playerSilenceProcessors::remove)
        fadingPlayer?.let(playerReplayGain::remove)
        fadingPlayer?.let(playerTrackLevels::remove)
        fadingPlayer?.let(playerSpectra::remove)
        fadingPlayer?.let(playerInspectors::remove)
        fadingPlayer?.let(::unregisterEqualizer)
        fadingPlayer = null
        fadingLoudnessEnhancer?.runCatching { release() }
        fadingLoudnessEnhancer = null
        isCrossfading = false
        updateFinePositionWake()
        sleepTimer.notifySongTransition()
        preloader.refresh()
    }

    private fun unregisterEqualizer(player: Player) {
        playerEqProcessors.remove(player)?.let { equalizerService.removeAudioProcessor(it) }
    }

    // the decoder's format for the song, a module's own codec name wins and youtube's record fills in what's missing
    private fun recordDecodedFormat(mediaId: String, format: androidx.media3.common.Format) {
        val codec = StreamFacts.codecOf(format.sampleMimeType, format.codecs)
        val sampleRate = format.sampleRate.takeIf { it > 0 }
        streamFacts.update { all ->
            val old = all[mediaId]
            val merged = if (old?.fromModule == true) {
                old.copy(codec = old.codec ?: codec, sampleRate = sampleRate ?: old.sampleRate)
            } else StreamFacts(codec = codec, sampleRate = sampleRate)
            // HE-AAC's container can give its core's rate; the decoder plays it at twice that
            val facts = if (merged.codec == "HE-AAC" && (merged.sampleRate ?: 0) in 1..24_000) {
                merged.copy(sampleRate = merged.sampleRate!! * 2)
            } else merged
            if (facts == old) all else all + (mediaId to facts)
        }
    }

    /** [mediaId] goes to YouTube: whatever a module said about it last time no longer holds */
    private fun forgetModuleFacts(mediaId: String) {
        streamFacts.update { all -> if (all[mediaId]?.fromModule == true) all - mediaId else all }
    }

    // providers that failed on this song lately, forgotten after a while or one slow answer sent the song to youtube forever
    private fun recentFailures(mediaId: String): Set<String> {
        val at = failedSourcesAt[mediaId]
        if (at != null && System.currentTimeMillis() - at > FailedSourceMemoryMs) {
            failedSources.remove(mediaId)
            failedSourcesAt.remove(mediaId)
        }
        return failedSources[mediaId].orEmpty()
    }

    // a song's own file or download plays from there and never looks online, or a module ahead of youtube streamed it instead
    private suspend fun deviceStream(mediaItem: androidx.media3.common.MediaItem): com.mochyy.mochymusic.playback.custom.CustomStreamResult? {
        val mediaId = mediaItem.mediaId
        val uri = mediaItem.localConfiguration?.uri
        val saved = database.song(mediaId).first()?.song
        val local = mediaId.startsWith("LOCAL_") || saved?.isLocal == true
        val file = localPlaybackUri(saved?.localUri?.takeIf { local }, uri?.toString())
        if (file != null) {
            forgetModuleFacts(mediaId)
            notePlayingFrom(mediaId, PlayingFrom(PlayingFrom.Device, getString(R.string.s3_playing_from_this_device_label)))
            // announced as "Playing from this device"
            return com.mochyy.mochymusic.playback.custom.CustomStreamResult(
                streamUrl = file,
                source = getString(R.string.s3_playing_from_this_device),
            )
        }
        if (isFullyDownloaded(mediaId)) {
            forgetModuleFacts(mediaId)
            notePlayingFrom(mediaId, PlayingFrom(PlayingFrom.Downloads, getString(R.string.s3_playing_from_downloads_label)))
            // the same item: the data source finds the download under its media id
            return com.mochyy.mochymusic.playback.custom.CustomStreamResult(
                streamUrl = uri?.toString() ?: mediaId,
                source = getString(R.string.s3_playing_from_downloads),
            )
        }
        // on a tv, the linked phone's downloads and song files stream from the phone over the wi-fi
        com.mochyy.mochymusic.link.PhoneFiles.streamUrl(mediaId)?.let { url ->
            forgetModuleFacts(mediaId)
            notePlayingFrom(mediaId, PlayingFrom(PlayingFrom.Device, getString(R.string.s3_playing_from_phone_label)))
            return com.mochyy.mochymusic.playback.custom.CustomStreamResult(
                streamUrl = url,
                source = getString(R.string.s3_playing_from_phone),
                cacheKey = com.mochyy.mochymusic.link.PhoneFiles.cacheKeyOf(mediaId),
            )
        }
        // a song a paired computer shares streams from the computer over the wi-fi
        com.mochyy.mochymusic.link.phone.ComputerFiles.streamUrl(mediaId)?.let { url ->
            forgetModuleFacts(mediaId)
            notePlayingFrom(mediaId, PlayingFrom(PlayingFrom.Device, getString(R.string.s3_playing_from_computer_label)))
            return com.mochyy.mochymusic.playback.custom.CustomStreamResult(
                streamUrl = url,
                source = getString(R.string.s3_playing_from_computer),
                cacheKey = com.mochyy.mochymusic.link.phone.ComputerFiles.cacheKeyOf(mediaId),
            )
        }
        if (local) throw java.io.FileNotFoundException("No local file for $mediaId")
        return null
    }

    // the first provider in the order that is on, hasn't failed on this song and has it, null hands it to the backend and none left throws
    private suspend fun routeStream(mediaId: String): com.mochyy.mochymusic.playback.custom.CustomStreamResult? {
        // offline no provider is asked, the song plays if cached and is skipped if not
        if (com.mochyy.mochymusic.utils.OfflineMode.isOn) return null
        // streaming unplugged in app manager: a song kept on the phone still plays from its copy, anything else is skipped with the reason
        if (!mediaId.startsWith("LOCAL_") && !com.mochyy.mochymusic.modules.graph.AppRoutes.isLive(com.mochyy.mochymusic.modules.graph.Slot.Stream)) {
            if (isFullyDownloaded(mediaId) || isFullyCached(mediaId)) return null
            throw com.mochyy.mochymusic.playback.custom.NoProviderException(getString(R.string.s3_no_streaming_unplugged))
        }
        forcedRoutes[mediaId]?.let { forced ->
            if (forced.providerId == com.mochyy.mochymusic.modules.SourceModules.YouTubeId) {
                return if (forced.forcedVideoId != null) {
                    forcedYouTubeStream(mediaId, forced) ?: run {
                        forcedRoutes.remove(mediaId)
                        if (mediaId.startsWith("LOCAL_")) null else youTubeRoute(mediaId)
                    }
                } else {
                    youTubeRoute(mediaId)
                }
            }
            forcedModuleStream(mediaId, forced)?.let { return it }
            // the picked provider doesn't have it any more: the usual order takes over
            forcedRoutes.remove(mediaId)
        }
        if (mediaId.startsWith(com.mochyy.mochymusic.modules.web.ProviderCatalog.prefix)) {
            val route = trackQueryOf(mediaId)?.let { sourceModules.exact(mediaId, it) }
                ?: throw com.mochyy.mochymusic.playback.custom.NoProviderException(getString(R.string.s3_stream_unavailable_selected))
            return moduleStream(mediaId, route.module, route.stream)
        }
        // imported files are never looked for online unless explicitly forced by the user
        if (mediaId.startsWith("LOCAL_")) return null
        val skip = recentFailures(mediaId)
        // a fresh lookup: a notice from one that never got to play no longer holds
        if (skip.isEmpty()) decoderNotices.remove(mediaId)
        // fast start: youtube starts the song at once and its lossless copy is faded in once it's loaded, or a copy found lately plays straight away
        if (fastStartAllowed() && canFastStart(skip)) {
            reusableUpgrade(mediaId, skip)?.let { return it }
            return youTubeRoute(mediaId)
        }
        // songs that only YouTube has (and the common case of YouTube first) need no lookup
        val first = sourceModules.order.value.firstOrNull { it !in skip && sourceModules.isUsableForStream(it) }
        if (first == com.mochyy.mochymusic.modules.SourceModules.YouTubeId) return youTubeRoute(mediaId)
        val track = trackQueryOf(mediaId)
        val route = sourceModules.route(track, skip) { id, passed ->
            if (!decoderNotices.containsKey(mediaId)) noteMissingDecoder(mediaId, passed.codec?.uppercase(), passed.sampleRateHz, from = id)
        }
        return when (route) {
            is com.mochyy.mochymusic.modules.SourceModules.Route.Module -> moduleStream(mediaId, route.module, route.stream)
            com.mochyy.mochymusic.modules.SourceModules.Route.YouTube -> youTubeRoute(mediaId)
            com.mochyy.mochymusic.modules.SourceModules.Route.Exhausted -> {
                val youTube = com.mochyy.mochymusic.modules.SourceModules.YouTubeId
                when {
                    // YouTube is in the order after providers that don't have it: it plays there
                    youTube !in skip && sourceModules.isUsableForStream(youTube) -> youTubeRoute(mediaId)
                    // the user turned YouTube off to hear only their other providers
                    !sourceModules.isEnabled(youTube) ->
                        throw com.mochyy.mochymusic.playback.custom.NoProviderException(getString(R.string.s3_no_providers_youtube_off))
                    else -> throw com.mochyy.mochymusic.playback.custom.NoProviderException(getString(R.string.s3_all_providers_failed))
                }
            }
        }
    }

    /** null hands the song to YouTube, which is all YouTube needs */
    private fun youTubeRoute(mediaId: String): com.mochyy.mochymusic.playback.custom.CustomStreamResult? {
        val youTube = com.mochyy.mochymusic.modules.SourceModules.YouTubeId
        resolvedSourceIds[mediaId] = youTube
        forgetModuleFacts(mediaId)
        notePlayingFrom(mediaId, PlayingFrom(youTube, "YouTube Music"))
        return null
    }

    private fun moduleStream(
        mediaId: String,
        module: com.mochyy.mochymusic.module.SourceModule,
        stream: com.mochyy.mochymusic.module.SourceStream,
    ): com.mochyy.mochymusic.playback.custom.CustomStreamResult {
        noteModuleStream(mediaId, module.info.id, module.info.name, stream)
        return moduleStreamResult(mediaId, module.info.id, module.info.name, stream)
    }

    // a module stream's cache key, and the checked source a module whose websites are limited reads through; the preloader comes here too, so what it saves is what plays
    private fun moduleStreamSource(
        mediaId: String,
        providerId: String,
        stream: com.mochyy.mochymusic.module.SourceStream,
    ): Pair<String, DataSource.Factory?> {
        val variant = listOf(stream.matched.id, stream.codec, stream.sampleRateHz, stream.qualityLabel).hashCode()
        val cacheKey = "$ModuleCacheKeyPrefix$providerId|$variant|$mediaId"
        val restricted = com.mochyy.mochymusic.modules.security.ModuleTraffic.restricted(providerId) ||
            providerId == com.mochyy.mochymusic.module.monochrome.MonochromeModule.Id ||
            providerId == com.mochyy.mochymusic.module.jiosaavn.JioSaavnModule.Id
        if (!restricted) moduleStreamHeaders[cacheKey] = stream.headers
        val guardedSource = if (restricted) {
            val source = ModuleStreamFactory(providerId, stream.url, stream.headers)
            if (playerCacheLimit != 0 && stream.format == com.mochyy.mochymusic.module.StreamFormat.Progressive) {
                CacheDataSource.Factory().setCache(playerCache).setUpstreamDataSourceFactory(source)
                    .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)
            } else source
        } else null
        return cacheKey to guardedSource
    }

    // what a player needs to fetch a module's stream, without telling anything the song plays from it yet
    private fun moduleStreamResult(
        mediaId: String,
        providerId: String,
        providerName: String,
        stream: com.mochyy.mochymusic.module.SourceStream,
    ): com.mochyy.mochymusic.playback.custom.CustomStreamResult {
        val (cacheKey, guardedSource) = moduleStreamSource(mediaId, providerId, stream)
        return com.mochyy.mochymusic.playback.custom.CustomStreamResult(
            streamUrl = stream.url,
            isHls = stream.format == com.mochyy.mochymusic.module.StreamFormat.Hls,
            isDash = stream.format == com.mochyy.mochymusic.module.StreamFormat.Dash,
            source = "$providerName · ${stream.qualityLabel}",
            widevineLicense = (stream.drm as? com.mochyy.mochymusic.module.StreamDrm.Widevine)?.license,
            cacheKey = cacheKey,
            guardedSource = guardedSource,
        )
    }

    // the song plays from this module now: its badge, its "playing from" and its place in history
    private fun noteModuleStream(mediaId: String, providerId: String, providerName: String, stream: com.mochyy.mochymusic.module.SourceStream) {
        resolvedSourceIds[mediaId] = providerId
        // the youtube path saves the song, a module has to as well or its plays never reach history
        scope.launch(Dispatchers.IO) { recoverSong(mediaId) }
        streamFacts.update {
            it + (mediaId to StreamFacts(
                codec = stream.codec,
                sampleRate = stream.sampleRateHz?.takeIf { hz -> hz > 0 },
                fromModule = true,
            ))
        }
        notePlayingFrom(mediaId, PlayingFrom(providerId, providerName, stream.qualityLabel, stream.matched.id))
        Timber.tag("StreamFetch").i("$mediaId plays from $providerName: ${stream.matched.title} · ${stream.qualityLabel}")
    }

    // fast start stays out of the way of data saver, offline mode, casting and an exclusive dac
    private fun fastStartAllowed(): Boolean =
        fastStartUpgrade && !com.mochyy.mochymusic.utils.OfflineMode.isOn &&
            !com.mochyy.mochymusic.utils.DataSaver.isActive(this) &&
            castConnectionHandler?.isCasting?.value != true &&
            audioPass.status.value !is AudioPass.Status.Playing

    // a lossless provider sits ahead of youtube in the order, so youtube can start the song while that one is asked; asks modules, so never on the main thread
    private fun canFastStart(skip: Set<String>): Boolean {
        val youTube = com.mochyy.mochymusic.modules.SourceModules.YouTubeId
        if (youTube in skip || !sourceModules.isUsableForStream(youTube)) return false
        return sourceModules.order.value.takeWhile { it != youTube }.any { id ->
            val module = sourceModules.module(id)
            id !in skip && module != null && sourceModules.isUsableForStream(id) &&
                QualityAutoUpgrade.isLosslessConfigured(module, sourceModules.playbackPicks(id, module))
        }
    }

    // a copy found for this song a little while ago plays straight away, its start likely still in the cache
    private fun reusableUpgrade(mediaId: String, skip: Set<String>): com.mochyy.mochymusic.playback.custom.CustomStreamResult? {
        val found = upgradedStreams[mediaId] ?: return null
        val module = sourceModules.module(found.providerId)
        val fresh = System.currentTimeMillis() - found.at < QualityAutoUpgrade.UpgradedMemoryMs
        if (!fresh || module == null || found.providerId in skip || !sourceModules.isUsableForStream(found.providerId) ||
            !QualityAutoUpgrade.isLosslessConfigured(module, sourceModules.playbackPicks(found.providerId, module))) {
            upgradedStreams.remove(mediaId)
            return null
        }
        return moduleStream(mediaId, module, found.stream)
    }

    private fun missedRecently(mediaId: String): Boolean =
        upgradeMissedAt[mediaId]?.let { System.currentTimeMillis() - it < QualityAutoUpgrade.MissedMemoryMs } == true

    // a song fast start began on youtube moves over to its lossless copy once it's playing
    private fun maybeStartQualityUpgrade(mediaId: String) {
        if (roomMode.value) return
        if (!fastStartUpgrade || player.currentMediaItem?.mediaId != mediaId) return
        if (_playingFrom.value[mediaId]?.providerId != com.mochyy.mochymusic.modules.SourceModules.YouTubeId) return
        if (forcedRoutes.containsKey(mediaId) || missedRecently(mediaId) || !fastStartAllowed()) return
        qualityUpgrader.start(mediaId)
    }

    private fun cancelQualityUpgrade() = qualityUpgrader.cancel()

    // the copy a provider ahead of youtube has of the song, in the order's own say on who goes first
    private suspend fun findBetterCopy(mediaId: String): QualityUpgradeDirector.Found? {
        val skip = recentFailures(mediaId)
        if (!canFastStart(skip)) return null
        val track = trackQueryOf(mediaId) ?: return null
        val preloaded = preloader.takeStream(mediaId, onlySaved = false)?.takeIf {
            com.mochyy.mochymusic.modules.DeviceDecoders.canPlay(it.stream) &&
                QualityAutoUpgrade.isLosslessConfigured(it.module, sourceModules.playbackPicks(it.module.info.id, it.module))
        }
        val route = preloaded
            ?: (sourceModules.route(track, skip, startAtCd = false) as? com.mochyy.mochymusic.modules.SourceModules.Route.Module)
            ?: return null
        val from = streamFacts.value[mediaId]?.codec ?: "OPUS"
        val to = QualityAutoUpgrade.codecOf(route.stream)
        if (to.equals(from, ignoreCase = true) || from.uppercase() in setOf("ALAC", "FLAC", "PCM")) return null
        return QualityUpgradeDirector.Found(
            mediaId = mediaId,
            providerId = route.module.info.id,
            providerName = route.module.info.name,
            stream = route.stream,
            fromCodec = QualityAutoUpgrade.spoken(from),
            toCodec = QualityAutoUpgrade.spoken(to),
        )
    }

    // the second player for a song's better copy: the same queue, order, speed and output, muted and paused until it's lined up
    private fun createUpgradeStandby(found: QualityUpgradeDirector.Found, positionMs: Long): ExoPlayer {
        val result = moduleStreamResult(found.mediaId, found.providerId, found.providerName, found.stream)
        val standby = createExoPlayer(publish = false, upgradeProvider = found.providerId, mediaSourceFactory = createMediaSourceFactory(PreResolvedStream(found.mediaId, result)))
        val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
        standby.setMediaItems(items, player.currentMediaItemIndex, positionMs)
        copyPlayOrder(from = player, to = standby)
        standby.repeatMode = player.repeatMode
        standby.shuffleModeEnabled = player.shuffleModeEnabled
        standby.playbackParameters = player.playbackParameters
        standby.volume = 0f
        standby.playWhenReady = false
        standby.prepare()
        return standby
    }

    // the copy becomes the player everything follows, the session and notification with it, and the old one plays on underneath for the fade
    private fun promoteUpgrade(standby: ExoPlayer, outgoing: ExoPlayer, found: QualityUpgradeDirector.Found) {
        val mediaId = found.mediaId
        // held like a crossfade, so skips, pause fades and crossmix keep their hands off both players meanwhile
        isCrossfading = true
        fadingPlayer = outgoing
        updateFinePositionWake()
        player = standby
        _playerFlow.value = standby
        announceEffectSession(standby.audioSessionId, open = true)
        outgoing.removeListener(this)
        outgoing.removeListener(sleepTimer)
        outgoing.pauseAtEndOfMediaItems = true
        standby.addListener(this)
        standby.addListener(sleepTimer)
        sleepTimer.player = standby
        // the old copy's listening goes over to the new one, less what the new one played muted while it lined up
        playerStats.remove(outgoing)?.let { stats ->
            val before = stats.playbackStats?.totalPlayTimeMs ?: 0L
            val muted = playerStats[standby]?.playbackStats?.totalPlayTimeMs ?: 0L
            carriedPlayTimeMs.merge(mediaId, (before - muted).coerceAtLeast(0L), Long::plus)
            outgoing.removeAnalyticsListener(stats)
        }
        try {
            (mediaSession as MediaSession).player = wrapSessionPlayer(standby)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to swap player in MediaSession")
            com.mochyy.mochymusic.utils.PlaybackLogManager.log(com.mochyy.mochymusic.utils.PlaybackLogLevel.ERROR, "Notification didn't move to the better copy", e.toString())
        }
        // the badge turns over as the copy fades in, and the next play of the song reuses it
        val result = moduleStreamResult(mediaId, found.providerId, found.providerName, found.stream)
        noteModuleStream(mediaId, found.providerId, found.providerName, found.stream)
        StreamFacts.selectedAudio(standby.currentTracks)?.let { recordDecodedFormat(mediaId, it) }
        playingStreams[mediaId] = result
        resolvedStreamSources[mediaId] = result.source ?: found.providerName
        upgradedStreams[mediaId] = UpgradedStream(found.providerId, found.stream)
        val actual = standby.audioFormat?.let { StreamFacts.codecOf(it.sampleMimeType) } ?: found.toCodec
        com.mochyy.mochymusic.ui.component.TopToaster.show(
            text = getString(R.string.module_upgraded, actual, found.providerName),
            actionLabel = getString(R.string.undo),
            durationMs = 9000L,
            onAction = {
                if (player.currentMediaItem?.mediaId == mediaId && upgradedStreams[mediaId]?.providerId == found.providerId) {
                    cancelQualityUpgrade()
                    upgradedStreams.remove(mediaId)
                    upgradeMissedAt[mediaId] = System.currentTimeMillis()
                    ProviderSwitchHost().switchTo(mediaId,
                        ForcedRoute(com.mochyy.mochymusic.modules.SourceModules.YouTubeId, null),
                        play = player.playWhenReady, fromStart = false)
                }
            },
        )
        updateEightDReverb(audioLab.eightD.value)
        com.mochyy.mochymusic.utils.PlaybackLogManager.log(
            com.mochyy.mochymusic.utils.PlaybackLogLevel.INFO,
            "Moved to ${found.providerName} (${found.fromCodec} to ${found.toCodec}) at ${com.mochyy.mochymusic.utils.makeTimeString(standby.currentPosition)}",
            mediaId,
        )
    }

    // the fade is over or cut short: the copy plays at its whole volume, the old player goes, and the song's end is planned again on the new one
    private fun finishUpgrade(outgoing: ExoPlayer) {
        if (!transport.isFading) runCatching { player.volume = targetVolume() }
        releaseSidePlayer(outgoing, announced = true)
        if (fadingPlayer === outgoing) fadingPlayer = null
        isCrossfading = false
        updateFinePositionWake()
        if (crossmixDirectorInit) crossmixDirector.onItemChanged()
        scheduleCrossfade()
    }

    // lets go of a second player and everything kept for it
    private fun releaseSidePlayer(side: ExoPlayer, announced: Boolean) {
        if (announced) runCatching { announceEffectSession(side.audioSessionId, open = false) }
        runCatching {
            side.stop()
            side.clearMediaItems()
            side.release()
        }
        playerCrossmixProcessors.remove(side)
        playerSilenceProcessors.remove(side)
        playerReplayGain.remove(side)
        playerTrackLevels.remove(side)
        playerSpectra.remove(side)
        playerInspectors.remove(side)
        unregisterEqualizer(side)
        updateFinePositionWake()
    }

    private fun notePlayingFrom(mediaId: String, from: PlayingFrom) {
        _playingFrom.update { if (it[mediaId] == from) it else it + (mediaId to from) }
    }

    /** the song as a module looks for it: its saved row, or the queue's own copy for a song played straight from search that isn't saved yet */
    private suspend fun trackQueryOf(mediaId: String): com.mochyy.mochymusic.module.TrackQuery? {
        database.song(mediaId).first()?.let {
            return com.mochyy.mochymusic.module.TrackQuery(
                title = it.song.title,
                artists = it.artists.map { a -> a.name },
                album = it.song.albumName ?: it.album?.title,
                durationMs = it.song.duration.takeIf { d -> d > 0 }?.times(1000L),
                videoId = com.mochyy.mochymusic.utils.youtubeIdOrNull(mediaId),
            )
        }
        // only the youtube path saves a new song, so without this every module was passed over for it
        val queued = withContext(Dispatchers.Main) { player.findNextMediaItemById(mediaId)?.metadata } ?: return null
        return com.mochyy.mochymusic.module.TrackQuery(
            title = queued.title,
            artists = queued.artists.map { it.name },
            album = queued.album?.title,
            durationMs = queued.duration.takeIf { it > 0 }?.times(1000L),
            videoId = com.mochyy.mochymusic.utils.youtubeIdOrNull(mediaId),
        )
    }

    private suspend fun resolveWith(
        module: com.mochyy.mochymusic.module.SourceModule,
        mediaId: String,
        overrideQuery: com.mochyy.mochymusic.module.TrackQuery? = null,
    ): com.mochyy.mochymusic.module.SourceStream? {
        val track = overrideQuery ?: trackQueryOf(mediaId) ?: return null
        val exactId = overrideQuery?.videoId
        if (exactId != null && com.mochyy.mochymusic.modules.web.ProviderCatalog.parse(exactId)?.first == module.info.id) {
            return sourceModules.exact(exactId, track)?.stream
        }
        val result = module.resolve(track, sourceModules.playbackPicks(module.info.id, module))
        return (result as? com.mochyy.mochymusic.module.ResolveResult.Found)?.stream
            ?.let { com.mochyy.mochymusic.modules.security.ModuleUrlGuard.sanitizeStream(it, sourceModules.reachOf(module.info.id)) }
            ?.takeIf { com.mochyy.mochymusic.modules.DeviceDecoders.canPlay(it) }
    }

    // the stream the switch already found is used once; a later replay asks the provider again (keeping any custom matched query)
    private suspend fun forcedModuleStream(mediaId: String, forced: ForcedRoute): com.mochyy.mochymusic.playback.custom.CustomStreamResult? {
        val module = sourceModules.module(forced.providerId) ?: return null
        val stream = forced.freshStream?.also { forced.freshStream = null }
            ?: runCatching { resolveWith(module, mediaId, forced.overrideQuery) }.getOrNull()
            ?: return null
        return moduleStream(mediaId, module, stream)
    }

    private suspend fun forcedYouTubeStream(mediaId: String, forced: ForcedRoute): com.mochyy.mochymusic.playback.custom.CustomStreamResult? {
        val targetId = forced.forcedVideoId ?: return youTubeRoute(mediaId)
        val youTube = com.mochyy.mochymusic.modules.SourceModules.YouTubeId
        var qualityLabel = forced.freshYouTubeQuality
        val url = forced.freshYouTubeUrl?.also { forced.freshYouTubeUrl = null }
            ?: CatalogBackend.resolveAudioStream(
                videoId = targetId,
                quality = streamQuality.name,
                networkMetered = connectivityManager.isActiveNetworkMetered,
            ).getOrNull()?.also { resolved ->
                if (qualityLabel == null) qualityLabel = formatYouTubeQuality(resolved)
            }?.streamUrl
            ?: return null
        resolvedSourceIds[mediaId] = youTube
        forgetModuleFacts(mediaId)
        notePlayingFrom(mediaId, PlayingFrom(youTube, "YouTube Music", qualityLabel, targetId))
        return com.mochyy.mochymusic.playback.custom.CustomStreamResult(
            streamUrl = url,
            source = "YouTube Music",
            cacheKey = "${ModuleCacheKeyPrefix}youtube|$mediaId|$targetId",
        )
    }

    private fun formatYouTubeQuality(stream: com.mochyy.mochymusic.module.catalog.BackendAudioStream): String? {
        val codec = when {
            stream.mimeType.contains("opus", ignoreCase = true) -> "Opus"
            stream.mimeType.contains("mp4a", ignoreCase = true) || stream.mimeType.contains("aac", ignoreCase = true) -> "AAC"
            stream.mimeType.contains("flac", ignoreCase = true) -> "FLAC"
            else -> null
        }
        val kbps = (stream.bitrate / 1000).takeIf { it > 0 }
        return listOfNotNull(codec, kbps?.let { "${it}k" }).joinToString(" ").ifBlank { null }
    }

    private inner class ProviderSwitchHost : ProviderSwitch.Host {
        override fun currentMediaId(): String? = player.currentMediaItem?.mediaId

        override fun wantsPlayback() = player.playWhenReady

        override suspend fun resolve(providerId: String, mediaId: String): ForcedRoute? = withContext(Dispatchers.IO) {
            if (providerId == com.mochyy.mochymusic.modules.SourceModules.YouTubeId) {
                val ytId = com.mochyy.mochymusic.utils.youtubeIdOrNull(mediaId) ?: return@withContext null
                val stream = CatalogBackend.resolveAudioStream(
                    videoId = ytId,
                    quality = streamQuality.name,
                    networkMetered = connectivityManager.isActiveNetworkMetered,
                ).getOrNull() ?: return@withContext null
                return@withContext ForcedRoute(
                    providerId, null, forcedVideoId = ytId,
                    freshYouTubeUrl = stream.streamUrl, freshYouTubeQuality = formatYouTubeQuality(stream),
                )
            }
            val module = sourceModules.module(providerId) ?: return@withContext null
            resolveWith(module, mediaId)?.let { ForcedRoute(providerId, it) }
        }

        override suspend fun resolveWithQuery(
            providerId: String,
            mediaId: String,
            query: com.mochyy.mochymusic.module.TrackQuery,
            videoId: String?,
        ): ForcedRoute? = withContext(Dispatchers.IO) {
            if (providerId == com.mochyy.mochymusic.modules.SourceModules.YouTubeId) {
                val targetId = videoId ?: query.videoId ?: com.mochyy.mochymusic.utils.youtubeIdOrNull(mediaId) ?: return@withContext null
                val stream = CatalogBackend.resolveAudioStream(
                    videoId = targetId,
                    quality = streamQuality.name,
                    networkMetered = connectivityManager.isActiveNetworkMetered,
                ).getOrNull() ?: return@withContext null
                return@withContext ForcedRoute(
                    providerId = providerId,
                    freshStream = null,
                    overrideQuery = query,
                    forcedVideoId = targetId,
                    freshYouTubeUrl = stream.streamUrl,
                    freshYouTubeQuality = formatYouTubeQuality(stream),
                )
            }
            val module = sourceModules.module(providerId) ?: return@withContext null
            resolveWith(module, mediaId, overrideQuery = query)?.let {
                ForcedRoute(providerId = providerId, freshStream = it, overrideQuery = query)
            }
        }

        override fun switchTo(mediaId: String, route: ForcedRoute, play: Boolean, fromStart: Boolean) {
            // a provider picked by hand is kept, never swapped for a copy found behind its back
            cancelQualityUpgrade()
            upgradedStreams.remove(mediaId)
            forcedRoutes[mediaId] = route
            failedSources.remove(mediaId)
            failedSourcesAt.remove(mediaId)
            val index = player.currentMediaItemIndex
            val position = if (fromStart) 0L else player.currentPosition
            // stopping releases the song's source; preparing again fetches it, now from the picked provider
            player.stop()
            player.prepare()
            player.seekTo(index, position)
            player.playWhenReady = play
        }
    }

    // the next song in play order that plays without a connection, or index unset when none does
    private fun nextOfflineIndex(): Int {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return C.INDEX_UNSET
        // repeat-one would only ever give back the song that just failed
        val repeatMode = if (player.repeatMode == REPEAT_MODE_ONE) REPEAT_MODE_OFF else player.repeatMode
        var index = player.currentMediaItemIndex
        repeat(timeline.windowCount) {
            index = timeline.getNextWindowIndex(index, repeatMode, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET || index == player.currentMediaItemIndex) return C.INDEX_UNSET
            if (playsOffline(player.getMediaItemAt(index))) return index
        }
        return C.INDEX_UNSET
    }

    // starts the song at [index] from the top, and plays it unless a cast is doing the playing
    private fun playOfflineSong(index: Int) {
        player.seekTo(index, C.TIME_UNSET)
        player.prepare()
        if (castConnectionHandler?.isCasting?.value != true) player.play()
    }

    /** An imported file, a download, or a song the player has cached whole. */
    private fun playsOffline(item: androidx.media3.common.MediaItem): Boolean {
        val scheme = item.localConfiguration?.uri?.scheme
        return scheme == "content" || scheme == "file" || item.mediaId.startsWith("LOCAL_") ||
            isFullyDownloaded(item.mediaId) || isFullyCached(item.mediaId)
    }

    /** every byte of the song is in the player's own cache, from having played it */
    private fun isFullyCached(mediaId: String): Boolean = runCatching {
        val length = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
            playerCache.getContentMetadata(mediaId)
        )
        length > 0 && playerCache.isCached(mediaId, 0, length)
    }.getOrDefault(false)

    /** every byte of the song is in the download cache */
    private fun isFullyDownloaded(mediaId: String): Boolean = runCatching {
        val length = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
            downloadCache.getContentMetadata(mediaId)
        )
        length > 0 && downloadCache.isCached(mediaId, 0, length)
    }.getOrDefault(false)

    // what the pause, play and skip fades need from the service
    private inner class TransportHost : TransportTransitions.Host {
        override val player: ExoPlayer get() = this@MusicService.player

        override fun processorFor(player: ExoPlayer): CrossmixTransitionAudioProcessor? = playerCrossmixProcessors[player]

        override fun targetVolume(): Float = this@MusicService.targetVolume()

        // not while casting or mid-crossmix, which drive the volume themselves, nor into an untouched dac, where a pause played on at full volume through the fade (issue 191)
        override fun canFade(): Boolean =
            castConnectionHandler?.isCasting?.value != true && !crossmixDirector.isTransitioning && fadingPlayer == null &&
                audioPass.status.value !is AudioPass.Status.Playing

        override fun beatMsFor(mediaId: String?): Double? =
            mediaId?.let { crossmixAnalysisRepository.cached(it)?.bpm }?.takeIf { it in 40f..240f }?.let { 60_000.0 / it }

        override fun blendSkip(previous: Boolean): Boolean = this@MusicService.blendSkip(previous)

        override fun blendJump(index: Int): Boolean = this@MusicService.blendJump(index)

        override fun blendsSkips(): Boolean = canBlendSkip()

        override suspend fun getReady(mediaId: String) = preloader.preloadPicked(mediaId)
    }

    // what preloading needs from the service
    private inner class PreloadHost : Preloader.Host {
        override val scope: CoroutineScope get() = this@MusicService.scope
        override val player: ExoPlayer get() = this@MusicService.player
        override val blendAhead: Int get() = if (skipBlend) this@MusicService.blendAhead else 0
        override suspend fun awaitPlaying() { isPlayingFlow.first { it } }
        override fun openSource(): DataSource = createDataSourceFactory().createDataSource()
        override fun moduleSource(moduleId: String, mediaId: String, stream: com.mochyy.mochymusic.module.SourceStream): Pair<String, DataSource.Factory> {
            val (key, guarded) = moduleStreamSource(mediaId, moduleId, stream)
            return key to (guarded ?: createDataSourceFactory())
        }
        // an imported song can carry a youtube id, the library still knows it's a file
        override suspend fun isOnPhone(mediaId: String): Boolean =
            onThePhone(mediaId) || database.song(mediaId).first()?.song?.isLocal == true
        override fun startsOnYouTube(): Boolean = this@MusicService.startsOnYouTube()
        override fun isForced(mediaId: String): Boolean = forcedRoutes.containsKey(mediaId)
        override fun recentFailures(mediaId: String): Set<String> = this@MusicService.recentFailures(mediaId)
        override suspend fun trackQuery(mediaId: String) = trackQueryOf(mediaId)
    }

    // what the quality upgrade needs from the service: the players, the providers and the levels
    private inner class QualityUpgradeHost : QualityUpgradeDirector.Host {
        override val currentPlayer: ExoPlayer get() = player

        override fun canSwap(): Boolean =
            !isCrossfading && fadingPlayer == null && secondaryPlayer == null && !transport.isFading &&
                !(crossmixDirectorInit && crossmixDirector.isArmingOrRunning) &&
                castConnectionHandler?.isCasting?.value != true &&
                audioPass.status.value !is AudioPass.Status.Playing

        override fun tailReservedMs(): Long =
            if (crossfadeEnabled || activePlaylistMixItEnabled) crossfadeDuration.toLong() + UpgradeCrossmixTailMs else 0L

        // the volume curve raises the volume to a power, so the share goes in under that root to come out as that share of the sound
        override fun volumeFor(share: Float): Float {
            val curve = audioFx.volumeCurve
            val part = share.coerceIn(0f, 1f)
            return targetVolume() * if (curve.enabled) part.pow(1f / curve.exponent.coerceIn(1f, 5f)) else part
        }

        override fun waitMs(): Long = com.mochyy.mochymusic.modules.ProviderWait.ms

        override suspend fun find(mediaId: String): QualityUpgradeDirector.Found? = findBetterCopy(mediaId)

        override suspend fun higher(previous: QualityUpgradeDirector.Found): QualityUpgradeDirector.Found? {
            val id = previous.providerId
            val web = sourceModules.module(id) as? com.mochyy.mochymusic.modules.web.WebModule ?: return null
            if (!sourceModules.isUsableForStream(id) || !fastStartAllowed()) return null
            val picks = sourceModules.playbackPicks(id, web)
            if (picks["quality"] != "hires") return null
            val query = trackQueryOf(previous.mediaId) ?: return null
            val stream = web.exact(previous.stream.matched.id, query, picks) ?: return null
            if (stream.url == previous.stream.url || !com.mochyy.mochymusic.modules.DeviceDecoders.canPlay(stream)) return null
            return QualityUpgradeDirector.Found(previous.mediaId, id, web.info.name, stream, previous.toCodec, "Hi-Res")
        }

        override fun onMissed(mediaId: String) {
            upgradeMissedAt[mediaId] = System.currentTimeMillis()
        }

        override fun createStandby(found: QualityUpgradeDirector.Found, positionMs: Long): ExoPlayer = createUpgradeStandby(found, positionMs)

        override fun promote(standby: ExoPlayer, outgoing: ExoPlayer, found: QualityUpgradeDirector.Found) = promoteUpgrade(standby, outgoing, found)

        override fun finish(outgoing: ExoPlayer) = finishUpgrade(outgoing)

        override fun discard(standby: ExoPlayer) = releaseSidePlayer(standby, announced = false)

        override fun spectrumOf(player: ExoPlayer): com.mochyy.mochymusic.playback.audio.AudioSpectrum? = playerSpectra[player]

        override fun heardGainDb(player: ExoPlayer): Float {
            if (!audioFx.normalize) return 0f
            val tags = playerReplayGain[player]
            val level = playerTrackLevels[player]
            val replayGain = tags?.linear(audioFx.replayGain, true) ?: 1f
            val normalization = if (tags?.present == true) 1f else level?.linear ?: 1f
            return 20f * kotlin.math.log10(replayGain * normalization) + (level?.boostDb ?: 0f)
        }

        override fun setMatch(player: ExoPlayer, linear: Float) {
            playerTrackLevels[player]?.match = linear
        }

        override fun note(mediaId: String, message: String) {
            com.mochyy.mochymusic.utils.PlaybackLogManager.log(com.mochyy.mochymusic.utils.PlaybackLogLevel.INFO, message, mediaId)
        }
    }

    /** what the Crossmix director needs from the service: players, the session, the queue */
    private inner class CrossmixHost : CrossmixDirector.Host {
        override val currentPlayer: ExoPlayer get() = player

        override fun processorFor(player: Player): CrossmixTransitionAudioProcessor? = playerCrossmixProcessors[player]

        override fun createIncoming(index: Int, positionMs: Long, parameters: PlaybackParameters): ExoPlayer {
            val incoming = createExoPlayer(publish = false)
            // Custom Mix It and Crossmix transitions must always receive PCM through the audio processor
            incoming.setOffloadEnabled(false)
            val items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
            incoming.setMediaItems(items, index, positionMs)
            copyPlayOrder(from = player, to = incoming)
            incoming.repeatMode = player.repeatMode
            incoming.shuffleModeEnabled = player.shuffleModeEnabled
            // the tempo is set before anything plays, changing it later resets the audio chain and cuts into the transition
            incoming.playbackParameters = parameters
            incoming.volume = if (isMuted.value) 0f else playerVolume.value
            updateTrackLevel(incoming)
            incoming.playWhenReady = false
            // not prepared here, the director arms its renderer first so audio buffered while paused doesn't get through untouched
            return incoming
        }

        override fun promote(incoming: ExoPlayer, outgoing: ExoPlayer) {
            fadingPlayer = outgoing
            player = incoming
            _playerFlow.value = incoming
            // set when it was made, seconds ago, so mute or slider changes since then never reached it
            incoming.volume = targetVolume()
            announceEffectSession(incoming.audioSessionId, open = true)

            outgoing.removeListener(this@MusicService)
            outgoing.removeListener(sleepTimer)
            // the outgoing player must never roll on into the next song itself
            outgoing.pauseAtEndOfMediaItems = true

            incoming.addListener(this@MusicService)
            incoming.addListener(sleepTimer)
            sleepTimer.player = incoming
            crossmixPairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
            val pairedOutgoing = outgoing
            val pairListener = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!crossmixDirector.isTransitioning || fadingPlayer !== pairedOutgoing) {
                        incoming.removeListener(this)
                        return
                    }
                    // pause and resume both sides together; an outgoing side that has played out stays put
                    if (isPlaying) {
                        val finished = pairedOutgoing.playbackState == Player.STATE_ENDED ||
                            (pairedOutgoing.duration > 0 && pairedOutgoing.currentPosition >= pairedOutgoing.duration - 250)
                        if (!finished) pairedOutgoing.play()
                    } else {
                        pairedOutgoing.pause()
                    }
                }
            }
            incoming.addListener(pairListener)
            crossmixPairListener = incoming to pairListener

            try {
                (mediaSession as MediaSession).player = wrapSessionPlayer(incoming)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to swap player in MediaSession")
                // release builds drop timber, and a failed swap leaves the notification on the old song while the new one plays
                com.mochyy.mochymusic.utils.PlaybackLogManager.log(com.mochyy.mochymusic.utils.PlaybackLogLevel.ERROR, "Notification didn't move to the mixed-in song", e.toString())
            }

            // the hooks a song change runs for the song now playing, which this player reached by a seek before it was ours
            currentMediaMetadata.value = incoming.currentMetadata
            promotingCrossmix = true
            try {
                onMediaItemTransition(incoming.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            } finally {
                promotingCrossmix = false
            }
        }

        override fun release(outgoing: ExoPlayer) {
            crossmixPairListener?.let { (p, l) -> runCatching { p.removeListener(l) } }
            crossmixPairListener = null
            runCatching { announceEffectSession(outgoing.audioSessionId, open = false) }
            runCatching {
                outgoing.stop()
                outgoing.clearMediaItems()
                outgoing.release()
            }
            playerCrossmixProcessors.remove(outgoing)
            playerSilenceProcessors.remove(outgoing)
            playerReplayGain.remove(outgoing)
            playerTrackLevels.remove(outgoing)
            playerSpectra.remove(outgoing)
            playerInspectors.remove(outgoing)
            unregisterEqualizer(outgoing)
            if (fadingPlayer === outgoing) fadingPlayer = null
            fadingLoudnessEnhancer?.runCatching { release() }
            fadingLoudnessEnhancer = null
            updateFinePositionWake()
            sleepTimer.notifySongTransition()
        }

        override fun discard(incoming: ExoPlayer) {
            runCatching {
                incoming.stop()
                incoming.release()
            }
            playerCrossmixProcessors.remove(incoming)
            playerSilenceProcessors.remove(incoming)
            playerReplayGain.remove(incoming)
            playerTrackLevels.remove(incoming)
            playerSpectra.remove(incoming)
            playerInspectors.remove(incoming)
            unregisterEqualizer(incoming)
            updateFinePositionWake()
        }

        override fun customTransition(outMediaId: String, inMediaId: String): com.mochyy.mochymusic.db.entities.PlaylistTransition? {
            if (!activePlaylistMixItEnabled) return null
            return activePlaylistTransitions[outMediaId to inMediaId]
        }

        override fun crossmixBlocker(hasCustomTransition: Boolean): String? {
            when {
                roomGuestMode.value -> return getString(R.string.s3_crossmix_blocker_room_guest)
                isCrossfading -> return getString(R.string.s3_crossmix_blocker_crossfade)
                player.repeatMode == REPEAT_MODE_ONE -> return getString(R.string.s3_crossmix_blocker_repeat)
                castConnectionHandler?.isCasting?.value == true -> return getString(R.string.s3_crossmix_blocker_cast)
                sleepTimer.pauseWhenSongEnd -> return getString(R.string.s3_crossmix_blocker_sleep)
            }
            if (hasCustomTransition) return null
            if (activePlaylistMixItEnabled && activePlaylistFallback != com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT) {
                return when (activePlaylistFallback) {
                    com.mochyy.mochymusic.mixit.MixItFallbackMode.CROSSMIX -> null
                    com.mochyy.mochymusic.mixit.MixItFallbackMode.AUTO_CROSSFADE -> getString(R.string.s3_crossmix_blocker_fallback_auto)
                    com.mochyy.mochymusic.mixit.MixItFallbackMode.OFF -> getString(R.string.s3_crossmix_blocker_fallback_off)
                    com.mochyy.mochymusic.mixit.MixItFallbackMode.APP_DEFAULT -> null
                }
            }
            if (!crossfadeEnabled) return getString(R.string.s3_crossmix_blocker_crossfade_off)
            val modeLabel = when (crossmixMode) {
                CrossmixMode.AUTO_CROSSFADE -> R.string.transition_auto
                CrossmixMode.MANUAL_CROSSFADE -> R.string.transition_manual
                CrossmixMode.OFF -> R.string.link_transition_off
                CrossmixMode.CROSSMIX -> return null
            }
            return getString(R.string.s3_crossmix_blocker_mode, getString(modeLabel))
        }

        // with gapless albums on the director only plays songs from one album straight through when their audio really runs together
        override fun albumOf(index: Int): String? {
            if (!crossfadeGapless || index !in 0 until player.mediaItemCount) return null
            return player.getMediaItemAt(index).mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }
        }

        override fun onStatus(status: String) {
            crossmixStatus.tryEmit(status)
        }

        override fun nextIndex(): Int =
            if (player.repeatMode == REPEAT_MODE_ONE) player.currentMediaItemIndex else player.nextMediaItemIndex

        override fun nextIndexAfter(index: Int): Int {
            if (player.repeatMode == REPEAT_MODE_ONE) return index
            val timeline = player.currentTimeline
            if (timeline.isEmpty || index !in 0 until timeline.windowCount) return C.INDEX_UNSET
            return timeline.getNextWindowIndex(index, player.repeatMode, player.shuffleModeEnabled)
        }

        // the next song's lyrics usually aren't fetched yet, so fetch and keep them now since synced lines say where its voice comes in
        override suspend fun lyrics(item: MediaItem): String? = withContext(Dispatchers.IO) {
            val stored = runCatching { database.lyrics(item.mediaId).first() }.getOrNull()?.takeIf { it.stillStands() }
            if (stored != null) return@withContext stored.lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
            val metadata = item.metadata ?: return@withContext null
            val found = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                runCatching { lyricsHelper.getLyrics(metadata) }.getOrNull()
            } ?: return@withContext null
            if (!com.mochyy.mochymusic.lyrics.LyricsHelper.shouldCache(found)) return@withContext null
            runCatching {
                database.query { upsert(LyricsEntity.fromLookup(metadata.id, found.lyrics, found.provider)) }
            }
            found.lyrics.takeUnless { it == LyricsEntity.LYRICS_NOT_FOUND }
        }

        override fun baseParameters(): PlaybackParameters = player.playbackParameters

        override fun onMixingChanged(mixing: Boolean) {
            crossmixMixing.value = mixing
            updateFinePositionWake()
        }

        override fun settings(): CrossmixSettings = crossmixSettings

        override fun learnedStartLatencyMs(): Double? = dataStore[CrossmixStartLatencyKey]?.toDouble()

        override fun onStartLatencyLearned(ms: Double) {
            scope.launch { dataStore.edit { it[CrossmixStartLatencyKey] = ms.toFloat() } }
        }
    }

    /** Host for live dual-player previews inside the Mix It Transition Editor. */
    private inner class MixItPreviewHost : MixItPreviewController.Host {
        override fun createPreviewPlayer(): ExoPlayer = createExoPlayer(publish = false).apply {
            setOffloadEnabled(false)
            pauseAtEndOfMediaItems = true
        }

        override fun processorFor(player: Player): CrossmixTransitionAudioProcessor? = playerCrossmixProcessors[player]

        override fun releasePreviewPlayer(player: ExoPlayer) {
            runCatching {
                player.stop()
                player.clearMediaItems()
                player.release()
            }
            playerCrossmixProcessors.remove(player)
            playerSilenceProcessors.remove(player)
            playerReplayGain.remove(player)
            playerTrackLevels.remove(player)
            playerSpectra.remove(player)
            playerInspectors.remove(player)
            unregisterEqualizer(player)
        }

        override fun pauseMainPlayback() {
            if (player.isPlaying || player.playWhenReady) {
                player.pause()
            }
        }

        override fun targetVolume(): Float = this@MusicService.targetVolume()

        override fun learnedStartLatencyMs(): Double = dataStore[CrossmixStartLatencyKey]?.toDouble() ?: 70.0

        override fun onPreviewActiveChanged(active: Boolean) {
            mixItPreviewActiveFlow.value = active
        }
    }

    companion object {
        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val YOUTUBE_PLAYLIST = "youtube_playlist"
        const val SEARCH = "search"
        const val SHUFFLE_ACTION = "__shuffle__"

        const val CHANNEL_ID = "music_channel_01"
        const val ERROR_CHANNEL_ID = "playback_errors_01"
        const val ERROR_NOTIFICATION_ID = 889
        const val NOTIFICATION_ID = 888
        const val ERROR_CODE_NO_STREAM = 1000001
        // each request for a youtube stream is capped to this, googlevideo slows down long open ended reads and a megabyte a request is what the desktop app uses
        const val CHUNK_LENGTH = 1024 * 1024L

        // a music video's audio or a studio swap can run a few seconds off the listed length, so only a bigger gap counts as an early end
        const val EARLY_END_SLACK_MS = 10_000L

        // start of the cache key for a module's stream, its own key keeps it apart from youtube's stream cached under the bare id
        const val ModuleCacheKeyPrefix = "module|"
        // crossmix arms about nine seconds before its first move, so a quality swap stays this far clear of the crossfade
        private const val UpgradeCrossmixTailMs = 12_000L

        // a blended skip crosses the two songs over in the fade's Length; never shorter than this, or it's a click
        const val SkipBlendMinMs = 300L
        // back after this far into a song starts it over, like the previous button always did
        const val BlendRestartAfterMs = 3_000L
        const val CrossfadeFrameMs = 16L
        // how long a crossfade waits for the new song to be heard before it lets go and the new song plays on its own
        const val CrossfadeStartWaitMs = 12_000L
        /** how long a provider that failed on a song is passed over for it (Force playback) */
        const val FailedSourceMemoryMs = 10L * 60 * 1000
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"
        // smart shuffle: a suggestion after every few songs of your own, looked up again once fewer than SMART_LOW are ahead
        private const val SMART_GAP = 3
        private const val SMART_BATCH = 5
        private const val SMART_LOW = 2
        private const val SMART_SEEDS = 3
        private const val SMART_CLOSEST = 12
        private const val SMART_PER_SEED = 2
        private const val SMART_RETRY_MS = 60_000L
        private const val NEXT_SHUFFLE_MS = 5_000L

        const val PERSISTENT_MANUAL_QUEUE_FILE = "persistent_manual_queue.data"
        const val PERSISTENT_PLAYLIST_ID_FILE = "persistent_playlist_id.txt"
        const val PERSISTENT_PLAYER_STATE_FILE = "persistent_player_state.data"
        const val MAX_CONSECUTIVE_ERR = 5
        // Keep at least this many songs queued after the current one.
        private const val QUEUE_RUNWAY_SIZE = 5
        private const val MAX_RUNWAY_ATTEMPTS = 3
        private const val AUTOPLAY_PREVIEW_RETRY_MS = 60_000L
        private const val MAX_RUNWAY_RETRIES = 5
        private const val RUNWAY_RETRY_BASE_MS = 5_000L
        const val MAX_RETRY_COUNT = 10

        private const val MAX_GAIN_MB = 300
        private const val MIN_GAIN_MB = -1500

        private const val TAG = "MusicService"

        @Volatile
        var isRunning = false
            private set
    }
}

/** How often a placed home screen widget's progress is redrawn while playing. */
private const val WidgetProgressIntervalMs = 1_000L

// what the lyric lines carry while no lyric widget is placed
private val NoLyricCue = WidgetLyricTracker.Cue("", "")

// a timed save skips a place in the song that moved less than this; coming back a second or two early doesn't matter
private const val PositionSaveStepMs = 2_000L

// the passthrough switch, its mode and whether anything shapes the sound, compared as one so audio pass hears each change once
private data class PassSettings(
    val enabled: Boolean,
    val mode: AudioPassMode,
    val blocked: Boolean,
    val fixedVolume: Boolean,
    val driver: com.mochyy.mochymusic.playback.audio.pass.UsbDriver,
    val everyRate: Boolean,
)

// reads a restore point from an older version even if fields were added since
private val passJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
