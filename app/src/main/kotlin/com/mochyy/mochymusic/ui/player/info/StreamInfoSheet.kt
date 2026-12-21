// StreamInfoSheet.kt

package com.mochyy.mochymusic.ui.player.info

import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import com.mochyy.mochymusic.playback.NextPreload
import com.mochyy.mochymusic.playback.Fetch
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.SignalPathKey
import com.mochyy.mochymusic.models.MediaMetadata
import com.mochyy.mochymusic.playback.MusicService
import com.mochyy.mochymusic.playback.PlayingFrom
import com.mochyy.mochymusic.ui.player.info.analysis.AudioAnalysisBanner
import com.mochyy.mochymusic.ui.player.info.analysis.AudioAnalysisSheet
import com.mochyy.mochymusic.ui.player.menu.LocalMenuSheetStack
import com.mochyy.mochymusic.ui.player.menu.MenuSheetSurface
import com.mochyy.mochymusic.ui.player.menu.SongHeader
import com.mochyy.mochymusic.ui.player.menu.rememberMenuSheetStack
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import androidx.compose.foundation.layout.padding

/** "stream info": where the playing song comes from, and its whole road to the speaker */
@Composable
fun StreamInfoSheet(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val service = playerConnection.service
    val metadata by playerConnection.mediaMetadata.collectAsState()
    val song = metadata ?: return
    var showForce by remember { mutableStateOf(false) }
    var showProviderSearch by remember { mutableStateOf(false) }
    // pinned when the banner is tapped, so skipping ahead doesn't swap the song under a read halfway through
    var analysing by remember { mutableStateOf<Triple<MediaItem, MediaMetadata, String?>?>(null) }
    val stack = LocalMenuSheetStack.current ?: rememberMenuSheetStack()

    val from by remember(song.id) { service.playingFrom.map { it[song.id] }.distinctUntilChanged() }.collectAsState(initial = null)
    val stats = rememberStatsInput(service, song.id, song.duration * 1000L)
    val pass = rememberPassFacts(service)
    val levels by service.audioPass.levels.collectAsState()
    val nextPreload by service.preloader.next.collectAsState()
    val (signalPathOn) = rememberPreference(SignalPathKey, defaultValue = true)
    // larping, the nerds get the level's gear story instead
    val larp = com.mochyy.mochymusic.ui.player.rememberLarpMode()
    val context = LocalContext.current
    val cards = if (larp != null) com.mochyy.mochymusic.ui.player.larpStatCards(larp) else remember(stats) { stats?.let { buildStatCards(context, it) }.orEmpty() }
    // with a usb dac, or anything audio pass took exclusively, the cards become the signal path
    val signalPath = stats?.takeIf { larp == null && signalPathOn && showsSignalPath(it, pass) }

    CompositionLocalProvider(LocalMenuSheetStack provides stack) {
        MenuSheetSurface(onDismiss = onDismiss, halfDetent = 0.72f, fullDetent = 0.94f) { _ ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = sheetHandleRoom())
                    .navigationBarsPadding(),
            ) {
                InfoColumn(modifier = Modifier.widthIn(max = 600.dp)) {
                    InfoSheetTitle(stringResource(R.string.ps_details_stream_info))
                    Spacer(Modifier.height(16.dp))
                    SongHeader(song)
                    InfoDivider()
                    InfoSectionTitle(stringResource(R.string.pc_info_provider))
                    Spacer(Modifier.height(12.dp))
                    ProviderRow(
                        service = service,
                        from = from,
                        onForce = { showForce = true },
                        onSearch = { showProviderSearch = true },
                    )
                    NerdsDivider()
                    AudioAnalysisBanner(onClick = {
                        analysing = playerConnection.player.currentMediaItem?.takeIf { it.mediaId == song.id }?.let { Triple(it, song, from?.providerId) }
                    })
                    Spacer(Modifier.height(24.dp))
                    InfoSectionTitle(stringResource(if (signalPath != null) R.string.signal_path_title else R.string.pc_info_format_about))
                    Spacer(Modifier.height(14.dp))
                    if (signalPath != null) {
                        SignalPathSection(signalPath, pass, levels)
                    } else {
                        cards.forEachIndexed { index, card ->
                            if (index > 0) CardConnector()
                            StatCardView(card)
                        }
                    }
                    nextPreload?.let { next ->
                        Spacer(Modifier.height(14.dp))
                        StatCardView(StatCard(stringResource(R.string.stream_info_preload), preloadLines(next)))
                    }
                }
            }
        }

        if (showForce) {
            ForceProviderSheet(currentProviderId = from?.providerId, onDismiss = { showForce = false })
        }

        if (showProviderSearch) {
            ProviderSearchSheet(
                song = song,
                currentProviderId = from?.providerId,
                onDismiss = { showProviderSearch = false },
            )
        }

        analysing?.let { (item, pinned, providerId) ->
            AudioAnalysisSheet(item = item, song = pinned, providerId = providerId, onDismiss = { analysing = null })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderRow(
    service: MusicService,
    from: PlayingFrom?,
    onForce: () -> Unit,
    onSearch: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val modules = service.sourceModules
    val order by modules.order.collectAsState()
    val youTubeOn by modules.youTubeEnabled.collectAsState()
    val entries by modules.entries.collectAsState()
    val hasProviders = remember(order, youTubeOn, entries) { order.any { modules.isUsable(it) } }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (from == null) {
            LoadingBar(width = 64.dp, height = 64.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                LoadingBar(width = 120.dp)
                Spacer(Modifier.height(10.dp))
                LoadingBar(width = 160.dp, height = 24.dp)
            }
            return@Row
        }
        ProviderLogo(from.providerId, from.name, 64.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            val larp = com.mochyy.mochymusic.ui.player.rememberLarpMode()
            val quality = if (larp != null) com.mochyy.mochymusic.ui.player.larpQualityText(larp) else from.quality
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = from.name,
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!quality.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = quality,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // side by side when they fit, wrapping cleanly when they don't
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                // only a module that publishes its code gets the star; others say nothing rather than a dead button
                val sourceUrl = modules.module(from.providerId)?.info?.sourceUrl
                if (sourceUrl != null) {
                    InfoPill(text = stringResource(R.string.pc_star_github), filled = false, onClick = { runCatching { uriHandler.openUri(sourceUrl) } })
                }
                // monochrome asked to be supported where people use it, so its donation page is one tap from the song
                if (from.providerId == com.mochyy.mochymusic.module.monochrome.MonochromeModule.Id) {
                    InfoPill(
                        text = stringResource(R.string.monochrome_support_open),
                        filled = false,
                        onClick = { runCatching { uriHandler.openUri(com.mochyy.mochymusic.module.monochrome.MonochromeModule.DonateUrl) } },
                    )
                }
                if (hasProviders || from.providerId != PlayingFrom.Device) {
                    InfoPill(text = stringResource(R.string.pc_info_force_change), filled = true, onClick = onForce)
                    InfoCircleIconButton(
                        iconRes = R.drawable.search_outline,
                        contentDescription = stringResource(R.string.pc_provider_search_title),
                        onClick = onSearch,
                    )
                }
            }
        }
    }
}

@Composable
internal fun StatCardView(card: StatCard) {
    // lines arrive as the decoder and track open; the card grows into them instead of jumping
    InfoCard(modifier = Modifier.animateContentSize(spring(stiffness = 500f))) {
        Text(
            text = card.title,
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
        )
        Spacer(Modifier.height(8.dp))
        card.lines.forEach { (label, value) -> StatLine(label, value) }
    }
}

// the preload card: where the next song plays from, then each module playback asks before youtube, then youtube with what it said
@Composable
private fun preloadLines(next: NextPreload): List<Pair<String, String>> {
    val using = stringResource(R.string.stream_info_preload_using)
    val ready = when (next) {
        NextPreload.Working -> return listOf(using to stringResource(R.string.stream_info_preload_working))
        NextPreload.OnPhone -> return listOf(using to stringResource(R.string.stream_info_preload_on_phone))
        NextPreload.PausedBatterySaver -> return listOf(using to stringResource(R.string.stream_info_preload_paused_saver))
        NextPreload.PausedLowBattery -> return listOf(using to stringResource(R.string.stream_info_preload_paused_battery))
        is NextPreload.Ready -> next
    }
    val lines = mutableListOf(using to (ready.using ?: stringResource(R.string.stream_info_preload_none)))
    ready.modules.forEach { (name, answer) ->
        val text = answerText(answer)
        val saved = ready.module?.takeIf { answer is SourceModules.Answer.Found }?.let { fetchText(it) }
        lines += name to listOfNotNull(text, saved).joinToString(" · ")
    }
    ready.youTube?.let { lines += "YouTube" to fetchText(it) }
    ready.whole?.let { lines += stringResource(R.string.stream_info_preload_whole) to fetchText(it) }
    return lines
}

@Composable
private fun answerText(answer: SourceModules.Answer?): String = when (answer) {
    is SourceModules.Answer.Found -> stringResource(R.string.stream_info_preload_found, answer.quality)
    SourceModules.Answer.NotFound -> stringResource(R.string.stream_info_preload_not_found)
    SourceModules.Answer.Unavailable -> stringResource(R.string.stream_info_preload_unavailable)
    SourceModules.Answer.Unplayable -> stringResource(R.string.stream_info_preload_unplayable)
    SourceModules.Answer.NoAnswer -> stringResource(R.string.stream_info_preload_no_answer)
    null -> stringResource(R.string.stream_info_preload_not_asked)
}

// its size, or why nothing was downloaded
@Composable
private fun fetchText(fetch: Fetch): String = when (fetch) {
    is Fetch.Done ->
        if (fetch.bytes > 0) stringResource(R.string.stream_info_preload_ready_size, Formatter.formatShortFileSize(LocalContext.current, fetch.bytes))
        else stringResource(R.string.stream_info_preload_saved)
    Fetch.Failed -> stringResource(R.string.stream_info_preload_failed)
    Fetch.NotNeeded -> stringResource(R.string.stream_info_preload_not_needed)
    Fetch.LookupOnly -> stringResource(R.string.stream_info_preload_lookup_only)
}
