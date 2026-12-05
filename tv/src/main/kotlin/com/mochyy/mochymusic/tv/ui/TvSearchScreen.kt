package com.mochyy.mochymusic.tv.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvTrack
import com.mochyy.mochymusic.tv.data.toTvTrack
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun TvSearchScreen(
    recentSearches: List<String>,
    onRecordSearch: (String) -> Unit,
    onPlayTrack: (TvTrack) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<YTItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchedOnce by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        query = clean
        onRecordSearch(clean)
        scope.launch {
            searching = true
            searchedOnce = true
            val combined = coroutineScope {
                val artistsDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_ARTIST).getOrNull()?.items.orEmpty().take(4)
                }
                val songsDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_SONG).getOrNull()?.items.orEmpty().take(16)
                }
                val albumsDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_ALBUM).getOrNull()?.items.orEmpty().take(6)
                }
                artistsDef.await() + songsDef.await() + albumsDef.await()
            }
            results = combined
            searching = false
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) runSearch(spoken)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = TvSpace.OverscanX, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TvText.Item.copy(color = TvColors.TextPrimary),
                cursorBrush = SolidColor(TvColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(TvColors.Card)
                    .border(1.dp, TvColors.Border, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(stringResource(R.string.search_hint), style = TvText.Sub)
                    }
                    inner()
                },
            )
            TvPillButton(
                text = stringResource(R.string.search_button),
                icon = Icons.Default.Search,
                selected = true,
                onClick = { runSearch(query) },
            )
            TvPillButton(
                text = stringResource(R.string.voice_search),
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    }
                    runCatching { voiceLauncher.launch(intent) }
                },
            )
        }

        if (recentSearches.isNotEmpty() && !searchedOnce) {
            Text(stringResource(R.string.recent_searches), style = TvText.Section)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(recentSearches, key = { it }) { item ->
                    TvPillButton(text = item, onClick = { runSearch(item) })
                }
            }
        }

        when {
            searching -> Text(stringResource(R.string.loading), style = TvText.Section)
            searchedOnce && results.isEmpty() -> Text(stringResource(R.string.no_results), style = TvText.Section)
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    itemsIndexed(results, key = { idx, item -> "${item.id}#$idx" }) { _, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvFocusable(shape = RoundedCornerShape(14.dp), scaleOnFocus = 1.02f) {
                                    when (item) {
                                        is SongItem -> onPlayTrack(item.toTvTrack())
                                        is AlbumItem -> onOpenAlbum(item.browseId)
                                        is PlaylistItem -> onOpenPlaylist(item.id)
                                        is ArtistItem -> onOpenArtist(item.id)
                                    }
                                }
                                .background(TvColors.Surface)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TvArtwork(
                                url = item.thumbnail,
                                size = 54.dp,
                                shape = if (item is ArtistItem) CircleShape else RoundedCornerShape(10.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = TvText.Item, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = when (item) {
                                    is SongItem -> item.artists.joinToString(", ") { it.name }
                                    is AlbumItem -> "Album · ${item.artists?.joinToString(", ") { it.name }.orEmpty()}"
                                    is PlaylistItem -> "Playlist · ${item.author?.name.orEmpty()}"
                                    is ArtistItem -> "Artist"
                                }
                                if (sub.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(sub, style = TvText.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (item is ArtistItem) {
                                TvBadge(text = "ARTIST", accent = true)
                            } else if (item is SongItem && (item.duration ?: 0) > 0) {
                                Text(formatDuration((item.duration ?: 0) * 1000L), style = TvText.Sub)
                            }
                        }
                    }
                }
            }
        }
    }
}
