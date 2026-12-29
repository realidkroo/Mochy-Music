// TvPlayerMenus.kt

package com.mochyy.mochymusic.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioNormalizationKey
import com.mochyy.mochymusic.constants.AudioQuality
import com.mochyy.mochymusic.constants.AudioQualityKey
import com.mochyy.mochymusic.constants.PlayVideoBackgroundKey
import com.mochyy.mochymusic.constants.PlayerStyle
import com.mochyy.mochymusic.constants.PlayerStyleKey
import com.mochyy.mochymusic.constants.PreferredLyricsProvider
import com.mochyy.mochymusic.constants.PreferredLyricsProviderKey
import com.mochyy.mochymusic.constants.SkipSilenceKey
import com.mochyy.mochymusic.constants.StudioForVideosKey
import com.mochyy.mochymusic.constants.TvFlagshipSquareKey
import com.mochyy.mochymusic.constants.VideoModeReturnStyleKey
import com.mochyy.mochymusic.constants.VideoModeWholeVideoKey
import com.mochyy.mochymusic.constants.VideoQuality
import com.mochyy.mochymusic.constants.VideoQualityKey
import com.mochyy.mochymusic.di.AudioLabEntryPoint
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.abs

internal enum class TvPlayerMenuKind { Settings, VisualMode, VideoQuality }

private enum class TvPlayerMenuPage { RootSettings, AudioQuality, VideoQuality, PlaybackSpeed, LyricsProvider, VisualMode }

// Mochy-styled dark glass player overlay for Settings, Visual mode, and Video quality
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvPlayerMenuOverlay(
    kind: TvPlayerMenuKind,
    onOpenRoute: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val startPage = remember(kind) {
        when (kind) {
            TvPlayerMenuKind.Settings -> TvPlayerMenuPage.RootSettings
            TvPlayerMenuKind.VisualMode -> TvPlayerMenuPage.VisualMode
            TvPlayerMenuKind.VideoQuality -> TvPlayerMenuPage.VideoQuality
        }
    }
    var page by remember(kind) { mutableStateOf(startPage) }
    val canGoUp = kind == TvPlayerMenuKind.Settings && page != TvPlayerMenuPage.RootSettings

    BackHandler {
        if (canGoUp) page = TvPlayerMenuPage.RootSettings else onDismiss()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.28f),
                    0.55f to Color.Black.copy(alpha = 0.62f),
                    1f to Color.Black.copy(alpha = 0.86f),
                ),
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            Modifier
                .padding(top = 24.dp, bottom = 24.dp, end = 28.dp)
                .width(404.dp)
                .fillMaxHeight()
                .tvPopIn()
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xF5191922),
                        0.45f to Color(0xF7111117),
                        1f to Color(0xFC0A0A0E),
                    ),
                )
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f)),
                    ),
                    RoundedCornerShape(28.dp),
                )
                .focusGroup(),
        ) {
            // soft ambient top glow matching Mochy player surfaces
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.08f), Color.Transparent),
                        ),
                    ),
            )

            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    val forward = targetState != TvPlayerMenuPage.RootSettings
                    (fadeIn(tween(180)) + slideInHorizontally(tween(220, easing = TvEase)) { if (forward) it / 8 else -it / 8 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(160)) { if (forward) -it / 8 else it / 8 })
                },
                label = "tvPlayerMenuPage",
            ) { current ->
                when (current) {
                    TvPlayerMenuPage.RootSettings -> TvPlayerRootSettingsPage(
                        onNavigate = { page = it },
                        onOpenAudioLab = {
                            onDismiss()
                            onOpenRoute("${TvRoutes.Settings}?section=audio_lab")
                        },
                    )
                    TvPlayerMenuPage.AudioQuality -> TvPlayerAudioQualityPage(
                        onBack = { if (canGoUp) page = TvPlayerMenuPage.RootSettings else onDismiss() },
                    )
                    TvPlayerMenuPage.VideoQuality -> TvPlayerVideoQualityPage(
                        onBack = { if (canGoUp) page = TvPlayerMenuPage.RootSettings else onDismiss() },
                    )
                    TvPlayerMenuPage.PlaybackSpeed -> TvPlayerSpeedPage(
                        onBack = { if (canGoUp) page = TvPlayerMenuPage.RootSettings else onDismiss() },
                    )
                    TvPlayerMenuPage.LyricsProvider -> TvPlayerLyricsProviderPage(
                        onBack = { if (canGoUp) page = TvPlayerMenuPage.RootSettings else onDismiss() },
                    )
                    TvPlayerMenuPage.VisualMode -> TvPlayerVisualModePage(
                        onBack = { if (canGoUp) page = TvPlayerMenuPage.RootSettings else onDismiss() },
                    )
                }
            }
        }
    }
}

@Composable
private fun TvPlayerRootSettingsPage(
    onNavigate: (TvPlayerMenuPage) -> Unit,
    onOpenAudioLab: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, AudioLabEntryPoint::class.java).audioLabStore()
    }
    val playback by store.playback.collectAsState()
    val eq by store.eq.collectAsState()
    val audioQuality by rememberEnumPreference(AudioQualityKey, AudioQuality.AUTO)
    val videoQuality by rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val lyricsProvider by rememberEnumPreference(PreferredLyricsProviderKey, PreferredLyricsProvider.LRCLIB)
    val style by rememberEnumPreference(PlayerStyleKey, PlayerStyle.FLAGSHIP)
    val square by rememberPreference(TvFlagshipSquareKey, false)
    var videoBg by rememberPreference(PlayVideoBackgroundKey, false)
    var skipSilence by rememberPreference(SkipSilenceKey, false)
    var audioNorm by rememberPreference(AudioNormalizationKey, true)
    var studioForVideos by rememberPreference(StudioForVideosKey, false)

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    val visualLabel = if (style == PlayerStyle.FLAGSHIP && square) {
        stringResource(R.string.tv_flagship_square)
    } else {
        stringResource(style.selectorNameRes)
    }

    TvMenuScaffold(
        title = stringResource(R.string.tv_player_settings),
        subtitle = stringResource(R.string.tv_player_settings_sub),
    ) {
        item("audio_q") {
            TvMenuNavRow(
                icon = R.drawable.music_note,
                title = stringResource(R.string.tv_audio_quality),
                value = tvAudioQualityLabel(audioQuality),
                onClick = { onNavigate(TvPlayerMenuPage.AudioQuality) },
                modifier = Modifier.focusRequester(firstFocus),
            )
        }
        item("video_q") {
            TvMenuNavRow(
                icon = R.drawable.tune,
                title = stringResource(R.string.tv_video_quality),
                value = tvVideoQualityLabel(videoQuality),
                onClick = { onNavigate(TvPlayerMenuPage.VideoQuality) },
            )
        }
        item("speed") {
            TvMenuNavRow(
                icon = R.drawable.speed,
                title = stringResource(R.string.tv_playback_speed),
                value = "%.2fx".format(playback.speed),
                onClick = { onNavigate(TvPlayerMenuPage.PlaybackSpeed) },
            )
        }
        item("lyrics_prov") {
            TvMenuNavRow(
                icon = R.drawable.lyrics,
                title = stringResource(R.string.tv_lyrics_provider),
                value = tvLyricsProviderLabel(lyricsProvider),
                onClick = { onNavigate(TvPlayerMenuPage.LyricsProvider) },
            )
        }
        item("visual_mode") {
            TvMenuNavRow(
                icon = R.drawable.palette,
                title = stringResource(R.string.tv_visual_mode),
                value = visualLabel,
                onClick = { onNavigate(TvPlayerMenuPage.VisualMode) },
            )
        }
        item("audio_lab") {
            TvMenuNavRow(
                icon = R.drawable.graphic_eq,
                title = stringResource(R.string.tv_open_audio_lab),
                value = if (eq.enabled) stringResource(R.string.tv_on) else stringResource(R.string.tv_off),
                onClick = onOpenAudioLab,
            )
        }
        item("video_bg") {
            TvMenuToggleRow(
                title = stringResource(R.string.tv_video_background),
                checked = videoBg,
                onCheckedChange = { videoBg = it },
            )
        }
        item("skip_silence") {
            TvMenuToggleRow(
                title = stringResource(R.string.tv_skip_silence),
                checked = skipSilence,
                onCheckedChange = { skipSilence = it },
            )
        }
        item("audio_norm") {
            TvMenuToggleRow(
                title = stringResource(R.string.tv_normalization),
                checked = audioNorm,
                onCheckedChange = { audioNorm = it },
            )
        }
        item("studio_vid") {
            TvMenuToggleRow(
                title = stringResource(R.string.tv_studio_for_videos),
                checked = studioForVideos,
                onCheckedChange = { studioForVideos = it },
            )
        }
    }
}

@Composable
private fun TvPlayerVisualModePage(onBack: () -> Unit) {
    var style by rememberEnumPreference(PlayerStyleKey, PlayerStyle.FLAGSHIP)
    var square by rememberPreference(TvFlagshipSquareKey, false)
    var videoReturn by rememberPreference(VideoModeReturnStyleKey, "")
    var videoBg by rememberPreference(PlayVideoBackgroundKey, false)
    var wholeVideo by rememberPreference(VideoModeWholeVideoKey, false)
    val squareLabel = stringResource(R.string.tv_flagship_square)
    val styleLabels = PlayerStyle.entries.associateWith { stringResource(it.selectorNameRes) }
    val options = remember(squareLabel, styleLabels) {
        PlayerStyle.entries.filter { it.availableOnTv }.flatMap { option ->
            if (option == PlayerStyle.FLAGSHIP) {
                listOf(
                    Triple(option, false, styleLabels.getValue(option)),
                    Triple(option, true, squareLabel),
                )
            } else {
                listOf(Triple(option, false, styleLabels.getValue(option)))
            }
        }
    }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    TvMenuScaffold(
        title = stringResource(R.string.tv_visual_mode),
        subtitle = stringResource(R.string.tv_visual_mode_sub),
    ) {
        itemsIndexed(options, key = { _, (st, sq, _) -> "${st.name}_$sq" }) { index, (st, sq, label) ->
            val selected = st == style && (st != PlayerStyle.FLAGSHIP || sq == square)
            TvMenuChoiceRow(
                label = label,
                selected = selected,
                onClick = {
                    if (st == PlayerStyle.VIDEO && style != PlayerStyle.VIDEO) videoReturn = style.name
                    if (st == PlayerStyle.FLAGSHIP) square = sq
                    style = st
                    onBack()
                },
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
        item("vid_bg") {
            Spacer(Modifier.height(6.dp))
            TvMenuToggleRow(
                title = stringResource(R.string.tv_video_background),
                checked = videoBg,
                onCheckedChange = { videoBg = it },
            )
        }
        item("whole_vid") {
            TvMenuToggleRow(
                title = stringResource(R.string.tv_whole_video_mode),
                checked = wholeVideo,
                onCheckedChange = { wholeVideo = it },
            )
        }
    }
}

@Composable
private fun TvPlayerVideoQualityPage(onBack: () -> Unit) {
    var quality by rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    val options = remember {
        listOf(
            VideoQuality.AUTO,
            VideoQuality.Q2160,
            VideoQuality.Q1440,
            VideoQuality.Q1080,
            VideoQuality.Q720,
            VideoQuality.Q480,
            VideoQuality.Q360,
        )
    }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    TvMenuScaffold(
        title = stringResource(R.string.tv_video_quality),
        subtitle = stringResource(R.string.tv_video_quality_sub),
    ) {
        itemsIndexed(options, key = { _, q -> q.name }) { index, option ->
            TvMenuChoiceRow(
                label = tvVideoQualityLabel(option),
                selected = option == quality,
                onClick = {
                    quality = option
                    onBack()
                },
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
    }
}

@Composable
private fun TvPlayerAudioQualityPage(onBack: () -> Unit) {
    var quality by rememberEnumPreference(AudioQualityKey, AudioQuality.AUTO)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    TvMenuScaffold(
        title = stringResource(R.string.tv_audio_quality),
        subtitle = "Streaming audio tier for this TV",
    ) {
        itemsIndexed(AudioQuality.entries, key = { _, q -> q.name }) { index, option ->
            TvMenuChoiceRow(
                label = tvAudioQualityLabel(option),
                selected = option == quality,
                onClick = {
                    quality = option
                    onBack()
                },
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
    }
}

@Composable
private fun TvPlayerSpeedPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, AudioLabEntryPoint::class.java).audioLabStore()
    }
    val playback by store.playback.collectAsState()
    val speeds = remember { listOf(0.5f, 0.75f, 0.9f, 1.0f, 1.1f, 1.25f, 1.5f, 1.75f, 2.0f) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    TvMenuScaffold(
        title = stringResource(R.string.tv_playback_speed),
        subtitle = "Current: %.2fx".format(playback.speed),
    ) {
        itemsIndexed(speeds, key = { _, s -> s.toString() }) { index, spd ->
            TvMenuChoiceRow(
                label = if (spd == 1.0f) "1.00x (Normal)" else "%.2fx".format(spd),
                selected = abs(playback.speed - spd) < 0.02f,
                onClick = {
                    store.updatePlayback { it.copy(speed = spd) }
                    onBack()
                },
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
        item("preserve") {
            Spacer(Modifier.height(6.dp))
            TvMenuToggleRow(
                title = stringResource(R.string.tv_preserve_pitch),
                checked = playback.preservePitch,
                onCheckedChange = { preserve -> store.updatePlayback { it.copy(preservePitch = preserve) } },
            )
        }
    }
}

@Composable
private fun TvPlayerLyricsProviderPage(onBack: () -> Unit) {
    var provider by rememberEnumPreference(PreferredLyricsProviderKey, PreferredLyricsProvider.LRCLIB)
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    TvMenuScaffold(
        title = stringResource(R.string.tv_lyrics_provider),
        subtitle = "Preferred source for synced lyrics",
    ) {
        itemsIndexed(PreferredLyricsProvider.entries, key = { _, p -> p.name }) { index, option ->
            TvMenuChoiceRow(
                label = tvLyricsProviderLabel(option),
                selected = option == provider,
                onClick = {
                    provider = option
                    onBack()
                },
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
    }
}

// ---- Mochy glass menu primitives ----

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvMenuScaffold(
    title: String,
    subtitle: String,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 22.dp)) {
        Text(
            title,
            style = TvText.Hero.copy(fontSize = 23.sp, lineHeight = 27.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            subtitle,
            style = TvText.Sub.copy(fontSize = 12.sp, color = Color(0xFFA0A0AC)),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides TvColumnPivot) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun TvMenuNavRow(
    icon: Int,
    title: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg by animateColorAsState(
        if (focused) Color.White else Color.White.copy(alpha = 0.065f),
        tween(160),
        label = "menuNavBg",
    )
    Row(
        modifier
            .fillMaxWidth()
            .tvClickable(
                shape = RoundedCornerShape(18.dp),
                look = TvFocusLook.Invert,
                focusedScale = 1.025f,
                interactionSource = interaction,
                onClick = onClick,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(
                1.dp,
                if (focused) Color.White else Color.White.copy(alpha = 0.09f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (focused) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = if (focused) Color.Black else Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = TvText.Item.copy(
                fontSize = 13.5.sp,
                color = if (focused) Color.Black else Color.White,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(CircleShape)
                .background(if (focused) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.11f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                value,
                style = TvText.Sub.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (focused) Color.Black else Color(0xFFE6E6EC),
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TvMenuChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg by animateColorAsState(
        when {
            focused -> Color.White
            selected -> Color.White.copy(alpha = 0.16f)
            else -> Color.White.copy(alpha = 0.055f)
        },
        tween(160),
        label = "menuChoiceBg",
    )
    Row(
        modifier
            .fillMaxWidth()
            .tvClickable(
                shape = RoundedCornerShape(18.dp),
                look = TvFocusLook.Invert,
                focusedScale = 1.025f,
                interactionSource = interaction,
                onClick = onClick,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(
                1.dp,
                when {
                    focused -> Color.White
                    selected -> Color.White.copy(alpha = 0.38f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = TvText.Item.copy(
                fontSize = 14.sp,
                fontWeight = if (selected || focused) FontWeight.SemiBold else FontWeight.Medium,
                color = if (focused) Color.Black else Color.White,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                painterResource(R.drawable.check),
                contentDescription = null,
                tint = if (focused) Color.Black else Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun TvMenuToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val trackColor by animateColorAsState(
        when {
            checked && focused -> Color.Black
            checked -> Color.White
            focused -> Color.Black.copy(alpha = 0.22f)
            else -> Color.White.copy(alpha = 0.16f)
        },
        tween(160),
        label = "menuSwTrack",
    )
    val thumbColor by animateColorAsState(
        when {
            checked && focused -> Color.White
            checked -> Color.Black
            else -> Color.White
        },
        tween(160),
        label = "menuSwThumb",
    )
    val thumbOffset by animateDpAsState(if (checked) 16.dp else 2.dp, tween(160), label = "menuSwOff")

    Row(
        modifier
            .fillMaxWidth()
            .tvClickable(
                shape = RoundedCornerShape(18.dp),
                look = TvFocusLook.Invert,
                focusedScale = 1.025f,
                interactionSource = interaction,
            ) { onCheckedChange(!checked) }
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.055f))
            .border(
                1.dp,
                if (focused) Color.White else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = TvText.Item.copy(
                fontSize = 13.5.sp,
                color = if (focused) Color.Black else Color.White,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(width = 36.dp, height = 22.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}
