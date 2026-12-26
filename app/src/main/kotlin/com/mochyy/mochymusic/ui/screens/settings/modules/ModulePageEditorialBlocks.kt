// virtualized 120fps live feed, explore grid, unified live search, floating top bar, editorial album/playlist/artist headers (animated & static), cover-palette backdrops, library links, and segmented/grouped setting blocks for module pages

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.mochyy.mochymusic.ui.component.coverTransitionKey
import com.mochyy.mochymusic.ui.component.homeSharedElement
import com.mochyy.mochymusic.backend.CanvasBackend
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.constants.DisableBlurKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.db.entities.Album as LocalAlbumEntity
import com.mochyy.mochymusic.db.entities.Artist as LocalArtistEntity
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist as LocalPlaylistEntity
import com.mochyy.mochymusic.db.entities.SearchHistory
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
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SearchSummaryPage
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.module.catalog.WatchEndpoint
import com.mochyy.mochymusic.modules.skin.HeroCards
import com.mochyy.mochymusic.modules.skin.MoodTile
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.playback.queues.YouTubeQueue
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.MenuState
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
import com.mochyy.mochymusic.viewmodels.ExploreViewModel
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import com.mochyy.mochymusic.viewmodels.MoodAndGenresViewModel
import com.mochyy.mochymusic.viewmodels.OnlineSearchSuggestionViewModel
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
private val BarLine = Color.White.copy(alpha = 0.14f)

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
private fun rememberBoundedImageRequest(url: String?, maxPx: Int): Any? {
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

// ---- floating top chrome bar --------------------------------------------------------------------

@Composable
internal fun PageFloatingBarBlock(block: PageBlock.FloatingBar, page: PageContext) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val title = block.title?.let { page.subject.fill(it, page.entry.values) }?.takeIf { it.isNotBlank() }

    val wantsProfile = "profile" in block.actions
    val pillActions = remember(block.actions) { block.actions.filterNot { it == "profile" } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (block.line) Modifier.drawBehind { drawLine(BarLine, Offset(0f, size.height), Offset(size.width, size.height), 0.6.dp.toPx()) } else Modifier)
            .padding(top = 6.dp, bottom = if (block.line) 10.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (block.showBack) {
            FloatingGlassCircle(icon = R.drawable.arrow_back) {
                page.navController.navigateUp()
            }
        }
        if (title != null) {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = block.titleSize.sp,
                letterSpacing = (-0.6).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (pillActions.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp)
                    .animateContentSize(tween()),
            ) {
                pillActions.forEach { action ->
                    val icon = when (action) {
                        "settings" -> R.drawable.settings
                        "history" -> R.drawable.music_history
                        "search" -> R.drawable.search_outline
                        "sort" -> R.drawable.tune
                        "share" -> R.drawable.share
                        "more" -> R.drawable.more_vert
                        "createplaylist" -> R.drawable.add
                        else -> null
                    }
                    if (icon != null) {
                        val active = (action == "search" && page.subjectSearchOpen) || (action == "sort" && page.subjectSort != SubjectSort.Default)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable {
                                    when (action) {
                                        "settings" -> page.navController.navigate("mochy_settings")
                                        "history" -> page.navController.navigate("history")
                                        "createplaylist" -> page.onRequestSheet(SheetKind.CreatePlaylist)
                                        "search" -> {
                                            if (page.subject.songs.isNotEmpty() || page.subject.albumEntity != null || page.subject.playlistEntity != null || page.subject.onlinePlaylist != null) {
                                                page.onToggleSubjectSearch()
                                            } else {
                                                page.navController.navigate("search_input")
                                            }
                                        }
                                        "sort" -> page.onCycleSubjectSort()
                                        "share" -> shareSubjectLink(context, page.subject)
                                        "more" -> openSubjectMoreMenu(page, menuState, database, scope)
                                    }
                                },
                        ) {
                            Icon(lookIcon(icon), contentDescription = action, tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
        if (wantsProfile) {
            ProfileAvatarButton(onClick = { page.navController.navigate("mochy_settings") })
        }
    }
}

@Composable
private fun ProfileAvatarButton(onClick: () -> Unit) {
    val homeVm: HomeViewModel = hiltViewModel()
    val accountImg by homeVm.accountImageUrl.collectAsState()
    val profilePicUri by rememberPreference(ProfilePicUriKey, "")
    val url = remember(profilePicUri, accountImg) {
        profilePicUri.takeIf { it.isNotBlank() }?.let { if (it.contains("://")) it else "file://$it" } ?: accountImg
    }
    val req = rememberBoundedImageRequest(url, 128)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick),
    ) {
        if (req != null) {
            AsyncImage(
                model = req,
                contentDescription = stringResource(R.string.page_label_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(painterResource(R.drawable.person), contentDescription = stringResource(R.string.page_label_profile), tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FloatingGlassCircle(icon: Int, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.6.dp, Color.White.copy(alpha = 0.20f), CircleShape)
            .clickable(onClick = onClick),
    ) {
        Icon(lookIcon(icon), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

private fun shareSubjectLink(context: android.content.Context, subject: PageSubject) {
    val url = subject.onlinePlaylist?.shareLink?.takeIf { it.isNotBlank() }
        ?: subject.albumEntity?.album?.playlistId?.let { "https://music.youtube.com/playlist?list=$it" }
        ?: subject.artist?.id?.let { "https://music.youtube.com/channel/$it" }
        ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

private fun openSubjectMoreMenu(
    page: PageContext,
    menuState: MenuState,
    database: com.mochyy.mochymusic.db.MusicDatabase,
    scope: CoroutineScope,
) {
    val subject = page.subject
    when {
        subject.albumEntity != null -> menuState.show {
            AlbumMenu(originalAlbum = subject.albumEntity, navController = page.navController, onDismiss = menuState::dismiss)
        }
        subject.playlistEntity != null -> menuState.show {
            PlaylistMenu(playlist = subject.playlistEntity, coroutineScope = scope, onDismiss = menuState::dismiss, navController = page.navController)
        }
        subject.onlinePlaylist != null -> menuState.show {
            YouTubePlaylistMenu(playlist = subject.onlinePlaylist, coroutineScope = scope, onDismiss = menuState::dismiss)
        }
        subject.artist != null -> {
            val artistId = subject.artist.id
            scope.launch {
                val entity = withContext(Dispatchers.IO) { database.artist(artistId).firstOrNull() }
                if (entity != null) {
                    menuState.show { ArtistMenu(originalArtist = entity, coroutineScope = scope, onDismiss = menuState::dismiss) }
                } else {
                    val item = ArtistItem(id = artistId, title = subject.artist.name, thumbnail = subject.cover)
                    menuState.show { YouTubeArtistMenu(artist = item, onDismiss = menuState::dismiss) }
                }
            }
        }
    }
}

// ---- live home feed block ------------------------------------------------------------------------

private data class HeroPickEntry(
    val key: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val item: CatalogItem,
    val isMadeForYouMesh: Boolean = false,
)

@Composable
internal fun PageHomeFeedBlock(block: PageBlock.HomeFeed, page: PageContext) {
    val viewModel: HomeViewModel = hiltViewModel()
    val homePage by viewModel.homePage.collectAsState()
    val explorePage by viewModel.explorePage.collectAsState()
    val dailyDiscover by viewModel.dailyDiscover.collectAsState()
    val similarRecs by viewModel.similarRecommendations.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
    val selectedChip by viewModel.selectedChip.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val quickPicks by viewModel.quickPicks.collectAsState()
    val connection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()

    fun flagOff(key: String?): Boolean = key != null && page.entry.values[key].equals("true", ignoreCase = true)
    val hideTopPicks = flagOff(block.hideTopPicksKey)
    val hideRecents = flagOff(block.hideRecentsKey)
    val hideMoods = flagOff(block.hideMoodsKey)
    val hideVideos = flagOff(block.hideVideosKey)
    val edgePad = 16.dp

    Column(verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxWidth()) {
        val chips = homePage?.chips.orEmpty()
        if (block.showChips && chips.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = edgePad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(chips, key = { it.title }) { chip ->
                    val picked = chip == selectedChip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (picked) Color.White else Color.White.copy(alpha = 0.10f))
                            .clickable { viewModel.toggleChip(chip) }
                            .padding(horizontal = 15.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = chip.title,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = if (picked) Color.Black else Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (isLoading && homePage == null && quickPicks.isNullOrEmpty() && dailyDiscover.isNullOrEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            return@Column
        }

        val sections = remember(homePage, hideVideos) {
            homePage?.sections.orEmpty().filter { sec ->
                if (!hideVideos) true else sec.items.none { (it as? SongItem)?.isVideoSong == true }
            }
        }

        // the picks row follows the listener: daily discover, similar picks, then the feed's lead items
        // the words read here, so the list below is built from plain strings and rebuilt only when they change
        val madeForYou = pageLabel(block.labels, "madeForYou", R.string.page_label_made_for_you)
        val mixedFromListening = stringResource(R.string.page_label_mixed_from_listening)
        val moreFrom = stringResource(R.string.page_label_more_from)
        val similarTo = stringResource(R.string.page_label_similar_to)
        val recommendedAlbum = stringResource(R.string.page_label_recommended_album)
        val featuredPlaylist = stringResource(R.string.page_label_featured_playlist)
        val recommendedArtist = stringResource(R.string.page_label_recommended_artist)
        val topPick = stringResource(R.string.page_label_top_pick)
        val heroPicks = remember(dailyDiscover, similarRecs, sections, madeForYou, moreFrom, block.hero.mesh) {
            buildList {
                val seen = HashSet<String>()
                // the first card is the feed's first playlist, drawn as a big gradient mix card
                val firstMix = sections.firstOrNull { sec -> sec.items.any { it is PlaylistItem } }
                    ?.items?.firstOrNull { it is PlaylistItem }
                if (firstMix != null && seen.add(firstMix.id)) {
                    val pl = firstMix as PlaylistItem
                    add(
                        HeroPickEntry(
                            key = "mix:${pl.id}",
                            eyebrow = madeForYou,
                            title = pl.title,
                            subtitle = pl.author?.name ?: pl.songCountText ?: mixedFromListening,
                            item = pl,
                            isMadeForYouMesh = block.hero.mesh,
                        ),
                    )
                }
                // Next: Daily Discover personalized recommendations
                dailyDiscover.orEmpty().forEach { dd ->
                    val rec = dd.recommendation
                    if (seen.add(rec.id)) {
                        val seedArtist = dd.seed.artists.firstOrNull()?.name ?: dd.seed.song.title
                        add(
                            HeroPickEntry(
                                key = "dd:${rec.id}",
                                eyebrow = moreFrom.format(seedArtist),
                                title = rec.title,
                                subtitle = catalogSubtitle(rec),
                                item = rec,
                            ),
                        )
                    }
                }
                // Next: Similar recommendations
                similarRecs.orEmpty().forEach { sim ->
                    sim.items.take(3).forEach { rec ->
                        if (seen.add(rec.id)) {
                            add(
                                HeroPickEntry(
                                    key = "sim:${rec.id}",
                                    eyebrow = similarTo.format(sim.title.title),
                                    title = rec.title,
                                    subtitle = catalogSubtitle(rec),
                                    item = rec,
                                ),
                            )
                        }
                    }
                }
                // Fill with lead online home section picks
                sections.firstOrNull()?.items.orEmpty().forEach { item ->
                    if (seen.add(item.id) && size < 14) {
                        add(
                            HeroPickEntry(
                                key = "lead:${item.id}",
                                eyebrow = when (item) {
                                    is AlbumItem -> item.year?.toString() ?: recommendedAlbum
                                    is PlaylistItem -> featuredPlaylist
                                    is ArtistItem -> recommendedArtist
                                    is SongItem -> topPick
                                },
                                title = item.title,
                                subtitle = catalogSubtitle(item),
                                item = item,
                            ),
                        )
                    }
                }
            }.take(14)
        }

        if (block.heroFirst && !hideTopPicks && heroPicks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(title = pageLabel(block.labels, "topPicks", R.string.page_label_top_picks))
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = edgePad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(heroPicks, key = { it.key }) { pick ->
                        val card = @Composable {
                            HeroPortraitCard(
                                pick = pick,
                                look = block.hero,
                                onClick = { openCatalogItem(pick.item, page.navController, connection) },
                                onMenu = { openCatalogMenu(pick.item, page.navController, menuState, scope) },
                            )
                        }
                        if (!block.hero.captionAbove) card() else Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(block.hero.width)) {
                            Text(
                                text = pick.eyebrow, fontFamily = InterFontFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.56f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            card()
                        }
                    }
                }
            }
        }

        // recently played, square covers in a row, its chevron opens the history
        val recents = recentlyPlayed.orEmpty()
        if (!hideRecents && recents.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(title = pageLabel(block.labels, "recentlyPlayed", R.string.page_label_recently_played), onChevronClick = { page.navController.navigate("history") })
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = edgePad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(recents.take(16), key = { "${it::class.simpleName}:${it.id}" }) { item ->
                        LocalItemShelfCard(
                            item = item,
                            width = block.cardWidth,
                            corner = block.cardCorner,
                            navController = page.navController,
                            connection = connection,
                            menuState = menuState,
                            scope = scope,
                        )
                    }
                }
            }
        }

        // 3) Quick Picks 4-row horizontal paged track columns
        val songLead = remember(sections, block.quickPicksRows) {
            sections.firstOrNull { sec -> sec.items.count { it is SongItem } >= block.quickPicksRows }
        }
        val leadSongs = remember(songLead) { songLead?.items?.filterIsInstance<SongItem>().orEmpty() }
        if (!hideRecents && leadSongs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(title = songLead?.title ?: pageLabel(block.labels, "quickPicks", R.string.page_label_quick_picks))
                }
                PagedSongsRow(
                    songs = leadSongs,
                    rowsPerCol = block.quickPicksRows,
                    edgePad = edgePad,
                    navController = page.navController,
                    connection = connection,
                    menuState = menuState,
                )
            }
        }

        // 4) Moods horizontal shelf
        val moods = explorePage?.moodAndGenres.orEmpty()
        if (block.showMoods && !hideMoods && moods.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(title = pageLabel(block.labels, "moods", R.string.page_label_moods), onChevronClick = { page.navController.navigate("mood_and_genres") })
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = edgePad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(moods.take(12), key = { "${it.endpoint.browseId}:${it.title}" }) { mood ->
                        MoodTileCard(
                            item = mood,
                            width = 136.dp,
                            corner = 12.dp,
                            onClick = { openMoodItem(mood, page.navController) },
                        )
                    }
                }
            }
        }

        // 5) Remaining catalog shelves (all LazyRow = 120fps)
        sections.forEachIndexed { secIdx, section ->
            if (!hideRecents && section == songLead) return@forEachIndexed
            if (secIdx == 0 && block.heroFirst && !hideTopPicks && dailyDiscover.isNullOrEmpty() && similarRecs.isNullOrEmpty()) return@forEachIndexed
            val songs = section.items.filterIsInstance<SongItem>()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.padding(horizontal = edgePad)) {
                    ShelfHeader(
                        title = section.title,
                        onChevronClick = section.endpoint?.let { ep ->
                            {
                                val params = ep.params?.let { "?params=${Uri.encode(it)}" }.orEmpty()
                                page.navController.navigate("youtube_browse/${Uri.encode(ep.browseId)}$params")
                            }
                        },
                    )
                }
                if (songs.size >= block.quickPicksRows * 2 && songs.size == section.items.size) {
                    PagedSongsRow(
                        songs = songs,
                        rowsPerCol = block.quickPicksRows,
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
                        items(section.items.take(18), key = { "${secIdx}:${it.id}" }) { item ->
                            StandardShelfCard(
                                item = item,
                                width = block.cardWidth,
                                corner = block.cardCorner,
                                onClick = { openCatalogItem(item, page.navController, connection) },
                                onMenu = { openCatalogMenu(item, page.navController, menuState, scope) },
                            )
                        }
                    }
                }
            }
        }

        // Load more / Refresh footer
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = edgePad, vertical = 4.dp),
        ) {
            val continuation = homePage?.continuation
            if (!continuation.isNullOrBlank()) {
                GlassActionPill(
                    label = stringResource(if (isLoadingMore) R.string.page_label_loading else R.string.page_label_load_more),
                    filled = false,
                    modifier = Modifier.weight(1f),
                    onClick = { if (!isLoadingMore) viewModel.loadMoreYouTubeItems(continuation) },
                )
            }
            GlassActionPill(
                label = stringResource(if (isRefreshing) R.string.page_label_refreshing else R.string.page_label_refresh),
                filled = false,
                modifier = Modifier.weight(1f),
                onClick = { if (!isRefreshing) viewModel.refresh() },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeroPortraitCard(
    pick: HeroPickEntry,
    look: HeroCards,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val corner = look.corner
    val req = rememberBoundedImageRequest(pick.item.thumbnail, 540)
    Box(
        modifier = Modifier
            .width(look.width)
            .aspectRatio(look.aspect)
            .homeSharedElement(coverTransitionKey(pick.item), corner, pick.item.thumbnail)
            .clip(ExactCornerShape(corner))
            .background(Color(0xFF1A1A1E))
            .border(0.5.dp, Color.White.copy(alpha = 0.14f), ExactCornerShape(corner))
            .combinedClickable(onClick = onClick, onLongClick = onMenu),
    ) {
        if (pick.isMadeForYouMesh) {
            // the mix card: a bright gradient with the playlist's name in the middle
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            0f to Color(0xFF1C4E80),
                            0.45f to Color(0xFF4CA855),
                            0.78f to Color(0xFF3FA8BD),
                            1f to Color(0xFF53B8CA),
                        ),
                    ),
            )
            Text(
                text = pick.title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                letterSpacing = (-0.6).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!look.captionAbove) Text(
                    text = pick.eyebrow,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                )
                if (pick.subtitle.isNotBlank()) {
                    Text(
                        text = pick.subtitle,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            // every other pick is its cover edge to edge, no live blur, with the words over a dark fade
            AsyncImage(
                model = req,
                contentDescription = pick.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to Color.Black.copy(alpha = 0.52f),
                            1f to Color.Black.copy(alpha = 0.88f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!look.captionAbove) Text(
                    text = pick.eyebrow,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = pick.title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (pick.subtitle.isNotBlank()) {
                    Text(
                        text = pick.subtitle,
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalItemShelfCard(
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
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (sub.isNotBlank()) {
            Text(
                text = sub,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandardShelfCard(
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
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (isArtist) TextAlign.Center else TextAlign.Start,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagedSongsRow(
    songs: List<SongItem>,
    rowsPerCol: Int,
    edgePad: Dp = 0.dp,
    navController: NavController,
    connection: com.mochyy.mochymusic.playback.PlayerConnection?,
    menuState: MenuState,
) {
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
                                fontSize = 15.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artists.joinToString(", ") { it.name },
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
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
                            Icon(painterResource(R.drawable.more_vert), contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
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
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val edgePad = 16.dp

    Column(verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxWidth()) {
        val newReleases = explorePage?.newReleaseAlbums.orEmpty()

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
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(newReleases.drop(1).take(16), key = { "nr:${it.browseId}" }) { album ->
                        StandardShelfCard(
                            item = album,
                            width = block.cardWidth,
                            corner = 10.dp,
                            onClick = { page.navController.navigate("album/${album.browseId}") },
                            onMenu = { openCatalogMenu(album, page.navController, menuState, scope) },
                        )
                    }
                }
            }
        }

        val allGroups = groups.orEmpty()
        if (allGroups.isEmpty() && newReleases.isEmpty()) {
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
private fun MoodTileCard(item: MoodAndGenres.Item, width: Dp, corner: Dp, onClick: () -> Unit) {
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

// ---- library links: one row per part of the library ----------------------------------------------

@Composable
internal fun PageLibraryLinksBlock(block: PageBlock.LibraryLinks, page: PageContext) {
    Column(Modifier.fillMaxWidth()) {
        block.items.forEachIndexed { idx, key ->
            val meta = when (key) {
                "playlists" -> Triple(block.labels["playlists"] ?: stringResource(R.string.playlists), R.drawable.queue_music, "library/playlists")
                "artists" -> Triple(block.labels["artists"] ?: stringResource(R.string.artists), R.drawable.artist, "library/artists")
                "albums" -> Triple(block.labels["albums"] ?: stringResource(R.string.albums), R.drawable.album, "library/albums")
                "songs" -> Triple(block.labels["songs"] ?: stringResource(R.string.songs), R.drawable.music_note, "library/songs")
                "downloaded" -> Triple(block.labels["downloaded"] ?: stringResource(R.string.downloaded), R.drawable.download, "auto_playlist/downloaded")
                "liked" -> Triple(block.labels["liked"] ?: stringResource(R.string.liked_songs), R.drawable.favorite, "auto_playlist/liked")
                "history" -> Triple(block.labels["history"] ?: stringResource(R.string.history), R.drawable.music_history, "history")
                else -> null
            } ?: return@forEachIndexed
            val (label, iconRes, route) = meta
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { page.navController.navigate(route) }
                    .padding(vertical = 13.dp, horizontal = 2.dp),
            ) {
                Icon(lookIcon(iconRes), contentDescription = null, tint = block.iconColor?.let { LookControls.color(it) } ?: Color.White, modifier = Modifier.size(22.dp))
                Text(
                    text = label,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 18.sp,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                Icon(painterResource(R.drawable.navigate_next), contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
            }
            if (idx < block.items.lastIndex) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f), thickness = 0.5.dp, modifier = Modifier.padding(start = 38.dp))
            }
        }
    }
}

// ---- unified live search block ------------------------------------------------------------------

private enum class LiveSearchSource(@StringRes val label: Int) { Online(R.string.page_search_online), Library(R.string.page_search_library) }

private enum class LiveSearchTab(@StringRes val label: Int, val filter: SearchFilter?) {
    All(R.string.filter_all, null),
    Songs(R.string.songs, SearchFilter.FILTER_SONG),
    Videos(R.string.page_search_videos, SearchFilter.FILTER_VIDEO),
    Albums(R.string.albums, SearchFilter.FILTER_ALBUM),
    Artists(R.string.artists, SearchFilter.FILTER_ARTIST),
    Playlists(R.string.playlists, SearchFilter.FILTER_COMMUNITY_PLAYLIST),
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PageSearchLiveBlock(block: PageBlock.SearchLive, page: PageContext) {
    // read here, since a tap that plays a library song names its queue outside composition
    val libraryQueueTitle = stringResource(R.string.page_search_library)
    val suggestionVm: OnlineSearchSuggestionViewModel = hiltViewModel()
    val suggestionState by suggestionVm.viewState.collectAsState()
    val database = LocalDatabase.current
    val connection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()

    val initialQuery = remember(page.subject.args) {
        page.subject.args["query"]?.let { runCatching { Uri.decode(it) }.getOrDefault(it) }.orEmpty()
    }
    var query by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var submittedQuery by rememberSaveable(initialQuery) { mutableStateOf(initialQuery) }
    var source by rememberSaveable { mutableStateOf(LiveSearchSource.Online) }
    var activeTab by rememberSaveable { mutableStateOf(LiveSearchTab.All) }

    var summary by remember { mutableStateOf<SearchSummaryPage?>(null) }
    var filteredItems by remember { mutableStateOf<List<CatalogItem>>(emptyList()) }
    var continuation by remember { mutableStateOf<String?>(null) }
    var loadingResults by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        suggestionVm.query.value = query
        if (query.isBlank()) {
            submittedQuery = ""
            summary = null
            filteredItems = emptyList()
            continuation = null
        }
    }

    LaunchedEffect(submittedQuery, activeTab, source) {
        val q = submittedQuery.trim()
        if (q.isEmpty() || source != LiveSearchSource.Online) return@LaunchedEffect
        loadingResults = true
        withContext(Dispatchers.IO) {
            runCatching { database.insert(SearchHistory(query = q)) }
            val activeFilter = activeTab.filter
            if (activeFilter == null) {
                summary = CatalogBackend.searchSummary(q).getOrNull()
                filteredItems = emptyList()
                continuation = null
            } else {
                val res = CatalogBackend.search(q, activeFilter).getOrNull()
                filteredItems = res?.items.orEmpty()
                continuation = res?.continuation
            }
        }
        loadingResults = false
    }

    val history by remember(database, query) { database.searchHistory(query) }.collectAsState(initial = emptyList())
    val localSongs by remember(database, query, source) {
        if (source == LiveSearchSource.Library && query.isNotBlank()) database.searchSongs(query, 40) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val localAlbums by remember(database, query, source) {
        if (source == LiveSearchSource.Library && query.isNotBlank()) database.searchAlbums(query, 16) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val localArtists by remember(database, query, source) {
        if (source == LiveSearchSource.Library && query.isNotBlank()) database.searchArtists(query, 16) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())
    val localPlaylists by remember(database, query, source) {
        if (source == LiveSearchSource.Library && query.isNotBlank()) database.searchPlaylists(query, 16) else kotlinx.coroutines.flow.flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val shape = RoundedCornerShape(block.corner)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(shape)
                .background(if (block.glass) Color.White.copy(alpha = 0.11f) else Color(0xFF1C1C1E))
                .border(0.6.dp, Color.White.copy(alpha = 0.14f), shape)
                .padding(horizontal = 14.dp),
        ) {
            Icon(
                painterResource(R.drawable.search_outline),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
                modifier = Modifier
                    .size(18.dp)
                    .clickable { if (query.isNotBlank()) submittedQuery = query.trim() },
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = block.placeholder ?: stringResource(R.string.page_search_placeholder),
                        fontFamily = InterFontFamily,
                        fontSize = 15.sp,
                        color = Color.White.copy(alpha = 0.45f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 15.sp, color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) submittedQuery = query.trim() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f))
                        .clickable {
                            query = ""
                            submittedQuery = ""
                        },
                ) {
                    Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.clear), tint = Color.White, modifier = Modifier.size(13.dp))
                }
            }
        }

        if (block.showSourceSwitcher) {
            SegmentedPillBar(
                items = LiveSearchSource.entries.map { it.name to stringResource(it.label) },
                selected = source.name,
                onSelect = { picked -> source = LiveSearchSource.valueOf(picked) },
            )
        }

        if (source == LiveSearchSource.Library) {
            if (query.isBlank()) {
                Text(
                    text = stringResource(R.string.page_search_library_hint),
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(vertical = 20.dp),
                )
            } else {
                if (localSongs.isEmpty() && localAlbums.isEmpty() && localArtists.isEmpty() && localPlaylists.isEmpty()) {
                    Text(stringResource(R.string.page_search_no_library_matches), fontFamily = InterFontFamily, fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 20.dp))
                }
                if (localSongs.isNotEmpty()) {
                    ShelfHeader(title = stringResource(R.string.songs))
                    localSongs.forEach { song ->
                        val meta = song.toMediaMetadata()
                        SearchResultSongRow(
                            title = meta.title,
                            subtitle = meta.artists.joinToString(", ") { it.name },
                            cover = meta.thumbnailUrl,
                            onClick = { connection?.playQueue(ListQueue(title = libraryQueueTitle, items = listOf(meta.toMediaItem()))) },
                            onMenu = { menuState.show { SongMenu(originalSong = song, navController = page.navController, onDismiss = menuState::dismiss) } },
                        )
                    }
                }
                if (localAlbums.isNotEmpty()) {
                    ShelfHeader(title = stringResource(R.string.albums))
                    localAlbums.forEach { album ->
                        SearchResultSongRow(
                            title = album.album.title,
                            subtitle = album.artists.joinToString(", ") { it.name },
                            cover = album.album.thumbnailUrl,
                            onClick = { page.navController.navigate("album/${album.id}") },
                            onMenu = { menuState.show { AlbumMenu(originalAlbum = album, navController = page.navController, onDismiss = menuState::dismiss) } },
                        )
                    }
                }
                if (localArtists.isNotEmpty()) {
                    ShelfHeader(title = stringResource(R.string.artists))
                    localArtists.forEach { artist ->
                        SearchResultSongRow(
                            title = artist.artist.name,
                            subtitle = stringResource(R.string.page_kind_artist),
                            cover = artist.artist.thumbnailUrl,
                            circle = true,
                            onClick = { page.navController.navigate("artist/${artist.id}") },
                            onMenu = { menuState.show { ArtistMenu(originalArtist = artist, coroutineScope = scope, onDismiss = menuState::dismiss) } },
                        )
                    }
                }
                if (localPlaylists.isNotEmpty()) {
                    ShelfHeader(title = stringResource(R.string.playlists))
                    localPlaylists.forEach { pl ->
                        SearchResultSongRow(
                            title = pl.playlist.name,
                            subtitle = pluralStringResource(R.plurals.n_song, pl.songCount, pl.songCount),
                            cover = pl.playlist.thumbnailUrl ?: pl.thumbnails.firstOrNull(),
                            onClick = { page.navController.navigate("local_playlist/${pl.id}") },
                            onMenu = { menuState.show { PlaylistMenu(playlist = pl, coroutineScope = scope, onDismiss = menuState::dismiss, navController = page.navController) } },
                        )
                    }
                }
            }
            return@Column
        }

        val showingResults = submittedQuery.isNotBlank() && submittedQuery.equals(query.trim(), ignoreCase = true)

        if (showingResults) {
            if (block.showFilters) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.bleedHorizontally(16.dp).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                ) {
                    LiveSearchTab.entries.forEach { tab ->
                        val lit = tab == activeTab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (lit) Color.White else Color.White.copy(alpha = 0.10f))
                                .clickable { activeTab = tab }
                                .padding(horizontal = 15.dp, vertical = 7.dp),
                        ) {
                            Text(stringResource(tab.label), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (lit) Color.Black else Color.White)
                        }
                    }
                }
            }

            if (loadingResults) {
                Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                }
            } else if (activeTab == LiveSearchTab.All) {
                val summaries = summary?.summaries.orEmpty()
                if (summaries.isEmpty()) {
                    Text(stringResource(R.string.page_search_no_results, submittedQuery), fontFamily = InterFontFamily, fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    val top = summaries.firstOrNull()?.items?.firstOrNull()
                    if (top != null) {
                        TopResultCard(
                            item = top,
                            onClick = { openCatalogItem(top, page.navController, connection) },
                            onMenu = { openCatalogMenu(top, page.navController, menuState, scope) },
                        )
                    }
                    summaries.forEachIndexed { sIdx, sec ->
                        val items = if (sIdx == 0 && top != null) sec.items.drop(1) else sec.items
                        if (items.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ShelfHeader(title = sec.title)
                                items.forEach { item ->
                                    CatalogResultRow(
                                        item = item,
                                        onClick = { openCatalogItem(item, page.navController, connection) },
                                        onMenu = { openCatalogMenu(item, page.navController, menuState, scope) },
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                if (filteredItems.isEmpty()) {
                    Text(stringResource(R.string.page_search_nothing_here), fontFamily = InterFontFamily, fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 24.dp))
                } else {
                    filteredItems.forEach { item ->
                        CatalogResultRow(
                            item = item,
                            onClick = { openCatalogItem(item, page.navController, connection) },
                            onMenu = { openCatalogMenu(item, page.navController, menuState, scope) },
                        )
                    }
                    val cont = continuation
                    if (!cont.isNullOrBlank()) {
                        GlassActionPill(
                            label = stringResource(R.string.page_label_load_more),
                            filled = false,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch(Dispatchers.IO) {
                                    val next = CatalogBackend.searchContinuation(cont).getOrNull()
                                    if (next != null) {
                                        filteredItems = (filteredItems + next.items).distinctBy { it.id }
                                        continuation = next.continuation
                                    }
                                }
                            },
                        )
                    }
                }
            }
        } else if (query.isNotBlank()) {
            suggestionState.suggestions.take(4).forEach { sug ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            query = sug
                            submittedQuery = sug
                        }
                        .padding(vertical = 9.dp, horizontal = 4.dp),
                ) {
                    Icon(painterResource(R.drawable.search_outline), contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
                    Text(sug, fontFamily = InterFontFamily, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(
                        painterResource(R.drawable.arrow_top_left),
                        contentDescription = stringResource(R.string.page_search_fill),
                        tint = Color.White.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp).clickable { query = sug },
                    )
                }
            }
            if (suggestionState.topMatches.isNotEmpty() || suggestionState.items.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
                (suggestionState.topMatches + suggestionState.items).distinctBy { it.id }.take(10).forEach { item ->
                    CatalogResultRow(
                        item = item,
                        onClick = { openCatalogItem(item, page.navController, connection) },
                        onMenu = { openCatalogMenu(item, page.navController, menuState, scope) },
                    )
                }
            }
        } else {
            if (block.showHistory && history.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(pageLabel(block.labels, "recent", R.string.page_search_recent), fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White, modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.clear),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.clickable { scope.launch(Dispatchers.IO) { database.clearSearchHistory() } },
                    )
                }
                history.take(15).forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                query = entry.query
                                submittedQuery = entry.query
                            }
                            .padding(vertical = 9.dp),
                    ) {
                        Icon(painterResource(R.drawable.music_history), contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                        Text(entry.query, fontFamily = InterFontFamily, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Icon(
                            painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.page_search_remove),
                            tint = Color.White.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp).clickable { scope.launch(Dispatchers.IO) { database.delete(entry) } },
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 0.5.dp)
                }
            }
            // the tiles pad themselves, so they get back the room this column keeps at its sides
            block.browse?.let { tiles -> Box(Modifier.bleedHorizontally(16.dp)) { PageExploreGridBlock(tiles, page) } }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopResultCard(item: CatalogItem, onClick: () -> Unit, onMenu: () -> Unit) {
    val sub = when (item) {
        is SongItem -> stringResource(R.string.page_search_song_by, item.artists.joinToString(", ") { it.name })
        is AlbumItem -> stringResource(R.string.page_search_album_by, item.artists?.joinToString(", ") { it.name }.orEmpty())
        is ArtistItem -> stringResource(R.string.page_kind_artist)
        is PlaylistItem -> stringResource(R.string.page_search_playlist_by, item.author?.name.orEmpty())
    }
    val req = rememberBoundedImageRequest(item.thumbnail, 220)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onMenu)
            .padding(14.dp),
    ) {
        AsyncImage(
            model = req,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(68.dp)
                .clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.page_search_top_result).uppercase(), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, letterSpacing = 0.8.sp, color = Color.White.copy(alpha = 0.55f))
            Text(item.title, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, fontFamily = InterFontFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onMenu),
        ) {
            Icon(painterResource(R.drawable.more_vert), contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun CatalogResultRow(item: CatalogItem, onClick: () -> Unit, onMenu: () -> Unit) {
    val sub = when (item) {
        is SongItem -> listOfNotNull(item.artists.joinToString(", ") { it.name }.ifBlank { null }, item.duration?.let { makeTimeString(it * 1000L) }).joinToString(" · ")
        is AlbumItem -> listOfNotNull(stringResource(R.string.page_kind_album), item.artists?.joinToString(", ") { it.name }?.ifBlank { null }, item.year?.toString()).joinToString(" · ")
        is ArtistItem -> stringResource(R.string.page_kind_artist)
        is PlaylistItem -> listOfNotNull(stringResource(R.string.page_kind_playlist), item.author?.name, item.songCountText).joinToString(" · ")
    }
    SearchResultSongRow(
        title = item.title,
        subtitle = sub,
        cover = item.thumbnail,
        circle = item is ArtistItem,
        onClick = onClick,
        onMenu = onMenu,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResultSongRow(
    title: String,
    subtitle: String,
    cover: String?,
    circle: Boolean = false,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val req = rememberBoundedImageRequest(cover, 160)
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(onClick = onClick, onLongClick = onMenu)
                .padding(vertical = 7.dp),
        ) {
            AsyncImage(
                model = req,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(50.dp)
                    .clip(if (circle) CircleShape else RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
            Column(Modifier.weight(1f)) {
                Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, fontFamily = InterFontFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.58f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onMenu),
            ) {
                Icon(painterResource(R.drawable.more_vert), contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp, modifier = Modifier.padding(start = 62.dp))
    }
}

// ---- album and playlist header, animated or still -------------------------------------------------

@Composable
internal fun PageDetailHeaderBlock(block: PageBlock.DetailHeader, page: PageContext) {
    val context = LocalContext.current
    val connection = LocalPlayerConnection.current
    val database = LocalDatabase.current
    val obscured = LocalAppContentObscured.current
    val disableBlur by rememberPreference(DisableBlurKey, false)
    val scope = rememberCoroutineScope()
    val subject = page.subject
    val forceFullBleed = block.fullBleedKey != null && page.entry.values[block.fullBleedKey].equals("true", ignoreCase = true)

    val albumEntity = subject.albumEntity
    val isBookmarked = albumEntity?.album?.bookmarkedAt != null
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
    val sidePad = 16.dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (useFullBleed && !subject.cover.isNullOrBlank()) {
            // the art runs edge to edge from the very top and dissolves into the page's colour behind the title and buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(470.dp),
            ) {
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

        // shuffle, a white play pill, then save or download, in one row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = sidePad + 12.dp),
        ) {
            DetailGlassCircleButton(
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

@Composable
private fun DetailTitleMeta(
    title: String,
    artistDisplay: String?,
    primaryArtistId: String?,
    metaLine: String,
    navController: NavController,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            lineHeight = 25.sp,
            color = Color.White,
            textAlign = TextAlign.Center,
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
                textAlign = TextAlign.Center,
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
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DetailGlassCircleButton(icon: Int, active: Boolean, size: Dp = 48.dp, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.13f))
            .border(0.6.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
    ) {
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
    val paletteColor = rememberSubjectPaletteColor(stillUrl)
    val bgState = remember { mutableStateOf(paletteColor) }
    bgState.value = paletteColor
    val edgePad = 16.dp

    Column(verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxWidth()) {
        // True full-bleed edge-to-edge hero starting at y = 0 (animated motion OR static HD photo dissolving cleanly into palette wash)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(450.dp),
        ) {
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
                    Icon(painterResource(R.drawable.more_vert), contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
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
private fun ShelfHeader(title: String, onChevronClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onChevronClick != null) Modifier.clickable(onClick = onChevronClick) else Modifier),
    ) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 21.sp,
            letterSpacing = (-0.25).sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onChevronClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(
                painterResource(R.drawable.navigate_next),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun GlassActionPill(label: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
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

private fun catalogSubtitle(item: CatalogItem): String = when (item) {
    is SongItem -> item.artists.joinToString(", ") { it.name }
    is AlbumItem -> listOfNotNull(item.artists?.joinToString(", ") { it.name }?.ifBlank { null }, item.year?.toString()).joinToString(" · ")
    is PlaylistItem -> item.author?.name ?: item.songCountText.orEmpty()
    is ArtistItem -> ""
}

private fun openCatalogItem(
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

private fun openCatalogMenu(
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

private fun openMoodItem(item: MoodAndGenres.Item, navController: NavController) {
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

// lets a scrolling row run out under its parent's side padding to the screen's edges, so its chips aren't cut 16dp short
private fun Modifier.bleedHorizontally(by: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val extra = by.roundToPx() * 2
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

// the module's word for [key] when it brings one in "labels", mochy's own otherwise
@Composable
private fun pageLabel(labels: Map<String, String>, key: String, @StringRes fallback: Int): String =
    labels[key] ?: stringResource(fallback)

// the key a library album or playlist hands its page over with, the same one mochy's own cards use
private fun localTransitionKey(item: LocalItem): String? = when (item) {
    is LocalAlbumEntity -> "album-${item.id}"
    is LocalPlaylistEntity -> "playlist-${item.id}"
    else -> null
}
