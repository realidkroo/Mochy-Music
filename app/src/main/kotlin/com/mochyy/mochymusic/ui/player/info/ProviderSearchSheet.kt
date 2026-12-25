// ProviderSearchSheet.kt

package com.mochyy.mochymusic.ui.player.info

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.backend.CatalogBackend
import com.mochyy.mochymusic.backend.ServiceIntegrationBackend
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.module.TrackQuery
import com.mochyy.mochymusic.module.catalog.SearchFilter
import com.mochyy.mochymusic.module.catalog.SongItem
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.modules.graph.AppRoutes
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.playback.ProviderSwitch
import com.mochyy.mochymusic.playback.ProviderSwitchState
import com.mochyy.mochymusic.ui.component.RemoteFocus
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.player.menu.LocalMenuSheetClose
import com.mochyy.mochymusic.ui.player.menu.MenuRowSurface
import com.mochyy.mochymusic.ui.player.menu.MenuSheetSurface
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.makeTimeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class ProviderMatchCandidate(
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String? = null,
    val durationMs: Long? = null,
    val artworkUrl: String? = null,
    val isrc: String? = null,
    val videoId: String? = null,
) {
    fun toTrackQuery(): TrackQuery = TrackQuery(
        title = title,
        artists = artists,
        album = album,
        durationMs = durationMs,
        isrc = isrc,
        videoId = videoId,
    )
}

/**
 * Stacked sheet launched from the search circle next to "Force change" in Stream Info.
 * Lets the user search for the exact song on any active provider (ideal for weird/local filenames)
 * and tapping a result forces that provider and restarts playback from 0:00.
 */
@Composable
fun ProviderSearchSheet(
    song: MediaMetadata,
    currentProviderId: String?,
    onDismiss: () -> Unit,
) {
    val service = LocalPlayerConnection.current?.service ?: return
    val modules = service.sourceModules
    val order by modules.order.collectAsState()
    val youTubeOn by modules.youTubeEnabled.collectAsState()
    val entries by modules.entries.collectAsState()
    val switchState by service.providerSwitch.state.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    val plan by AppRoutes.plan.collectAsState()
    val providers = remember(order, youTubeOn, entries, plan) {
        if (plan.isLive(Slot.Stream)) order.filter(modules::isUsableForStream) else emptyList()
    }
    var selectedProviderId by remember(providers, currentProviderId) {
        val initial = currentProviderId?.takeIf { it in providers } ?: providers.firstOrNull()
        mutableStateOf(initial)
    }
    val initialQuery = remember(song.id) { cleanInitialSearchQuery(song) }
    var query by remember(song.id) { mutableStateOf(initialQuery) }
    var submittedQuery by remember(song.id) { mutableStateOf(initialQuery) }
    val cache = remember(song.id, entries, plan) { linkedMapOf<Pair<String, String>, List<ProviderMatchCandidate>>() }
    var retry by remember { mutableStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<ProviderMatchCandidate>>(emptyList()) }

    LaunchedEffect(Unit) { modules.refresh() }
    DisposableEffect(Unit) { onDispose { service.providerSwitch.acknowledge() } }

    // Debounced auto-search as the user edits the query or switches providers
    LaunchedEffect(query) {
        delay(210)
        submittedQuery = query.trim()
    }

    LaunchedEffect(selectedProviderId, submittedQuery, query, retry, entries, plan) {
        failed = false
        results = emptyList()
        if (query.trim() != submittedQuery) {
            searching = query.isNotBlank()
            return@LaunchedEffect
        }
        val pid = selectedProviderId
        val q = submittedQuery.trim()
        if (pid == null || q.isBlank()) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        val key = pid to q
        cache[key]?.let {
            results = it
            searching = false
            return@LaunchedEffect
        }
        searching = true
        try {
            val matches = withContext(Dispatchers.IO) {
                if (modules.searchable().any { it.first == pid }) {
                    modules.searchCatalog(pid, q).take(20).map { row ->
                        val track = row.track
                        ProviderMatchCandidate(track.id, track.title, splitArtistNames(track.artist),
                            album = track.album, durationMs = track.durationMs, artworkUrl = track.thumbnailUrl, isrc = track.isrc,
                            videoId = com.mochyy.mochymusic.modules.web.ProviderCatalog.mediaId(pid, track.id))
                    }
                } else searchForProvider(pid, q)
            }
            val ranked = matches.distinctBy { it.id }.sortedByDescending { item ->
                val title = item.title.trim()
                val artist = item.artists.joinToString(" ")
                val duration = item.durationMs
                val closeLength = duration != null && song.duration > 0 && kotlin.math.abs(duration - song.duration * 1000L) <= 3000L
                val relevance = when {
                    title.equals(q, true) || "$title $artist".equals(q, true) || "$artist $title".equals(q, true) -> 4
                    title.length >= 3 && q.contains(title, true) -> 3
                    title.startsWith(q, true) || artist.equals(q, true) -> 2
                    else -> 0
                }
                relevance * 2 + if (closeLength) 1 else 0
            }
            if (ranked.isNotEmpty()) {
                if (cache.size >= 8) cache.remove(cache.keys.first())
                cache[key] = ranked
            }
            results = ranked
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
        searching = false
    }

    MenuSheetSurface(onDismiss = onDismiss, halfDetent = 0.80f, fullDetent = 0.94f) { _ ->
        val close = LocalMenuSheetClose.current
        LaunchedEffect(switchState) {
            if (switchState is ProviderSwitchState.Done) {
                delay(550)
                close()
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = sheetHandleRoom())
                .navigationBarsPadding(),
        ) {
            InfoColumn(modifier = Modifier.widthIn(max = 600.dp)) {
                InfoSheetTitle(stringResource(R.string.pc_provider_search_title))
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.pc_provider_search_hint),
                    color = InfoMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(14.dp))

                if (providers.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MenuRowSurface)
                            .padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pc_provider_search_no_providers),
                            color = InfoMuted,
                            fontSize = 13.sp,
                        )
                    }
                    return@InfoColumn
                }

                // Provider selector pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    providers.forEach { pid ->
                        val selected = pid == selectedProviderId
                        val shape = RoundedCornerShape(50)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .height(34.dp)
                                .clip(shape)
                                .then(
                                    if (selected) Modifier.background(Color.White)
                                    else Modifier.background(MenuRowSurface).border(1.dp, Color.White.copy(alpha = 0.16f), shape),
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = RemoteFocus,
                                ) {
                                    if (selectedProviderId != pid) service.providerSwitch.cancel()
                                    selectedProviderId = pid
                                }
                                .padding(start = 6.dp, end = 12.dp),
                        ) {
                            ProviderLogo(pid, modules.nameOf(pid), 22.dp)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = modules.nameOf(pid),
                                color = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Search input
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MenuRowSurface)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.search_outline),
                        contentDescription = null,
                        tint = InfoMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.pc_provider_search_placeholder),
                                color = InfoMuted,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    submittedQuery = query.trim()
                                    keyboard?.hide()
                                },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.clear),
                            tint = InfoMuted,
                            modifier = Modifier
                                .size(32.dp)
                                .clickable { query = "" }.padding(6.dp),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                ProviderSearchSwitchStatus(switchState, nameOf = modules::nameOf)

                val activePid = selectedProviderId
                val trimmed = query.trim()
                if (switchState is ProviderSwitchState.Working) {
                    androidx.compose.material3.TextButton(onClick = service.providerSwitch::cancel) {
                        Text(stringResource(android.R.string.cancel))
                    }
                }

                if (searching) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                } else if (failed) {
                    Text(
                        stringResource(R.string.module_search_failed) + " · " + stringResource(R.string.aa_try_again),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth().clickable { retry++ }.padding(16.dp),
                    )
                } else if (results.isEmpty() && submittedQuery.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MenuRowSurface)
                            .padding(16.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pc_provider_search_empty),
                            color = InfoMuted,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    results.forEachIndexed { index, item ->
                        if (index == 0) {
                            Text(stringResource(R.string.search_top_result), color = InfoMuted, fontSize = 12.sp,
                                modifier = Modifier.padding(bottom = 8.dp))
                        }
                        ProviderMatchRow(
                            candidate = item,
                            top = index == 0,
                            enabled = activePid != null,
                            onClick = {
                                val pid = activePid ?: return@ProviderMatchRow
                                keyboard?.hide()
                                service.providerSwitch.forceWithQuery(
                                    providerId = pid,
                                    query = item.toTrackQuery(),
                                    videoId = item.videoId,
                                    fromStart = true,
                                )
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                if (activePid != null && activePid != SourceModules.YouTubeId && trimmed.isNotBlank()) {
                    Text(
                        stringResource(R.string.pc_provider_search_direct, trimmed, modules.nameOf(activePid)),
                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(MenuRowSurface).clickable {
                                keyboard?.hide()
                                service.providerSwitch.forceWithQuery(activePid, parseManualTrackQuery(trimmed))
                            }.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderMatchRow(
    candidate: ProviderMatchCandidate,
    top: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (top) Color.White.copy(alpha = 0.16f) else MenuRowSurface)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = RemoteFocus,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (!candidate.artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = candidate.artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.10f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = InfoMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.title,
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = buildList {
                if (candidate.artists.isNotEmpty()) add(candidate.artists.joinToString(", "))
                else candidate.album?.takeIf { it.isNotBlank() }?.let { add(it) }
            }.joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    color = InfoMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        candidate.durationMs?.takeIf { it > 0L }?.let { ms ->
            Spacer(Modifier.width(8.dp))
            Text(
                text = makeTimeString(ms),
                color = InfoMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ProviderSearchSwitchStatus(state: ProviderSwitchState, nameOf: (String) -> String) {
    AnimatedVisibility(
        visible = state !is ProviderSwitchState.Idle,
        enter = fadeIn(tween(200)) + expandVertically(tween(260)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(220)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MenuRowSurface)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            when (state) {
                is ProviderSwitchState.Working -> {
                    Text(stringResource(R.string.pc_force_fetching, nameOf(state.providerId)), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.pc_force_try_of, state.attempt, state.of), color = InfoMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    val progress by animateFloatAsState(state.attempt / state.of.toFloat(), label = "providerSearchProgress")
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(Color.White))
                    }
                }
                is ProviderSwitchState.Failed -> {
                    Text(stringResource(R.string.pc_force_unavailable), color = Color(0xFFFF7A7A), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.pc_force_failed, nameOf(state.providerId), ProviderSwitch.SearchMaxTries),
                        color = InfoMuted,
                        fontSize = 12.sp,
                    )
                }
                is ProviderSwitchState.Done -> {
                    Text(stringResource(R.string.pc_force_now_playing, nameOf(state.providerId)), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                ProviderSwitchState.Idle -> Unit
            }
        }
    }
}

private suspend fun searchForProvider(providerId: String, query: String): List<ProviderMatchCandidate> {
    // 1. Direct provider search for any installed ServiceIntegrationModule (Spotify, Apple Music, Navidrome, etc.)
    if (ServiceIntegrationBackend.isInstalled(providerId)) {
        val result = ServiceIntegrationBackend.search(providerId, query, limit = 20)
        if (result.tracks.isNotEmpty()) {
            return result.tracks.mapIndexed { idx, t ->
                ProviderMatchCandidate(
                    id = t.id ?: "${t.title}|${t.artist}|$idx",
                    title = t.title,
                    artists = splitArtistNames(t.artist),
                    album = t.album,
                    durationMs = t.durationMs,
                    artworkUrl = t.artworkUrl,
                    isrc = t.isrc,
                )
            }
        }
    }

    // 2. YouTube Music search (also used as canonical track picker for SourceModules without their own search catalog)
    if (CatalogBackend.isAvailable.value) {
        val songs = CatalogBackend.search(query, SearchFilter.FILTER_SONG)
            .getOrNull()
            ?.items
            ?.filterIsInstance<SongItem>()
            .orEmpty()
        if (songs.isNotEmpty()) {
            return songs.take(20).map { s ->
                ProviderMatchCandidate(
                    id = s.id,
                    title = s.title,
                    artists = s.artists.map { it.name },
                    album = s.album?.name,
                    durationMs = s.duration?.takeIf { it > 0 }?.times(1000L),
                    artworkUrl = s.thumbnail,
                    videoId = s.id,
                )
            }
        }
    }

    // 3. Fallback: if another ServiceIntegrationModule is signed in, offer its canonical search results so the user can pick clean metadata
    val fallbackMod = ServiceIntegrationBackend.all().firstOrNull { ServiceIntegrationBackend.isSignedIn(it.serviceId) }
    if (fallbackMod != null && fallbackMod.serviceId != providerId) {
        val result = ServiceIntegrationBackend.search(fallbackMod.serviceId, query, limit = 15)
        return result.tracks.mapIndexed { idx, t ->
            ProviderMatchCandidate(
                id = t.id ?: "${t.title}|${t.artist}|$idx",
                title = t.title,
                artists = splitArtistNames(t.artist),
                album = t.album,
                durationMs = t.durationMs,
                artworkUrl = t.artworkUrl,
                isrc = t.isrc,
            )
        }
    }

    return emptyList()
}

private fun splitArtistNames(raw: String): List<String> =
    raw.split(",", "&", "feat.", "ft.")
        .map { it.trim() }
        .filter { it.isNotEmpty() }

private val FileExtRegex = Regex("\\.(mp3|flac|m4a|aac|ogg|opus|wav|aiff|alac|wma)$", RegexOption.IGNORE_CASE)
private val LeadingTrackNumRegex = Regex("^\\d{1,3}\\s*[.\\-_)]\\s*")
private val BracketNoiseRegex = Regex("\\[(?:320\\s*kbps|256\\s*kbps|128\\s*kbps|flac|hi-?res|lossless|web|cd|mp3)[^\\]]*]", RegexOption.IGNORE_CASE)

private fun cleanInitialSearchQuery(song: MediaMetadata): String {
    val cleanTitle = song.title
        .replace(FileExtRegex, "")
        .replace(LeadingTrackNumRegex, "")
        .replace(BracketNoiseRegex, "")
        .replace('_', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()
    val artist = song.artists
        .map { it.name.trim() }
        .filter { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) && !it.equals("unknown artist", ignoreCase = true) }
        .firstOrNull()
    return when {
        cleanTitle.isNotBlank() && !artist.isNullOrBlank() && !cleanTitle.contains(artist, ignoreCase = true) ->
            "$cleanTitle $artist"
        cleanTitle.isNotBlank() -> cleanTitle
        else -> artist.orEmpty()
    }
}

private fun parseManualTrackQuery(raw: String): TrackQuery {
    val trimmed = raw.trim()
    val sep = listOf(" - ", " \u2013 ", " \u2014 ").firstOrNull { trimmed.contains(it) }
    return if (sep != null) {
        val parts = trimmed.split(sep, limit = 2)
        TrackQuery(
            title = parts[1].trim().ifBlank { trimmed },
            artists = listOfNotNull(parts[0].trim().takeIf { it.isNotBlank() }),
        )
    } else {
        TrackQuery(title = trimmed, artists = emptyList())
    }
}
