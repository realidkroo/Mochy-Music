// the live home feed as rows of the page's own list, so only what's on screen is made and the next rows load before the end is reached

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.HomePage
import com.mochyy.mochymusic.module.catalog.MoodAndGenres
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.modules.skin.HeroCards
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.playback.PlayerConnection
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.LocalPlayerBottomSheetState
import com.mochyy.mochymusic.ui.component.MenuState
import com.mochyy.mochymusic.ui.component.coverTransitionKey
import com.mochyy.mochymusic.ui.component.homeSharedElement
import com.mochyy.mochymusic.ui.screens.NetworkReload
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.HomeCategory
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull

internal data class HeroPickEntry(
    val key: String,
    val eyebrow: String,
    val title: String,
    val subtitle: String,
    val item: CatalogItem,
    val isMadeForYouMesh: Boolean = false,
)

/** one more row of the feed, with whether its songs go in columns */
@Immutable
internal class HomeShelf(val key: String, val section: HomePage.Section, val songs: List<SongItem>?)

/** everything the feed shows right now, gathered above the list so each row can be an item of its own */
@Stable
internal class HomeFeed(
    val block: PageBlock.HomeFeed,
    val page: PageContext,
    val viewModel: HomeViewModel,
    val chips: List<HomePage.Chip>,
    val selectedChip: HomePage.Chip?,
    val picks: List<HeroPickEntry>,
    val recents: List<LocalItem>,
    val quick: HomeShelf?,
    val moods: List<MoodAndGenres.Item>,
    val shelves: List<HomeShelf>,
    val waiting: Boolean,
    val loadingMore: Boolean,
    val connection: PlayerConnection?,
    val menuState: MenuState,
    val scope: CoroutineScope,
)


@Composable
internal fun rememberHomeFeed(block: PageBlock.HomeFeed, page: PageContext): HomeFeed {
    val viewModel: HomeViewModel = hiltViewModel()
    val homePage by viewModel.homePage.collectAsState()
    val explorePage by viewModel.explorePage.collectAsState()
    val dailyDiscover by viewModel.dailyDiscover.collectAsState()
    val similarRecs by viewModel.similarRecommendations.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsState()
    val selectedChip by viewModel.selectedChip.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val connection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()

    HomeKeepsItselfFresh(viewModel, connection)
    val list = page.list
    LaunchedEffect(list, viewModel) {
        if (list == null) return@LaunchedEffect
        // asked for a few rows early, and again after each page that comes in while the end is still near
        snapshotFlow {
            val info = list.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            homePage.takeIf { !isLoadingMore && last >= info.totalItemsCount - RowsAhead }
        }.distinctUntilChanged().collect { if (it != null) viewModel.loadMoreHome() }
    }

    fun flagOff(key: String?): Boolean = key != null && page.entry.values[key].equals("true", ignoreCase = true)
    val hideTopPicks = flagOff(block.hideTopPicksKey)
    val hideRecents = flagOff(block.hideRecentsKey)
    val hideMoods = flagOff(block.hideMoodsKey)
    val hideVideos = flagOff(block.hideVideosKey)

    val sections = remember(homePage, hideVideos) {
        homePage?.sections.orEmpty().filter { sec -> !hideVideos || sec.items.none { (it as? SongItem)?.isVideoSong == true } }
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
    val picks = if (block.heroFirst && !hideTopPicks) heroPicks else emptyList()

    val quickRows = block.quickPicksRows
    val songLead = remember(sections, quickRows) { sections.firstOrNull { sec -> sec.items.count { it is SongItem } >= quickRows } }
    val quick = remember(songLead, hideRecents) {
        songLead?.takeIf { !hideRecents }?.let { HomeShelf("quick", it, it.items.filterIsInstance<SongItem>()) }
    }
    // with nothing learnt yet the first row already went up into the picks, so it isn't shown twice
    val leadInPicks = picks.isNotEmpty() && dailyDiscover.isNullOrEmpty() && similarRecs.isNullOrEmpty()
    val listened = rememberListenedRows(viewModel, quickRows)
    val shelves = remember(sections, quick, leadInPicks, quickRows, listened) {
        val feedRows = sections.mapIndexedNotNull { index, section ->
            if (section === quick?.section || (index == 0 && leadInPicks)) return@mapIndexedNotNull null
            val songs = section.items.filterIsInstance<SongItem>()
            HomeShelf("$index:${section.title}", section, songs.takeIf { it.size >= quickRows * 2 && it.size == section.items.size })
        }
        // one of the listener's own rows after each of the feed's, so neither crowds the other out
        buildList {
            for (i in 0 until maxOf(feedRows.size, listened.size)) {
                feedRows.getOrNull(i)?.let(::add)
                listened.getOrNull(i)?.let(::add)
            }
        }
    }
    return HomeFeed(
        block = block,
        page = page,
        viewModel = viewModel,
        chips = if (block.showChips) homePage?.chips.orEmpty() else emptyList(),
        selectedChip = selectedChip,
        picks = picks,
        recents = if (hideRecents) emptyList() else recentlyPlayed.orEmpty(),
        quick = quick,
        moods = if (block.showMoods && !hideMoods) explorePage?.moodAndGenres.orEmpty() else emptyList(),
        shelves = shelves,
        waiting = isLoading && homePage == null && picks.isEmpty(),
        loadingMore = isLoadingMore,
        connection = connection,
        menuState = menuState,
        scope = scope,
    )
}

// the rows grown from what was listened to, by mochy itself or by the module that picks home's music
@Composable
private fun rememberListenedRows(viewModel: HomeViewModel, quickRows: Int): List<HomeShelf> {
    val categories by viewModel.homeCategories.collectAsState()
    val because = stringResource(R.string.home_because_you_like)
    val moreLike = stringResource(R.string.home_more_like)
    val newFromArtists = stringResource(R.string.home_new_from_your_artists)
    return remember(categories, quickRows, because, moreLike, newFromArtists) {
        categories.orEmpty().filter { it.items.isNotEmpty() }.map { row ->
            val title = when (row.kind) {
                HomeCategory.Kind.BecauseYouLike -> "$because ${row.title}"
                HomeCategory.Kind.MoreLikeArtist -> "$moreLike ${row.title}"
                HomeCategory.Kind.NewFromArtists -> newFromArtists
                else -> row.title
            }
            val items = row.items.distinctBy { it.id }
            val songs = items.filterIsInstance<SongItem>()
            HomeShelf("row:${row.id}", HomePage.Section(title = title, endpoint = row.endpoint, items = items), songs.takeIf { it.size >= quickRows * 2 && it.size == items.size })
        }
    }
}

// the same moments mochy's own home looks at itself again: after some listening, coming back to it, or the network returning
@Composable
private fun HomeKeepsItselfFresh(viewModel: HomeViewModel, connection: PlayerConnection?) {
    val sheet = LocalPlayerBottomSheetState.current
    NetworkReload(onReload = viewModel::refresh)
    LaunchedEffect(connection) { if (connection != null) viewModel.attachPlayer(connection) }
    LaunchedEffect(sheet) {
        if (sheet == null) return@LaunchedEffect
        snapshotFlow { sheet.isExpanded }.distinctUntilChanged().drop(1).collect { open -> if (!open) viewModel.onListeningBreak() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onListeningBreak() }
}

/** the feed's rows straight in the page's list */
internal fun LazyListScope.homeFeed(feed: HomeFeed, id: String) {
    if (feed.chips.isNotEmpty()) item("$id:chips", "chips") { HomeRow { HomeChips(feed) } }
    if (feed.waiting) {
        item("$id:waiting", "waiting") { HomeSpinner(Modifier.padding(vertical = 48.dp)) }
        return
    }
    if (feed.picks.isNotEmpty()) item("$id:picks", "picks") { HomeRow { HomePicks(feed) } }
    if (feed.recents.isNotEmpty()) item("$id:recents", "shelf") { HomeRow { HomeRecents(feed) } }
    feed.quick?.let { quick -> item("$id:quick", "songs") { HomeRow { HomeShelfRow(feed, quick) } } }
    if (feed.moods.isNotEmpty()) item("$id:moods", "moods") { HomeRow { HomeMoods(feed) } }
    items(feed.shelves, key = { "$id:${it.key}" }, contentType = { if (it.songs != null) "songs" else "shelf" }) { shelf ->
        HomeRow { HomeShelfRow(feed, shelf) }
    }
    item("$id:foot", "foot") { HomeFoot(feed) }
}

/** the same rows one under another, for a feed inside a card or a column where there's no list to join */
@Composable
internal fun PageHomeFeedBlock(block: PageBlock.HomeFeed, page: PageContext) {
    val feed = rememberHomeFeed(block, page)
    Column(Modifier.fillMaxWidth()) {
        if (feed.chips.isNotEmpty()) HomeRow { HomeChips(feed) }
        if (feed.waiting) {
            HomeSpinner(Modifier.padding(vertical = 48.dp))
            return@Column
        }
        if (feed.picks.isNotEmpty()) HomeRow { HomePicks(feed) }
        if (feed.recents.isNotEmpty()) HomeRow { HomeRecents(feed) }
        feed.quick?.let { HomeRow { HomeShelfRow(feed, it) } }
        if (feed.moods.isNotEmpty()) HomeRow { HomeMoods(feed) }
        feed.shelves.forEach { HomeRow { HomeShelfRow(feed, it) } }
        HomeFoot(feed)
    }
}

@Composable
private fun HomeRow(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = LocalShelfLook.current.space)) { content() }
}

@Composable
private fun HomeSpinner(modifier: Modifier) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
    }
}

// a spinner while the next rows come in; the button is only for a feed that never came at all
@Composable
private fun HomeFoot(feed: HomeFeed) {
    if (feed.loadingMore) {
        HomeSpinner(Modifier.padding(vertical = 12.dp))
    } else if (feed.shelves.isEmpty() && feed.picks.isEmpty() && feed.quick == null) {
        val refreshing by feed.viewModel.isRefreshing.collectAsState()
        GlassActionPill(
            label = stringResource(if (refreshing) R.string.page_label_loading else R.string.page_label_try_again),
            filled = false,
            modifier = Modifier.fillMaxWidth().padding(horizontal = LocalShelfLook.current.edge),
            onClick = { feed.viewModel.refresh() },
        )
    }
}

@Composable
private fun HomeChips(feed: HomeFeed) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalShelfLook.current.edge),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(feed.chips, key = { it.title }) { chip ->
            val picked = chip == feed.selectedChip
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (picked) Color.White else Color.White.copy(alpha = 0.10f))
                    .clickable { feed.viewModel.toggleChip(chip) }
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

@Composable
private fun HomeHeading(title: String, onOpen: (() -> Unit)? = null) {
    Box(Modifier.padding(start = LocalShelfLook.current.edge, end = LocalShelfLook.current.edge, bottom = 11.dp)) { ShelfHeader(title = title, onChevronClick = onOpen) }
}

@Composable
private fun HomePicks(feed: HomeFeed) {
    val block = feed.block
    val nav = feed.page.navController
    HomeHeading(pageLabel(block.labels, "topPicks", R.string.page_label_top_picks))
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalShelfLook.current.edge),
        horizontalArrangement = Arrangement.spacedBy(LocalShelfLook.current.gap),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(feed.picks, key = { it.key }, contentType = { "pick" }) { pick ->
            val card = @Composable {
                HeroPortraitCard(
                    pick = pick,
                    look = block.hero,
                    onClick = { openCatalogItem(pick.item, nav, feed.connection) },
                    onMenu = { openCatalogMenu(pick.item, nav, feed.menuState, feed.scope) },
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

// square covers in a row, its chevron opens the history
@Composable
private fun HomeRecents(feed: HomeFeed) {
    val nav = feed.page.navController
    HomeHeading(pageLabel(feed.block.labels, "recentlyPlayed", R.string.page_label_recently_played)) { nav.navigate("history") }
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalShelfLook.current.edge),
        horizontalArrangement = Arrangement.spacedBy(LocalShelfLook.current.gap),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(feed.recents.take(16), key = { "${it::class.simpleName}:${it.id}" }, contentType = { "card" }) { item ->
            LocalItemShelfCard(
                item = item,
                width = feed.block.cardWidth,
                corner = feed.block.cardCorner,
                navController = nav,
                connection = feed.connection,
                menuState = feed.menuState,
                scope = feed.scope,
            )
        }
    }
}

@Composable
private fun HomeMoods(feed: HomeFeed) {
    val nav = feed.page.navController
    HomeHeading(pageLabel(feed.block.labels, "moods", R.string.page_label_moods)) { nav.navigate("mood_and_genres") }
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalShelfLook.current.edge),
        horizontalArrangement = Arrangement.spacedBy(LocalShelfLook.current.gap),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(feed.moods.take(12), key = { "${it.endpoint.browseId}:${it.title}" }, contentType = { "mood" }) { mood ->
            MoodTileCard(item = mood, width = 136.dp, corner = 12.dp, onClick = { openMoodItem(mood, nav) })
        }
    }
}

@Composable
private fun HomeShelfRow(feed: HomeFeed, shelf: HomeShelf) {
    val block = feed.block
    val nav = feed.page.navController
    val section = shelf.section
    HomeHeading(
        section.title,
        section.endpoint?.let { ep ->
            {
                val params = ep.params?.let { "?params=${Uri.encode(it)}" }.orEmpty()
                nav.navigate("youtube_browse/${Uri.encode(ep.browseId)}$params")
            }
        },
    )
    if (shelf.songs != null) {
        PagedSongsRow(
            songs = shelf.songs,
            rowsPerCol = block.quickPicksRows,
            edgePad = LocalShelfLook.current.edge,
            navController = nav,
            connection = feed.connection,
            menuState = feed.menuState,
        )
        return
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = LocalShelfLook.current.edge),
        horizontalArrangement = Arrangement.spacedBy(LocalShelfLook.current.gap),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(section.items.take(18), key = { it.id }, contentType = { "card" }) { item ->
            StandardShelfCard(
                item = item,
                width = block.cardWidth,
                corner = block.cardCorner,
                onClick = { openCatalogItem(item, nav, feed.connection) },
                onMenu = { openCatalogMenu(item, nav, feed.menuState, feed.scope) },
            )
        }
    }
}

// how many rows before the end the next ones are asked for
private const val RowsAhead = 4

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
