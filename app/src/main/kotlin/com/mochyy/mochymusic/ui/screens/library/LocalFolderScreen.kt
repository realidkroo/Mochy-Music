// one folder of the local tab: the path down to it as pills, play shuffle and queue for everything inside, the folders in it, then its own songs with each file's format

package com.mochyy.mochymusic.ui.screens.library

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.AlbumEntity
import com.mochyy.mochymusic.db.entities.FormatEntity
import com.mochyy.mochymusic.db.entities.Song
import com.mochyy.mochymusic.extensions.toMediaItem
import com.mochyy.mochymusic.playback.queues.ListQueue
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.SongSwipeBox
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.component.detail.CircleAction
import com.mochyy.mochymusic.ui.component.detail.PlayPill
import com.mochyy.mochymusic.ui.component.librarySwipeAction
import com.mochyy.mochymusic.ui.component.queueSwipeAction
import com.mochyy.mochymusic.ui.menu.SongMenu
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.screens.search.SearchHorizontalPadding
import com.mochyy.mochymusic.ui.screens.search.rememberCollapseProgress
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.LocalFolderCard
import com.mochyy.mochymusic.viewmodels.LocalFolderPage
import com.mochyy.mochymusic.viewmodels.LocalFolderViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** the route of one folder page, the path rides as a query so the folder of files with no known place (an empty path) opens too */
fun localFolderRoute(path: String): String = "local_folder?path=${Uri.encode(path)}"

const val LocalFolderRoutePattern = "local_folder?path={path}"

@Composable
fun LocalFolderScreen(
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
) {
    val viewModel: LocalFolderViewModel = hiltViewModel()
    val state by viewModel.state.collectAsState()
    val playerConnection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val nowPlaying = playerConnection?.mediaMetadata?.collectAsState()
    val isPlaying = playerConnection?.isEffectivelyPlaying?.collectAsState()

    val page = state?.page
    val title = localFolderName(viewModel.path, page?.name.orEmpty())
    var query by remember { mutableStateOf(TextFieldValue()) }
    // filtered off the main thread so typing in a big folder never stalls the keyboard
    val results by produceState(initialValue = emptyList<Song>(), query.text, page) {
        val needle = query.text.trim()
        val songs = page?.allSongs.orEmpty()
        value = if (needle.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                songs.filter { song ->
                    song.song.title.contains(needle, ignoreCase = true) ||
                        song.artists.any { it.name.contains(needle, ignoreCase = true) }
                }
            }
        }
    }

    val listState = rememberLazyListState()
    val glassState = remember { GlassState() }
    val collapse = rememberCollapseProgress(listState)
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    val queuedText = stringResource(R.string.lib_folder_queued, title)

    fun play(songs: List<Song>, start: Int, shuffle: Boolean) {
        if (songs.isEmpty()) return
        val ordered = if (shuffle) songs.shuffled() else songs
        playerConnection?.playQueue(ListQueue(title = title, items = ordered.map { it.toMediaItem() }, startIndex = if (shuffle) 0 else start))
    }

    val openMenu: (Song) -> Unit = { song ->
        menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) }
    }

    LibraryScaffold(
        title = title,
        subtitle = page?.let { folderSubtitle(it) },
        searchPlaceholder = stringResource(R.string.lib_folder_search, title),
        query = query,
        onQueryChange = { query = it },
        listState = listState,
        glassState = glassState,
        collapseProvider = { collapse.value },
        pureBlack = pureBlack,
        bottomInset = bottomInset,
        modifier = modifier,
    ) {
        if (state != null && page == null) {
            item(key = "folder_empty") { LibraryEmptyState() }
            return@LibraryScaffold
        }
        page ?: return@LibraryScaffold

        if (query.text.isNotBlank()) {
            folderSongRows(results, "folder_result", { nowPlaying?.value?.id }, { isPlaying?.value == true }, { play(results, results.indexOf(it), false) }, openMenu)
            return@LibraryScaffold
        }

        if (page.crumbs.size > 1) {
            item(key = "folder_crumbs") {
                FolderPathChips(page, onOpen = { navController.navigate(localFolderRoute(it)) })
                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        val album = state?.album
        if (album != null) {
            item(key = "folder_album") {
                FolderAlbumHero(album, page)
                Spacer(modifier = Modifier.height(18.dp))
            }
        }

        item(key = "folder_actions") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding),
            ) {
                PlayPill(isPlaying = false, onClick = { play(page.allSongs, 0, false) })
                Spacer(modifier = Modifier.width(9.dp))
                CircleAction(
                    icon = R.drawable.shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    onClick = { play(page.allSongs, 0, true) },
                    spinOnClick = true,
                )
                Spacer(modifier = Modifier.width(9.dp))
                CircleAction(
                    icon = R.drawable.queue_music,
                    contentDescription = stringResource(R.string.lib_folder_add_to_queue),
                    onClick = {
                        playerConnection?.addToQueue(page.allSongs.map { it.toMediaItem() })
                        TopToaster.show(queuedText)
                    },
                )
            }
        }

        if (page.folders.isNotEmpty()) {
            item(key = "folder_folders_header") {
                Spacer(modifier = Modifier.height(22.dp))
                LibraryCapsLabel(stringResource(R.string.lib_folder_folders))
                Spacer(modifier = Modifier.height(8.dp))
            }
            items(page.folders, key = { "folder_${it.path}" }, contentType = { "folder_row" }) { folder ->
                FolderRow(folder, onOpen = { navController.navigate(localFolderRoute(folder.path)) })
            }
        }

        if (page.songs.isNotEmpty()) {
            item(key = "folder_songs_header") {
                Spacer(modifier = Modifier.height(22.dp))
                LibraryCapsLabel(stringResource(R.string.songs))
                Spacer(modifier = Modifier.height(8.dp))
            }
            folderSongRows(page.songs, "folder_song", { nowPlaying?.value?.id }, { isPlaying?.value == true }, { play(page.songs, page.songs.indexOf(it), false) }, openMenu)
        }
    }
}

// a folder holding one album shows it like the album: its cover, its name, and who made it and when
@Composable
private fun FolderAlbumHero(album: AlbumEntity, page: LocalFolderPage) {
    val artist = page.songs.firstOrNull()?.artists?.firstOrNull()?.name
    val year = album.year?.toString()
    val byline = when {
        artist != null && year != null -> stringResource(R.string.lib_folder_subtitle, artist, year)
        else -> artist ?: year
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = SearchHorizontalPadding),
    ) {
        LibraryGridArtwork(
            url = album.thumbnailUrl ?: page.songs.firstNotNullOfOrNull { it.song.thumbnailUrl },
            corner = 22.dp,
            modifier = Modifier.size(208.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = album.title,
            color = SearchColors.Primary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (byline != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = byline, color = SearchColors.Secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

@Composable
private fun folderSubtitle(page: LocalFolderPage): String {
    val songs = pluralStringResource(R.plurals.lib_folder_song_count, page.allSongs.size, page.allSongs.size)
    if (page.folders.isEmpty()) return songs
    val folders = pluralStringResource(R.plurals.lib_folder_count, page.folders.size, page.folders.size)
    return stringResource(R.string.lib_folder_subtitle, folders, songs)
}

// the path above the folder as the library's tab pills in one track, scrolling sideways when it's deep, the folder itself is the picked one
@Composable
private fun FolderPathChips(page: LocalFolderPage, onOpen: (String) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = SearchHorizontalPadding),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(ChipTrack)
                .padding(3.dp),
        ) {
            page.crumbs.forEachIndexed { index, crumb ->
                val isHere = index == page.crumbs.lastIndex
                if (index > 0) {
                    Icon(
                        painter = painterResource(R.drawable.navigate_next),
                        contentDescription = null,
                        tint = SearchColors.Placeholder,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (isHere) ChipSelected else Chip)
                        .clickable(enabled = !isHere, role = Role.Button) { onOpen(crumb.path) }
                        .heightIn(min = 28.dp)
                        .padding(horizontal = 14.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = localFolderName(crumb.path, crumb.name),
                        color = if (isHere) SearchColors.Primary else SearchColors.Primary.copy(alpha = 0.72f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderRow(folder: LocalFolderCard, onOpen: () -> Unit) {
    LibraryListRow(
        title = localFolderName(folder.path, folder.name),
        subtitle = pluralStringResource(R.plurals.lib_folder_song_count, folder.songCount, folder.songCount),
        thumbnailUrl = folder.covers.firstOrNull(),
        onClick = onOpen,
        onLongClick = onOpen,
    )
}

// now playing id and is playing are read inside each row so a song starting or pausing only redraws the rows
private fun LazyListScope.folderSongRows(
    songs: List<Song>,
    keyPrefix: String,
    nowPlayingId: () -> String?,
    isPlaying: () -> Boolean,
    onPlay: (Song) -> Unit,
    onMenu: (Song) -> Unit,
) {
    items(songs, key = { "${keyPrefix}_${it.id}" }, contentType = { "folder_song" }) { song ->
        SongSwipeBox(
            slab = false,
            library = { librarySwipeAction(song.song) },
            queue = { queueSwipeAction { song.toMediaItem() } },
        ) {
            val active = nowPlayingId() == song.id
            LibraryListRow(
                title = song.song.title,
                subtitle = song.artists.joinToString { it.name }.ifBlank { null },
                thumbnailUrl = song.song.thumbnailUrl,
                isActive = active,
                isPlaying = active && isPlaying(),
                songId = song.id,
                onClick = { onPlay(song) },
                onLongClick = { onMenu(song) },
                trailing = song.format?.let { format -> { FormatBadge(format) } },
            )
        }
    }
}

// the file's format in a small pill with its quality under it, sample rate for lossless files and bitrate for the rest
@Composable
private fun FormatBadge(format: FormatEntity) {
    val kind = formatKind(format) ?: return
    val quality = when {
        kind.lossless -> format.sampleRate?.takeIf { it > 0 }?.let { stringResource(R.string.lib_format_khz, khz(it)) }
        format.bitrate > 0 -> stringResource(R.string.lib_format_kbps, format.bitrate / 1000)
        else -> null
    }
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(SearchColors.TileHigh)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(text = kind.label, color = SearchColors.Primary.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
        }
        if (quality != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(text = quality, color = SearchColors.Secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private class FormatKind(val label: String, val lossless: Boolean)

// codec names are the same in every language, so they stay as they are
private fun formatKind(format: FormatEntity): FormatKind? {
    val codecs = format.codecs.lowercase()
    val mime = format.mimeType.lowercase()
    return when {
        codecs.contains("flac") || mime.contains("flac") -> FormatKind("FLAC", true)
        codecs == "alac" -> FormatKind("ALAC", true)
        codecs == "pcm" || mime.contains("wav") -> FormatKind("WAV", true)
        codecs.contains("opus") || mime.contains("opus") -> FormatKind("OPUS", false)
        mime.contains("ogg") -> FormatKind("OGG", false)
        codecs.startsWith("mp4a") || mime.contains("mp4") || mime.contains("aac") -> FormatKind("AAC", false)
        codecs == "mp3" || mime.contains("mpeg") -> FormatKind("MP3", false)
        else -> null
    }
}

// 44100 reads 44.1, 96000 reads 96
private fun khz(sampleRate: Int): String {
    val tenths = (sampleRate + 50) / 100
    return if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
}
