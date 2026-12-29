// everything that stands under the search field: what was opened before, matches while typing, results, and the notes in between

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.offline.Download
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.LocalItem
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.modules.skin.FlatRowLook
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.bleedHorizontally
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.lookIcon
import com.mochyy.mochymusic.utils.RecentFinds
import com.mochyy.mochymusic.utils.makeTimeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** the search in the page's own list: the room its field floats over, then a row for each thing found */
internal fun LazyListScope.searchRows(block: PageBlock.SearchLive, page: PageContext, search: PageSearch, parts: List<SearchPart>, slot: String) {
    item(key = slot, contentType = "search") {
        if (block.rises) PageSearchSlot(block, search)
        else Box(Modifier.padding(start = page.side, end = page.side, bottom = 14.dp)) { PageSearchBar(block, page, search, page.under) }
    }
    items(parts, key = { "$slot:${it.key}" }, contentType = { it::class }) { part ->
        if (part == SearchPart.Browse) block.browse?.let { PageExploreGridBlock(it, page) }
        else Box(Modifier.fillMaxWidth().padding(horizontal = page.side)) { SearchPartView(part, block, page, search) }
    }
}

/** the whole search as one piece, for a page that has it inside something else */
@Composable
internal fun PageSearchLiveBlock(block: PageBlock.SearchLive, page: PageContext) {
    val search = rememberPageSearch(page.subject)
    val still = remember(block) { block.copy(rises = false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = page.side)) {
        PageSearchBar(still, page, search, page.under)
        Spacer(Modifier.height(14.dp))
        rememberSearchParts(still, search).forEach { part ->
            if (part == SearchPart.Browse) Box(Modifier.bleedHorizontally(page.side)) { still.browse?.let { PageExploreGridBlock(it, page) } }
            else SearchPartView(part, still, page, search)
        }
    }
}

@Composable
private fun SearchPartView(part: SearchPart, block: PageBlock.SearchLive, page: PageContext, search: PageSearch) {
    when (part) {
        is SearchPart.Heading -> SearchHeading(part, block)
        is SearchPart.Find -> SearchFind(part, block.row, page)
        is SearchPart.Words -> SearchWords(part, search)
        is SearchPart.Note -> SearchNote(part)
        SearchPart.Tabs -> SearchTabs(search, page)
        SearchPart.Loading -> Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
        }
        SearchPart.More -> SearchMore(search)
        SearchPart.Browse -> Unit
    }
}

@Composable
private fun SearchHeading(part: SearchPart.Heading, block: PageBlock.SearchLive) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val reach = block.row?.reach ?: 0.dp
    val lineOut = block.row?.lineOut ?: 0.dp
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .reachRight(reach)
            .fillMaxWidth()
            // flat rows only have a line under them, so the first one gets its line from up here
            .drawBehind { if (block.row != null) drawLine(FlatLine, Offset(0f, size.height), Offset(size.width + lineOut.toPx(), size.height), 0.5.dp.toPx()) }
            .padding(top = 10.dp, bottom = if (block.row != null) 13.dp else 6.dp),
    ) {
        Text(
            part.title, fontFamily = InterFontFamily, fontWeight = if (block.row != null) FontWeight.SemiBold else FontWeight.Bold,
            fontSize = block.headingSize.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        if (part.clears) {
            Text(
                stringResource(R.string.clear), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold,
                fontSize = if (block.row != null) (block.headingSize - 1.4f).sp else 13.sp,
                color = block.clearColor?.let { LookControls.color(it) } ?: Color.White.copy(alpha = 0.6f),
                modifier = Modifier.clickable(interactionSource = null, indication = null) {
                    scope.launch(Dispatchers.IO) { if (block.finds) RecentFinds.clear(context) else database.clearSearchHistory() }
                },
            )
        }
    }
}

@Composable
private fun SearchFind(part: SearchPart.Find, look: FlatRowLook?, page: PageContext) {
    val item = part.item
    val context = LocalContext.current
    val database = LocalDatabase.current
    val connection = LocalPlayerConnection.current
    val menus = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val shelfName = stringResource(R.string.page_search_library)
    val open: () -> Unit = {
        scope.launch {
            RecentFinds.add(context, item)
            // a file on the phone has no radio to go on with, so it plays by itself
            val file = if (item is SongItem) part.local as? Song ?: database.song(item.id).first()?.takeIf { it.song.isLocal } else null
            when {
                file != null -> connection?.playQueue(ListQueue(title = shelfName, items = listOf(file.toMediaItem())))
                item is PlaylistItem && item.isOwn -> page.navController.navigate("local_playlist/${item.id}")
                else -> openCatalogItem(item, page.navController, connection)
            }
        }
    }
    val menu: () -> Unit = {
        when (val local: LocalItem? = part.local) {
            is Song -> menus.show { SongMenu(originalSong = local, navController = page.navController, onDismiss = menus::dismiss) }
            is Album -> menus.show { AlbumMenu(originalAlbum = local, navController = page.navController, onDismiss = menus::dismiss) }
            is Artist -> menus.show { ArtistMenu(originalArtist = local, coroutineScope = scope, onDismiss = menus::dismiss) }
            is Playlist -> menus.show { PlaylistMenu(playlist = local, coroutineScope = scope, onDismiss = menus::dismiss, navController = page.navController) }
            else -> if (!(item is PlaylistItem && item.isOwn)) openCatalogMenu(item, page.navController, menus, scope)
        }
    }
    when {
        look != null -> FlatFind(item, look, open, menu)
        part.best -> TopResultCard(item, open, menu)
        else -> SearchResultRow(item, open, menu)
    }
}

// made in mochy, so its page is the library's own
private val PlaylistItem.isOwn get() = id.startsWith("LP") && id.length == 10

@Composable
private fun FlatFind(item: CatalogItem, look: FlatRowLook, onOpen: () -> Unit, onMenu: () -> Unit) {
    val song = item as? SongItem
    val database = LocalDatabase.current
    val downloads = LocalDownloadUtil.current
    val liked by remember(database, song?.id) { song?.let { database.song(it.id).map { found -> found?.song?.liked == true }.distinctUntilChanged() } ?: NeverLiked }.collectAsState(false)
    val saved by remember(downloads, song?.id) { song?.let { downloads.getDownload(it.id).map { found -> found?.state == Download.STATE_COMPLETED }.distinctUntilChanged() } ?: NeverLiked }.collectAsState(false)
    FlatRow(
        look = look,
        title = item.title,
        subtitle = kindLine(item),
        line = true,
        onClick = onOpen,
        onLongClick = onMenu,
        starred = liked,
        explicit = item.explicit,
        trailing = if (song == null) null else {
            {
                if (saved) Icon(lookIcon(R.drawable.offline), contentDescription = stringResource(R.string.downloaded), tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(15.dp))
                RowDots(onMenu)
            }
        },
    ) {
        FlatThumb(rememberBoundedImageRequest(item.thumbnail?.ifBlank { null }, 200), R.drawable.music_note, look.thumb, look.corner, round = item is ArtistItem)
    }
}

private val NeverLiked = kotlinx.coroutines.flow.flowOf(false)

@Composable
private fun kindLine(item: CatalogItem): String {
    val by = when (item) {
        is SongItem -> item.artists.joinToString(", ") { it.name }
        is AlbumItem -> item.artists.orEmpty().joinToString(", ") { it.name }
        is PlaylistItem -> item.author?.name.orEmpty()
        is ArtistItem -> return stringResource(R.string.page_kind_artist)
    }
    return when (item) {
        is SongItem -> if (by.isBlank()) stringResource(R.string.page_kind_song) else stringResource(R.string.page_search_song_by, by)
        is AlbumItem -> if (by.isBlank()) stringResource(R.string.page_kind_album) else stringResource(R.string.page_search_album_by, by)
        else -> if (by.isBlank()) stringResource(R.string.page_kind_playlist) else stringResource(R.string.page_search_playlist_by, by)
    }
}

@Composable
private fun SearchWords(part: SearchPart.Words, search: PageSearch) {
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val kept = part.kept
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().clickable { search.submit(part.text) }.padding(vertical = 11.dp),
        ) {
            Icon(lookIcon(if (kept != null) R.drawable.music_history else R.drawable.search_outline), contentDescription = null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(18.dp))
            Text(part.text, fontFamily = InterFontFamily, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(
                painterResource(if (kept != null) R.drawable.close else R.drawable.arrow_top_left),
                contentDescription = stringResource(if (kept != null) R.string.page_search_remove else R.string.page_search_fill),
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(17.dp).clickable {
                    if (kept != null) scope.launch(Dispatchers.IO) { database.delete(kept) } else search.query = part.text
                },
            )
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp)
    }
}

@Composable
private fun SearchNote(part: SearchPart.Note) {
    Text(
        if (part.about != null) stringResource(part.text, part.about) else stringResource(part.text),
        fontFamily = InterFontFamily, fontSize = 14.sp, color = Color.White.copy(alpha = 0.55f), modifier = Modifier.padding(vertical = 22.dp),
    )
}

@Composable
private fun SearchTabs(search: PageSearch, page: PageContext) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.bleedHorizontally(page.side).fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = page.side).padding(bottom = 8.dp),
    ) {
        SearchTab.entries.forEach { tab ->
            val lit = tab == search.tab
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (lit) Color.White else Color.White.copy(alpha = 0.10f))
                    .clickable { search.tab = tab }
                    .padding(horizontal = 15.dp, vertical = 7.dp),
            ) {
                Text(stringResource(tab.label), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (lit) Color.Black else Color.White)
            }
        }
    }
}

@Composable
private fun SearchMore(search: PageSearch) {
    val scope = rememberCoroutineScope()
    GlassActionPill(
        label = stringResource(R.string.page_label_load_more),
        filled = false,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        onClick = {
            val from = search.more
            if (from != null) scope.launch(Dispatchers.IO) {
                val next = CatalogBackend.searchContinuation(from).getOrNull() ?: return@launch
                search.items = (search.items + next.items).distinctBy { it.id }
                search.more = next.continuation
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopResultCard(item: CatalogItem, onClick: () -> Unit, onMenu: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), shape)
            .combinedClickable(onClick = onClick, onLongClick = onMenu)
            .padding(14.dp),
    ) {
        AsyncImage(
            model = rememberBoundedImageRequest(item.thumbnail, 220),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(68.dp).clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.page_search_top_result).uppercase(), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, letterSpacing = 0.8.sp, color = Color.White.copy(alpha = 0.55f))
            Text(item.title, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(kindLine(item), fontFamily = InterFontFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RowDots(onMenu)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchResultRow(item: CatalogItem, onClick: () -> Unit, onMenu: () -> Unit) {
    val about = when (item) {
        is SongItem -> listOfNotNull(item.artists.joinToString(", ") { it.name }.ifBlank { null }, item.duration?.let { makeTimeString(it * 1000L) })
        is AlbumItem -> listOfNotNull(stringResource(R.string.page_kind_album), item.artists?.joinToString(", ") { it.name }?.ifBlank { null }, item.year?.toString())
        is ArtistItem -> listOf(stringResource(R.string.page_kind_artist))
        is PlaylistItem -> listOfNotNull(stringResource(R.string.page_kind_playlist), item.author?.name, item.songCountText)
    }.joinToString(" · ")
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = onClick, onLongClick = onMenu).padding(vertical = 7.dp),
        ) {
            AsyncImage(
                model = rememberBoundedImageRequest(item.thumbnail, 160),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(50.dp).clip(if (item is ArtistItem) CircleShape else RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
            )
            Column(Modifier.weight(1f)) {
                Text(item.title, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (about.isNotBlank()) Text(about, fontFamily = InterFontFamily, fontSize = 13.sp, color = Color.White.copy(alpha = 0.58f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RowDots(onMenu)
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.08f), thickness = 0.5.dp, modifier = Modifier.padding(start = 62.dp))
    }
}
