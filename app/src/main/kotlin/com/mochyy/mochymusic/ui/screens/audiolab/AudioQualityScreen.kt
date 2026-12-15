// settings > audio quality: the streaming switches, the streaming and download orders, and each provider's quality in a sheet

package com.mochyy.mochymusic.ui.screens.audiolab

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.FastStartUpgradeKey
import com.mochyy.mochymusic.constants.ProviderWaitDefaultSeconds
import com.mochyy.mochymusic.constants.ProviderWaitKey
import com.mochyy.mochymusic.constants.ProviderWaitMaxSeconds
import com.mochyy.mochymusic.constants.ProviderWaitMinSeconds
import com.mochyy.mochymusic.ui.component.DefaultPlayerSeekBarSlider
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.screens.settings.ValueTitle
import kotlin.math.roundToInt
import com.mochyy.mochymusic.constants.StudioForVideosKey
import com.mochyy.mochymusic.module.ServiceIds
import com.mochyy.mochymusic.module.monochrome.MonochromeModule
import com.mochyy.mochymusic.modules.SourceModules
import com.mochyy.mochymusic.modules.graph.QualityView
import com.mochyy.mochymusic.modules.graph.Slot
import com.mochyy.mochymusic.modules.graph.StackRow
import com.mochyy.mochymusic.ui.component.HapticCue
import com.mochyy.mochymusic.ui.component.LocalMochyHaptics
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.component.SubSettingsSearchBar
import com.mochyy.mochymusic.ui.component.rememberLogoPainter
import com.mochyy.mochymusic.ui.screens.settings.SettingsSection
import com.mochyy.mochymusic.ui.screens.settings.matching
import com.mochyy.mochymusic.ui.screens.settings.modules.moduleRoute
import com.mochyy.mochymusic.ui.screens.settings.switchItem
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.AppManagerViewModel
import com.mochyy.mochymusic.viewmodels.ModulesViewModel

private val PlusButtonBg = Color(0xFF232327)

@Composable
fun AudioQualityScreen(
    navController: NavController,
    modules: ModulesViewModel = hiltViewModel(),
    appManager: AppManagerViewModel = hiltViewModel(),
) {
    var query by remember { mutableStateOf("") }
    val (studioOnly, setStudioOnly) = rememberPreference(StudioForVideosKey, defaultValue = false)
    val (fastStartUpgrade, setFastStartUpgrade) = rememberPreference(FastStartUpgradeKey, defaultValue = true)
    val (providerWait, setProviderWait) = rememberPreference(ProviderWaitKey, defaultValue = ProviderWaitDefaultSeconds)

    val entries by modules.entries.collectAsState()
    val youTubeOn by modules.youTubeEnabled.collectAsState()
    val slots by appManager.slots.collectAsState()
    val overlay = LocalZoomOutOverlayState.current
    val haptics = LocalMochyHaptics.current
    val context = LocalContext.current
    val metered = remember {
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.isActiveNetworkMetered == true
    }

    val streamSlot = slots[Slot.Stream]
    val downloadSlot = slots[Slot.Download]
    val streamRows = remember(streamSlot) { streamSlot?.rows.orEmpty().filterNot { it.paused } }
    val downloadRows = remember(downloadSlot) { downloadSlot?.rows.orEmpty().filterNot { it.paused } }

    val openModule = { id: String -> navController.navigate(moduleRoute(id)) }

    val openQualityPicker = { slot: Slot, row: StackRow ->
        val view = slots[slot]?.qualities?.get(row.id)
        overlay.showProviderQualitySheet(
            row = row,
            slot = slot,
            qualityView = view,
            metered = metered,
            onPick = { optionId ->
                if (row.id == SourceModules.YouTubeId && !youTubeOn) {
                    modules.setEnabled(SourceModules.YouTubeId, true)
                }
                appManager.pickQuality(slot, row.id, optionId)
            },
            onOpenModule = openModule,
        )
    }

    val openAddPicker = { slot: Slot ->
        val candidates = buildAddableProviders(
            slotRows = slots[slot]?.rows.orEmpty(),
            entries = entries,
            youTubeOn = youTubeOn,
            signInHint = context.getString(R.string.aq_status_sign_in),
            offHint = context.getString(R.string.aq_status_off_tap),
        )
        overlay.showAddProviderSheet(
            slot = slot,
            candidates = candidates,
            onAdd = { item ->
                if (item.needsEnable) modules.setEnabled(item.id, true)
                appManager.setPaused(slot, item.id, false)
            },
            onBrowseModules = { navController.navigate("modules") },
        )
    }

    val streamingOptionItems = listOf(
        switchItem(
            key = "Use only studio version",
            title = stringResource(R.string.aq_studio_only),
            icon = painterResource(R.drawable.music_note),
            checked = studioOnly,
            onCheckedChange = setStudioOnly,
        ),
        switchItem(
            key = "Play low quality first to replace loading lossless file",
            title = stringResource(R.string.aq_fast_start_upgrade),
            icon = painterResource(R.drawable.speed),
            checked = fastStartUpgrade,
            onCheckedChange = setFastStartUpgrade,
        ),
        // a slow provider like Monochrome's quick check can be given longer before mochy moves on, up to a minute
        SettingsItem(
            title = { ValueTitle(stringResource(R.string.aq_provider_wait), stringResource(R.string.settings_seconds_short, providerWait)) },
            highlightKey = "Provider wait",
            searchText = stringResource(R.string.aq_provider_wait),
            description = {
                DefaultPlayerSeekBarSlider(
                    value = providerWait.toFloat(),
                    onValueChange = { setProviderWait(it.roundToInt().coerceIn(ProviderWaitMinSeconds, ProviderWaitMaxSeconds)) },
                    valueRange = ProviderWaitMinSeconds.toFloat()..ProviderWaitMaxSeconds.toFloat(),
                    steps = (ProviderWaitMaxSeconds - ProviderWaitMinSeconds) / 5 - 1,
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.timer),
            iconShape = CircleShape,
        ),
    ).matching(query)

    val streamTitle = stringResource(R.string.aq_streaming_order)
    val streamSub = stringResource(R.string.aq_streaming_order_sub)
    val downloadTitle = stringResource(R.string.aq_download_order)
    val downloadSub = stringResource(R.string.aq_download_order_sub)

    val showStreamOrder = query.isBlank() ||
        streamTitle.contains(query, ignoreCase = true) ||
        streamSub.contains(query, ignoreCase = true) ||
        streamRows.any { it.name.contains(query, ignoreCase = true) }

    val showDownloadOrder = query.isBlank() ||
        downloadTitle.contains(query, ignoreCase = true) ||
        downloadSub.contains(query, ignoreCase = true) ||
        downloadRows.any { it.name.contains(query, ignoreCase = true) }

    SubSettingsScaffold(
        title = stringResource(R.string.aq_page_title),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        SettingsSection(
            title = stringResource(R.string.aq_section_streaming_options),
            items = streamingOptionItems,
        )

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 680.dp && showStreamOrder && showDownloadOrder
            if (sideBySide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    ProviderOrderSection(
                        title = streamTitle,
                        subtitle = streamSub,
                        slot = Slot.Stream,
                        rows = streamRows,
                        qualities = streamSlot?.qualities.orEmpty(),
                        metered = metered,
                        onAddClick = {
                            haptics.play(HapticCue.TAP)
                            openAddPicker(Slot.Stream)
                        },
                        onReorder = { ids -> appManager.reorder(Slot.Stream, ids) },
                        onDelete = { row -> appManager.setPaused(Slot.Stream, row.id, true) },
                        onOpenQuality = { row -> openQualityPicker(Slot.Stream, row) },
                        modifier = Modifier.weight(1f),
                    )
                    ProviderOrderSection(
                        title = downloadTitle,
                        subtitle = downloadSub,
                        slot = Slot.Download,
                        rows = downloadRows,
                        qualities = downloadSlot?.qualities.orEmpty(),
                        metered = metered,
                        onAddClick = {
                            haptics.play(HapticCue.TAP)
                            openAddPicker(Slot.Download)
                        },
                        onReorder = { ids -> appManager.reorder(Slot.Download, ids) },
                        onDelete = { row -> appManager.setPaused(Slot.Download, row.id, true) },
                        onOpenQuality = { row -> openQualityPicker(Slot.Download, row) },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    if (showStreamOrder) {
                        ProviderOrderSection(
                            title = streamTitle,
                            subtitle = streamSub,
                            slot = Slot.Stream,
                            rows = streamRows,
                            qualities = streamSlot?.qualities.orEmpty(),
                            metered = metered,
                            onAddClick = {
                                haptics.play(HapticCue.TAP)
                                openAddPicker(Slot.Stream)
                            },
                            onReorder = { ids -> appManager.reorder(Slot.Stream, ids) },
                            onDelete = { row -> appManager.setPaused(Slot.Stream, row.id, true) },
                            onOpenQuality = { row -> openQualityPicker(Slot.Stream, row) },
                        )
                        Spacer(Modifier.height(24.dp))
                    }
                    if (showDownloadOrder) {
                        ProviderOrderSection(
                            title = downloadTitle,
                            subtitle = downloadSub,
                            slot = Slot.Download,
                            rows = downloadRows,
                            qualities = downloadSlot?.qualities.orEmpty(),
                            metered = metered,
                            onAddClick = {
                                haptics.play(HapticCue.TAP)
                                openAddPicker(Slot.Download)
                            },
                            onReorder = { ids -> appManager.reorder(Slot.Download, ids) },
                            onDelete = { row -> appManager.setPaused(Slot.Download, row.id, true) },
                            onOpenQuality = { row -> openQualityPicker(Slot.Download, row) },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun ProviderOrderSection(
    title: String,
    subtitle: String,
    slot: Slot,
    rows: List<StackRow>,
    qualities: Map<String, QualityView>,
    metered: Boolean,
    onAddClick: () -> Unit,
    onReorder: (List<String>) -> Unit,
    onDelete: (StackRow) -> Unit,
    onOpenQuality: (StackRow) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 2.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MutedText,
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(PlusButtonBg)
                    .clickable(onClick = onAddClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.add),
                    contentDescription = stringResource(R.string.aq_add_provider),
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        ProviderOrderBoard(
            slot = slot,
            rows = rows,
            qualities = qualities,
            metered = metered,
            onReorder = onReorder,
            onDelete = onDelete,
            onOpenQuality = onOpenQuality,
            onEmptyClick = onAddClick,
        )
    }
}

internal fun providerLogo(id: String): Int? = when (id) {
    ServiceIds.APPLE_MUSIC -> R.drawable.provider_apple_music
    ServiceIds.NAVIDROME -> R.drawable.provider_navidrome
    MonochromeModule.Id -> R.drawable.provider_monochrome
    SourceModules.YouTubeId -> R.drawable.provider_youtube_music
    else -> null
}

// a provider with no logo of its own (jiosaavn, a module from a link) shows its first letter instead of a blank tile
@Composable
internal fun ProviderLogo(logo: Int?, size: Int, name: String? = null) {
    Box(
        modifier = Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.26f).dp)).background(Color(0xFFD9D9D9)),
        contentAlignment = Alignment.Center,
    ) {
        if (logo != null) {
            Image(
                rememberLogoPainter(logo),
                null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size.dp),
            )
        } else if (name != null) {
            Text(
                name.take(1).uppercase(),
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (size * 0.44f).sp,
                color = Color.Black.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
internal fun QualityRow(title: String, description: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Color(0xFF2A2A2E) else Color(0xFF111113), tween(200), label = "row")
    val alpha by animateFloatAsState(if (enabled) 1f else 0.35f, tween(250), label = "enabled")
    val check by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "check")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
            Text(description, fontFamily = InterFontFamily, fontSize = 11.sp, lineHeight = 14.sp, color = LabColors.Secondary)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = check; scaleY = check; this.alpha = check },
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.check), null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}
