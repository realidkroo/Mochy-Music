// what the user pinned to their library, as covers in a grid, a row or a list on a module page

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Album
import com.mochyy.mochymusic.db.entities.Artist
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.module.catalog.AlbumItem
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.module.catalog.CatalogItem
import com.mochyy.mochymusic.module.catalog.PlaylistItem
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.modules.skin.MediaListLayout
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.Material3MenuGroup
import com.mochyy.mochymusic.ui.component.Material3MenuItemData
import com.mochyy.mochymusic.ui.component.homeSharedElement
import com.mochyy.mochymusic.ui.component.menuFootRoom
import com.mochyy.mochymusic.ui.component.menuSidePadding
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.screens.audiolab.LabColors
import com.mochyy.mochymusic.ui.screens.library.openLibraryItem
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PageSpeedDialBlock(block: PageBlock.SpeedDial, page: PageContext) {
    val database = LocalDatabase.current
    val connection = LocalPlayerConnection.current
    val menus = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val pinned by remember(database) { database.pinnedItems() }.collectAsState(initial = emptyList())
    val items = remember(pinned, block.limit) { pinned.take(block.limit) }
    if (items.isEmpty()) {
        if (block.empty?.isEmpty() == true) return
        Text(
            block.empty?.takeIf { it.isNotBlank() } ?: stringResource(R.string.module_page_empty_speed_dial),
            fontFamily = InterFontFamily, fontSize = 13.sp, color = LabColors.Secondary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        )
        return
    }
    // a pinned file of the phone's own plays from its file, so its row is looked up first
    val open: (CatalogItem) -> Unit = { item ->
        scope.launch {
            val known = if (item is SongItem) withContext(Dispatchers.IO) { database.song(item.id).firstOrNull() } else null
            openLibraryItem(item, page.navController, connection, listOfNotNull(known))
        }
    }
    val menu: (CatalogItem) -> Unit = { item ->
        scope.launch {
            val about: Any? = withContext(Dispatchers.IO) {
                when (item) {
                    is SongItem -> database.song(item.id).firstOrNull()
                    is AlbumItem -> database.album(item.browseId).firstOrNull()
                    is ArtistItem -> database.artist(item.id).firstOrNull()
                    is PlaylistItem -> database.playlist(item.id).firstOrNull()
                }
            }
            val close = { menus.dismiss() }
            menus.show {
                when (about) {
                    is Song -> SongMenu(originalSong = about, navController = page.navController, onDismiss = close)
                    is Album -> AlbumMenu(originalAlbum = about, navController = page.navController, onDismiss = close)
                    is Artist -> ArtistMenu(originalArtist = about, coroutineScope = scope, onDismiss = close)
                    is Playlist -> PlaylistMenu(playlist = about, coroutineScope = scope, onDismiss = close, navController = page.navController)
                    // a pin the library knows nothing more about can still be taken down
                    else -> UnpinMenu {
                        close()
                        scope.launch(Dispatchers.IO) { database.speedDialDao.delete(item.id) }
                    }
                }
            }
        }
    }
    when (block.layout) {
        MediaListLayout.Row -> Row(
            horizontalArrangement = Arrangement.spacedBy(block.gap),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            items.forEach { PinnedTile(it, block, Modifier.width(112.dp), open, menu) }
        }
        MediaListLayout.Grid -> Column(verticalArrangement = Arrangement.spacedBy(17.dp)) {
            items.chunked(block.columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(block.gap), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { PinnedTile(it, block, Modifier.weight(1f), open, menu) }
                    repeat(block.columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        MediaListLayout.List, MediaListLayout.Compact -> Column {
            items.forEachIndexed { index, item ->
                FlatRow(
                    look = PinnedRow, title = item.title, subtitle = catalogSubtitle(item).ifBlank { null }, line = index < items.lastIndex,
                    onClick = { open(item) }, onLongClick = { menu(item) },
                ) { FlatThumb(item.thumbnail, iconOf(item), PinnedRow.thumb, block.corner, item is ArtistItem) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedTile(item: CatalogItem, block: PageBlock.SpeedDial, modifier: Modifier, open: (CatalogItem) -> Unit, menu: (CatalogItem) -> Unit) {
    val key = when (item) {
        is AlbumItem -> "album-${item.browseId}"
        is PlaylistItem -> "playlist-${item.id}"
        else -> null
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.combinedClickable(interactionSource = null, indication = null, onClick = { open(item) }, onLongClick = { menu(item) }),
    ) {
        FlatCover(
            item.thumbnail?.takeIf { it.isNotBlank() }, iconOf(item),
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .homeSharedElement(key, block.corner, item.thumbnail)
                .clip(if (item is ArtistItem) CircleShape else ExactCornerShape(block.corner)),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            item.title, fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.8.sp, lineHeight = 16.sp,
            color = Color.White, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UnpinMenu(onUnpin: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = menuSidePadding(20.dp))) {
        Material3MenuGroup(
            listOf(
                Material3MenuItemData(
                    icon = { Icon(painterResource(R.drawable.close), null, tint = LocalContentColor.current, modifier = Modifier.size(20.dp)) },
                    title = { Text(stringResource(R.string.unpin_from_speed_dial)) },
                    onClick = onUnpin,
                ),
            ),
        )
        Spacer(Modifier.height(menuFootRoom()))
    }
}

private fun iconOf(item: CatalogItem): Int = when (item) {
    is SongItem -> R.drawable.music_note
    is AlbumItem -> R.drawable.album
    is ArtistItem -> R.drawable.artist
    is PlaylistItem -> R.drawable.queue_music
}

private val PinnedRow = com.mochyy.mochymusic.modules.skin.FlatRowLook(chevron = false)
