package com.mochyy.mochymusic.tv.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
import com.music.innertube.pages.BrowseResult
import com.music.innertube.pages.MoodAndGenres
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

class TvSearchState {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<YTItem>>(emptyList())
    var searchedOnce by mutableStateOf(false)
    var categories by mutableStateOf<List<MoodAndGenres>?>(null)
    var newReleases by mutableStateOf<List<AlbumItem>?>(null)
}

@Composable
private fun TvDiscoverContent(
    recentSearches: List<String>,
    albums: List<AlbumItem>?,
    categories: List<MoodAndGenres>,
    releasesError: Boolean,
    categoriesError: Boolean,
    onSearch: (String) -> Unit,
    onOpenCategory: (TvDetailTarget.Category) -> Unit,
    onOpenAlbum: (String) -> Unit,
    onRetryReleases: () -> Unit,
    onRetryCategories: () -> Unit,
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        if (recentSearches.isNotEmpty()) {
            item(key = "recent_searches") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.recent_searches), style = TvText.Section)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(recentSearches, key = { it }) { query ->
                            TvPillButton(text = query, onClick = { onSearch(query) })
                        }
                    }
                }
            }
        }

        categories.forEachIndexed { index, group ->
            item(key = "categories_$index") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(group.title, style = TvText.Section)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp, horizontal = 3.dp),
                    ) {
                        items(group.items) { item ->
                            val shape = RoundedCornerShape(14.dp)
                            val color = Color(item.stripeColor.toInt()).copy(alpha = 1f)
                            Box(
                                modifier = Modifier
                                    .width(144.dp)
                                    .height(58.dp)
                                    .tvFocusable(shape = shape, scaleOnFocus = 1f) {
                                        onOpenCategory(
                                            TvDetailTarget.Category(
                                                item.title, item.endpoint.browseId, item.endpoint.params,
                                            ),
                                        )
                                    }
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(lerp(TvColors.Card, color, 0.27f), lerp(TvColors.Card, color, 0.44f)),
                                        ),
                                    )
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(item.title, style = TvText.Item, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        if (categoriesError) {
            item(key = "categories_error") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.explore_categories_unavailable), style = TvText.Sub)
                    TvPillButton(text = stringResource(R.string.retry), onClick = onRetryCategories)
                }
            }
        }

        item(key = "new_releases") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.explore_new_releases), style = TvText.Section)
                when {
                    releasesError || albums?.isEmpty() == true -> {
                        Text(stringResource(R.string.explore_unavailable), style = TvText.Sub)
                        TvPillButton(text = stringResource(R.string.retry), onClick = onRetryReleases)
                    }
                    albums == null -> Text(stringResource(R.string.loading), style = TvText.Sub)
                    else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(albums, key = { it.browseId }) { album ->
                            TvMediaCard(
                                title = album.title,
                                subtitle = album.artists.orEmpty().joinToString { it.name },
                                thumbnailUrl = album.thumbnail,
                                onClick = { onOpenAlbum(album.browseId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TvSearchScreen(
    searchState: TvSearchState,
    recentSearches: List<String>,
    onRecordSearch: (String) -> Unit,
    onOpenCategory: (TvDetailTarget.Category) -> Unit,
    onPlayTrack: (TvTrack) -> Unit,
    onTrackLongClick: (TvTrack) -> Unit = {},
    onOpenAlbum: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
) {
    var query by searchState::query
    var results by searchState::results
    var editingQuery by remember { mutableStateOf(false) }
    var returnToQueryButton by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var searchedOnce by searchState::searchedOnce
    var focusNewResults by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var liveSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var releasesError by remember { mutableStateOf(false) }
    var categoriesError by remember { mutableStateOf(false) }
    var categoriesAttempt by remember { mutableIntStateOf(0) }
    var releasesAttempt by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val firstResultFocus = remember { FocusRequester() }
    val searchButtonFocus = remember { FocusRequester() }
    val queryButtonFocus = remember { FocusRequester() }
    val queryFieldFocus = remember { FocusRequester() }

    LaunchedEffect(editingQuery) {
        if (editingQuery) {
            queryFieldFocus.requestFocus()
            keyboard?.show()
        } else if (returnToQueryButton) {
            queryButtonFocus.requestFocus()
            returnToQueryButton = false
        }
    }

    BackHandler(enabled = editingQuery) {
        keyboard?.hide()
        returnToQueryButton = true
        editingQuery = false
    }

    LaunchedEffect(releasesAttempt, searchedOnce) {
        if (!searchedOnce && searchState.newReleases == null) {
            releasesError = false
            withContext(Dispatchers.IO) { YouTube.explore() }
                .onSuccess { page -> searchState.newReleases = page.newReleaseAlbums.distinctBy { it.browseId }.take(20) }
                .onFailure { releasesError = true }
        }
    }

    LaunchedEffect(categoriesAttempt, searchedOnce) {
        if (!searchedOnce && searchState.categories == null) {
            categoriesError = false
            withContext(Dispatchers.IO) { YouTube.moodAndGenres() }
                .onSuccess { groups ->
                    val available = groups.filter { it.items.isNotEmpty() }
                    if (available.isEmpty()) categoriesError = true
                    else searchState.categories = available
                }
                .onFailure { categoriesError = true }
        }
    }

    LaunchedEffect(query, editingQuery) {
        val clean = query.trim()
        if (clean.length < 2) {
            liveSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280L)
        val fetched = withContext(Dispatchers.IO) {
            YouTube.searchSuggestions(clean).getOrNull()?.queries.orEmpty()
        }
        liveSuggestions = fetched
            .filterNot { it.equals(clean, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(6)
    }

    fun runSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        keyboard?.hide()
        if (editingQuery) searchButtonFocus.requestFocus()
        editingQuery = false
        query = clean
        onRecordSearch(clean)
        searchJob?.cancel()
        searchJob = scope.launch {
            searching = true
            searchedOnce = true
            val combined = coroutineScope {
                val suggestionsDef = async(Dispatchers.IO) {
                    YouTube.searchSuggestions(clean).getOrNull()
                }
                val artistsDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_ARTIST).getOrNull()?.items.orEmpty().take(4)
                }
                val songsDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_SONG).getOrNull()?.items.orEmpty().take(14)
                }
                val videosDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_VIDEO).getOrNull()?.items.orEmpty().take(6)
                }
                val albumsDef = async(Dispatchers.IO) {
                    YouTube.search(clean, YouTube.SearchFilter.FILTER_ALBUM).getOrNull()?.items.orEmpty().take(6)
                }

                val sugg = suggestionsDef.await()
                val recommended = sugg?.recommendedItems.orEmpty()
                val primary = recommended + artistsDef.await() + songsDef.await() + albumsDef.await() + videosDef.await()

                // Fuzzy typo recovery: if primary results are weak/empty and YouTube suggested a corrected query, also fetch it
                val correctedQuery = sugg?.queries?.firstOrNull()?.takeIf { !it.equals(clean, ignoreCase = true) }
                val fallbackItems = if (primary.size < 4 && correctedQuery != null) {
                    YouTube.search(correctedQuery, YouTube.SearchFilter.FILTER_SONG).getOrNull()?.items.orEmpty().take(10)
                } else {
                    emptyList()
                }

                val deduped = (primary + fallbackItems).distinctBy { "${it::class.simpleName}:${it.id}" }
                deduped.sortedByDescending { item ->
                    val sub = when (item) {
                        is SongItem -> item.artists.joinToString(" ") { it.name }
                        is AlbumItem -> item.artists?.joinToString(" ") { it.name }.orEmpty()
                        is PlaylistItem -> item.author?.name.orEmpty()
                        is ArtistItem -> ""
                    }
                    val fuzzy = tvFuzzyMatchScore(clean, item.title, sub)
                    val typeBoost = when {
                        item is SongItem && !item.isVideoSong -> 0.14f
                        item is ArtistItem -> 0.10f
                        item is AlbumItem -> 0.06f
                        else -> 0.0f
                    }
                    fuzzy + typeBoost
                }
            }
            ensureActive()
            results = combined
            focusNewResults = combined.isNotEmpty()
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
            .padding(
                start = TvSpace.OverscanX,
                end = TvSpace.OverscanX,
                top = TvSpace.TopBarOverlayOffset,
                bottom = 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val hint = stringResource(R.string.search_hint)
            val queryStyle = TvText.Item.copy(color = TvColors.TextPrimary)
            val fieldSurface = Modifier
                .background(TvColors.Card, CircleShape)
                .border(1.dp, TvColors.Border, CircleShape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
            if (editingQuery) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = queryStyle,
                    cursorBrush = SolidColor(TvColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch(query) }),
                    modifier = Modifier.weight(1f).focusRequester(queryFieldFocus).then(fieldSurface),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text(hint, style = TvText.Sub)
                        inner()
                    },
                )
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(queryButtonFocus)
                        .tvFocusable(shape = CircleShape, scaleOnFocus = 1f) { editingQuery = true }
                        .then(fieldSurface),
                ) {
                    Text(
                        text = query.ifEmpty { hint },
                        style = if (query.isEmpty()) TvText.Sub else queryStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TvPillButton(
                text = stringResource(R.string.search_button),
                icon = Icons.Default.Search,
                selected = true,
                modifier = Modifier.focusRequester(searchButtonFocus),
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
            if (searchedOnce) {
                TvPillButton(text = stringResource(R.string.clear_search)) {
                    searchButtonFocus.requestFocus()
                    keyboard?.hide()
                    editingQuery = false
                    searchJob?.cancel()
                    searching = false
                    focusNewResults = false
                    query = ""
                    results = emptyList()
                    searchedOnce = false
                }
            }
        }

        if (liveSuggestions.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(liveSuggestions, key = { "sugg_$it" }) { suggestion ->
                    TvPillButton(text = suggestion, compact = true) { runSearch(suggestion) }
                }
            }
        }

        when {
            searching -> Text(stringResource(R.string.loading), style = TvText.Section)
            !searchedOnce -> TvDiscoverContent(
                recentSearches = recentSearches,
                albums = searchState.newReleases,
                categories = searchState.categories.orEmpty(),
                onOpenCategory = onOpenCategory,
                releasesError = releasesError,
                categoriesError = categoriesError,
                onSearch = ::runSearch,
                onOpenAlbum = onOpenAlbum,
                onRetryCategories = { categoriesAttempt++ },
                onRetryReleases = {
                    searchState.newReleases = null
                    releasesAttempt++
                },
            )
            results.isEmpty() -> Text(stringResource(R.string.no_results), style = TvText.Section)
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    itemsIndexed(results, key = { idx, item -> "${item.id}#$idx" }) { idx, item ->
                        if (idx == 0 && focusNewResults) {
                            LaunchedEffect(Unit) {
                                firstResultFocus.requestFocus()
                                focusNewResults = false
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (idx == 0) Modifier.focusRequester(firstResultFocus) else Modifier)
                                .tvFocusable(
                                    scaleOnFocus = 1.02f,
                                    onLongClick = if (item is SongItem) {
                                        { onTrackLongClick(item.toTvTrack()) }
                                    } else null,
                                ) {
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
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                when {
                                    item is ArtistItem -> TvBadge(text = "ARTIST", accent = true)
                                    item is AlbumItem -> TvBadge(text = "ALBUM")
                                    item is SongItem && item.isVideoSong -> TvBadge(text = "VIDEO", accent = true)
                                    item is SongItem -> TvBadge(text = "SONG")
                                }
                                if (item is SongItem && (item.duration ?: 0) > 0) {
                                    Text(formatDuration((item.duration ?: 0) * 1000L), style = TvText.Sub)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvCategoryScreen(
    target: TvDetailTarget.Category,
    onOpenItem: (YTItem) -> Unit,
) {
    var sections by remember(target) { mutableStateOf<List<BrowseResult.Item>?>(null) }
    var failed by remember(target) { mutableStateOf(false) }
    var attempt by remember(target) { mutableIntStateOf(0) }

    LaunchedEffect(target, attempt) {
        failed = false
        withContext(Dispatchers.IO) { YouTube.browse(target.browseId, target.params) }
            .onSuccess { result -> sections = result.items.filter { it.items.isNotEmpty() } }
            .onFailure { failed = true }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(
            start = TvSpace.OverscanX,
            end = TvSpace.OverscanX,
            top = TvSpace.TopBarOverlayOffset,
            bottom = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(target.title, style = TvText.Title)
        val loadedSections = sections
        when {
            failed -> {
                Text(stringResource(R.string.explore_unavailable), style = TvText.Sub)
                TvPillButton(text = stringResource(R.string.retry)) { attempt++ }
            }
            loadedSections == null -> Text(stringResource(R.string.loading), style = TvText.Sub)
            loadedSections.isEmpty() -> Text(stringResource(R.string.no_results), style = TvText.Sub)
            else -> LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                items(loadedSections) { section ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        section.title?.let { Text(it, style = TvText.Section) }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        ) {
                            items(section.items) { item ->
                                TvMediaCard(
                                    title = item.title,
                                    subtitle = when (item) {
                                        is SongItem -> item.artists.joinToString { it.name }
                                        is AlbumItem -> item.artists.orEmpty().joinToString { it.name }
                                        is PlaylistItem -> item.author?.name
                                        is ArtistItem -> null
                                    },
                                    thumbnailUrl = item.thumbnail,
                                    round = item is ArtistItem,
                                    onClick = { onOpenItem(item) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Lightweight fuzzy similarity scorer combining exact/prefix/substring matches with
 * token-level Levenshtein similarity so typos and mixed Korean+English queries rank accurately.
 */
internal fun tvFuzzyMatchScore(query: String, title: String, subtitle: String): Float {
    val q = query.lowercase().trim()
    if (q.isEmpty()) return 0f
    val t = title.lowercase().trim()
    val s = subtitle.lowercase().trim()
    val combined = "$t $s".trim()

    if (t == q) return 1.0f
    if (t.startsWith(q)) return 0.92f
    if (t.contains(q)) return 0.84f
    if (combined.contains(q)) return 0.76f

    val qTokens = q.split(Regex("""\s+""")).filter { it.isNotEmpty() }
    val targetTokens = combined.split(Regex("""[\s,\-·()\[\]/]+""")).filter { it.isNotEmpty() }
    if (qTokens.isEmpty() || targetTokens.isEmpty()) return levenshteinSimilarity(q, t)

    var tokenSum = 0f
    for (qt in qTokens) {
        var best = 0f
        for (tt in targetTokens) {
            val score = when {
                tt == qt -> 1.0f
                tt.startsWith(qt) -> 0.90f
                tt.contains(qt) -> 0.80f
                else -> levenshteinSimilarity(qt, tt)
            }
            if (score > best) best = score
        }
        tokenSum += best
    }
    val avgTokenScore = tokenSum / qTokens.size.toFloat()
    val wholeTitleScore = levenshteinSimilarity(q, t)
    return max(avgTokenScore, wholeTitleScore)
}

private fun levenshteinSimilarity(a: String, b: String): Float {
    if (a == b) return 1f
    val maxLen = max(a.length, b.length)
    if (maxLen == 0) return 1f
    if (a.isEmpty() || b.isEmpty()) return 0f
    var prev = IntArray(b.length + 1) { it }
    var curr = IntArray(b.length + 1)
    for (i in 1..a.length) {
        curr[0] = i
        val ca = a[i - 1]
        for (j in 1..b.length) {
            val cost = if (ca == b[j - 1]) 0 else 1
            curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
        }
        val tmp = prev
        prev = curr
        curr = tmp
    }
    return (1f - (prev[b.length].toFloat() / maxLen.toFloat())).coerceIn(0f, 1f)
}
