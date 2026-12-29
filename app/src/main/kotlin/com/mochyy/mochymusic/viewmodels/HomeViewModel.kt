// HomeViewModel.kt

package com.mochyy.mochymusic.viewmodels

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.CatalogArtistRef as Artist
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import kotlinx.coroutines.flow.combine
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.module.catalog.BrowseEndpoint
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.filterExplicit
import com.mochyy.mochymusic.module.catalog.filterVideoSongs
import com.mochyy.mochymusic.module.catalog.filterYoutubeShorts
import com.mochyy.mochymusic.module.catalog.ChartsPage
import com.mochyy.mochymusic.module.catalog.ExplorePage
import com.mochyy.mochymusic.module.catalog.HomePage
import com.mochyy.mochymusic.module.catalog.ArtistPage
import com.mochyy.mochymusic.backend.completed
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.HideVideoSongsKey
import com.mochyy.mochymusic.constants.HideYoutubeShortsKey
import com.mochyy.mochymusic.constants.OfflineModeKey
import com.mochyy.mochymusic.constants.InnerTubeCookieKey
import com.mochyy.mochymusic.constants.PageIdKey
import com.mochyy.mochymusic.constants.AuthUserKey
import com.mochyy.mochymusic.constants.QuickPicks
import com.mochyy.mochymusic.constants.QuickPicksKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.db.entities.SpeedDialItem
import com.mochyy.mochymusic.extensions.filterVideoSongs
import com.mochyy.mochymusic.extensions.toEnum
import com.mochyy.mochymusic.models.ArtistGroup
import com.mochyy.mochymusic.models.SimilarRecommendation
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.utils.ArtistVideos
import com.mochyy.mochymusic.utils.FeedVideoKind
import com.mochyy.mochymusic.utils.HomeVideo
import com.mochyy.mochymusic.utils.AiMusicFilter
import com.mochyy.mochymusic.utils.NotRecommended
import com.mochyy.mochymusic.utils.RecommendationFilter
import com.mochyy.mochymusic.utils.isAiMusic
import com.mochyy.mochymusic.utils.withoutAi
import com.mochyy.mochymusic.utils.SongVersions
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import com.mochyy.mochymusic.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import com.mochyy.mochymusic.constants.LastPlayedLikedSongsTimeKey
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.ui.screens.recap.RecapStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DailyDiscoverItem(
    val seed: Song,
    val recommendation: CatalogItem,
    val relatedEndpoint: BrowseEndpoint?
)

@kotlinx.serialization.Serializable
data class CommunityPlaylistItem(
    val playlist: PlaylistItem,
    val songs: List<SongItem>
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
    musicImportService: com.mochyy.mochymusic.importer.MusicImportService,
) : ViewModel() {
    private val homeFeedCache = HomeFeedCache(context)

    val isRefreshing = MutableStateFlow(false)
    val isLoading = MutableStateFlow(false)

    private val quickPicksEnum = context.dataStore.data.map {
        it[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS)
    }.distinctUntilChanged()

    val quickPicks = MutableStateFlow<List<LocalItem>?>(null)
    val dailyDiscover = MutableStateFlow<List<DailyDiscoverItem>?>(null)
    val forgottenFavorites = MutableStateFlow<List<Song>?>(null)
    val keepListening = MutableStateFlow<List<LocalItem>?>(null)
    val similarRecommendations = MutableStateFlow<List<SimilarRecommendation>?>(null)
    val accountPlaylists = MutableStateFlow<List<PlaylistItem>?>(null)
    val localPlaylists = MutableStateFlow<List<com.mochyy.mochymusic.db.entities.Playlist>?>(null)

    // a new install's hero, one song from each artist picked in onboarding until there's history, null while it's being asked for, empty when there's nothing to ask or the asking failed
    val starterSongs = MutableStateFlow<List<StarterSong>?>(null)

    /** Library artists (onboarding's picks on a new install), for the hero before there's any history. */
    val libraryArtists = database.artists(com.mochyy.mochymusic.constants.ArtistSortType.CREATE_DATE, true)
        .map { artists -> artists.filter { it.artist.isYouTubeArtist }.take(5) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())
    val homePage = MutableStateFlow<HomePage?>(null)
    val userRecommendedSongs = MutableStateFlow<List<SongItem>>(emptyList())
    val promotedHomeSectionIndex = MutableStateFlow<Int?>(null)
    val explorePage = MutableStateFlow<ExplorePage?>(null)
    val communityPlaylists = MutableStateFlow<List<CommunityPlaylistItem>?>(null)
    val selectedChip = MutableStateFlow<HomePage.Chip?>(null)
    private val previousHomePage = MutableStateFlow<HomePage?>(null)

    val recentlyPlayed = MutableStateFlow<List<LocalItem>?>(null)

    val mostPlayedSongsForHome = MutableStateFlow<List<Song>?>(null)

    val recentHistorySongs = MutableStateFlow<List<Song>?>(null)

    // prepare the reel away from the first frame and only while the carousel needs it
    val gachaPool = combine(
        mostPlayedSongsForHome, forgottenFavorites, dailyDiscover, recentHistorySongs, keepListening,
    ) { mostPlayed, favorites, discover, history, listening ->
        buildList<MediaMetadata> {
            mostPlayed?.forEach { add(it.toMediaMetadata()) }
            favorites?.forEach { add(it.toMediaMetadata()) }
            discover?.forEach { pick -> (pick.recommendation as? SongItem)?.let { add(it.toMediaMetadata()) } }
            history?.forEach { add(it.toMediaMetadata()) }
            listening?.forEach { if (it is Song) add(it.toMediaMetadata()) }
        }.filter { !it.thumbnailUrl.isNullOrEmpty() }.distinctBy { it.id }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val artistListItems = MutableStateFlow<List<ArtistGroup>?>(null)

    val allTimeHits = MutableStateFlow<List<CatalogItem>?>(null)

    val liveShows = MutableStateFlow<List<HomeVideo>?>(null)
    val musicVideos = MutableStateFlow<List<HomeVideo>?>(null)

    /** "Because you like", "More like", genre and new-release rows, in the order Home shows them */
    val homeCategories = MutableStateFlow<List<HomeCategory>?>(null)
    private val categoryParts = ConcurrentHashMap<HomeCategory.Kind, List<HomeCategory>>()

    /** name of the installed service module currently replacing Home & algorithm (e.g. "Spotify", "Apple Music"), or null for default catalog */
    val activeHomeServiceName = MutableStateFlow<String?>(null)

    /** "Your mixes": six mood mixes grown from your liked songs, library and what you've been playing */
    val yourMixes = MutableStateFlow<List<HomeMix>?>(null)
    private var yourMixesJob: Job? = null
    @Volatile
    private var yourMixesBuiltAt = 0L

    /** true while new mixes are being made, so Home can say so instead of showing nothing */
    val yourMixesLoading = MutableStateFlow(false)

    /** the mixes already kept in the library, by [YourMixesBuilder.savedKey], so their button shows a tick */
    val savedMixKeys = MutableStateFlow<Set<String>>(emptySet())

    /** "mixes of your artists": a few mixes grown from the genres and artists you have the most of */
    val styleMixes = MutableStateFlow<List<HomeMix>?>(null)

    /** the ids of the mixes kept as playlists that renew every week */
    val liveMixIds = MutableStateFlow<Set<String>>(emptySet())

    // keep video shelf flows lazy so offscreen home tabs stop holding active background combines
    val feedVideoKinds: StateFlow<Map<Int, FeedVideoKind>> = homePage
        .map { page ->
            page?.sections.orEmpty()
                .mapIndexedNotNull { index, section ->
                    ArtistVideos.feedShelfKind(section.title, section.items)?.let { index to it }
                }
                .toMap()
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    val feedVideoRows: StateFlow<Map<Int, List<HomeVideo>>> = combine(homePage, feedVideoKinds) { page, kinds ->
        page?.sections.orEmpty()
            .mapIndexedNotNull { index, section ->
                if (kinds[index] != FeedVideoKind.Other) return@mapIndexedNotNull null
                index to section.items.filterIsInstance<SongItem>().map(ArtistVideos::feedVideo)
            }
            .toMap()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    val liveRow: StateFlow<List<HomeVideo>?> = combine(liveShows, homePage, feedVideoKinds) { own, page, kinds ->
        ArtistVideos.merge(own, feedVideos(page, kinds, FeedVideoKind.Live))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val musicVideoRow: StateFlow<List<HomeVideo>?> = combine(musicVideos, homePage, feedVideoKinds) { own, page, kinds ->
        ArtistVideos.merge(own, feedVideos(page, kinds, FeedVideoKind.MusicVideos))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    private fun feedVideos(page: HomePage?, kinds: Map<Int, FeedVideoKind>, kind: FeedVideoKind): List<HomeVideo> =
        page?.sections.orEmpty().flatMapIndexed { index, section ->
            if (kinds[index] == kind) section.items.filterIsInstance<SongItem>().map(ArtistVideos::feedVideo) else emptyList()
        }

    // one fetch per artist page per load, shared by every row that reads one
    private val artistPages = ConcurrentHashMap<String, Deferred<ArtistPage?>>()

    private suspend fun artistPage(id: String): ArtistPage? {
        val page = artistPages.computeIfAbsent(id) {
            viewModelScope.async(Dispatchers.IO) { CatalogBackend.artist(id).getOrNull() }
        }.await()
        // a failed fetch shouldn't stick for the rest of the load
        if (page == null) artistPages.remove(id)
        return page
    }

    private val recommender = HomeRecommender(database, ::artistPage)
    private val signals = ListeningSignals(context)
    private val yourMixesBuilder = YourMixesBuilder(context, database)

    val allLocalItems = MutableStateFlow<List<LocalItem>>(emptyList())
    val allYtItems = MutableStateFlow<List<CatalogItem>>(emptyList())

    val lastPlayedSong = database.recentEvents(1)
        .map { it.firstOrNull()?.song?.toMediaMetadata() }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    // what you pinned, the same pins Library shows; Home lists them in their own row
    val pinnedItems: StateFlow<List<CatalogItem>> = database.pinnedItems()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    // youtube's own speed dial shelf, pulled out of the feed so it can live behind the hero
    private val youTubeSpeedDial = homePage
        .map { page -> page?.sections?.firstOrNull { it.isSpeedDial }?.items.orEmpty() }
        .distinctUntilChanged()

    // your pins first, then youtube's speed dial; only a short one gets topped up from what you play
    val speedDialItems: StateFlow<List<CatalogItem>> =
        combine(
            pinnedItems,
            youTubeSpeedDial,
            keepListening,
            quickPicks
        ) { pinned, fromYouTube, keepListening, quick ->
            val filled = (pinned + fromYouTube).distinctBy { it.id }.toMutableList()
            val targetSize = 27

            if (filled.size < targetSize) {

                keepListening?.let { k ->
                    val needed = targetSize - filled.size
                    val available = k.filter { item ->
                        filled.none { p -> p.id == item.id }
                    }.mapNotNull { item ->
                        when (item) {
                            is Song -> SongItem(
                                id = item.id,
                                title = item.title,
                                artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                thumbnail = item.thumbnailUrl ?: "",
                                explicit = false
                            )
                            is Album -> AlbumItem(
                                browseId = item.id,
                                playlistId = item.album.playlistId ?: "",
                                title = item.title,
                                artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                year = item.album.year,
                                thumbnail = item.thumbnailUrl ?: ""
                            )
                            is com.mochyy.mochymusic.db.entities.Playlist -> com.mochyy.mochymusic.module.catalog.PlaylistItem(
                                id = item.id,
                                title = item.title,
                                author = Artist(name = context.getString(R.string.ui_local_playlist), id = null),
                                songCountText = context.resources.getQuantityString(R.plurals.n_song, item.songCount, item.songCount),
                                thumbnail = item.thumbnails.firstOrNull() ?: "",
                                playEndpoint = null,
                                shuffleEndpoint = null,
                                radioEndpoint = null
                            )
                            else -> null
                        }
                    }
                    filled.addAll(available.take(needed))
                }
            }

            if (filled.size < targetSize) {

                quick?.let { q ->
                    val needed = targetSize - filled.size
                    val available = q.filter { item ->
                        filled.none { p -> p.id == item.id }
                    }.mapNotNull { item ->
                        when (item) {
                            is Song -> SongItem(
                                id = item.id,
                                title = item.title,
                                artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                thumbnail = item.thumbnailUrl ?: "",
                                explicit = false
                            )
                            is com.mochyy.mochymusic.db.entities.Playlist -> com.mochyy.mochymusic.module.catalog.PlaylistItem(
                                id = item.id,
                                title = item.title,
                                author = Artist(name = context.getString(R.string.ui_local_playlist), id = null),
                                songCountText = context.resources.getQuantityString(R.plurals.n_song, item.songCount, item.songCount),
                                thumbnail = item.thumbnails.firstOrNull() ?: "",
                                playEndpoint = null,
                                shuffleEndpoint = null,
                                radioEndpoint = null
                            )
                            else -> null
                        }
                    }
                    filled.addAll(available.take(needed))
                }
            }

            filled
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val accountName = MutableStateFlow(context.getString(R.string.ui_account_guest))
    val accountImageUrl = MutableStateFlow<String?>(null)

    fun togglePin(item: CatalogItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val speedDialItem = SpeedDialItem.fromYTItem(item)
            val isPinned = database.speedDialDao.isPinned(speedDialItem.id).first()
            if (isPinned) {
                database.speedDialDao.delete(speedDialItem.id)
            } else {
                database.pinToSpeedDial(speedDialItem)
            }
        }
    }

    // load local playlist tracks inside the viewmodel so composables never issue room queries directly
    fun loadPlaylistSongs(playlistId: String, onLoaded: (List<com.mochyy.mochymusic.db.entities.PlaylistSong>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val songs = database.playlistSongs(playlistId).first()
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onLoaded(songs)
            }
        }
    }

    private suspend fun getDailyDiscover() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)

        // fetch bounded seed pools in parallel instead of loading every liked song in the library
        val (recent, mostPlayed, likedSongs) = kotlinx.coroutines.coroutineScope {
            val recentDef = async(Dispatchers.IO) { database.recentEvents(100).first().map { it.song }.distinctBy { it.id } }
            val mostDef = async(Dispatchers.IO) { database.mostPlayedSongs(0L, limit = 20).first() }
            val likedDef = async(Dispatchers.IO) { database.randomLikedSongs(20) }
            Triple(recentDef.await(), mostDef.await(), likedDef.await())
        }
        if (recent.isEmpty() && likedSongs.isEmpty()) return

        // seeds from three directions so the cards don't all orbit one song, somthing you liked, something you play all the time and something you played just now, one seed per artist
        val hidden = NotRecommended.songs
        val seeds = buildList<Song> {
            fun takeFrom(songs: List<Song>, count: Int) {
                songs.shuffled()
                    .filter { song ->
                        song.id !in hidden &&
                            none { it.id == song.id } &&
                            none { it.artists.firstOrNull()?.id == song.artists.firstOrNull()?.id }
                    }
                    .take(count)
                    .forEach { add(it) }
            }
            takeFrom(likedSongs, 2)
            takeFrom(mostPlayed.take(20), 2)
            takeFrom(recent.take(15), 2)
            if (size < 5) takeFrom(recent, 5 - size)
        }

        // anything you've already heard isn't much of a discovery
        val heard = database.allPlayedSongIds().toHashSet()
        val hideAi = hidesAi()
        val items = java.util.Collections.synchronizedList(mutableListOf<DailyDiscoverItem>())

        kotlinx.coroutines.coroutineScope {
            seeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = CatalogBackend.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    if (endpoint != null) {
                        CatalogBackend.related(endpoint).onSuccess { page ->
                            val candidates = page.songs.filter { item ->
                                item.id != seed.id && item.id !in hidden &&
                                    !(hideVideoSongs && item.isVideoSong) &&
                                    !(hideExplicit && item.explicit) &&
                                    !(hideAi && item.isAiMusic())
                            }
                            val recommendation = candidates.filter { it.id !in heard }.shuffled().firstOrNull()
                                ?: candidates.shuffled().firstOrNull()

                            if (recommendation != null) {
                                items.add(
                                    DailyDiscoverItem(
                                        seed = seed,
                                        recommendation = recommendation,
                                        relatedEndpoint = endpoint
                                    )
                                )
                            }
                        }
                    }
                }
            }.forEach { it.join() }
        }

        // an empty result means the requests failed not that there's nothing to show, one card per artist so a single act can't take over the hero
        val found = items.toList()
            .distinctBy { it.recommendation.id }
            .distinctBy { (it.recommendation as? SongItem)?.artists?.firstOrNull()?.name ?: it.recommendation.id }
        if (found.isNotEmpty()) dailyDiscover.value = found.shuffled()
    }

    private suspend fun getQuickPicks() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        when (quickPicksEnum.first()) {
            QuickPicks.QUICK_PICKS -> {
                val thirtyDaysAgo = System.currentTimeMillis() - 86400000L * 30L
                val topSongs = database.mostPlayedSongs(fromTimeStamp = thirtyDaysAgo, limit = 20)
                    .first()
                    .filterVideoSongs(hideVideoSongs)
                    .filterNot { it.id in NotRecommended }

                quickPicks.value = topSongs.distinctBy { it.id }.take(20)
            }
            QuickPicks.LAST_LISTEN -> {
                val song = database.recentEvents(1).first().firstOrNull()?.song
                if (song != null && database.hasRelatedSongs(song.id)) {
                    val hideAi = hidesAi()
                    quickPicks.value = database.getRelatedSongs(song.id).first().filterVideoSongs(hideVideoSongs)
                        .filterNot { it.id in NotRecommended || (hideAi && it.isAiMusic()) }.shuffled().take(20)
                }
            }
        }
    }

    private suspend fun getCommunityPlaylists() {
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 4
        val artistSeeds = database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .shuffled().take(3)
        val songSeeds = database.mostPlayedSongs(fromTimeStamp, limit = 5).first()
            .shuffled().take(2)

        val candidatePlaylists = java.util.Collections.synchronizedList(mutableListOf<PlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            artistSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    artistPage(seed.id)?.let { page ->
                        page.sections.forEach { section ->
                            section.items.filterIsInstance<PlaylistItem>().forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" &&
                                    playlist.author?.name != "YouTube" &&
                                    playlist.author?.name != "Playlist" &&
                                    playlist.author?.name != seed.artist.name &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }
                }
            }

            songSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = CatalogBackend.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    if (endpoint != null) {
                        CatalogBackend.related(endpoint).onSuccess { page ->
                            page.playlists.forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" &&
                                    playlist.author?.name != "YouTube" &&
                                    playlist.author?.name != "Playlist" &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }
                }
            }
        }

        val uniqueCandidates = candidatePlaylists.distinctBy { it.id }.shuffled().take(5)

        val playlists = java.util.Collections.synchronizedList(mutableListOf<CommunityPlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            uniqueCandidates.map { playlist ->
                launch(Dispatchers.IO) {
                    CatalogBackend.playlist(playlist.id).onSuccess { page ->
                        val songs = page.songs.take(10)
                        if (songs.isNotEmpty()) {

                            val songCountText = page.playlist.songCountText ?: playlist.songCountText
                            val updatedPlaylist = playlist.copy(songCountText = songCountText)
                            playlists.add(CommunityPlaylistItem(updatedPlaylist, songs))
                        }
                    }
                }
            }.forEach { it.join() }
        }

        // a failed fetch used to overwrite the cached section with nothing, which is how from the community vanished until the next lucky refresh
        val hideAi = hidesAi()
        val kept = playlists.mapNotNull { item ->
            if (hideAi && item.playlist.isAiMusic()) return@mapNotNull null
            item.copy(songs = item.songs.withoutAi(hideAi)).takeIf { it.songs.isNotEmpty() }
        }
        if (kept.isNotEmpty()) {
            val fresh = kept.shuffled()
            communityPlaylists.value = fresh
            homeFeedCache.saveCommunityPlaylists(fresh)
        }
    }

    private suspend fun loadRecentlyPlayed() {
        val songs = database.recentlyPlayedSongs(limit = 8).first()
        val albums = database.recentlyPlayedAlbums(limit = 6).first()
        val playlists = database.recentlyPlayedPlaylists(limit = 6).first()

        val merged = mutableListOf<LocalItem>()
        val maxLen = maxOf(songs.size, albums.size, playlists.size)
        for (i in 0 until maxLen) {
            songs.getOrNull(i)?.let { merged.add(it) }
            albums.getOrNull(i)?.let { merged.add(it) }
            playlists.getOrNull(i)?.let { merged.add(it) }
        }

        val lastPlayedLikedSongs = context.dataStore.get(LastPlayedLikedSongsTimeKey, 0L)
        if (System.currentTimeMillis() - lastPlayedLikedSongs < 86400000L * 7) {
            val likedCount = database.likedSongsCount().first()
            val likedPlaylistEntity = com.mochyy.mochymusic.db.entities.Playlist(
                playlist = com.mochyy.mochymusic.db.entities.PlaylistEntity(id = "liked", name = context.getString(R.string.liked), thumbnailUrl = likedCoverImage()),
                songCount = likedCount,
                songThumbnails = listOf()
            )
            merged.removeAll { it.id == "liked" }
            merged.add(0, likedPlaylistEntity)
        }

        recentlyPlayed.value = merged.distinctBy { it.id }.take(15)
    }

    private suspend fun loadMostPlayedForHome() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val thirtyDaysAgo = System.currentTimeMillis() - 86400000L * 30L
        mostPlayedSongsForHome.value = database.mostPlayedSongs(fromTimeStamp = thirtyDaysAgo, limit = 20)
            .first()
            .filterVideoSongs(hideVideoSongs)
            .distinctBy { it.id }
            .take(20)
    }

    private suspend fun loadRecentHistory() {
        recentHistorySongs.value = database.recentEvents(15).first().map { it.song }.distinctBy { it.id }
    }

    private suspend fun loadAllTimeHits() {

        var page = CatalogBackend.getChartsPage().onFailure { reportException(it) }.getOrNull()
        var section = page?.sections?.firstOrNull { it.chartType == ChartsPage.ChartType.TOP }
            ?: page?.sections?.firstOrNull { it.items.isNotEmpty() }
        if (section == null) {
            delay(1500)
            page = CatalogBackend.getChartsPage().onFailure { reportException(it) }.getOrNull()
            section = page?.sections?.firstOrNull { it.chartType == ChartsPage.ChartType.TOP }
                ?: page?.sections?.firstOrNull { it.items.isNotEmpty() }
        }
        // a chart is a list of songs here, even when YouTube ranks the videos
        val hits = section?.items?.distinctBy { it.id }?.withoutAi(hidesAi())?.take(20)?.let { SongVersions.preferSongs(it) }
        if (!hits.isNullOrEmpty()) {
            allTimeHits.value = hits
            homeFeedCache.saveAllTimeHits(hits)
        }
    }

    // live shows and music videos for you, the videos and live performances shelves off the pages of the artists you've played most this month, dealt out one artist at a time
    private suspend fun loadArtistVideos() {
        // the same switch that keeps video versions out of every other list
        if (context.dataStore.get(HideVideoSongsKey, false)) {
            liveShows.value = null
            musicVideos.value = null
            return
        }
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)

        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 30
        val artists = database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .sortedByDescending { it.timeListened ?: 0 }
            .take(6)
        if (artists.isEmpty()) return

        val perArtist = coroutineScope {
            artists.map { artist ->
                async(Dispatchers.IO) {
                    val shelves = ArtistVideos.shelves(artistPage(artist.id)?.sections.orEmpty())
                    // a few of each artist's six most popular, so a refresh doesn't show the same three
                    fun pick(videos: List<SongItem>) = videos.filterExplicit(hideExplicit)
                        .take(6).shuffled().take(3)
                        .map { ArtistVideos.homeVideo(it, artist.artist.name) }
                    pick(shelves.liveShows) to pick(shelves.musicVideos)
                }
            }.awaitAll()
        }

        val live = ArtistVideos.interleave(perArtist.map { it.first }, limit = 12).distinctBy { it.item.id }
        val liveIds = live.mapTo(HashSet()) { it.item.id }
        val official = ArtistVideos.interleave(
            perArtist.map { (_, videos) -> videos.filterNot { it.item.id in liveIds } },
            limit = 12,
        ).distinctBy { it.item.id }

        // nothing back (offline mid-load, a hiccup) keeps what's already on screen
        if (live.isNotEmpty()) {
            liveShows.value = live
            homeFeedCache.saveLiveShows(live)
        }
        if (official.isNotEmpty()) {
            musicVideos.value = official
            homeFeedCache.saveMusicVideos(official)
        }
    }

    /** Home's recommendation rows. each kind shows as soon as it's ready rather than waiting on the slowest */
    private suspend fun loadCategories() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val profile = recommender.profile(signals)
        val artistSeeds = profile.topArtists.take(8).shuffled().take(3)

        supervisorScope {
            launchSafely {
                publishCategories(
                    HomeCategory.Kind.BecauseYouLike,
                    recommender.becauseYouLike(profile, profile.songSeeds.take(4), hideExplicit),
                )
            }
            launchSafely {
                publishCategories(
                    HomeCategory.Kind.MoreLikeArtist,
                    recommender.moreLike(profile, artistSeeds, hideExplicit),
                )
            }
            launchSafely {
                val genres = recommender.genres(profile, hideExplicit)
                publishCategories(HomeCategory.Kind.YourGenre, genres.filter { it.kind == HomeCategory.Kind.YourGenre })
                publishCategories(HomeCategory.Kind.NewGenre, genres.filter { it.kind == HomeCategory.Kind.NewGenre })
            }
            launchSafely {
                recommender.newFromArtists(profile, hideExplicit)?.let {
                    publishCategories(HomeCategory.Kind.NewFromArtists, listOf(it))
                }
            }
        }
        homeCategories.value?.let { homeFeedCache.saveCategories(it) }
    }

    // an empty result is a failed request, so the rows already on screen stay
    @Synchronized
    private fun publishCategories(kind: HomeCategory.Kind, found: List<HomeCategory>) {
        val hideAi = hidesAi()
        val rows = found.mapNotNull { row -> row.copy(items = row.items.withoutAi(hideAi)).takeIf { it.items.isNotEmpty() } }
        if (rows.isEmpty()) return
        categoryParts[kind] = rows
        homeCategories.value = HomeRecommender.arrange(categoryParts.toMap())
    }

    private suspend fun loadLocalDataPhase() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val picksOn = com.mochyy.mochymusic.modules.graph.AppRoutes.isLive(com.mochyy.mochymusic.modules.graph.Slot.Picks)
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2

        // run independent local room queries in parallel to cut home startup latency
        coroutineScope {
            val quickJob = launch(Dispatchers.IO) { if (picksOn) getQuickPicks() else quickPicks.value = emptyList() }
            val recentJob = launch(Dispatchers.IO) { loadRecentlyPlayed() }
            val mostJob = launch(Dispatchers.IO) { if (picksOn) loadMostPlayedForHome() else mostPlayedSongsForHome.value = emptyList() }
            val historyJob = launch(Dispatchers.IO) { loadRecentHistory() }
            val forgottenDef = async(Dispatchers.IO) {
                if (!picksOn) emptyList() else database.forgottenFavorites().first().distinctBy { it.id }
                    .filterVideoSongs(hideVideoSongs).shuffled().take(20)
            }
            val keepSongsDef = async(Dispatchers.IO) {
                if (!picksOn) emptyList() else database.mostPlayedSongs(fromTimeStamp, limit = 15, offset = 5).first()
                    .filterVideoSongs(hideVideoSongs).shuffled().take(10)
            }
            val keepAlbumsDef = async(Dispatchers.IO) {
                if (!picksOn) emptyList() else database.mostPlayedAlbums(fromTimeStamp, limit = 8, offset = 2).first()
                    .filter { it.album.thumbnailUrl != null }.shuffled().take(5)
            }
            val keepArtistsDef = async(Dispatchers.IO) {
                if (!picksOn) emptyList() else database.mostPlayedArtists(fromTimeStamp).first()
                    .filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }.shuffled().take(5)
            }
            val playlistsDef = async(Dispatchers.IO) { database.playlistsByUpdatedDateAsc().first() }

            forgottenFavorites.value = forgottenDef.await()
            val keepListeningSongs = keepSongsDef.await()
            val keepListeningAlbums = keepAlbumsDef.await()
            val keepListeningArtists = keepArtistsDef.await()
            val playlists = playlistsDef.await()

            val mostPlayedSongsIds = keepListeningSongs.map { it.id }
            val matchingPlaylistIds = if (picksOn && mostPlayedSongsIds.isNotEmpty()) {
                database.playlistIdsContainingSongs(mostPlayedSongsIds).toSet()
            } else emptySet()
            val keepListeningPlaylists = if (picksOn) {
                playlists.filter { it.id in matchingPlaylistIds }.shuffled().take(3)
            } else emptyList()

            val combinedKeep = if (!picksOn) {
                mutableListOf()
            } else {
                (keepListeningSongs + keepListeningAlbums + keepListeningArtists + keepListeningPlaylists)
                    .shuffled()
                    .toMutableList()
            }

            val lastPlayedLikedSongs = context.dataStore.get(LastPlayedLikedSongsTimeKey, 0L)
            if (System.currentTimeMillis() - lastPlayedLikedSongs < 86400000L * 7) {
                val likedCount = database.likedSongsCount().first()
                val likedPlaylistEntity = com.mochyy.mochymusic.db.entities.Playlist(
                    playlist = com.mochyy.mochymusic.db.entities.PlaylistEntity(id = "liked", name = context.getString(R.string.liked), thumbnailUrl = likedCoverImage()),
                    songCount = likedCount,
                    songThumbnails = listOf(),
                )
                combinedKeep.removeAll { it.id == "liked" }
                combinedKeep.add(0, likedPlaylistEntity)
            }
            keepListening.value = combinedKeep
            localPlaylists.value = playlists.distinctBy { it.id }

            quickJob.join()
            recentJob.join()
            mostJob.join()
            historyJob.join()
        }
    }

    private suspend fun loadSimilarRecommendations() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2
        val hidden = NotRecommended.songs

        coroutineScope {
            val artistDeferreds = database.mostPlayedArtists(fromTimeStamp, limit = 15).first()
                .filter { it.artist.isYouTubeArtist }
                .shuffled().take(4)
                .map { artist ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<CatalogItem>()
                        artistPage(artist.id)?.let { page ->
                            page.sections.takeLast(3).forEach { section -> items += section.items }
                        }
                        SimilarRecommendation(
                            title = artist,
                            items = items
                                .distinctBy { item -> item.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .filterNot { it.id in hidden }
                                .shuffled()
                                .take(12)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val songDeferreds = database.mostPlayedSongs(fromTimeStamp, limit = 15).first()
                .filter { it.album != null }
                .shuffled().take(3)
                .map { song ->
                    async(Dispatchers.IO) {
                        val endpoint = CatalogBackend.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint
                            ?: return@async null
                        val page = CatalogBackend.related(endpoint).getOrNull() ?: return@async null
                        SimilarRecommendation(
                            title = song,
                            items = (page.songs.shuffled().take(10) +
                                    page.albums.shuffled().take(5) +
                                    page.artists.shuffled().take(3) +
                                    page.playlists.shuffled().take(3))
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .filterNot { it.id in hidden }
                                .shuffled()
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val albumDeferreds = database.mostPlayedAlbums(fromTimeStamp, limit = 10).first()
                .filter { it.album.thumbnailUrl != null }
                .shuffled().take(2)
                .map { album ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<CatalogItem>()
                        CatalogBackend.album(album.id).onSuccess { page ->
                            page.otherVersions.let { items += it }
                        }
                        album.artists.firstOrNull()?.id?.let { artistId ->
                            artistPage(artistId)?.let { page ->
                                page.sections.lastOrNull()?.items?.let { items += it }
                            }
                        }
                        SimilarRecommendation(
                            title = album,
                            items = items
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .filterNot { it.id in hidden }
                                .shuffled()
                                .take(10)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val results = (artistDeferreds + songDeferreds + albumDeferreds).awaitAll()
            val nonNullResults = results.filterNotNull()
            // nothing came back: keep what the artist list already shows
            if (nonNullResults.isEmpty()) return@coroutineScope
            val hideAi = hidesAi()
            similarRecommendations.value = nonNullResults
                .mapNotNull { row -> row.copy(items = row.items.withoutAi(hideAi)).takeIf { it.items.isNotEmpty() } }
                .ifEmpty { return@coroutineScope }
                .shuffled()

            data class GroupAccumulator(
                var artistId: String?,
                var artistName: String,
                var artistThumbnailUrl: String?,
                val items: MutableList<CatalogItem> = mutableListOf(),
            )

            val groups = linkedMapOf<String, GroupAccumulator>()
            fun addToGroup(key: String, name: String, thumbnailUrl: String?, id: String?, item: CatalogItem?) {
                val group = groups.getOrPut(key) { GroupAccumulator(id, name, thumbnailUrl) }
                if (thumbnailUrl != null && group.artistThumbnailUrl == null) group.artistThumbnailUrl = thumbnailUrl
                if (item != null && group.items.none { it.id == item.id }) group.items.add(item)
            }

            nonNullResults.forEach { rec ->
                val seed = rec.title
                rec.items.forEach { item ->
                    when {
                        item is ArtistItem -> addToGroup(item.id ?: item.title, item.title, item.thumbnail, item.id, null)
                        seed is com.mochyy.mochymusic.db.entities.Artist -> addToGroup(seed.id, seed.title, seed.thumbnailUrl, seed.id, item)
                        else -> {
                            val itemArtist = when (item) {
                                is SongItem -> item.artists.firstOrNull()
                                is AlbumItem -> item.artists?.firstOrNull()
                                else -> null
                            }
                            if (itemArtist?.name != null) {
                                addToGroup(itemArtist.id ?: itemArtist.name, itemArtist.name, null, itemArtist.id, item)
                            }
                        }
                    }
                }
            }

            artistListItems.value = groups.values
                .filter { it.items.isNotEmpty() }
                .map {
                    ArtistGroup(
                        artistName = it.artistName,
                        artistId = it.artistId,
                        artistThumbnailUrl = it.artistThumbnailUrl,
                        items = it.items.take(5)
                    )
                }
                .shuffled()
                .take(15)
        }
    }

    private suspend fun loadStarterSongs() {
        if (database.eventCount().first() > 0) {
            starterSongs.value = emptyList()
            return
        }
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val picked = database.artists(com.mochyy.mochymusic.constants.ArtistSortType.CREATE_DATE, true).first()
            .filter { it.artist.isYouTubeArtist }
            .take(5)
        try {
            starterSongs.value = coroutineScope {
                picked.map { artist ->
                    async {
                        // an artist page leads with its top songs, one of the first few so a reinstall doesn't greet you with the very same card
                        val top = artistPage(artist.id)?.sections.orEmpty().firstNotNullOfOrNull { section ->
                            section.items.filterIsInstance<SongItem>().filterExplicit(hideExplicit).takeIf { it.isNotEmpty() }
                        } ?: return@async null
                        StarterSong(
                            song = top.take(3).random(),
                            artistName = artist.artist.name,
                            artistThumbnail = artist.artist.thumbnailUrl,
                        )
                    }
                }.awaitAll().filterNotNull()
            }
        } finally {
            // a failed or cancelled ask must not leave the hero waiting on it
            if (starterSongs.value == null) starterSongs.value = emptyList()
        }
    }

    private fun hidesAi() = AiMusicFilter.isOn

    private fun isCommunityOrTrendingSection(title: String): Boolean {
        val titleLower = title.lowercase()
        return "trending" in titleLower || "community" in titleLower
    }

    private suspend fun loadNetworkDataPhase() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
        val hideAi = hidesAi()
        val hidden = NotRecommended.songs

        // each source on its own, one failing request must not cancel the others which took whole sections down, and an unexpected throw shouldn't reach the crash handler
        supervisorScope {
            launchSafely { loadStarterSongs() }
            launchSafely { getDailyDiscover() }
            launchSafely { getCommunityPlaylists() }
            launchSafely { loadSimilarRecommendations() }
            launchSafely {
                CatalogBackend.home().onSuccess { page ->
                    val filteredSections = page.sections.mapNotNull { section ->
                        if (isCommunityOrTrendingSection(section.title)) return@mapNotNull null
                        val filteredItems = section.items
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                            .filterYoutubeShorts(hideYoutubeShorts)
                            .withoutAi(hideAi).distinctBy { it.id }
                            .filterNot { it.id in hidden }
                        if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                    }
                    homePage.value = page.copy(sections = songVersionsOf(filteredSections))
                    homeFeedCache.saveHomePage(homePage.value!!)
                    refreshUserRecommendations()
                }.onFailure { reportException(it) }
            }
            launchSafely {
                CatalogBackend.explore().onSuccess { page ->
                    explorePage.value = page.copy(
                        newReleaseAlbums = page.newReleaseAlbums.filterExplicit(hideExplicit)
                    )
                    homeFeedCache.saveExplorePage(explorePage.value!!)
                }.onFailure { reportException(it) }
            }
            launchSafely { loadAllTimeHits() }
            launchSafely { loadArtistVideos() }
            launchSafely { loadCategories() }
            if (CatalogBackend.cookie != null) {
                launchSafely { loadAccountPlaylists() }
            }
        }

        allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                homePage.value?.sections?.flatMap { it.items }.orEmpty()
        refreshUserRecommendations()
    }

    private fun refreshUserRecommendations() {
        val sections = homePage.value?.sections.orEmpty()
        // Prefer YouTube Music's personalized Quick Picks / song-heavy home shelf from the active pack
        val preferredIndex = sections.indexOfFirst { section ->
            val t = section.title.lowercase()
            !section.isSpeedDial &&
                section.items.count { it is SongItem } >= 4 &&
                ("quick pick" in t || "start radio" in t || "recommended" in t || "for you" in t || "listen again" in t)
        }.takeIf { it >= 0 } ?: sections.indexOfFirst { section ->
            !section.isSpeedDial && section.items.isNotEmpty() && section.items.all { it is SongItem }
        }.takeIf { it >= 0 }

        promotedHomeSectionIndex.value = preferredIndex
        val fromHome = buildList {
            preferredIndex?.let { idx ->
                addAll(sections.getOrNull(idx)?.items.orEmpty().filterIsInstance<SongItem>())
            }
            sections.forEachIndexed { idx, section ->
                if (idx != preferredIndex && !section.isSpeedDial) {
                    addAll(section.items.filterIsInstance<SongItem>())
                }
            }
            dailyDiscover.value.orEmpty().forEach { d ->
                (d.recommendation as? SongItem)?.let(::add)
            }
            similarRecommendations.value.orEmpty().forEach { sim ->
                addAll(sim.items.filterIsInstance<SongItem>())
            }
        }
            .distinctBy { it.id }
            .take(18)

        if (fromHome.isNotEmpty()) {
            userRecommendedSongs.value = fromHome
            UserRecommendationsCache.songs.value = fromHome
        }
    }

    private fun CoroutineScope.launchSafely(block: suspend () -> Unit) = launch(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reportException(e)
        }
    }

    private val loadMutex = Mutex()

    @Volatile
    private var reloadRequested = false

    // init, pull to refresh and the network back reload can all ask at once, overlapping runs used to race each other's writes so a request mid load now just queues one more pass
    private suspend fun load() {
        if (!loadMutex.tryLock()) {
            reloadRequested = true
            return
        }
        try {
            do {
                reloadRequested = false
                loadOnce()
            } while (reloadRequested)
        } finally {
            loadMutex.unlock()
        }
    }

    private suspend fun loadOnce() {
        isLoading.value = true
        signals.markRefreshed()
        artistPages.clear()

        selectedChip.value = null
        previousHomePage.value = null
        moodsAdded.clear()
        moreFailedAt = 0L

        loadLocalDataPhase()
        isLoading.value = false

        val offlineMode = context.dataStore.get(OfflineModeKey, false)
        val hasCatalog = CatalogBackend.isAvailable.value
        val activeService = ServiceHomeProvider.activeHomeModule()
        activeHomeServiceName.value = activeService?.info?.name
        try {
            if (!offlineMode && activeService != null) {
                loadServiceHomePhase()
            } else if (!offlineMode && hasCatalog && homeUsesCatalog()) {
                // set the cookie here rather than trusting the account collector to have run first, when it lost that race the account playlists were silently skipped
                context.dataStore.get(InnerTubeCookieKey, "").takeIf { it.isNotEmpty() }?.let { CatalogBackend.cookie = it }
                loadNetworkDataPhase()
            } else {
                // home unplugged or without the catalog in its stack: an earlier feed shown from the cache goes too
                if (!offlineMode && com.mochyy.mochymusic.modules.graph.AppRoutes.plan.value.compiled) clearOnlineHomeForProviderSwitch()
                if (starterSongs.value == null) starterSongs.value = emptyList()
            }
            if (!offlineMode) loadExtraServiceShelves()
            loadYourMixes()
        } finally {
            // drop raw artist pages once the rows built from them are published
            artistPages.clear()
        }
        lastLoadAt = SystemClock.elapsedRealtime()
    }

    // built on its own so it never holds up the rest of Home; the last mixes show at once from disk and are made again every few hours, or right away when [force]
    private fun loadYourMixes(force: Boolean = false) {
        if (yourMixesJob?.isActive == true) return
        yourMixesJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                if (yourMixes.value == null) {
                    yourMixesBuilder.cached()?.let { cached ->
                        yourMixes.value = cached.mixes.moods
                        styleMixes.value = cached.mixes.styles
                        yourMixesBuiltAt = cached.builtAt
                    }
                }
                refreshSavedMixes()
                val fresh = System.currentTimeMillis() - yourMixesBuiltAt < YOUR_MIXES_MAX_AGE_MS
                if (!force && fresh && yourMixes.value?.isNotEmpty() == true) return@launch

                yourMixesLoading.value = true
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val built = yourMixesBuilder.build(recommender.profile(signals), hideExplicit, hidesAi())
                // a failed build keeps the mixes already on screen
                if (built.moods.isNotEmpty() || yourMixes.value == null) yourMixes.value = built.moods
                if (built.styles.isNotEmpty() || styleMixes.value == null) styleMixes.value = built.styles
                if (built.moods.isNotEmpty() || built.styles.isNotEmpty()) {
                    yourMixesBuiltAt = System.currentTimeMillis()
                    refreshLiveMixes(built.moods + built.styles)
                }
                refreshSavedMixes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
            } finally {
                yourMixesLoading.value = false
            }
        }
    }

    /** the button next to "Your mixes": new mixes now instead of waiting for the next ones */
    fun rebuildYourMixes() = loadYourMixes(force = true)

    // a saved mix whose playlist was deleted since loses its tick and can be saved again
    private suspend fun refreshSavedMixes() {
        val saved = yourMixesBuilder.savedMixes()
        val stillThere = saved.filter { (_, playlistId) -> database.playlist(playlistId).first() != null }
        if (stillThere.size != saved.size) yourMixesBuilder.rememberSaved(stillThere)
        savedMixKeys.value = stillThere.keys

        val live = yourMixesBuilder.liveMixes()
        val liveThere = live.filter { (_, entry) -> database.playlist(entry.playlistId).first() != null }
        if (liveThere.size != live.size) yourMixesBuilder.rememberLive(liveThere)
        liveMixIds.value = liveThere.keys
    }

    // a weekly playlist a week old gets the songs of the newest mix of the same kind, keeping its name
    private suspend fun refreshLiveMixes(mixes: List<HomeMix>) {
        val now = System.currentTimeMillis()
        val live = yourMixesBuilder.liveMixes().toMutableMap()
        var changed = false
        live.forEach { (mixId, entry) ->
            if (now - entry.refreshedAt < LIVE_MIX_EVERY_MS) return@forEach
            val mix = mixes.firstOrNull { it.id == mixId } ?: return@forEach
            val playlist = database.playlist(entry.playlistId).first()?.playlist ?: return@forEach
            writePlaylistSongs(playlist.copy(thumbnailUrl = mix.thumbnailUrl, lastUpdateTime = java.time.LocalDateTime.now()), mix, replace = true)
            live[mixId] = entry.copy(refreshedAt = now)
            changed = true
        }
        if (changed) yourMixesBuilder.rememberLive(live)
    }

    private fun writePlaylistSongs(playlist: com.mochyy.mochymusic.db.entities.PlaylistEntity, mix: HomeMix, replace: Boolean) {
        database.transaction {
            if (replace) {
                clearPlaylist(playlist.id)
                update(playlist)
            } else {
                insert(playlist)
            }
            mix.songs.forEachIndexed { index, song ->
                insert(song)
                insert(
                    com.mochyy.mochymusic.db.entities.PlaylistSongMap(
                        songId = song.id,
                        playlistId = playlist.id,
                        position = index,
                    ),
                )
            }
        }
    }

    /**
     * keeps a mix as a playlist of your own in the library, songs and order as they are now; with [live]
     * the playlist gets this mix's newest songs every week. false when it's already there, so it isn't saved twice
     */
    fun saveMixToLibrary(mix: HomeMix, name: String, live: Boolean = false): Boolean {
        if (mix.songs.isEmpty()) return false
        val key = yourMixesBuilder.savedKey(mix)
        if (if (live) mix.id in liveMixIds.value else key in savedMixKeys.value) return false
        val playlist = com.mochyy.mochymusic.db.entities.PlaylistEntity(
            name = name,
            bookmarkedAt = java.time.LocalDateTime.now(),
            isEditable = true,
            thumbnailUrl = mix.thumbnailUrl,
        )
        if (live) {
            liveMixIds.value = liveMixIds.value + mix.id
            yourMixesBuilder.rememberLive(yourMixesBuilder.liveMixes() + (mix.id to LiveMix(playlist.id, System.currentTimeMillis())))
        } else {
            savedMixKeys.value = savedMixKeys.value + key
            yourMixesBuilder.rememberSaved(yourMixesBuilder.savedMixes() + (key to playlist.id))
        }
        writePlaylistSongs(playlist, mix, replace = false)
        return true
    }

    /** what tells a mix apart when marking it saved */
    fun mixSavedKey(mix: HomeMix): String = yourMixesBuilder.savedKey(mix)

    // the catalog's own home only loads while it's in the app graph's home stack; unplugged, home keeps to your library
    private fun homeUsesCatalog(): Boolean =
        com.mochyy.mochymusic.modules.graph.AppRoutes.sources(com.mochyy.mochymusic.modules.graph.Slot.Home)
            .contains(com.mochyy.mochymusic.modules.graph.SlotItems.Catalog)

    // services further down the home stack add their shelves under the main feed, each row labelled with the service
    private suspend fun loadExtraServiceShelves() {
        val extras = com.mochyy.mochymusic.modules.graph.AppRoutes.extraHomeServices()
        if (extras.isEmpty()) return
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideAi = hidesAi()
        for (id in extras) {
            val module = ServiceIntegrationBackend.module(id) ?: continue
            val feed = runCatching { ServiceHomeProvider.loadHomeFeed(context, database, hideExplicit, module) }.getOrNull() ?: continue
            val rows = feed.categories.mapNotNull { row -> row.copy(items = row.items.withoutAi(hideAi)).takeIf { it.items.isNotEmpty() } }
            if (rows.isEmpty()) continue
            rows.groupBy { it.kind }.forEach { (kind, found) -> categoryParts[kind] = categoryParts[kind].orEmpty() + found }
            homeCategories.value = HomeRecommender.arrange(categoryParts.toMap())
        }
    }

    /** Completely replaces Mochy's online Home feed, Hero carousel & algorithm rows with the active service module (Spotify, Apple Music, etc.) */
    private suspend fun loadServiceHomePhase() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideAi = hidesAi()

        // Clear any YouTube-only shelves so the Home screen belongs purely to the active service module
        communityPlaylists.value = null
        liveShows.value = null
        musicVideos.value = null
        explorePage.value = null
        accountPlaylists.value = null
        similarRecommendations.value = null
        starterSongs.value = emptyList()
        categoryParts.clear()

        val feed = ServiceHomeProvider.loadHomeFeed(context, database, hideExplicit) ?: return
        activeHomeServiceName.value = feed.serviceName

        val filteredDaily = feed.dailyDiscover.filterNot { hideAi && (it.recommendation as? SongItem)?.isAiMusic() == true }
        if (filteredDaily.isNotEmpty()) {
            dailyDiscover.value = filteredDaily
        }

        val filteredCategories = feed.categories.mapNotNull { row ->
            row.copy(items = row.items.withoutAi(hideAi)).takeIf { it.items.isNotEmpty() }
        }
        if (filteredCategories.isNotEmpty()) {
            filteredCategories.groupBy { it.kind }.forEach { (k, v) -> categoryParts[k] = v }
            homeCategories.value = HomeRecommender.arrange(categoryParts.toMap())
        } else {
            homeCategories.value = emptyList()
        }

        val filteredSections = feed.homePage.sections.mapNotNull { section ->
            section.copy(items = section.items.withoutAi(hideAi)).takeIf { it.items.isNotEmpty() }
        }
        homePage.value = feed.homePage.copy(sections = filteredSections)
        allTimeHits.value = feed.allTimeHits.withoutAi(hideAi).takeIf { it.isNotEmpty() }
        artistListItems.value = feed.artistGroups.takeIf { it.isNotEmpty() }
        allYtItems.value = filteredSections.flatMap { it.items } + filteredCategories.flatMap { it.items }
    }

    private fun clearOnlineHomeForProviderSwitch() {
        homePage.value = null
        explorePage.value = null
        dailyDiscover.value = null
        communityPlaylists.value = null
        liveShows.value = null
        musicVideos.value = null
        allTimeHits.value = null
        artistListItems.value = null
        similarRecommendations.value = null
        accountPlaylists.value = null
        categoryParts.clear()
        homeCategories.value = null
    }

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore

    fun loadMoreYouTubeItems(continuation: String?) {
        if (continuation == null || _isLoadingMore.value || activeHomeServiceName.value != null) return

        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
            val hideAi = hidesAi()
            val nextSections = CatalogBackend.home(continuation).getOrNull() ?: run {
                moreFailedAt = SystemClock.elapsedRealtime()
                _isLoadingMore.value = false
                return@launch
            }

            // filter only the newly appended page instead of reprocessing all previously loaded sections
            val filteredNext = songVersionsOf(nextSections.sections).mapNotNull { section ->
                if (isCommunityOrTrendingSection(section.title)) return@mapNotNull null
                val filteredItems = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                    .withoutAi(hideAi).distinctBy { it.id }
                if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
            }
            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = homePage.value?.sections.orEmpty() + filteredNext,
            )
            _isLoadingMore.value = false
        }
    }

    // the moods along the top of the feed whose rows were already added under it, and when asking for more last went wrong
    private val moodsAdded = HashSet<String>()
    private var moreFailedAt = 0L

    // home keeps going as it's scrolled: youtube's next page while there is one, then its moods one after another
    fun loadMoreHome() {
        if (_isLoadingMore.value || activeHomeServiceName.value != null || loadMutex.isLocked) return
        if (moreFailedAt != 0L && SystemClock.elapsedRealtime() - moreFailedAt < 10_000L) return
        val shown = homePage.value ?: return
        if (shown.continuation != null) return loadMoreYouTubeItems(shown.continuation)
        if (selectedChip.value != null) return
        val mood = shown.chips.orEmpty().firstOrNull { chip -> chip.endpoint?.params?.let { it !in moodsAdded } == true } ?: return
        val params = mood.endpoint?.params ?: return
        _isLoadingMore.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
                val hideAi = hidesAi()
                val next = CatalogBackend.home(params = params).getOrNull()
                if (next == null) {
                    moreFailedAt = SystemClock.elapsedRealtime()
                    return@launch
                }
                moodsAdded += params
                val titles = homePage.value?.sections.orEmpty().mapTo(HashSet()) { it.title.lowercase() }
                val rows = songVersionsOf(next.sections).mapNotNull { section ->
                    if (isCommunityOrTrendingSection(section.title) || !titles.add(section.title.lowercase())) return@mapNotNull null
                    val items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                        .withoutAi(hideAi).distinctBy { it.id }
                    section.copy(items = items).takeIf { items.isNotEmpty() }
                }
                // the page may have been reloaded or narrowed to one mood while this was on its way
                if (selectedChip.value != null) return@launch
                homePage.value = homePage.value?.let { now -> now.copy(sections = now.sections + rows, continuation = now.continuation ?: next.continuation) }
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    fun toggleChip(chip: HomePage.Chip?) {
        if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
            homePage.value = previousHomePage.value
            previousHomePage.value = null
            selectedChip.value = null
            return
        }

        if (selectedChip.value == null) {
            previousHomePage.value = homePage.value
        }

        viewModelScope.launch(Dispatchers.IO) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
            val hideAi = hidesAi()
            val nextSections = CatalogBackend.home(params = chip.endpoint?.params).getOrNull() ?: return@launch

            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = songVersionsOf(
                    nextSections.sections.map { section ->
                        section.copy(
                            items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                                .withoutAi(hideAi).distinctBy { it.id },
                        )
                    }
                )
            )
            selectedChip.value = chip
        }
    }

    /** the feed's song rows get song versions (see [SongVersions]); its video rows stay videos */
    private suspend fun songVersionsOf(sections: List<HomePage.Section>): List<HomePage.Section> = coroutineScope {
        sections.map { section ->
            async {
                if (ArtistVideos.feedShelfKind(section.title, section.items) != null) {
                    section
                } else {
                    section.copy(items = SongVersions.preferSongs(section.items))
                }
            }
        }.awaitAll()
    }

    @Volatile
    private var lastLoadAt = 0L
    private val listeningRefresh = Mutex()

    // home has no pull to refresh, it refreshes itself when your listening says it's worth it, two skips or four songs rebuild the listening rows, half an hour away reloads the page, never more than once a minute or on top of a running load
    fun onListeningBreak() {
        val sinceLoad = SystemClock.elapsedRealtime() - lastLoadAt
        if (lastLoadAt == 0L || sinceLoad < 60_000L || loadMutex.isLocked || listeningRefresh.isLocked) return
        val stale = sinceLoad > 30 * 60_000L
        val tasteMoved = signals.skipsSinceRefresh >= 2 || signals.playsSinceRefresh >= 4
        if (!stale && !tasteMoved) return
        viewModelScope.launch(Dispatchers.IO) {
            if (stale) load() else refreshFromListening()
        }
    }

    // only what grows from your listening, your own rows, the hero's picks and the recommendation and video rows, youtube's feed and the charts don't change with a skip
    private suspend fun refreshFromListening() {
        if (!listeningRefresh.tryLock()) return
        try {
            signals.markRefreshed()
            lastLoadAt = SystemClock.elapsedRealtime()
            artistPages.clear()
            loadLocalDataPhase()
            if (context.dataStore.get(OfflineModeKey, false)) return
            if (ServiceHomeProvider.isHomeActive()) {
                loadServiceHomePhase()
                return
            }
            supervisorScope {
                launchSafely { getDailyDiscover() }
                launchSafely { loadCategories() }
                launchSafely { loadArtistVideos() }
            }
        } finally {
            artistPages.clear()
            listeningRefresh.unlock()
        }
    }

    private var listening: Job? = null
    private var listeningTo: PlayerConnection? = null
    private val unregisterMemoryTrim = com.mochyy.mochymusic.utils.AppMemory.register { level ->
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            artistPages.clear()
            if (selectedChip.value == null) previousHomePage.value = null
        }
    }

    override fun onCleared() {
        unregisterMemoryTrim()
        artistPages.clear()
        listening?.cancel()
        listening = null
        listeningTo = null
        super.onCleared()
    }

    /** follows the player to tell skips from songs played through; see [ListeningSignals] */
    fun attachPlayer(connection: PlayerConnection) {
        if (listeningTo === connection) return
        listeningTo = connection
        listening?.cancel()
        listening = viewModelScope.launch {
            var current: MediaMetadata? = null
            var playedMs = 0L
            var playingSince = -1L
            combine(connection.mediaMetadata, connection.isEffectivelyPlaying) { metadata, playing -> metadata to playing }
                .collect { (metadata, playing) ->
                    val now = SystemClock.elapsedRealtime()
                    if (playingSince >= 0) {
                        playedMs += now - playingSince
                        playingSince = -1L
                    }
                    if (metadata?.id != current?.id) {
                        current?.let { signals.onTrackLeft(it, playedMs) }
                        current = metadata
                        playedMs = 0L
                    }
                    if (playing && metadata != null) playingSince = now
                }
        }
    }

    private suspend fun loadAccountPlaylists() {
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, true)
        CatalogBackend.library("FEmusic_liked_playlists").completed().onSuccess {
            accountPlaylists.value = it.items.filterIsInstance<PlaylistItem>().distinctBy { it.id }
                .filterNot { it.id == "SE" }
                .filterYoutubeShorts(hideYoutubeShorts).distinctBy { it.id }
        }.onFailure {
            reportException(it)
        }
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                isRefreshing.value = true
                load()
            } finally {
                isRefreshing.value = false
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }
    }

    // a song you said not to recommend, or anything by an artist you blocked, leaves its row the moment you say so and never comes back on a reload
    private fun dropUnwantedFromRows() {
        quickPicks.keepWanted { it?.filterNot(RecommendationFilter::unwanted) }
        keepListening.keepWanted { it?.filterNot(RecommendationFilter::unwanted) }
        forgottenFavorites.keepWanted { it?.filterNot(RecommendationFilter::unwanted) }
        dailyDiscover.keepWanted { it?.filterNot { item -> RecommendationFilter.unwanted(item.recommendation) } }
        userRecommendedSongs.keepWanted { it.filterNot(RecommendationFilter::unwanted) }
        allTimeHits.keepWanted { it?.filterNot(RecommendationFilter::unwanted) }
        similarRecommendations.keepWanted { rows ->
            rows?.mapNotNull { row ->
                if (RecommendationFilter.unwanted(row.title)) null
                else row.copy(items = row.items.filterNot(RecommendationFilter::unwanted)).takeIf { it.items.isNotEmpty() }
            }
        }
        // sections stay in place even when emptied, the promoted and video rows are picked by their index
        homePage.keepWanted { page ->
            page?.copy(sections = page.sections.map { section ->
                if (section.isSpeedDial) section else section.copy(items = section.items.filterNot(RecommendationFilter::unwanted))
            })
        }
    }

    // runs again whenever the row or the lists change; compare-and-set so a newer load landing meanwhile is never overwritten
    private fun <T> MutableStateFlow<T>.keepWanted(prune: (T) -> T) {
        viewModelScope.launch(Dispatchers.Default) {
            combine(this@keepWanted, RecommendationFilter.changes) { value, _ -> value }.collect { value ->
                if (value == null || RecommendationFilter.isEmpty) return@collect
                val pruned = prune(value)
                if (pruned != value) compareAndSet(value, pruned)
            }
        }
    }

    init {
        RecapStrings.bind(context)
        dropUnwantedFromRows()

        // every finished import brings new songs, playlists and likes: rebuild Home around them
        viewModelScope.launch {
            musicImportService.progress
                .map { it.isDone && it.matchedTracks > 0 }
                .distinctUntilChanged()
                .collect { finishedWithSongs -> if (finishedWithSongs) refresh() }
        }

        // load cached feed snapshots in parallel and only seed flows that are still null so live fetches are never clobbered
        viewModelScope.launch(Dispatchers.IO) {
            if (ServiceHomeProvider.isHomeActive() || !homeUsesCatalog()) return@launch
            val hideVideos = context.dataStore.get(HideVideoSongsKey, false)
            coroutineScope {
                val homeDef = async { homeFeedCache.loadHomePage() }
                val communityDef = async { homeFeedCache.loadCommunityPlaylists() }
                val hitsDef = async { homeFeedCache.loadAllTimeHits() }
                val liveDef = async { if (!hideVideos) homeFeedCache.loadLiveShows() else null }
                val mvDef = async { if (!hideVideos) homeFeedCache.loadMusicVideos() else null }
                val categoriesDef = async { homeFeedCache.loadCategories() }

                homeDef.await()?.let { if (homePage.value == null) homePage.value = it }
                communityDef.await()?.let { if (communityPlaylists.value == null) communityPlaylists.value = it }
                hitsDef.await()?.let { if (allTimeHits.value == null) allTimeHits.value = it }
                liveDef.await()?.let { if (liveShows.value == null) liveShows.value = it }
                mvDef.await()?.let { if (musicVideos.value == null) musicVideos.value = it }
                categoriesDef.await()?.let { cached ->
                    cached.groupBy { it.kind }.forEach { (kind, rows) -> categoryParts.putIfAbsent(kind, rows) }
                    if (homeCategories.value == null) homeCategories.value = cached
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[InnerTubeCookieKey] }
                .distinctUntilChanged()
                .first()

            load()
        }

        viewModelScope.launch(Dispatchers.IO) {
            // its database writes ripple through every Home row; not while the launch intro plays
            com.mochyy.mochymusic.ui.launch.LaunchGate.awaitIntro()
            syncUtils.tryAutoSync()
        }

        // distinct so any other preference write no longer re-fetches the account, collectlatest so a cookie or channel change mid fetch wins instead of being dropped
        viewModelScope.launch(Dispatchers.IO) {
            var isFirstCookie = true
            var lastCookie: String? = null
            context.dataStore.data
                .map { Triple(it[InnerTubeCookieKey], it[PageIdKey], it[AuthUserKey]) }
                .distinctUntilChanged()
                .collectLatest { (cookie, _, _) ->
                    val signedInLater = !isFirstCookie
                    // the same login moved onto another channel, whose home and playlists are its own
                    val switchedAccount = signedInLater && !cookie.isNullOrEmpty() && cookie == lastCookie
                    isFirstCookie = false
                    lastCookie = cookie

                    if (!cookie.isNullOrEmpty()) {
                        CatalogBackend.cookie = cookie

                        CatalogBackend.accountInfo().onSuccess { info ->
                            accountName.value = info.name
                            accountImageUrl.value = info.thumbnailUrl
                        }.onFailure {
                            reportException(it)
                        }
                        // the first load() fetches these itself, a later sign-in has to do it here
                        if (switchedAccount) refresh() else if (signedInLater) loadAccountPlaylists()
                    } else {
                        accountName.value = context.getString(R.string.ui_account_guest)
                        accountImageUrl.value = null
                        accountPlaylists.value = null
                    }
                }
        }

        viewModelScope.launch(Dispatchers.IO) {
            // automatically load catalog shelves as soon as a user installs a .mochypck catalog backend
            var seenInitial = false
            CatalogBackend.isAvailable.collect { available ->
                if (!seenInitial) {
                    seenInitial = true
                    return@collect
                }
                if (available) {
                    load()
                } else {
                    homePage.value = null
                    explorePage.value = null
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            // the home stack in app manager changed, or a service signed in or out: home swaps at once, no restart
            var seenInitial = false
            var lastStack: List<String> = emptyList()
            combine(com.mochyy.mochymusic.modules.graph.AppRoutes.plan, ServiceIntegrationBackend.stateVersion) { _, ver -> ver }.collect { _ ->
                val nextName = ServiceHomeProvider.activeHomeModule()?.info?.name
                // your picks being plugged in or out counts as a change to home's stack
                val picks = if (com.mochyy.mochymusic.modules.graph.AppRoutes.isLive(com.mochyy.mochymusic.modules.graph.Slot.Picks)) listOf("picks") else emptyList()
                val stack = com.mochyy.mochymusic.modules.graph.AppRoutes.sources(com.mochyy.mochymusic.modules.graph.Slot.Home) + picks
                if (!seenInitial) {
                    seenInitial = true
                    activeHomeServiceName.value = nextName
                    lastStack = stack
                    return@collect
                }
                if (nextName != activeHomeServiceName.value || stack != lastStack) {
                    activeHomeServiceName.value = nextName
                    lastStack = stack
                    clearOnlineHomeForProviderSwitch()
                    load()
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[HideYoutubeShortsKey] ?: true }
                .distinctUntilChanged()
                .collect {
                    if (CatalogBackend.cookie != null && accountPlaylists.value != null) {
                        loadAccountPlaylists()
                    }
                }
        }
    }

    // liked songs' cover as a picture, so home's cards, their colours and the see-all list show it like any playlist's
    private suspend fun likedCoverImage(): String? = try {
        com.mochyy.mochymusic.ui.component.LikedCoverImage.url(context, database.likedCovers().first())
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

/** a song by one of the artists picked in onboarding, put forward on a new install's hero */
data class StarterSong(
    val song: SongItem,
    val artistName: String,
    val artistThumbnail: String?,
)

/** Shared in-memory cache of the active user's personalized song picks from Home so Search can surface them instantly. */
object UserRecommendationsCache {
    val songs = MutableStateFlow<List<SongItem>>(emptyList())
}
