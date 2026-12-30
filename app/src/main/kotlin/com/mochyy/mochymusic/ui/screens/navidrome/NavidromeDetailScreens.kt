// native Navidrome / OpenSubsonic detail screens: album, artist, playlist, and genre

package com.mochyy.mochymusic.ui.screens.navidrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadService
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalDownloadUtil
import com.mochyy.mochymusic.LocalPlayerAwareWindowInsets
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.playback.ExoDownloadService
import com.mochyy.mochymusic.module.navidrome.NavidromeAlbum
import com.mochyy.mochymusic.module.navidrome.NavidromeArtist
import com.mochyy.mochymusic.module.navidrome.NavidromeModule
import com.mochyy.mochymusic.module.navidrome.NavidromePlaylist
import com.mochyy.mochymusic.module.navidrome.NavidromeSong
import com.mochyy.mochymusic.ui.component.TopToaster
import com.mochyy.mochymusic.ui.screens.search.SearchColors
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableStatusBars
import com.mochyy.mochymusic.viewmodels.NavidromeViewModel
import com.mochyy.mochymusic.viewmodels.navidromeAlbumRoute
import com.mochyy.mochymusic.viewmodels.navidromeArtistRoute
import kotlinx.coroutines.launch

private val NavidromeBlue = Color(0xFF0084FF)

@Composable
fun NavidromeAlbumScreen(
    albumId: String,
    navController: NavController,
    viewModel: NavidromeViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var album by remember { mutableStateOf<NavidromeAlbum?>(null) }
    var loading by remember { mutableStateOf(true) }
    var starred by remember { mutableStateOf(false) }

    LaunchedEffect(albumId, viewModel.accountVersion.collectAsStateWithLifecycle().value) {
        loading = true
        val loaded = viewModel.loadAlbumDetail(albumId)
        album = loaded
        starred = loaded?.starred == true
        loading = false
    }

    NavidromeDetailScaffold(
        title = album?.name ?: "Album",
        onBack = { navController.navigateUp() },
        loading = loading,
        empty = album == null,
        emptyMessage = "Couldn't load album from Navidrome.",
    ) { bottomInset ->
        val data = album ?: return@NavidromeDetailScaffold
        val nowPlayingId = playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()?.value?.id
        val localFileIds by viewModel.localFileSongIds.collectAsStateWithLifecycle()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset + 28.dp),
        ) {
            item(key = "header") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    CoverArt(url = data.coverArtUrl, size = 220.dp, round = false)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = data.name,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (data.artist.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = data.artist,
                            color = if (data.artistId != null) NavidromeBlue else SearchColors.Secondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = data.artistId != null) {
                                    data.artistId?.let { navController.navigate(navidromeArtistRoute(it)) }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    val meta = listOfNotNull(
                        data.year?.toString(),
                        data.genre,
                        "${data.songs.size} songs",
                    ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(text = meta, color = SearchColors.Secondary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    val downloadUtil = LocalDownloadUtil.current
                    val allDownloaded = data.songs.isNotEmpty() && data.songs.all {
                        val mid = NavidromeModule.songMediaId(it.id)
                        downloadUtil.downloadStates[mid] == Download.STATE_COMPLETED || mid in localFileIds
                    }
                    ActionBar(
                        onPlay = { viewModel.playSongs(playerConnection, data.name, data.songs, 0, shuffle = false) },
                        onShuffle = { viewModel.playSongs(playerConnection, data.name, data.songs, 0, shuffle = true) },
                        allDownloaded = allDownloaded,
                        onDownload = {
                            if (allDownloaded) {
                                val hasExo = data.songs.any {
                                    downloadUtil.downloadStates[NavidromeModule.songMediaId(it.id)] == Download.STATE_COMPLETED
                                }
                                if (hasExo) {
                                    viewModel.removeDownloads(data.songs)
                                    TopToaster.show("Removed offline downloads for \"${data.name}\"")
                                } else {
                                    TopToaster.show("\"${data.name}\" is matched to local files on this device")
                                }
                            } else {
                                viewModel.downloadSongs(data.songs) { TopToaster.show(it) }
                            }
                        },
                        starred = starred,
                        onToggleStar = {
                            val next = !starred
                            starred = next
                            scope.launch {
                                if (!viewModel.toggleAlbumStarred(data.id, next)) starred = !next
                            }
                        },
                    )
                    data.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = notes,
                            color = SearchColors.Secondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            val multiDisc = data.songs.mapNotNull { it.discNumber }.distinct().size > 1
            var lastDisc: Int? = null
            itemsIndexed(data.songs, key = { idx, s -> "${s.id}_$idx" }) { index, song ->
                if (multiDisc && song.discNumber != null && song.discNumber != lastDisc) {
                    lastDisc = song.discNumber
                    SectionLabel("Disc ${song.discNumber}")
                }
                val mid = NavidromeModule.songMediaId(song.id)
                NavidromeSongRow(
                    song = song,
                    trackNum = song.trackNumber ?: (index + 1),
                    isActive = nowPlayingId == mid,
                    isOnDevice = mid in localFileIds,
                    onClick = { viewModel.playSongs(playerConnection, data.name, data.songs, index) },
                    onDownload = {
                        viewModel.downloadSongs(listOf(song)) { TopToaster.show(it) }
                    },
                    onToggleStar = { next ->
                        scope.launch {
                            if (viewModel.toggleSongStarred(song, next)) {
                                album = album?.copy(
                                    songs = album?.songs.orEmpty().map {
                                        if (it.id == song.id) it.copy(starred = next) else it
                                    },
                                )
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun NavidromeArtistScreen(
    artistId: String,
    navController: NavController,
    viewModel: NavidromeViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var artist by remember { mutableStateOf<NavidromeArtist?>(null) }
    var loading by remember { mutableStateOf(true) }
    var starred by remember { mutableStateOf(false) }

    LaunchedEffect(artistId, viewModel.accountVersion.collectAsStateWithLifecycle().value) {
        loading = true
        val loaded = viewModel.loadArtistDetail(artistId)
        artist = loaded
        starred = loaded?.starred == true
        loading = false
    }

    NavidromeDetailScaffold(
        title = artist?.name ?: "Artist",
        onBack = { navController.navigateUp() },
        loading = loading,
        empty = artist == null,
        emptyMessage = "Couldn't load artist from Navidrome.",
    ) { bottomInset ->
        val data = artist ?: return@NavidromeDetailScaffold
        val nowPlayingId = playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()?.value?.id
        val localFileIds by viewModel.localFileSongIds.collectAsStateWithLifecycle()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset + 28.dp),
        ) {
            item(key = "artist_header") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    CoverArt(url = data.coverArtUrl, size = 160.dp, round = true)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = data.name,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${data.albums.size} albums",
                        color = SearchColors.Secondary,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (data.topSongs.isNotEmpty()) {
                            PillButton(label = "Play", primary = true) {
                                viewModel.playSongs(playerConnection, data.name, data.topSongs, 0)
                            }
                            PillButton(label = "Shuffle", primary = false) {
                                viewModel.playSongs(playerConnection, data.name, data.topSongs, 0, shuffle = true)
                            }
                        }
                        PillButton(label = if (starred) "Starred" else "Star", primary = false) {
                            val next = !starred
                            starred = next
                            scope.launch {
                                if (!viewModel.toggleArtistStarred(data.id, next)) starred = !next
                            }
                        }
                    }
                    data.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = bio,
                            color = SearchColors.Secondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            if (data.albums.isNotEmpty()) {
                item(key = "albums_title") { SectionLabel("Albums") }
                val rows = data.albums.chunked(2)
                itemsIndexed(rows, key = { i, _ -> "alb_row_$i" }) { _, pair ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                    ) {
                        pair.forEach { alb ->
                            NavidromeAlbumCard(
                                album = alb,
                                onClick = { navController.navigate(navidromeAlbumRoute(alb.id)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (data.topSongs.isNotEmpty()) {
                item(key = "top_songs_title") { SectionLabel("Top songs") }
                itemsIndexed(data.topSongs, key = { idx, s -> "top_${s.id}_$idx" }) { index, song ->
                    val mid = NavidromeModule.songMediaId(song.id)
                    NavidromeSongRow(
                        song = song,
                        trackNum = null,
                        isActive = nowPlayingId == mid,
                        isOnDevice = mid in localFileIds,
                        onClick = { viewModel.playSongs(playerConnection, data.name, data.topSongs, index) },
                        onDownload = {
                            viewModel.downloadSongs(listOf(song)) { TopToaster.show(it) }
                        },
                        onToggleStar = { next ->
                            scope.launch {
                                if (viewModel.toggleSongStarred(song, next)) {
                                    artist = artist?.copy(
                                        topSongs = artist?.topSongs.orEmpty().map {
                                            if (it.id == song.id) it.copy(starred = next) else it
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun NavidromePlaylistScreen(
    playlistId: String,
    navController: NavController,
    viewModel: NavidromeViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var playlist by remember { mutableStateOf<NavidromePlaylist?>(null) }
    var loading by remember { mutableStateOf(true) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }

    fun reload() {
        scope.launch {
            loading = true
            playlist = viewModel.loadPlaylistDetail(playlistId)
            loading = false
        }
    }

    LaunchedEffect(playlistId, viewModel.accountVersion.collectAsStateWithLifecycle().value) {
        loading = true
        playlist = viewModel.loadPlaylistDetail(playlistId)
        loading = false
    }

    if (showRename && playlist != null) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Rename playlist") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    placeholder = { Text("Playlist name") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = renameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            showRename = false
                            scope.launch {
                                if (viewModel.renamePlaylist(playlistId, trimmed)) {
                                    playlist = playlist?.copy(name = trimmed)
                                    TopToaster.show("Renamed playlist")
                                }
                            }
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text("Cancel") } },
        )
    }

    if (showDelete && playlist != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete playlist on Navidrome?") },
            text = { Text("This deletes \"${playlist?.name}\" from your Navidrome server.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDelete = false
                        scope.launch {
                            if (viewModel.deletePlaylist(playlistId)) {
                                TopToaster.show("Playlist deleted")
                                navController.navigateUp()
                            }
                        }
                    },
                ) { Text("Delete", color = Color(0xFFFF6961)) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancel") } },
        )
    }

    NavidromeDetailScaffold(
        title = playlist?.name ?: "Playlist",
        onBack = { navController.navigateUp() },
        loading = loading,
        empty = playlist == null,
        emptyMessage = "Couldn't load playlist from Navidrome.",
    ) { bottomInset ->
        val data = playlist ?: return@NavidromeDetailScaffold
        val nowPlayingId = playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()?.value?.id
        val localFileIds by viewModel.localFileSongIds.collectAsStateWithLifecycle()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset + 28.dp),
        ) {
            item(key = "pl_header") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    CoverArt(url = data.coverArtUrl, size = 200.dp, round = false)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = data.name,
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = listOfNotNull(
                        data.owner?.let { "By $it" },
                        "${data.songs.size} songs",
                    ).joinToString(" • ")
                    Spacer(Modifier.height(4.dp))
                    Text(text = subtitle, color = SearchColors.Secondary, fontSize = 13.sp)
                    data.comment?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(text = it, color = SearchColors.Secondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(14.dp))
                    val downloadUtil = LocalDownloadUtil.current
                    val allDownloaded = data.songs.isNotEmpty() && data.songs.all {
                        val mid = NavidromeModule.songMediaId(it.id)
                        downloadUtil.downloadStates[mid] == Download.STATE_COMPLETED || mid in localFileIds
                    }
                    ActionBar(
                        onPlay = { viewModel.playSongs(playerConnection, data.name, data.songs, 0) },
                        onShuffle = { viewModel.playSongs(playerConnection, data.name, data.songs, 0, shuffle = true) },
                        allDownloaded = allDownloaded,
                        onDownload = {
                            if (allDownloaded) {
                                val hasExo = data.songs.any {
                                    downloadUtil.downloadStates[NavidromeModule.songMediaId(it.id)] == Download.STATE_COMPLETED
                                }
                                if (hasExo) {
                                    viewModel.removeDownloads(data.songs)
                                    TopToaster.show("Removed offline downloads for \"${data.name}\"")
                                } else {
                                    TopToaster.show("\"${data.name}\" is matched to local files on this device")
                                }
                            } else {
                                viewModel.downloadSongs(data.songs) { TopToaster.show(it) }
                            }
                        },
                        starred = null,
                        onToggleStar = null,
                    )
                    if (!data.isStarredVirtual && data.isEditable) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton(label = "Rename", primary = false) {
                                renameInput = data.name
                                showRename = true
                            }
                            PillButton(label = "Delete", primary = false) {
                                showDelete = true
                            }
                        }
                    }
                }
            }
            itemsIndexed(data.songs, key = { idx, s -> "pl_${s.id}_$idx" }) { index, song ->
                val mid = NavidromeModule.songMediaId(song.id)
                NavidromeSongRow(
                    song = song,
                    trackNum = null,
                    isActive = nowPlayingId == mid,
                    isOnDevice = mid in localFileIds,
                    onClick = { viewModel.playSongs(playerConnection, data.name, data.songs, index) },
                    onDownload = {
                        viewModel.downloadSongs(listOf(song)) { TopToaster.show(it) }
                    },
                    onToggleStar = { next ->
                        scope.launch {
                            if (viewModel.toggleSongStarred(song, next)) {
                                playlist = playlist?.copy(
                                    songs = playlist?.songs.orEmpty().map {
                                        if (it.id == song.id) it.copy(starred = next) else it
                                    },
                                )
                            }
                        }
                    },
                    onRemove = if (data.isEditable) {
                        {
                            scope.launch {
                                if (viewModel.removeSongFromPlaylist(data.id, song.id)) {
                                    playlist = playlist?.copy(
                                        songs = playlist?.songs.orEmpty().filterNot { it.id == song.id },
                                    )
                                    TopToaster.show("Removed from ${data.name}")
                                }
                            }
                        }
                    } else null,
                )
            }
        }
    }
}

@Composable
fun NavidromeGenreScreen(
    genre: String,
    navController: NavController,
    viewModel: NavidromeViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    var songs by remember { mutableStateOf<List<NavidromeSong>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(genre, viewModel.accountVersion.collectAsStateWithLifecycle().value) {
        loading = true
        songs = viewModel.loadGenreSongs(genre)
        loading = false
    }

    NavidromeDetailScaffold(
        title = genre,
        onBack = { navController.navigateUp() },
        loading = loading,
        empty = songs.isEmpty(),
        emptyMessage = "No songs found in \"$genre\" on Navidrome.",
    ) { bottomInset ->
        val nowPlayingId = playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()?.value?.id
        val localFileIds by viewModel.localFileSongIds.collectAsStateWithLifecycle()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset + 28.dp),
        ) {
            item(key = "genre_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Text(text = genre, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(text = "${songs.size} songs on Navidrome", color = SearchColors.Secondary, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    val downloadUtil = LocalDownloadUtil.current
                    val allDownloaded = songs.isNotEmpty() && songs.all {
                        val mid = NavidromeModule.songMediaId(it.id)
                        downloadUtil.downloadStates[mid] == Download.STATE_COMPLETED || mid in localFileIds
                    }
                    ActionBar(
                        onPlay = { viewModel.playSongs(playerConnection, genre, songs, 0) },
                        onShuffle = { viewModel.playSongs(playerConnection, genre, songs, 0, shuffle = true) },
                        allDownloaded = allDownloaded,
                        onDownload = {
                            if (allDownloaded) {
                                val hasExo = songs.any {
                                    downloadUtil.downloadStates[NavidromeModule.songMediaId(it.id)] == Download.STATE_COMPLETED
                                }
                                if (hasExo) {
                                    viewModel.removeDownloads(songs)
                                    TopToaster.show("Removed offline downloads for \"$genre\"")
                                } else {
                                    TopToaster.show("\"$genre\" is matched to local files on this device")
                                }
                            } else {
                                viewModel.downloadSongs(songs) { TopToaster.show(it) }
                            }
                        },
                        starred = null,
                        onToggleStar = null,
                    )
                }
            }
            itemsIndexed(songs, key = { idx, s -> "g_${s.id}_$idx" }) { index, song ->
                val mid = NavidromeModule.songMediaId(song.id)
                NavidromeSongRow(
                    song = song,
                    trackNum = null,
                    isActive = nowPlayingId == mid,
                    isOnDevice = mid in localFileIds,
                    onClick = { viewModel.playSongs(playerConnection, genre, songs, index) },
                    onDownload = {
                        viewModel.downloadSongs(listOf(song)) { TopToaster.show(it) }
                    },
                    onToggleStar = { next ->
                        scope.launch {
                            if (viewModel.toggleSongStarred(song, next)) {
                                songs = songs.map { if (it.id == song.id) it.copy(starred = next) else it }
                            }
                        }
                    },
                )
            }
        }
    }
}

// ---- shared UI pieces -------------------------------------------------------------------------

@Composable
private fun NavidromeDetailScaffold(
    title: String,
    onBack: () -> Unit,
    loading: Boolean,
    empty: Boolean,
    emptyMessage: String,
    content: @Composable (bottomInset: androidx.compose.ui.unit.Dp) -> Unit,
) {
    val topInset = WindowInsets.stableStatusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(top = topInset),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back),
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
            Text(
                text = title,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
            }
            empty -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(emptyMessage, color = SearchColors.Secondary, fontSize = 14.sp)
            }
            else -> content(bottomInset)
        }
    }
}

@Composable
private fun ActionBar(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    allDownloaded: Boolean = false,
    onDownload: () -> Unit,
    starred: Boolean?,
    onToggleStar: (() -> Unit)?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillButton(label = "Play", primary = true, onClick = onPlay)
        PillButton(label = "Shuffle", primary = false, onClick = onShuffle)
        PillButton(label = if (allDownloaded) "Downloaded" else "Download", primary = false, onClick = onDownload)
        if (starred != null && onToggleStar != null) {
            PillButton(label = if (starred) "Starred" else "Star", primary = false, onClick = onToggleStar)
        }
    }
}

@Composable
internal fun PillButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (primary) Color.White else Color(0xFF232326))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (primary) Color.Black else Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun CoverArt(url: String?, size: androidx.compose.ui.unit.Dp, round: Boolean) {
    val shape = if (round) CircleShape else RoundedCornerShape(14.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Color(0xFF1C1C1F)),
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painter = painterResource(if (round) R.drawable.artist else R.drawable.music_note),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.45f),
                modifier = Modifier.size(size * 0.4f),
            )
        }
    }
}

@Composable
internal fun NavidromeAlbumCard(
    album: NavidromeAlbum,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF141416))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF202024)),
        ) {
            if (!album.coverArtUrl.isNullOrBlank()) {
                AsyncImage(
                    model = album.coverArtUrl,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.album),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = album.name,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = listOfNotNull(album.artist.takeIf { it.isNotBlank() }, album.year?.toString()).joinToString(" • "),
            color = SearchColors.Secondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun NavidromeSongRow(
    song: NavidromeSong,
    trackNum: Int?,
    isActive: Boolean,
    isOnDevice: Boolean = false,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onToggleStar: (Boolean) -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        if (trackNum != null) {
            Text(
                text = trackNum.toString(),
                color = if (isActive) NavidromeBlue else SearchColors.Secondary,
                fontSize = 13.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.width(28.dp),
            )
        } else {
            CoverArt(url = song.coverArtUrl, size = 46.dp, round = false)
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isActive) NavidromeBlue else Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = buildList {
                if (song.artist.isNotBlank()) add(song.artist)
                song.suffix?.uppercase()?.takeIf { it.isNotBlank() }?.let { add(it) }
                if (song.durationSec > 0) add("%d:%02d".format(song.durationSec / 60, song.durationSec % 60))
            }.joinToString(" • ")
            Text(
                text = detail,
                color = SearchColors.Secondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        val downloadUtil = LocalDownloadUtil.current
        val mediaId = NavidromeModule.songMediaId(song.id)
        val downloadState = downloadUtil.downloadStates[mediaId]
        IconButton(onClick = { onToggleStar(!song.starred) }, modifier = Modifier.size(36.dp)) {
            Icon(
                painter = painterResource(if (song.starred) R.drawable.favorite else R.drawable.favorite_border),
                contentDescription = if (song.starred) "Unstar" else "Star",
                tint = if (song.starred) Color(0xFFFF4D6D) else SearchColors.Secondary,
                modifier = Modifier.size(19.dp),
            )
        }
        IconButton(
            onClick = {
                when {
                    isOnDevice -> {
                        TopToaster.show("\"${song.title}\" is matched to a local file on this device")
                    }
                    downloadState == Download.STATE_COMPLETED -> {
                        DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, mediaId, false)
                        TopToaster.show("Removed \"${song.title}\" from offline downloads")
                    }
                    downloadState == Download.STATE_DOWNLOADING || downloadState == Download.STATE_QUEUED -> {
                        DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, mediaId, false)
                        TopToaster.show("Canceled download for \"${song.title}\"")
                    }
                    else -> onDownload()
                }
            },
            modifier = Modifier.size(36.dp),
        ) {
            when {
                isOnDevice -> Icon(
                    painter = painterResource(R.drawable.offline),
                    contentDescription = "Available locally on this device",
                    tint = Color(0xFF4ADE80),
                    modifier = Modifier.size(19.dp),
                )
                downloadState == Download.STATE_COMPLETED -> Icon(
                    painter = painterResource(R.drawable.offline),
                    contentDescription = "Downloaded offline",
                    tint = Color(0xFF4ADE80),
                    modifier = Modifier.size(19.dp),
                )
                downloadState == Download.STATE_DOWNLOADING || downloadState == Download.STATE_QUEUED -> CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = NavidromeBlue,
                    modifier = Modifier.size(16.dp),
                )
                else -> Icon(
                    painter = painterResource(R.drawable.download),
                    contentDescription = "Download",
                    tint = SearchColors.Secondary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = "Remove",
                    tint = SearchColors.Secondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = SearchColors.Secondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
    )
}
