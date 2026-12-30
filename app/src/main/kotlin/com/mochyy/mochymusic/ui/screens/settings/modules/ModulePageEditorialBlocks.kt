// virtualized 120fps live feed, explore grid, unified live search, floating top bar, editorial album/playlist/artist headers (animated & static), cover-palette backdrops, library links, and segmented/grouped setting blocks for module pages

package com.mochyy.mochymusic.ui.screens.settings.modules

import com.mochyy.mochymusic.ui.player.CanvasArtworkPlayer
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.ui.utils.isWideLayout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import android.net.Uri
import androidx.annotation.StringRes
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.mochyy.mochymusic.LocalAppContentObscured
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.catalog.ChartsPage
import com.mochyy.mochymusic.ui.component.ChromeSurface
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LookGlassButton
import com.mochyy.mochymusic.ui.component.coverTransitionKey
import com.mochyy.mochymusic.ui.component.glassRoot
import com.mochyy.mochymusic.ui.component.homeSharedElement
import com.mochyy.mochymusic.backend.CanvasBackend
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.db.entities.Album as LocalAlbumEntity
import com.mochyy.mochymusic.db.entities.Artist as LocalArtistEntity
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist as LocalPlaylistEntity
import com.mochyy.mochymusic.db.entities.Song as LocalSongEntity
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.module.FieldKind
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.MoodAndGenres
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.modules.skin.MoodTile
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.LookSegments
import com.mochyy.mochymusic.ui.component.MenuState
import com.mochyy.mochymusic.ui.component.rememberSurfaceGlass
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.menu.YouTubeAlbumMenu
import com.mochyy.mochymusic.ui.menu.YouTubeArtistMenu
import com.mochyy.mochymusic.ui.menu.YouTubePlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubeSongMenu
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.screens.artist.ArtistBanner
import com.mochyy.mochymusic.ui.screens.artist.ArtistName
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.lookIcon
import com.mochyy.mochymusic.utils.makeTimeString
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.ChartsViewModel
import com.mochyy.mochymusic.viewmodels.ExploreViewModel
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.SlotItems
import com.mochyy.mochymusic.viewmodels.MoodAndGenresViewModel
import com.mochyy.mochymusic.viewmodels.ServiceShelvesViewModel
import com.mochyy.mochymusic.viewmodels.SERVICE_CATEGORY_PREFIX
import com.mochyy.mochymusic.viewmodels.coverKey
import com.mochyy.mochymusic.viewmodels.parseServiceCategoryQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

// ---- shared fast LRU caches (zero repeat decodes / network lookups) -----------------------------

private val PaletteColorCache = LruCache<String, Color>(128)
private val AlbumMotionUrlCache = LruCache<String, String>(64)
private val DefaultPaletteWash = Color(0xFF1A181C)
private const val NoMotionSentinel = "__NONE__"

@Composable
internal fun rememberSubjectPaletteColor(coverUrl: String?): Color {
    val context = LocalContext.current
    val initial = remember(coverUrl) {
        if (coverUrl.isNullOrBlank()) DefaultPaletteWash else PaletteColorCache.get(coverUrl) ?: DefaultPaletteWash
    }
    val extracted by produceState(initialValue = initial, coverUrl) {
        if (coverUrl.isNullOrBlank()) {
            value = DefaultPaletteWash
            return@produceState
        }
        PaletteColorCache.get(coverUrl)?.let {
            value = it
            return@produceState
        }
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                val req = ImageRequest.Builder(context)
                    .data(coverUrl)
                    .size(96)
                    .allowHardware(false)
                    .build()
                val bmp = loader.execute(req).image?.toBitmap() ?: return@runCatching DefaultPaletteWash
                val pal = Palette.from(bmp).maximumColorCount(10).generate()
                val swatch = pal.darkVibrantSwatch ?: pal.vibrantSwatch ?: pal.darkMutedSwatch ?: pal.mutedSwatch ?: pal.dominantSwatch
                val base = swatch?.rgb?.let { Color(it) } ?: DefaultPaletteWash
                // keep the cover's warm tone while staying dark enough for white text on top
                Color(
                    red = (base.red * 0.44f + 0.04f).coerceIn(0.05f, 0.42f),
                    green = (base.green * 0.44f + 0.03f).coerceIn(0.04f, 0.38f),
                    blue = (base.blue * 0.44f + 0.04f).coerceIn(0.05f, 0.44f),
                    alpha = 1f,
                )
            }.getOrDefault(DefaultPaletteWash)
        }
        PaletteColorCache.put(coverUrl, resolved)
        value = resolved
    }
    val animated by animateColorAsState(extracted, tween(300), label = "subjectPaletteWash")
    return animated
}

@Composable
internal fun PagePaletteBackdrop(coverUrl: String?, wash: Float) {
    val color = rememberSubjectPaletteColor(coverUrl)
    // one flat colour, the same one a banner or a header art dissolves into, so there's no step where the picture ends
    Box(
        Modifier
            .fillMaxSize()
            .background(color.copy(alpha = wash)),
    )
}

@Composable
internal fun rememberBoundedImageRequest(url: String?, maxPx: Int): Any? {
    val context = LocalContext.current
    return remember(context, url, maxPx) {
        url?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(maxPx)
                .crossfade(180)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        }
    }
}

// only the bending glass needs the picture captured, without it this would be a second copy of the hero for nothing
@Composable
private fun heroCapture(state: GlassState): Modifier {
    val obscured = LocalAppContentObscured.current
    return if (rememberSurfaceGlass(ChromeSurface.Button) != null) Modifier.glassRoot(state, isActive = { !obscured.value }) else Modifier
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LocalItemShelfCard(
    item: LocalItem,
    width: Dp,
    corner: Dp,
    navController: NavController,
    connection: com.mochyy.mochymusic.playback.PlayerConnection?,
    menuState: MenuState,
    scope: CoroutineScope,
) {
    val isArtist = item is LocalArtistEntity
    val sub = when (item) {
        is LocalSongEntity -> item.artists.joinToString(", ") { it.name }
        is LocalAlbumEntity -> item.artists.joinToString(", ") { it.name }
        is LocalPlaylistEntity -> pluralStringResource(R.plurals.n_song, item.songCount, item.songCount)
        is LocalArtistEntity -> ""
    }
    val req = rememberBoundedImageRequest(item.thumbnailUrl, 360)
    Column(
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier
            .width(width)
            .combinedClickable(
                onClick = {
                    when (item) {
                        is LocalSongEntity -> connection?.playQueue(ListQueue(title = item.title, items = listOf(item.toMediaMetadata().toMediaItem())))
                        is LocalAlbumEntity -> navController.navigate("album/${item.id}")
                        is LocalArtistEntity -> navController.navigate("artist/${item.id}")
                        is LocalPlaylistEntity -> navController.navigate("local_playlist/${item.id}")
                    }
                },
                onLongClick = {
                    menuState.show {
                        when (item) {
                            is LocalSongEntity -> SongMenu(originalSong = item, navController = navController, onDismiss = menuState::dismiss)
                            is LocalAlbumEntity -> AlbumMenu(originalAlbum = item, navController = navController, onDismiss = menuState::dismiss)
                            is LocalArtistEntity -> ArtistMenu(originalArtist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
                            is LocalPlaylistEntity -> PlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss, navController = navController)
                        }
                    }
                },
            ),
    ) {
        AsyncImage(
            model = req,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .homeSharedElement(localTransitionKey(item), corner, item.thumbnailUrl)
                .clip(if (isArtist) CircleShape else ExactCornerShape(corner))
                .background(Color.White.copy(alpha = 0.06f)),
        )
        ShelfWords(item.title, sub)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StandardShelfCard(
    item: CatalogItem,
    width: Dp,
    corner: Dp,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val isVideo = (item as? SongItem)?.isVideoSong == true
    val isArtist = item is ArtistItem
    val cardW = if (isVideo) 220.dp else width
    val artShape = if (isArtist) CircleShape else ExactCornerShape(corner)
    val subtitle = catalogSubtitle(item)
    val req = rememberBoundedImageRequest(item.thumbnail, if (isVideo) 480 else 360)
    Column(
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier
            .width(cardW)
            .combinedClickable(onClick = onClick, onLongClick = onMenu),
    ) {
        AsyncImage(
            model = req,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isVideo) Modifier.aspectRatio(16f / 9f) else Modifier.aspectRatio(1f))
                .homeSharedElement(coverTransitionKey(item), corner, item.thumbnail)
                .clip(artShape)
                .background(Color.White.copy(alpha = 0.06f)),
        )
        ShelfWords(item.title, subtitle, centred = isArtist)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PagedSongsRow(
    songs: List<SongItem>,
    rowsPerCol: Int,
    edgePad: Dp = 0.dp,
    navController: NavController,
    connection: com.mochyy.mochymusic.playback.PlayerConnection?,
    menuState: MenuState,
) {
    val look = LocalShelfLook.current
    val cols = remember(songs, rowsPerCol) { songs.chunked(rowsPerCol.coerceAtLeast(1)) }
    LazyRow(
        contentPadding = PaddingValues(horizontal = edgePad),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        itemsIndexed(cols, key = { i, c -> "${i}:${c.firstOrNull()?.id.orEmpty()}" }) { _, col ->
            Column(
                modifier = Modifier.width(304.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                col.forEachIndexed { idx, song ->
                    val req = rememberBoundedImageRequest(song.thumbnail, 160)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .combinedClickable(
                                onClick = {
                                    connection?.playQueue(YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), song.toMediaMetadata()))
                                },
                                onLongClick = {
                                    menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) }
                                },
                            )
                            .padding(vertical = 6.dp),
                    ) {
                        AsyncImage(
                            model = req,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = look.song.sp,
                                lineHeight = look.lineOf(look.song),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artists.joinToString(", ") { it.name },
                                fontFamily = InterFontFamily,
                                fontSize = look.songBy.sp,
                                lineHeight = look.lineOf(look.songBy),
                                color = Color.White.copy(alpha = 0.56f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable {
                                    menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) }
                                },
                        ) {
                            Icon(lookIcon(R.drawable.more_vert), contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        }
                    }
                    if (idx < col.lastIndex) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp, modifier = Modifier.padding(start = 60.dp))
                    }
                }
            }
        }
    }
}

// ---- live explore page ------------------------------------------------------------------------

@Composable
internal fun PageExploreGridBlock(block: PageBlock.ExploreGrid, page: PageContext) {
    val moodVm: MoodAndGenresViewModel = hiltViewModel()
    val exploreVm: ExploreViewModel = hiltViewModel()
    val groups by moodVm.moodAndGenres.collectAsState()
    val explorePage by exploreVm.explorePage.collectAsState()
    val serviceVm: ServiceShelvesViewModel = hiltViewModel()
    val service by serviceVm.state.collectAsState()
    val charts = if (block.showCharts && (service.name == null || homeKeepsCatalog())) rememberCharts() else emptyList()
    val connection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val edgePad = page.side
    val shelves = LocalShelfLook.current

    Column(verticalArrangement = Arrangement.spacedBy(shelves.space - 4.dp), modifier = Modifier.fillMaxWidth()) {
        // a module that picks home's music picks here too, the catalog's own only come along while it's still in home's stack
        val fromCatalog = service.name == null || homeKeepsCatalog()
        val newReleases = if (fromCatalog) explorePage?.newReleaseAlbums.orEmpty() else emptyList()
        if (service.shelves.isNotEmpty()) PageServiceShelves(service.shelves, serviceVm, block.cardWidth, edgePad)

        // wide feature cards, the label, title and subtitle above a 16:10 picture
        if (block.showFeatures && newReleases.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = edgePad),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(newReleases.take(8), key = { "feat:${it.browseId}" }) { album ->
                    EditorialNewFeatureCard(
                        album = album,
                        onClick = { page.navController.navigate("album/${album.browseId}") },
                        onMenu = { openCatalogMenu(album, page.navController, menuState, scope) },
                    )
                }
            }
        }

        // 2) New Releases square shelf
        if (block.showNewReleases && newReleases.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(title = pageLabel(block.labels, "newReleases", R.string.page_label_new_releases), onChevronClick = { page.navController.navigate("new_release") })
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = edgePad),
                    horizontalArrangement = Arrangement.spacedBy(shelves.gap),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(newReleases.drop(1).take(16), key = { "nr:${it.browseId}" }) { album ->
                        StandardShelfCard(
                            item = album,
                            width = block.cardWidth,
                            corner = shelves.cover ?: 10.dp,
                            onClick = { page.navController.navigate("album/${album.browseId}") },
                            onMenu = { openCatalogMenu(album, page.navController, menuState, scope) },
                        )
                    }
                }
            }
        }

        charts.forEach { chart ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) { ShelfHeader(title = chart.title) }
                val songs = remember(chart) { chart.items.filterIsInstance<SongItem>() }
                if (songs.size >= ChartRows && songs.size == chart.items.size) {
                    PagedSongsRow(songs, ChartRows, edgePad, page.navController, connection, menuState)
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = edgePad),
                        horizontalArrangement = Arrangement.spacedBy(shelves.gap),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(chart.items.distinctBy { it.id }.take(20), key = { "chart:${it.id}" }) { item ->
                            StandardShelfCard(
                                item = item,
                                width = block.cardWidth,
                                corner = shelves.cover ?: 10.dp,
                                onClick = { openCatalogItem(item, page.navController, connection) },
                                onMenu = { openCatalogMenu(item, page.navController, menuState, scope) },
                            )
                        }
                    }
                }
            }
        }

        val allGroups = groups.orEmpty()
        if (allGroups.isEmpty() && newReleases.isEmpty() && service.shelves.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 44.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            return@Column
        }

        allGroups.forEach { group ->
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = edgePad),
            ) {
                if (block.showTitles) ShelfHeader(title = group.title)
                val rows = remember(group.items, block.columns) { group.items.chunked(block.columns) }
                Column(verticalArrangement = Arrangement.spacedBy(block.gap)) {
                    rows.forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(block.gap), modifier = Modifier.fillMaxWidth()) {
                            rowItems.forEach { item ->
                                LaunchedEffect(item.endpoint.browseId, item.endpoint.params) {
                                    moodVm.requestCovers(item.endpoint.browseId, item.endpoint.params)
                                }
                                val cover = moodVm.covers[coverKey(item.endpoint.browseId, item.endpoint.params)]?.firstOrNull()
                                MoodSleeveCard(
                                    item = item,
                                    coverUrl = cover,
                                    aspect = block.aspect,
                                    corner = block.corner,
                                    duotoneFill = block.tile == MoodTile.Duotone,
                                    modifier = Modifier.weight(1f),
                                    onClick = { openMoodItem(item, page.navController) },
                                )
                            }
                            repeat(block.columns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

private fun homeKeepsCatalog(): Boolean = SlotItems.Catalog in AppRoutes.sources(Slot.Home)

// the charts, asked for once per visit and left out quietly when there are none
@Composable
private fun rememberCharts(): List<ChartsPage.ChartSection> {
    val charts: ChartsViewModel = hiltViewModel()
    val found by charts.chartsPage.collectAsState()
    LaunchedEffect(charts) { if (charts.chartsPage.value == null) charts.loadCharts() }
    val topSongs = stringResource(R.string.page_label_top_songs)
    val plain = stringResource(R.string.page_label_charts)
    return remember(found, topSongs, plain) {
        found?.sections.orEmpty().filter { it.items.isNotEmpty() }.take(4).map { section ->
            section.copy(title = section.title.ifBlank { if (section.items.all { it is SongItem }) topSongs else plain })
        }
    }
}

private const val ChartRows = 4

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EditorialNewFeatureCard(
    album: AlbumItem,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val artist = album.artists?.joinToString(", ") { it.name }.orEmpty()
    val req = rememberBoundedImageRequest(album.thumbnail, 560)
    Column(
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .width(308.dp)
            .combinedClickable(onClick = onClick, onLongClick = onMenu),
    ) {
        Text(
            text = (album.year?.let { stringResource(R.string.page_label_new_release_year, it.toString()) } ?: stringResource(R.string.page_label_new_release)).uppercase(),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            letterSpacing = 0.5.sp,
            color = Color.White.copy(alpha = 0.52f),
            maxLines = 1,
        )
        Text(
            text = album.title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 20.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (artist.isNotBlank()) {
            Text(
                text = artist,
                fontFamily = InterFontFamily,
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.54f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.48f)
                .homeSharedElement("album-${album.id}", 14.dp, album.thumbnail)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1C1C20)),
        ) {
            AsyncImage(
                model = req,
                contentDescription = album.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
            )
        }
    }
}

@Composable
private fun MoodSleeveCard(
    item: MoodAndGenres.Item,
    coverUrl: String?,
    aspect: Float,
    corner: Dp,
    // the cover over the whole tile with the name at the bottom, instead of peeking out at the side
    duotoneFill: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val stripe = remember(item.stripeColor) { Color(item.stripeColor).copy(alpha = 1f) }
    val duotone = remember(stripe) {
        ColorFilter.colorMatrix(
            ColorMatrix(
                floatArrayOf(
                    stripe.red * 0.55f, stripe.red * 0.35f, stripe.red * 0.10f, 0f, stripe.red * 45f,
                    stripe.green * 0.55f, stripe.green * 0.35f, stripe.green * 0.10f, 0f, stripe.green * 45f,
                    stripe.blue * 0.55f, stripe.blue * 0.35f, stripe.blue * 0.10f, 0f, stripe.blue * 45f,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }
    val req = rememberBoundedImageRequest(coverUrl, 280)
    Box(
        modifier = modifier
            .aspectRatio(aspect)
            .clip(ExactCornerShape(corner))
            .background(stripe)
            .clickable(onClick = onClick),
    ) {
        if (req != null) {
            AsyncImage(
                model = req,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = duotone,
                modifier = Modifier
                    .fillMaxWidth(if (duotoneFill) 1f else 0.74f)
                    .fillMaxHeight()
                    .align(Alignment.CenterEnd),
            )
            if (!duotoneFill) Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.horizontalGradient(0f to stripe, 0.32f to stripe.copy(alpha = 0.85f), 0.75f to Color.Transparent)),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.22f)))),
        )
        Text(
            text = item.title,
            fontFamily = InterFontFamily,
            fontWeight = if (duotoneFill) FontWeight.SemiBold else FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(if (duotoneFill) Alignment.BottomStart else Alignment.TopStart).padding(12.dp),
        )
    }
}

@Composable
internal fun MoodTileCard(item: MoodAndGenres.Item, width: Dp, corner: Dp, onClick: () -> Unit) {
    val stripe = remember(item.stripeColor) { Color(item.stripeColor).copy(alpha = 1f) }
    Box(
        modifier = Modifier
            .width(width)
            .height(82.dp)
            .clip(ExactCornerShape(corner))
            .background(Brush.linearGradient(listOf(stripe, stripe.copy(alpha = 0.58f))))
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Text(
            text = item.title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

// ---- album and playlist header, animated or still -------------------------------------------------

@Composable
internal fun PageDetailHeaderBlock(block: PageBlock.DetailHeader, page: PageContext) {
    val obscured = LocalAppContentObscured.current
    val disableBlur by rememberPreference(DisableBlurKey, false)
    val subject = page.subject
    val forceFullBleed = block.fullBleedKey != null && page.entry.values[block.fullBleedKey].equals("true", ignoreCase = true)

    val albumEntity = subject.albumEntity
    val primaryArtist = albumEntity?.artists?.firstOrNull()
    val artistDisplay = albumEntity?.artists?.joinToString(", ") { it.name }?.takeIf { it.isNotBlank() }
        ?: subject.onlinePlaylist?.author?.name
    val paletteColor = rememberSubjectPaletteColor(subject.cover)
    val bgState = remember { mutableStateOf(paletteColor) }
    bgState.value = paletteColor

    // the album's animated cover when it has one, looked up once and kept in a small cache
    val motionCacheKey = remember(subject.title, artistDisplay) {
        if (subject.title.isBlank()) null else "${subject.title}|${artistDisplay.orEmpty()}"
    }
    val motionUrl by produceState<String?>(
        initialValue = motionCacheKey?.let { AlbumMotionUrlCache.get(it)?.takeUnless { v -> v == NoMotionSentinel } },
        motionCacheKey,
        subject.songs.firstOrNull()?.id,
    ) {
        if (motionCacheKey == null) {
            value = null
            return@produceState
        }
        val cached = AlbumMotionUrlCache.get(motionCacheKey)
        if (cached != null) {
            value = cached.takeUnless { it == NoMotionSentinel }
            return@produceState
        }
        // let the opening cover morph settle before starting a canvas network lookup
        kotlinx.coroutines.delay(380)
        val seed = subject.songs.firstOrNull()
        val artists = seed?.artists?.map { it.name }?.filter { it.isNotBlank() }
            ?: listOfNotNull(artistDisplay)
        val found = withContext(Dispatchers.IO) {
            runCatching {
                CanvasBackend.canvasForTrack(
                    TrackQuery(
                        title = seed?.title ?: subject.title,
                        artists = artists,
                        album = subject.title,
                        videoId = seed?.id,
                    ),
                )?.preferredAnimationUrl
            }.getOrNull()
        }
        AlbumMotionUrlCache.put(motionCacheKey, found ?: NoMotionSentinel)
        value = found
    }

    val useFullBleed = !motionUrl.isNullOrBlank() || forceFullBleed
    val totalSec = remember(subject.songs) { subject.songs.sumOf { it.duration.coerceAtLeast(0) } }
    val songsCountLabel = if (subject.songs.isNotEmpty()) pluralStringResource(R.plurals.n_song, subject.songs.size, subject.songs.size) else null
    val metaLine = remember(subject, totalSec, songsCountLabel) {
        buildList {
            albumEntity?.album?.year?.let { add(it.toString()) }
            songsCountLabel?.let { add(it) }
            if (totalSec > 0) add(makeTimeString(totalSec * 1000L))
        }.joinToString(" · ").ifBlank { subject.subtitle }
    }
    val beside = page.edgeToEdge && isWideLayout()
    val sidePad = if (beside) DetailSideInset else 16.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (beside) {
            DetailBeside(block, page, motionUrl) {
                DetailTitleMeta(
                    title = subject.title,
                    artistDisplay = artistDisplay,
                    primaryArtistId = primaryArtist?.id,
                    metaLine = metaLine,
                    navController = page.navController,
                    centred = false,
                )
            }
        } else if (useFullBleed && !subject.cover.isNullOrBlank()) {
            // the art runs edge to edge from the very top and dissolves into the page's colour behind the title and buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pullRoom(page.pull)
                    .height(470.dp),
            ) {
                Box(Modifier.fillMaxSize().pullZoom(page.pull)) {
                ArtistBanner(
                    photoUrl = subject.cover,
                    stillUrl = subject.cover,
                    motionUrl = motionUrl,
                    playMotion = { !motionUrl.isNullOrBlank() && !obscured.value },
                    edgeBlur = !disableBlur,
                    height = 470.dp,
                    scrollProgress = { 0f },
                    background = bgState,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to paletteColor.copy(alpha = 0.72f),
                                0.85f to paletteColor.copy(alpha = 0.96f),
                                1f to paletteColor,
                            ),
                        ),
                )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    DetailTitleMeta(
                        title = subject.title,
                        artistDisplay = artistDisplay,
                        primaryArtistId = primaryArtist?.id,
                        metaLine = metaLine,
                        navController = page.navController,
                    )
                }
            }
        } else {
            // a framed square cover, centred under the floating back and action buttons
            Spacer(Modifier.height(if (page.edgeToEdge) 104.dp else 8.dp))
            val winWidthDp = with(androidx.compose.ui.platform.LocalDensity.current) {
                androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp()
            }
            val side = (winWidthDp * 0.70f).coerceIn(190.dp, 268.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val req = rememberBoundedImageRequest(subject.cover, 640)
                AsyncImage(
                    model = req,
                    contentDescription = subject.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(side)
                        .shadow(20.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                DetailTitleMeta(
                    title = subject.title,
                    artistDisplay = artistDisplay,
                    primaryArtistId = primaryArtist?.id,
                    metaLine = metaLine,
                    navController = page.navController,
                )
            }
            Spacer(Modifier.height(16.dp))
        }

        if (!beside) DetailButtons(block, page, Modifier.fillMaxWidth().padding(horizontal = sidePad + 12.dp), Alignment.CenterHorizontally)

        // Expandable in-list search filter
        AnimatedVisibility(visible = block.showSearchFilter && page.subjectSearchOpen) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = sidePad, end = sidePad, top = 14.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp),
            ) {
                Icon(painterResource(R.drawable.search_outline), contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (page.subjectQuery.isEmpty()) {
                        Text(stringResource(R.string.page_detail_filter), fontFamily = InterFontFamily, fontSize = 14.sp, color = Color.White.copy(alpha = 0.45f))
                    }
                    BasicTextField(
                        value = page.subjectQuery,
                        onValueChange = page.onSubjectQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 14.sp, color = Color.White),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (page.subjectQuery.isNotEmpty()) {
                    Icon(
                        painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.clear),
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp).clickable { page.onSubjectQueryChange("") },
                    )
                }
            }
        }

        // the about text sits right on the page's colour, no box behind it
        val about = subject.description?.takeIf { it.isNotBlank() }
        if (block.showAbout && about != null) {
            var expanded by rememberSaveable(about) { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(start = sidePad + 2.dp, end = sidePad + 2.dp, top = 16.dp, bottom = 6.dp),
            ) {
                Text(
                    text = about,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = if (expanded) 40 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = if (expanded) 0.dp else 46.dp),
                )
                if (!expanded) {
                    Text(
                        text = stringResource(R.string.page_text_more).uppercase(),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// shuffle, a white play pill, then save or download, in one row
@Composable
private fun DetailButtons(block: PageBlock.DetailHeader, page: PageContext, modifier: Modifier, align: Alignment.Horizontal) {
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val subject = page.subject
    val albumEntity = subject.albumEntity
    val isBookmarked = albumEntity?.album?.bookmarkedAt != null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp, align),
        modifier = modifier,
    ) {
        DetailGlassCircleButton(
            under = page.under,
            icon = R.drawable.shuffle,
            active = false,
            size = 48.dp,
            onClick = {
                val items = subject.songs.shuffled().map(MediaMetadata::toMediaItem)
                if (items.isNotEmpty()) connection?.playQueue(ListQueue(title = subject.title, items = items))
            },
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(172.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .clickable {
                    val items = subject.songs.map(MediaMetadata::toMediaItem)
                    if (items.isNotEmpty()) connection?.playQueue(ListQueue(title = subject.title, items = items))
                },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Icon(lookIcon(R.drawable.play), contentDescription = stringResource(R.string.play), tint = Color.Black, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.play), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.Black)
            }
        }
        if (block.showBookmark && albumEntity != null) {
            DetailGlassCircleButton(
                under = page.under,
                icon = if (isBookmarked) R.drawable.check else R.drawable.add,
                active = isBookmarked,
                size = 48.dp,
                onClick = {
                    scope.launch(Dispatchers.IO) {
                        database.query {
                            update(albumEntity.album.copy(bookmarkedAt = if (isBookmarked) null else LocalDateTime.now()))
                        }
                    }
                },
            )
        } else if (block.showDownload && subject.songs.isNotEmpty()) {
            DetailGlassCircleButton(
                under = page.under,
                icon = R.drawable.download,
                active = false,
                size = 48.dp,
                onClick = {
                    subject.songs.forEach { song ->
                        val req = DownloadRequest.Builder(song.id, song.id.toUri())
                            .setCustomCacheKey(song.id)
                            .setData(song.title.toByteArray())
                            .build()
                        DownloadService.sendAddDownload(context, ExoDownloadService::class.java, req, false)
                    }
                },
            )
        }
    }
}

/** the cover at the side with the title and the buttons beside it, where a cover across the whole window would leave no room for the songs */
@Composable
private fun DetailBeside(block: PageBlock.DetailHeader, page: PageContext, motionUrl: String?, words: @Composable () -> Unit) {
    val obscured = LocalAppContentObscured.current
    val side = if (LocalConfiguration.current.screenHeightDp < 600) 200.dp else 260.dp
    Row(
        horizontalArrangement = Arrangement.spacedBy(34.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = DetailSideInset, end = DetailSideInset, bottom = 24.dp)
            .windowInsetsPadding(WindowInsets.stableStatusBars)
            .padding(top = 10.dp)
            .height(side),
    ) {
        Box(
            Modifier
                .size(side)
                .shadow(20.dp, RoundedCornerShape(10.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        ) {
            AsyncImage(
                model = rememberBoundedImageRequest(page.subject.cover, 640),
                contentDescription = page.subject.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (!motionUrl.isNullOrBlank() && !obscured.value) {
                CanvasArtworkPlayer(primaryUrl = motionUrl, fallbackUrl = null, isPlaying = true, maxSizePx = 720, modifier = Modifier.fillMaxSize())
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Spacer(Modifier.weight(0.42f))
            words()
            Spacer(Modifier.weight(1f))
            DetailButtons(block, page, Modifier.fillMaxWidth(), Alignment.Start)
        }
    }
}

/** how far in a list page stands on a wide window, clear of the back button floating at its corner */
internal val DetailSideInset = 74.dp

@Composable
private fun DetailTitleMeta(
    title: String,
    artistDisplay: String?,
    primaryArtistId: String?,
    metaLine: String,
    navController: NavController,
    centred: Boolean = true,
) {
    val align = if (centred) TextAlign.Center else TextAlign.Start
    Column(horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            lineHeight = 25.sp,
            color = Color.White,
            textAlign = align,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!artistDisplay.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = artistDisplay,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 18.sp,
                color = Color.White.copy(alpha = 0.88f),
                textAlign = align,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (primaryArtistId != null) Modifier.clickable { navController.navigate("artist/$primaryArtistId") } else Modifier,
            )
        }
        if (metaLine.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = metaLine,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.62f),
                textAlign = align,
            )
        }
    }
}

@Composable
private fun DetailGlassCircleButton(icon: Int, active: Boolean, under: GlassState?, size: Dp = 48.dp, onClick: () -> Unit) {
    LookGlassButton(under, Modifier.size(size), active = active, onClick = onClick) {
        Icon(lookIcon(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

// ---- editorial artist showcase (Full-bleed Animated & Static, 120fps LazyRows) ------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PageArtistShowcaseBlock(block: PageBlock.ArtistShowcase, page: PageContext) {
    val artist = page.subject.artist ?: return
    val connection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val obscured = LocalAppContentObscured.current
    val disableBlur by rememberPreference(DisableBlurKey, false)
    val scope = rememberCoroutineScope()

    val header = artist.header
    val stillUrl = header?.bannerUrl ?: header?.avatarUrl ?: page.subject.cover
    val motionUrl = if (block.motion) header?.motionUrl else null
    val latestRelease = remember(artist.albums) { artist.albums.firstOrNull() }
    val heroGlass = remember { GlassState() }
    val paletteColor = rememberSubjectPaletteColor(stillUrl)
    val bgState = remember { mutableStateOf(paletteColor) }
    bgState.value = paletteColor
    val edgePad = 16.dp

    Column(verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxWidth()) {
        // True full-bleed edge-to-edge hero starting at y = 0 (animated motion OR static HD photo dissolving cleanly into palette wash)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pullRoom(page.pull)
                .height(450.dp),
        ) {
            Box(Modifier.fillMaxSize().then(heroCapture(heroGlass)).pullZoom(page.pull)) {
            ArtistBanner(
                photoUrl = header?.avatarUrl ?: stillUrl,
                stillUrl = stillUrl,
                motionUrl = motionUrl,
                playMotion = { block.motion && !motionUrl.isNullOrBlank() && !obscured.value },
                edgeBlur = !disableBlur,
                height = 450.dp,
                scrollProgress = { 0f },
                background = bgState,
                // the photo stays sharp up top and only frosts into the page under the name and buttons
                topBlur = false,
                bottomBlurFraction = 0.42f,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.48f to paletteColor.copy(alpha = 0.72f),
                            0.86f to paletteColor.copy(alpha = 0.96f),
                            1f to paletteColor,
                        ),
                    ),
            )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                ArtistName(
                    name = artist.name,
                    logoUrl = header?.logoUrl,
                    logoAspect = header?.logoAspect,
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    DetailGlassCircleButton(
                        under = heroGlass,
                        icon = R.drawable.shuffle,
                        active = false,
                        size = 50.dp,
                        onClick = {
                            val items = page.subject.songs.shuffled().map(MediaMetadata::toMediaItem)
                            if (items.isNotEmpty()) connection?.playQueue(ListQueue(title = artist.name, items = items))
                        },
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable {
                                val items = page.subject.songs.map(MediaMetadata::toMediaItem)
                                if (items.isNotEmpty()) connection?.playQueue(ListQueue(title = artist.name, items = items))
                            },
                    ) {
                        Icon(lookIcon(R.drawable.play), contentDescription = stringResource(R.string.play), tint = Color.Black, modifier = Modifier.size(28.dp))
                    }
                    DetailGlassCircleButton(
                        under = heroGlass,
                        icon = if (artist.liked || artist.subscribed == true) R.drawable.favorite else R.drawable.favorite_border,
                        active = artist.liked || artist.subscribed == true,
                        size = 50.dp,
                        onClick = {
                            if (artist.showSubscribe) artist.onToggleSubscribe() else artist.onToggleLike()
                        },
                    )
                }
            }
        }

        // Latest Release squircle glass card
        if (block.showLatestRelease && latestRelease != null) {
            val req = rememberBoundedImageRequest(latestRelease.thumbnail, 260)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = edgePad)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .combinedClickable(
                        onClick = { page.navController.navigate("album/${latestRelease.browseId}") },
                        onLongClick = { openCatalogMenu(latestRelease, page.navController, menuState, scope) },
                    )
                    .padding(12.dp),
            ) {
                AsyncImage(
                    model = req,
                    contentDescription = latestRelease.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(92.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)),
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = (latestRelease.year?.toString() ?: pageLabel(block.labels, "latestRelease", R.string.page_artist_latest_release)).uppercase(),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.6.sp,
                        color = Color.White.copy(alpha = 0.58f),
                    )
                    Text(
                        text = latestRelease.title,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.page_artist_recent_release),
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable { openCatalogMenu(latestRelease, page.navController, menuState, scope) },
                ) {
                    Icon(lookIcon(R.drawable.more_vert), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        // All separated catalog sections (all LazyRow = 120fps)
        artist.sections.forEachIndexed { sIdx, section ->
            if (section.items.isEmpty()) return@forEachIndexed
            val songs = section.items.filterIsInstance<SongItem>()
            val seeAllAction: (() -> Unit)? = section.moreEndpoint?.let { ep ->
                {
                    val params = ep.params?.let { "?params=${Uri.encode(it)}" }.orEmpty()
                    page.navController.navigate("artist/${artist.id}/items?browseId=${Uri.encode(ep.browseId)}$params")
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(title = section.title, onChevronClick = seeAllAction)
                }
                if (songs.size == section.items.size && songs.size >= 4) {
                    PagedSongsRow(
                        songs = songs.take(20),
                        rowsPerCol = 4,
                        edgePad = edgePad,
                        navController = page.navController,
                        connection = connection,
                        menuState = menuState,
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = edgePad),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(section.items.take(16), key = { "${sIdx}:${it.id}" }) { item ->
                            StandardShelfCard(
                                item = item,
                                width = 148.dp,
                                corner = 10.dp,
                                onClick = { openCatalogItem(item, page.navController, connection) },
                                onMenu = { openCatalogMenu(item, page.navController, menuState, scope) },
                            )
                        }
                    }
                }
            }
        }

        // About Artist + Glass Stat Chips
        val bio = artist.bio?.takeIf { it.isNotBlank() }
        if ((block.showBio && bio != null) || (block.showStats && (!artist.monthlyListeners.isNullOrBlank() || !artist.subscribers.isNullOrBlank()))) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = edgePad),
            ) {
                ShelfHeader(title = stringResource(R.string.page_artist_about, artist.name))
                if (block.showStats && (!artist.monthlyListeners.isNullOrBlank() || !artist.subscribers.isNullOrBlank())) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        artist.monthlyListeners?.takeIf { it.isNotBlank() }?.let {
                            StatGlassChip(label = stringResource(R.string.page_artist_monthly_listeners), value = it, modifier = Modifier.weight(1f))
                        }
                        artist.subscribers?.takeIf { it.isNotBlank() }?.let {
                            StatGlassChip(label = stringResource(R.string.page_artist_subscribers), value = it, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (block.showBio && bio != null) {
                    var expanded by rememberSaveable(bio) { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { expanded = !expanded }
                            .padding(14.dp),
                    ) {
                        Text(
                            text = bio,
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = if (expanded) 50 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(if (expanded) R.string.page_text_less else R.string.page_text_more),
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = Color.White,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatGlassChip(label: String, value: String, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(value, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, fontFamily = InterFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1)
    }
}

// ---- segmented & grouped setting renderers ------------------------------------------------------

@Composable
internal fun PageStyledSettingBlock(block: PageBlock.Setting, page: PageContext) {
    val field = page.entry.fields.firstOrNull { it.id == block.key } ?: return
    val current = page.entry.values[field.id] ?: field.default
    when {
        block.style == "segmented" && field.kind == FieldKind.Select && field.options.size in 2..5 -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Text(field.label, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
                if (field.description.isNotBlank()) {
                    Text(field.description, fontFamily = InterFontFamily, fontSize = 12.sp, color = Color.White.copy(alpha = 0.56f))
                }
                SegmentedPillBar(
                    items = field.options.map { it.id to it.label },
                    selected = current,
                    onSelect = { page.onField(page.entry.id, field.id, it) },
                )
            }
        }
        block.style == "grouped" && field.kind == FieldKind.Toggle -> {
            val checked = current.equals("true", ignoreCase = true)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { page.onField(page.entry.id, field.id, (!checked).toString()) }
                    .padding(vertical = 6.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(field.label, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color.White)
                    if (field.description.isNotBlank()) {
                        Text(field.description, fontFamily = InterFontFamily, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f), maxLines = 2)
                    }
                }
                AppSwitch(
                    checked = checked,
                    onCheckedChange = { page.onField(page.entry.id, field.id, it.toString()) },
                )
            }
        }
        else -> {
            val one = page.entry.copy(fields = listOf(field))
            ModuleOptions(entry = one, onPick = { _, _ -> }, onField = { f, v -> page.onField(page.entry.id, f, v) }, titled = false)
        }
    }
}

@Composable
internal fun SegmentedPillBar(
    items: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    LookControls.segments?.let { look ->
        LookSegments(look, items.map { it.second }, items.indexOfFirst { it.first == selected }.coerceAtLeast(0), { onSelect(items[it].first) }, Modifier)
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(3.dp),
    ) {
        items.forEach { (value, label) ->
            val lit = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (lit) Color.White else Color.Transparent)
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
            ) {
                Text(
                    text = label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (lit) Color.Black else Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// ---- shared helpers -----------------------------------------------------------------------------

@Composable
internal fun GlassActionPill(label: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(50))
            .background(if (filled) Color.White else Color.White.copy(alpha = 0.10f))
            .border(0.5.dp, Color.White.copy(alpha = if (filled) 0f else 0.14f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
    ) {
        Text(label, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = if (filled) Color.Black else Color.White)
    }
}

internal fun catalogSubtitle(item: CatalogItem): String = when (item) {
    is SongItem -> item.artists.joinToString(", ") { it.name }
    is AlbumItem -> listOfNotNull(item.artists?.joinToString(", ") { it.name }?.ifBlank { null }, item.year?.toString()).joinToString(" · ")
    is PlaylistItem -> item.author?.name ?: item.songCountText.orEmpty()
    is ArtistItem -> ""
}

internal fun openCatalogItem(
    item: CatalogItem,
    navController: NavController,
    connection: com.mochyy.mochymusic.playback.PlayerConnection?,
) {
    when (item) {
        is SongItem -> connection?.playQueue(YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata()))
        is AlbumItem -> navController.navigate("album/${item.browseId}")
        is ArtistItem -> navController.navigate("artist/${item.id}")
        is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
    }
}

internal fun openCatalogMenu(
    item: CatalogItem,
    navController: NavController,
    menuState: MenuState,
    scope: CoroutineScope,
) {
    menuState.show {
        when (item) {
            is SongItem -> YouTubeSongMenu(song = item, navController = navController, onDismiss = menuState::dismiss)
            is AlbumItem -> YouTubeAlbumMenu(albumItem = item, navController = navController, onDismiss = menuState::dismiss)
            is ArtistItem -> YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss)
            is PlaylistItem -> YouTubePlaylistMenu(playlist = item, coroutineScope = scope, onDismiss = menuState::dismiss)
        }
    }
}

internal fun openMoodItem(item: MoodAndGenres.Item, navController: NavController) {
    val browseId = item.endpoint.browseId
    if (browseId.startsWith(SERVICE_CATEGORY_PREFIX)) {
        val q = parseServiceCategoryQuery(browseId, item.title)
        navController.navigate("search/${Uri.encode(q)}")
    } else {
        val params = item.endpoint.params?.let { "?params=${Uri.encode(it)}" }.orEmpty()
        navController.navigate("youtube_browse/${Uri.encode(browseId)}$params")
    }
}

internal enum class SubjectSort { Default, Title, Artist }

// the module's word for [key] when it brings one in "labels", mochy's own otherwise
@Composable
internal fun pageLabel(labels: Map<String, String>, key: String, @StringRes fallback: Int): String =
    labels[key] ?: stringResource(fallback)

// the key a library album or playlist hands its page over with, the same one mochy's own cards use
private fun localTransitionKey(item: LocalItem): String? = when (item) {
    is LocalAlbumEntity -> "album-${item.id}"
    is LocalPlaylistEntity -> "playlist-${item.id}"
    else -> null
}
