// AddToPlaylistDialog.kt

package com.mochyy.mochymusic.ui.menu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.db.entities.PlaylistEntity
import com.mochyy.mochymusic.ui.component.CreatePlaylistDialog
import com.mochyy.mochymusic.ui.component.DefaultDialog
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.PlaylistThumbnail
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.SheetLabel
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.component.SheetSearchField
import com.mochyy.mochymusic.extensions.isUserLoggedIn
import com.mochyy.mochymusic.importer.PlaylistAddedHere
import com.mochyy.mochymusic.importer.ServiceSyncEngine
import com.mochyy.mochymusic.models.toMediaMetadata
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.SyncUtils
import com.mochyy.mochymusic.viewmodels.PlaylistsViewModel
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.completed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import timber.log.Timber
import java.text.Collator
import java.time.LocalDateTime
import java.util.Locale

/** How many playlists the "recents" section shows. */
private const val RecentCount = 4

// add to playlist as a sheet, a search field, the playlists used most recently, all the others and create playlist pinned below, shown through the popup system over whatever menu opened it, and the top song gives a playlist made right here its cover colours
/** The top toast for songs just added to [playlist]: what went in, and Undo (not for a synced playlist, which YouTube has already been told about). */

internal fun announceAddedToPlaylist(
    database: com.mochyy.mochymusic.db.MusicDatabase,
    playlist: Playlist,
    ids: List<String>,
    context: android.content.Context,
) {
    if (ids.isEmpty()) return
    kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
        val first = database.song(ids.first()).firstOrNull()?.song
        val name = playlist.playlist.name
        com.mochyy.mochymusic.ui.component.TopToaster.show(
            text =
                if (ids.size == 1) {
                    context.getString(R.string.pc_added_one, first?.title ?: context.getString(R.string.pc_song_fallback), name)
                } else {
                    context.getString(R.string.pc_added_many, ids.size, name)
                },
            thumbnail = first?.thumbnailUrl,
            iconRes = R.drawable.playlist_add,
            actionLabel = if (playlist.playlist.browseId == null) context.getString(R.string.undo) else null,
            onAction = { database.query { ids.chunked(500).forEach { removeAddedSongs(playlist.id, it, playlist.songCount) } } },
        )
    }
}

// a playlist that mirrors youtube keeps unconfirmed local additions pending until youtube confirms them, saves the returned set video id so later removes and moves reach youtube right away, and cleans up the pending state on success
internal suspend fun addToPlaylistKeepingSync(
    context: android.content.Context,
    database: com.mochyy.mochymusic.db.MusicDatabase,
    playlist: Playlist,
    ids: List<String>,
) {
    if (ids.isEmpty()) return
    val browseId = playlist.playlist.browseId
    if (browseId != null) {
        PlaylistAddedHere.add(context, playlist.id, ids)
        database.addSongsToPlaylistTop(playlist, ids)
    } else {
        database.addSongToPlaylist(playlist, ids)
    }
    announceAddedToPlaylist(database, playlist, ids, context)

    // a playlist you collaborate on reads as not editable (only its owner gets youtube's edit header) but takes your songs, and one that refuses them keeps them pending
    if (browseId == null) {
        val nonLocal = ids.chunked(500).flatMap { database.getSongsByIds(it) }
            .filterNot { it.song.isLocal && com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(it.id) == null }
            .map { it.toMediaMetadata() }
        if (nonLocal.isNotEmpty()) {
            ServiceSyncEngine.from(context)?.pushPlaylistTracksAddedIfLinked(playlist.id, nonLocal)
        }
        return
    }

    // skip device-local files - never send local audio file IDs to YouTube
    val nonLocalIds = ids.chunked(500).flatMap { database.getSongsByIds(it) }
        .filterNot { it.song.isLocal || it.song.localUri != null }
        .map { it.id }
    if (nonLocalIds.isEmpty()) return

    // run on SyncUtils' application-scoped syncScope so dismissing AddToPlaylistDialog never cancels the YouTube push
    val syncUtils = SyncUtils.from(context)
    if (syncUtils != null) {
        syncUtils.addSongsToSyncedPlaylist(playlist.id, browseId, nonLocalIds)
        return
    }

    if (!context.isUserLoggedIn()) return
    CatalogBackend.addVideosToPlaylistWithSetVideoIds(browseId, nonLocalIds)
        .onSuccess { addedPairs ->
            val confirmed = if (addedPairs.isNotEmpty()) addedPairs.map { it.first } else nonLocalIds
            PlaylistAddedHere.confirmAdded(context, playlist.id, confirmed)
            if (addedPairs.isNotEmpty()) {
                val queues = addedPairs.groupBy({ it.first }, { it.second }).mapValues { ArrayDeque(it.value) }
                val maps = database.playlistSongs(playlist.id).first().map { it.map }.sortedBy { it.position }
                database.withTransaction {
                    maps.forEach { map ->
                        if (map.setVideoId == null) {
                            queues[map.songId]?.removeFirstOrNull()?.let { svid ->
                                update(map.copy(setVideoId = svid))
                            }
                        }
                    }
                }
            }
        }
        .onFailure { e ->
            Timber.w(e, "Failed to push playlist additions to YouTube ($browseId); kept pending for next sync")
        }
}

// removes a song from a synced playlist locally and on youtube, if the set video id wasn't stored locally yet its fetched from youtube first, and if offline or failed the removal stays pending for the next sync
internal suspend fun removeFromPlaylistKeepingSync(
    context: android.content.Context,
    database: com.mochyy.mochymusic.db.MusicDatabase,
    playlistId: String,
    browseId: String?,
    songId: String,
    setVideoId: String?,
) {
    if (browseId == null) return
    val syncUtils = SyncUtils.from(context)
    if (syncUtils != null) {
        syncUtils.removeSongsFromSyncedPlaylist(playlistId, browseId, listOf(songId to setVideoId))
        return
    }
    PlaylistAddedHere.addRemoval(context, playlistId, listOf(songId))
    if (!context.isUserLoggedIn()) return

    val resolvedSetVideoId = setVideoId
        ?: database.playlistSongs(playlistId).first()
            .firstOrNull { it.song.id == songId && it.map.setVideoId != null }?.map?.setVideoId
        ?: CatalogBackend.playlist(browseId).completed().getOrNull()
            ?.songs?.firstOrNull { it.id == songId && it.setVideoId != null }?.setVideoId

    if (resolvedSetVideoId == null) {
        Timber.w("removeFromPlaylistKeepingSync: No setVideoId found for song=$songId in playlist=$browseId; kept pending")
        return
    }

    CatalogBackend.removeFromPlaylist(browseId, songId, resolvedSetVideoId)
        .onSuccess {
            PlaylistAddedHere.confirmRemoved(context, playlistId, listOf(songId))
        }
        .onFailure { e ->
            Timber.w(e, "Failed to remove song=$songId from YouTube playlist=$browseId; kept pending")
        }
}

@Composable
fun AddToPlaylistDialog(
    isVisible: Boolean,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    onGetSong: suspend (Playlist) -> List<String>,
    onDismiss: () -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel(),
    topSongId: String? = null,
    topSongArtworkUrl: String? = null,
    onChooseDestination: ((Playlist) -> Unit)? = null,
) {
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext

    // Read through these: the sheet is composed by the popup host from lambdas made when it opened.
    val currentOnGetSong by rememberUpdatedState(onGetSong)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val playlists = viewModel.allPlaylists.collectAsState()
    val navPlaylists = remember { mutableStateOf<List<com.mochyy.mochymusic.module.navidrome.NavidromePlaylist>>(emptyList()) }

    LaunchedEffect(isVisible) {
        if (!isVisible || onChooseDestination != null) {
            navPlaylists.value = emptyList()
            return@LaunchedEffect
        }
        val nav = com.mochyy.mochymusic.backend.ServiceIntegrationBackend.module(com.mochyy.mochymusic.module.ServiceIds.NAVIDROME)
            as? com.mochyy.mochymusic.module.navidrome.NavidromeModule
        if (nav != null && nav.accountState() is com.mochyy.mochymusic.module.AccountState.SignedIn) {
            navPlaylists.value = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching { nav.allPlaylists().filter { !it.isStarredVirtual && it.isEditable } }.getOrDefault(emptyList())
            }
        } else {
            navPlaylists.value = emptyList()
        }
    }

    var showCreate by remember { mutableStateOf(false) }
    var showDuplicate by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var songIds by remember { mutableStateOf<List<String>?>(null) }
    var duplicates by remember { mutableStateOf(emptyList<String>()) }

    // This sheet's own handle, for closing exactly it: Create playlist opens over it.
    val sheet = remember { arrayOfNulls<PopupSheetHandle>(1) }

    val pick: (Playlist) -> Unit = pick@{ playlist ->
        if (onChooseDestination != null) {
            sheet[0]?.dismiss()
            onChooseDestination(playlist)
            return@pick
        }
        selectedPlaylist = playlist
        scope.launch(Dispatchers.IO) {
            if (songIds == null) {
                songIds = currentOnGetSong(playlist)
            }
            val ids = songIds.orEmpty()
            duplicates = ids.chunked(500).flatMap { database.playlistDuplicates(playlist.id, it) }
            if (duplicates.isNotEmpty()) {
                showDuplicate = true
            } else {
                sheet[0]?.dismiss()
                currentOnDismiss()
                addToPlaylistKeepingSync(context, database, playlist, ids)
            }
        }
    }

    val pickNavidrome: (com.mochyy.mochymusic.module.navidrome.NavidromePlaylist) -> Unit = { navPl ->
        sheet[0]?.dismiss()
        currentOnDismiss()
        scope.launch(Dispatchers.IO) {
            val nav = com.mochyy.mochymusic.backend.ServiceIntegrationBackend.module(com.mochyy.mochymusic.module.ServiceIds.NAVIDROME)
                as? com.mochyy.mochymusic.module.navidrome.NavidromeModule ?: return@launch
            val placeholder = Playlist(
                playlist = PlaylistEntity(name = navPl.name),
                songCount = 0,
                songThumbnails = emptyList(),
            )
            val ids = currentOnGetSong(placeholder)
            val rawIds = ids.mapNotNull { com.mochyy.mochymusic.module.navidrome.NavidromeModule.extractSongId(it) }
            if (rawIds.isEmpty()) {
                com.mochyy.mochymusic.ui.component.TopToaster.show("Only Navidrome tracks can be added to a Navidrome playlist")
                return@launch
            }
            val ok = runCatching { nav.addTracksToPlaylist(navPl.id, rawIds) }.getOrDefault(false)
            if (ok) {
                com.mochyy.mochymusic.ui.component.TopToaster.show("Added to \"${navPl.name}\" on Navidrome")
            } else {
                com.mochyy.mochymusic.ui.component.TopToaster.error("Couldn't add to \"${navPl.name}\" on Navidrome")
            }
        }
    }

    if (isVisible) {
        DisposableEffect(menuState) {
            // Each opening starts from a clean pick: songs are asked for again.
            songIds = null
            var closed = false
            sheet[0] =
                menuState.showWithHandle(
                    buttonBar = {
                        SheetPillButton(
                            text = stringResource(R.string.pc_create_playlist),
                            onClick = { showCreate = true },
                        )
                    },
                    onClosed = {
                        closed = true
                        currentOnDismiss()
                    },
                ) {
                    AddToPlaylistContent(
                        playlists = playlists,
                        navidromePlaylists = navPlaylists,
                        onPick = pick,
                        onPickNavidrome = pickNavidrome,
                    )
                }
            onDispose {
                if (!closed) sheet[0]?.dismiss()
            }
        }
    }

    if (showCreate) {
        CreatePlaylistDialog(
            onDismiss = { showCreate = false },
            initialTextFieldValue = initialTextFieldValue,
            allowSyncing = allowSyncing,
            topSongId = topSongId,
            topSongArtworkUrl = topSongArtworkUrl,
        )
    }

    if (showDuplicate) {
        DefaultDialog(
            title = { Text(stringResource(R.string.duplicates)) },
            buttons = {
                TextButton(
                    onClick = {
                        showDuplicate = false
                        sheet[0]?.dismiss()
                        currentOnDismiss()
                        val keep = songIds!!.filter { !duplicates.contains(it) }
                        val playlist = selectedPlaylist!!
                        scope.launch(Dispatchers.IO) { addToPlaylistKeepingSync(context, database, playlist, keep) }
                    },
                ) {
                    Text(stringResource(R.string.skip_duplicates))
                }

                TextButton(
                    onClick = {
                        showDuplicate = false
                        sheet[0]?.dismiss()
                        currentOnDismiss()
                        val ids = songIds!!
                        val playlist = selectedPlaylist!!
                        scope.launch(Dispatchers.IO) { addToPlaylistKeepingSync(context, database, playlist, ids) }
                    },
                ) {
                    Text(stringResource(R.string.add_anyway))
                }

                TextButton(
                    onClick = {
                        showDuplicate = false
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            onDismiss = {
                showDuplicate = false
            },
        ) {
            Text(
                text =
                    if (duplicates.size == 1) {
                        stringResource(R.string.duplicates_description_single)
                    } else {
                        stringResource(R.string.duplicates_description_multiple, duplicates.size)
                    },
                textAlign = TextAlign.Start,
                modifier = Modifier.align(Alignment.Start),
            )
        }
    }
}

@Composable
private fun AddToPlaylistContent(
    playlists: State<List<Playlist>>,
    navidromePlaylists: State<List<com.mochyy.mochymusic.module.navidrome.NavidromePlaylist>>,
    onPick: (Playlist) -> Unit,
    onPickNavidrome: (com.mochyy.mochymusic.module.navidrome.NavidromePlaylist) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val all = playlists.value
    val navList = remember(navidromePlaylists.value, query) {
        val needle = query.trim()
        if (needle.isEmpty()) navidromePlaylists.value
        else navidromePlaylists.value.filter { it.name.contains(needle, ignoreCase = true) }
    }

    // recents are the playlists touched last, only worth a section of their own once there are more playlists than it would show, with few one list is simpler
    val sections =
        remember(all, query) {
            val needle = query.trim()
            if (needle.isNotEmpty()) {
                val hits = all.filter { it.playlist.name.contains(needle, ignoreCase = true) }
                Sections(recents = emptyList(), rest = hits, searching = true)
            } else if (all.size > RecentCount) {
                val recents =
                    all
                        .sortedByDescending { it.playlist.lastUpdateTime ?: it.playlist.createdAt ?: LocalDateTime.MIN }
                        .take(RecentCount)
                val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
                val rest = (all - recents.toSet()).sortedWith(compareBy(collator) { it.playlist.name })
                Sections(recents = recents, rest = rest, searching = false)
            } else {
                val collator = Collator.getInstance(Locale.getDefault()).apply { strength = Collator.PRIMARY }
                Sections(recents = emptyList(), rest = all.sortedWith(compareBy(collator) { it.playlist.name }), searching = false)
            }
        }

    Column(modifier = Modifier.fillMaxWidth()) {
        SheetSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.pc_search_your_playlist),
        )
        Spacer(Modifier.height(16.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(bottom = 12.dp),
        ) {
            if (navList.isNotEmpty()) {
                item(key = "nav-label") { SheetLabel("NAVIDROME", Modifier.padding(bottom = 6.dp)) }
                items(navList, key = { "nav-${it.id}" }) { navPl ->
                    NavidromePlaylistPickRow(playlist = navPl, onClick = { onPickNavidrome(navPl) })
                }
                item(key = "nav-gap") { Spacer(Modifier.height(14.dp)) }
            }

            if (sections.recents.isNotEmpty()) {
                item(key = "recents-label") { SheetLabel(stringResource(R.string.sheet_label_recents), Modifier.padding(bottom = 6.dp)) }
                items(sections.recents, key = { "recent-${it.id}" }) { playlist ->
                    PlaylistPickRow(playlist = playlist, onClick = { onPick(playlist) })
                }
                item(key = "recents-gap") { Spacer(Modifier.height(14.dp)) }
            }

            if (sections.rest.isNotEmpty()) {
                item(key = "all-label") {
                    SheetLabel(
                        stringResource(if (sections.searching) R.string.sheet_label_results else R.string.sheet_label_all),
                        Modifier.padding(bottom = 6.dp),
                    )
                }
                items(sections.rest, key = { "all-${it.id}" }) { playlist ->
                    PlaylistPickRow(playlist = playlist, onClick = { onPick(playlist) })
                }
            } else if (sections.recents.isEmpty() && navList.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(if (sections.searching) R.string.pc_no_playlists_found else R.string.pc_no_playlists_yet),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                    )
                }
            }
        }
    }
}

private class Sections(
    val recents: List<Playlist>,
    val rest: List<Playlist>,
    val searching: Boolean,
)

/** A playlist as the mock draws it: a rounded square cover, its name, and under it the song count. */
@Composable
private fun PlaylistPickRow(
    playlist: Playlist,
    onClick: () -> Unit,
) {
    val count =
        if (playlist.songCount == 0 && playlist.playlist.remoteSongCount != null) {
            playlist.playlist.remoteSongCount
        } else {
            playlist.songCount
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = RemoteFocus,
                    onClick = onClick,
                ).padding(vertical = 6.dp),
    ) {
        PlaylistThumbnail(
            thumbnails = playlist.thumbnails,
            size = 52.dp,
            placeHolder = {
                Icon(
                    painter = painterResource(R.drawable.queue_music),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp),
                )
            },
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.playlist.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(R.plurals.n_song, count, count),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NavidromePlaylistPickRow(
    playlist: com.mochyy.mochymusic.module.navidrome.NavidromePlaylist,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = RemoteFocus,
                    onClick = onClick,
                ).padding(vertical = 6.dp),
    ) {
        PlaylistThumbnail(
            thumbnails = listOfNotNull(playlist.coverArtUrl),
            size = 52.dp,
            placeHolder = {
                Icon(
                    painter = painterResource(R.drawable.provider_navidrome),
                    contentDescription = null,
                    tint = Color(0xFF0084FF),
                    modifier = Modifier.size(24.dp),
                )
            },
            shape = RoundedCornerShape(12.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${pluralStringResource(R.plurals.n_song, playlist.songCount, playlist.songCount)} • Navidrome",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
