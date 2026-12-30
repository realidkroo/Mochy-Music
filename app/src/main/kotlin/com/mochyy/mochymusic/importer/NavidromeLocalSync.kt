package com.mochyy.mochymusic.importer

import android.content.Context
import androidx.media3.exoplayer.offline.DownloadService
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.isInternetConnected
import com.mochyy.mochymusic.module.AccountState
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.playback.DownloadUtil
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.utils.OfflineMode
import com.mochyy.mochymusic.viewmodels.toMediaMetadata
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Pure strict matcher (Title + Artist + Album + Duration within ±2s) used to pair phone audio files
 * with identical tracks on a Navidrome server without false-matching remixes, edits, or compilations.
 */
object NavidromeLocalMatcher {
    const val DURATION_TOLERANCE_SEC = 2

    data class LocalTrackInfo(
        val title: String,
        val artists: List<String>,
        val album: String?,
        val durationSec: Int,
    )

    private val MojibakeCharsets: List<Charset> = listOf("windows-1250", "windows-1252", "ISO-8859-1")
        .mapNotNull { runCatching { Charset.forName(it) }.getOrNull() }

    /**
     * Repairs common single-byte mojibake caused by Android MediaMetadataRetriever reading UTF-8
     * ID3 tags as CP1250/CP1252/Latin-1 (e.g. "TE CONOCĂŤ" -> "TE CONOCÍ"). Leaves valid UTF-8
     * strings untouched because strict re-encoding + strict UTF-8 decoding only succeeds and shortens
     * the string when multi-byte UTF-8 sequences were actually split into single-byte characters.
     */
    internal fun repairMojibake(raw: String): String {
        if (raw.all { it.code < 128 }) return raw
        for (cs in MojibakeCharsets) {
            val repaired = runCatching {
                val encoder = cs.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                val bytes = encoder.encode(CharBuffer.wrap(raw))
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                decoder.decode(ByteBuffer.wrap(bytes.array(), bytes.arrayOffset(), bytes.limit())).toString()
            }.getOrNull()
            if (repaired != null && repaired.length < raw.length && !repaired.contains('\uFFFD')) {
                return repaired
            }
        }
        return raw
    }

    internal fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val nfkc = Normalizer.normalize(repairMojibake(raw), Normalizer.Form.NFKC)
        val sb = StringBuilder(nfkc.length)
        var prevSpace = true
        for (ch in nfkc) {
            if (ch == '\u200B' || ch == '\u200C' || ch == '\u200D' || ch == '\u200E' || ch == '\u200F' || ch == '\uFEFF' || ch == '\u3164') {
                continue
            }
            val mapped = when (ch) {
                '\u2018', '\u2019', '\u02BC', '`' -> '\''
                '\u201C', '\u201D' -> '"'
                '\u2013', '\u2014' -> '-'
                else -> ch.lowercaseChar()
            }
            if (mapped.isWhitespace()) {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(mapped)
                prevSpace = false
            }
        }
        return sb.toString().trim()
    }

    internal fun artistTokens(names: List<String>): Set<String> =
        names.asSequence()
            .flatMap { it.split(ArtistSplitRegex).asSequence() }
            .map { normalize(it).trim('(', ')', '[', ']').trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun firstArtistToken(names: List<String>): String? =
        names.asSequence()
            .flatMap { it.split(ArtistSplitRegex).asSequence() }
            .map { normalize(it).trim('(', ')', '[', ']').trim() }
            .firstOrNull { it.isNotEmpty() }

    fun isStrictMatch(local: LocalTrackInfo, nav: NavidromeSong): Boolean {
        val localTitle = normalize(local.title)
        val navTitle = normalize(nav.title)
        if (localTitle.isEmpty() || localTitle != navTitle) return false

        val localAlbum = normalize(local.album)
        val navAlbum = normalize(nav.album)
        if (localAlbum.isEmpty() || localAlbum != navAlbum) return false

        val localArtistFull = normalize(local.artists.joinToString(", "))
        val navArtistFull = normalize(nav.artist)
        if (localArtistFull.isEmpty() || navArtistFull.isEmpty()) return false

        // Navidrome often appends composer/songwriter credits after " • " (e.g. "Artist • Real Name")
        // or exposes only the lead artist while the local file lists all featured artists.
        val navPrimaryArtist = nav.artist.substringBefore(" • ").trim()
        val localTokens = artistTokens(local.artists)
        val navTokens = artistTokens(listOf(nav.artist))
        val navPrimaryTokens = artistTokens(listOf(navPrimaryArtist))
        val leadMatches = firstArtistToken(local.artists) != null &&
            firstArtistToken(local.artists) == firstArtistToken(listOf(navPrimaryArtist))
        val artistMatches = localArtistFull == navArtistFull ||
            localArtistFull == normalize(navPrimaryArtist) ||
            localTokens == navTokens ||
            (navPrimaryTokens.isNotEmpty() && localTokens == navPrimaryTokens) ||
            (leadMatches && navPrimaryTokens.isNotEmpty() && localTokens.containsAll(navPrimaryTokens))
        if (!artistMatches) return false

        if (local.durationSec <= 0 || nav.durationSec <= 0) return false
        return abs(local.durationSec - nav.durationSec) <= DURATION_TOLERANCE_SEC
    }

    fun findBestMatch(local: LocalTrackInfo, candidates: List<NavidromeSong>): NavidromeSong? =
        candidates
            .filter { isStrictMatch(local, it) }
            .minByOrNull { abs(local.durationSec - it.durationSec) }

    private val ArtistSplitRegex = Regex("""[,;&•/]+""")
}

data class NavidromeLocalSyncResult(
    val checked: Int = 0,
    val matched: Int = 0,
    val likesSynced: Int = 0,
    val scrobblesSent: Int = 0,
    val duplicateDownloadsRemoved: Int = 0,
)

data class NavidromeLocalSyncState(
    val running: Boolean = false,
    val checked: Int = 0,
    val total: Int = 0,
    val matched: Int = 0,
)

/**
 * Matches local phone audio files (`LOCAL_*`) against your signed-in Navidrome library using strict
 * Title + Artist + Album + Duration equality. Matched songs are merged into a single
 * `svc:navidrome:<id>` entry keeping `localUri` + `isLocal = true`, and any redundant ExoPlayer
 * downloads for matched tracks are immediately canceled/removed.
 */
@Singleton
class NavidromeLocalSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val downloadUtil: Lazy<DownloadUtil>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(NavidromeLocalSyncState())
    val state: StateFlow<NavidromeLocalSyncState> = _state.asStateFlow()

    fun syncInBackground() {
        scope.launch {
            runCatching { syncLocalSongs() }
                .onFailure { Timber.w(it, "Background Navidrome local sync failed") }
        }
    }

    suspend fun syncLocalSongs(): NavidromeLocalSyncResult {
        if (OfflineMode.isOn || !context.isInternetConnected()) return NavidromeLocalSyncResult()
        val nav = ServiceIntegrationBackend.module(ServiceIds.NAVIDROME) as? NavidromeModule
            ?: return NavidromeLocalSyncResult()
        if (nav.accountState() !is AccountState.SignedIn) return NavidromeLocalSyncResult()

        NavidromeAccess.refresh()
        return mutex.withLock {
            val unlinked = database.unlinkedLocalPhoneSongs()
            val alreadyLinked = database.linkedNavidromeLocalSongs()
            val knownNavByTitle: Map<String, List<NavidromeSong>> = database.unlinkedNavidromeSongs()
                .filterNot { it.id in NavidromeAccess.hidden.value }
                .mapNotNull { dbSong ->
                    val rawId = NavidromeModule.extractSongId(dbSong.id) ?: return@mapNotNull null
                    NavidromeSong(
                        id = rawId,
                        title = dbSong.song.title,
                        artist = dbSong.artists.joinToString("; ") { it.name },
                        artistId = dbSong.artists.firstOrNull()?.id?.substringAfter("svc:${ServiceIds.NAVIDROME}:art:", "")?.takeIf { it.isNotBlank() },
                        album = dbSong.song.albumName ?: dbSong.album?.title,
                        albumId = dbSong.song.albumId?.substringAfter("svc:${ServiceIds.NAVIDROME}:alb:", "")?.takeIf { it.isNotBlank() },
                        durationSec = dbSong.song.duration,
                        genre = dbSong.song.genre,
                        coverArtUrl = dbSong.song.thumbnailUrl,
                        starred = dbSong.song.liked,
                        playCount = if (dbSong.song.totalPlayTime > 0L) 1 else 0,
                    )
                }
                .groupBy { NavidromeLocalMatcher.normalize(it.title) }

            _state.value = NavidromeLocalSyncState(running = true, checked = 0, total = unlinked.size, matched = 0)
            try {
                var matchedCount = 0
                var likesSynced = 0
                var scrobblesSent = 0
                var duplicatesRemoved = 0
                var checkedCount = 0
                val toRemoveDownloads = LinkedHashSet<String>()

                if (unlinked.isNotEmpty()) {
                    val searchCache = ConcurrentHashMap<String, List<NavidromeSong>>()
                    val gate = Semaphore(SEARCH_CONCURRENCY)

                    val pairs: List<Pair<Song, NavidromeSong?>> = coroutineScope {
                        unlinked.map { localSong ->
                            async(Dispatchers.IO) {
                                val info = NavidromeLocalMatcher.LocalTrackInfo(
                                    title = localSong.song.title,
                                    artists = localSong.artists.map { it.name },
                                    album = localSong.song.albumName ?: localSong.album?.title,
                                    durationSec = localSong.song.duration,
                                )
                                val normTitle = NavidromeLocalMatcher.normalize(info.title)
                                var match: NavidromeSong? = null

                                if (normTitle.isNotEmpty() && info.durationSec > 0 && !info.album.isNullOrBlank()) {
                                    // 1. Instant zero-network check against already-known Navidrome tracks in Room
                                    val localDbCandidates = knownNavByTitle[normTitle].orEmpty()
                                    match = NavidromeLocalMatcher.findBestMatch(info, localDbCandidates)

                                    // 2. Query Navidrome search3 by repaired title (cached per normalized title)
                                    val searchTitle = NavidromeLocalMatcher.repairMojibake(info.title)
                                    if (match == null) {
                                        val titleCandidates = searchCache[normTitle] ?: gate.withPermit {
                                            searchCache[normTitle] ?: runCatching {
                                                nav.searchLibrary(query = searchTitle, limit = 40).songs
                                            }.getOrDefault(emptyList()).also { searchCache[normTitle] = it }
                                        }
                                        match = NavidromeLocalMatcher.findBestMatch(info, titleCandidates)
                                    }

                                    // 3. Fallback search by title + primary artist for common/short titles that overflowed 40 hits
                                    if (match == null) {
                                        val primaryArtist = info.artists.firstOrNull()?.trim().orEmpty()
                                        if (primaryArtist.isNotEmpty()) {
                                            val fallbackKey = "$normTitle|${NavidromeLocalMatcher.normalize(primaryArtist)}"
                                            val fallbackCandidates = searchCache[fallbackKey] ?: gate.withPermit {
                                                searchCache[fallbackKey] ?: runCatching {
                                                    nav.searchLibrary(query = "$searchTitle $primaryArtist", limit = 40).songs
                                                }.getOrDefault(emptyList()).also { searchCache[fallbackKey] = it }
                                            }
                                            match = NavidromeLocalMatcher.findBestMatch(info, fallbackCandidates)
                                        }
                                    }
                                }

                                checkedCount++
                                _state.value = _state.value.copy(checked = checkedCount)
                                localSong to match
                            }
                        }.awaitAll()
                    }

                    val claimedNavIds = HashSet<String>()
                    val zone = ZoneId.systemDefault()
                    val activeDownloadIds = downloadUtil.get().downloadStates.keys.toSet()

                    for ((localSong, navSong) in pairs) {
                        if (navSong == null) continue
                        val navMediaId = NavidromeModule.songMediaId(navSong.id)
                        if (!claimedNavIds.add(navMediaId)) continue

                        val latestPlayMs = database.latestEventTimestamp(localSong.id)
                            ?.atZone(zone)
                            ?.toInstant()
                            ?.toEpochMilli()

                        val merged = runCatching {
                            database.mergeLocalSongIntoNavidrome(
                                localSong = localSong,
                                navMetadata = navSong.toMediaMetadata(),
                                navStarred = navSong.starred,
                                navGenre = navSong.genre,
                            )
                        }.onFailure {
                            Timber.w(it, "Failed to merge local song %s into %s", localSong.id, navMediaId)
                        }.getOrDefault(false)

                        if (!merged) continue
                        matchedCount++
                        _state.value = _state.value.copy(matched = matchedCount)

                        if (navMediaId in activeDownloadIds) {
                            toRemoveDownloads += navMediaId
                        }

                        // Two-way star sync: local like -> Navidrome star
                        if (localSong.song.liked && !navSong.starred) {
                            if (runCatching { nav.setTrackLiked(navSong.id, true) }.getOrDefault(false)) {
                                likesSynced++
                            }
                        } else if (!localSong.song.liked && navSong.starred) {
                            likesSynced++
                        }

                        // Sync unrecorded local play history to Navidrome if Navidrome has 0 plays
                        if ((localSong.song.totalPlayTime > 0L || latestPlayMs != null) && navSong.playCount == 0) {
                            val ts = latestPlayMs ?: System.currentTimeMillis()
                            if (runCatching { nav.scrobble(navSong.id, submission = true, timeMs = ts) }.getOrDefault(false)) {
                                scrobblesSent++
                            }
                        }
                    }
                }

                // Reconcile likes AND clean up any duplicate ExoPlayer downloads for already-linked songs
                if (alreadyLinked.isNotEmpty()) {
                    val activeDownloadIds = downloadUtil.get().downloadStates.keys.toSet()
                    val starredIds = runCatching { nav.starredItems().songs.mapTo(HashSet()) { it.id } }.getOrNull()
                    for (song in alreadyLinked) {
                        if (song.id in activeDownloadIds) {
                            toRemoveDownloads += song.id
                            database.query { clearSongDownloadedFlag(song.id) }
                        }
                        if (starredIds != null) {
                            val navId = NavidromeModule.extractSongId(song.id) ?: continue
                            val remoteStarred = navId in starredIds
                            if (song.song.liked && !remoteStarred) {
                                if (runCatching { nav.setTrackLiked(navId, true) }.getOrDefault(false)) {
                                    likesSynced++
                                }
                            } else if (!song.song.liked && remoteStarred) {
                                database.query {
                                    update(song.song.copy(liked = true, likedDate = song.song.likedDate ?: LocalDateTime.now()))
                                }
                                likesSynced++
                            }
                        }
                    }
                }

                if (toRemoveDownloads.isNotEmpty()) {
                    duplicatesRemoved = toRemoveDownloads.size
                    withContext(Dispatchers.Main) {
                        toRemoveDownloads.forEach { mediaId ->
                            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, mediaId, false)
                        }
                    }
                }

                NavidromeLocalSyncResult(
                    checked = unlinked.size,
                    matched = matchedCount,
                    likesSynced = likesSynced,
                    scrobblesSent = scrobblesSent,
                    duplicateDownloadsRemoved = duplicatesRemoved,
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _state.value = _state.value.copy(running = false)
            }
        }
    }

    companion object {
        private const val SEARCH_CONCURRENCY = 4
    }
}
