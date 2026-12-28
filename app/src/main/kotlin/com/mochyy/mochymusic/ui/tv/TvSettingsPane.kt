// TvSettingsPane.kt

package com.mochyy.mochymusic.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.BuildConfig
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AudioQuality
import com.mochyy.mochymusic.constants.AudioQualityKey
import com.mochyy.mochymusic.constants.AutoLoadMoreKey
import com.mochyy.mochymusic.constants.AutoSkipNextOnErrorKey
import com.mochyy.mochymusic.constants.BlurQuality
import com.mochyy.mochymusic.constants.BlurQualityKey
import com.mochyy.mochymusic.constants.DynamicThemeKey
import com.mochyy.mochymusic.constants.EnableBetterLyricsKey
import com.mochyy.mochymusic.constants.EnableElementBlurAnimatorKey
import com.mochyy.mochymusic.constants.HideExplicitKey
import com.mochyy.mochymusic.constants.MaxImageCacheSizeKey
import com.mochyy.mochymusic.constants.MaxSongCacheSizeKey
import com.mochyy.mochymusic.constants.PauseListenHistoryKey
import com.mochyy.mochymusic.constants.PauseSearchHistoryKey
import com.mochyy.mochymusic.constants.PersistentShuffleAcrossQueuesKey
import com.mochyy.mochymusic.constants.PlayVideoBackgroundKey
import com.mochyy.mochymusic.constants.PreferredLyricsProvider
import com.mochyy.mochymusic.constants.PreferredLyricsProviderKey
import com.mochyy.mochymusic.constants.RememberShuffleAndRepeatKey
import com.mochyy.mochymusic.constants.ShowArtistVideoKey
import com.mochyy.mochymusic.constants.ShowAudioQualityBadgeKey
import com.mochyy.mochymusic.constants.SkipSilenceKey
import com.mochyy.mochymusic.constants.StudioForVideosKey
import com.mochyy.mochymusic.constants.VideoModeWholeVideoKey
import com.mochyy.mochymusic.constants.VideoQuality
import com.mochyy.mochymusic.constants.VideoQualityKey
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.screens.donate.showDonateSheet
import com.mochyy.mochymusic.ui.screens.update.rememberUpdateState
import com.mochyy.mochymusic.ui.screens.update.showUpdateSheet
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.rememberPreference

internal enum class TvSettingsSection(val id: String, val labelRes: Int, val iconRes: Int) {
    AudioLab("audio_lab", R.string.tv_settings_audio_lab, R.drawable.graphic_eq),
    AudioQuality("audio_quality", R.string.tv_settings_audio_quality, R.drawable.music_note),
    Playback("playback", R.string.tv_settings_playback, R.drawable.play),
    NowPlaying("now_playing", R.string.tv_settings_now_playing, R.drawable.lyrics),
    Appearance("appearance", R.string.tv_settings_appearance, R.drawable.palette),
    PrivacyStorage("privacy_storage", R.string.tv_settings_privacy_storage, R.drawable.storage),
    About("about", R.string.tv_settings_about, R.drawable.info),
}

// pure TV-native settings hub: moving up/down in the left sidebar previews each section live
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvSettingsPane(initialSection: String? = null) {
    val start = remember(initialSection) {
        TvSettingsSection.entries.firstOrNull { it.id == initialSection } ?: TvSettingsSection.AudioLab
    }
    var selected by remember { mutableStateOf(start) }
    var contentHasFocus by remember { mutableStateOf(false) }
    val sidebarFocus = remember { TvSettingsSection.entries.associateWith { FocusRequester() } }
    val contentFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { sidebarFocus[start]?.requestFocus() }
    }

    // Back from the right pane returns focus to the active sidebar row first
    BackHandler(enabled = contentHasFocus) {
        runCatching { sidebarFocus[selected]?.requestFocus() }
    }

    Row(
        Modifier
            .fillMaxSize()
            .background(TvColors.Ground)
            .padding(start = TvSpace.Start, end = TvSpace.End, top = TvSpace.Top, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Left sidebar: live-switches right pane on focus as D-pad moves up/down
        Column(
            Modifier
                .width(236.dp)
                .fillMaxHeight()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                        runCatching { contentFocus.requestFocus() }
                        true
                    } else {
                        false
                    }
                },
        ) {
            Text(stringResource(R.string.tv_settings), style = TvText.PageTitle)
            Spacer(Modifier.height(14.dp))
            CompositionLocalProvider(LocalBringIntoViewSpec provides TvColumnPivot) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(TvSettingsSection.entries, key = { it.id }) { section ->
                        val active = section == selected
                        val interaction = remember { MutableInteractionSource() }
                        val focused by interaction.collectIsFocusedAsState()
                        val bg by animateColorAsState(
                            when {
                                focused -> Color.White
                                active -> Color.White.copy(alpha = 0.13f)
                                else -> Color.Transparent
                            },
                            tween(180),
                            label = "sidebarBg",
                        )
                        val fg = when {
                            focused -> Color.Black
                            active -> Color.White
                            else -> Color(0xFFA8A8B0)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .focusRequester(sidebarFocus.getValue(section))
                                .onFocusChanged { state ->
                                    if (state.isFocused) selected = section
                                }
                                .tvClickable(
                                    shape = RoundedCornerShape(16.dp),
                                    look = TvFocusLook.Invert,
                                    focusedScale = 1.02f,
                                    interactionSource = interaction,
                                ) {
                                    selected = section
                                    runCatching { contentFocus.requestFocus() }
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(bg)
                                .then(
                                    if (active && !focused) {
                                        Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painterResource(section.iconRes),
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(section.labelRes),
                                style = TvText.Item.copy(
                                    color = fg,
                                    fontSize = 14.sp,
                                    fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Right detail pane
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF151519), Color(0xFF0E0E11)),
                    ),
                )
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f))),
                    RoundedCornerShape(26.dp),
                )
                .onFocusChanged { contentHasFocus = it.hasFocus }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft && !contentHasFocus) {
                        runCatching { sidebarFocus[selected]?.requestFocus() }
                        true
                    } else {
                        false
                    }
                },
        ) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "tvSettingsSection",
            ) { section ->
                when (section) {
                    TvSettingsSection.AudioLab -> TvAudioLabPane(firstFocus = contentFocus)
                    TvSettingsSection.AudioQuality -> TvAudioQualitySection(firstFocus = contentFocus)
                    TvSettingsSection.Playback -> TvPlaybackSection(firstFocus = contentFocus)
                    TvSettingsSection.NowPlaying -> TvNowPlayingSection(firstFocus = contentFocus)
                    TvSettingsSection.Appearance -> TvAppearanceSection(firstFocus = contentFocus)
                    TvSettingsSection.PrivacyStorage -> TvPrivacyStorageSection(firstFocus = contentFocus)
                    TvSettingsSection.About -> TvAboutSection(firstFocus = contentFocus)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvAudioQualitySection(firstFocus: FocusRequester) {
    var audioQuality by rememberEnumPreference(AudioQualityKey, AudioQuality.AUTO)
    var videoQuality by rememberEnumPreference(VideoQualityKey, VideoQuality.AUTO)
    var studioForVideos by rememberPreference(StudioForVideosKey, false)
    var showQualityBadge by rememberPreference(ShowAudioQualityBadgeKey, true)

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_audio_quality),
                subtitle = "Streaming audio and Full video playback quality on this TV",
            )
        }
        item("audio_q") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_audio_quality),
                subtitle = tvAudioQualityLabel(audioQuality),
                options = AudioQuality.entries,
                selected = audioQuality,
                labelOf = ::tvAudioQualityLabel,
                onSelect = { audioQuality = it },
                firstChipFocus = firstFocus,
            )
        }
        item("video_q") {
            val tvVideoOptions = remember {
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
            TvSettingChipGroup(
                title = stringResource(R.string.tv_video_quality),
                subtitle = tvVideoQualityLabel(videoQuality),
                options = tvVideoOptions,
                selected = videoQuality,
                labelOf = ::tvVideoQualityLabel,
                onSelect = { videoQuality = it },
            )
        }
        item("studio_videos") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_studio_for_videos),
                subtitle = "Prefer studio track audio when playing music videos",
                checked = studioForVideos,
                onCheckedChange = { studioForVideos = it },
            )
        }
        item("quality_badge") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_audio_quality_badge),
                subtitle = "Show audio quality info on the player screen",
                checked = showQualityBadge,
                onCheckedChange = { showQualityBadge = it },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvPlaybackSection(firstFocus: FocusRequester) {
    var skipSilence by rememberPreference(SkipSilenceKey, false)
    var autoLoadMore by rememberPreference(AutoLoadMoreKey, true)
    var autoSkipError by rememberPreference(AutoSkipNextOnErrorKey, false)
    var rememberShuffleRepeat by rememberPreference(RememberShuffleAndRepeatKey, true)
    var persistentShuffle by rememberPreference(PersistentShuffleAcrossQueuesKey, false)
    var hideExplicit by rememberPreference(HideExplicitKey, false)

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_playback),
                subtitle = "Queue behavior and playback controls",
            )
        }
        item("skip_silence") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_skip_silence),
                subtitle = "Automatically skip quiet gaps in tracks",
                checked = skipSilence,
                onCheckedChange = { skipSilence = it },
                modifier = Modifier.focusRequester(firstFocus),
            )
        }
        item("auto_load") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_auto_load_more),
                subtitle = "Keep music playing when the queue finishes",
                checked = autoLoadMore,
                onCheckedChange = { autoLoadMore = it },
            )
        }
        item("auto_skip_err") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_auto_skip_error),
                subtitle = "Move to the next track if a stream fails to load",
                checked = autoSkipError,
                onCheckedChange = { autoSkipError = it },
            )
        }
        item("remember_sr") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_remember_shuffle_repeat),
                subtitle = "Restore shuffle and repeat state when reopening Mochy",
                checked = rememberShuffleRepeat,
                onCheckedChange = { rememberShuffleRepeat = it },
            )
        }
        item("persist_shuffle") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_persistent_shuffle),
                subtitle = "Keep shuffle active when starting a new playlist or album",
                checked = persistentShuffle,
                onCheckedChange = { persistentShuffle = it },
            )
        }
        item("hide_explicit") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_hide_explicit),
                subtitle = "Filter explicit tracks from recommendations and queues",
                checked = hideExplicit,
                onCheckedChange = { hideExplicit = it },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvNowPlayingSection(firstFocus: FocusRequester) {
    var lyricsProvider by rememberEnumPreference(PreferredLyricsProviderKey, PreferredLyricsProvider.LRCLIB)
    var betterLyrics by rememberPreference(EnableBetterLyricsKey, true)
    var videoBg by rememberPreference(PlayVideoBackgroundKey, false)
    var artistVideo by rememberPreference(ShowArtistVideoKey, false)
    var wholeVideo by rememberPreference(VideoModeWholeVideoKey, false)

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_now_playing),
                subtitle = "Lyrics sources and video backdrops on the TV player",
            )
        }
        item("lyrics_prov") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_lyrics_provider),
                subtitle = tvLyricsProviderLabel(lyricsProvider),
                options = PreferredLyricsProvider.entries,
                selected = lyricsProvider,
                labelOf = ::tvLyricsProviderLabel,
                onSelect = { lyricsProvider = it },
                firstChipFocus = firstFocus,
            )
        }
        item("better_lyrics") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_enable_better_lyrics),
                subtitle = "Use word-by-word synced lyrics when available",
                checked = betterLyrics,
                onCheckedChange = { betterLyrics = it },
            )
        }
        item("video_bg") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_video_background),
                subtitle = "Play looping video backdrops behind the cover",
                checked = videoBg,
                onCheckedChange = { videoBg = it },
            )
        }
        item("artist_video") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_artist_video),
                subtitle = "Show artist canvas clips where available",
                checked = artistVideo,
                onCheckedChange = { artistVideo = it },
            )
        }
        item("whole_video") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_whole_video_mode),
                subtitle = "Play the full music video when Full video mode is active",
                checked = wholeVideo,
                onCheckedChange = { wholeVideo = it },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvAppearanceSection(firstFocus: FocusRequester) {
    var blurQuality by rememberEnumPreference(BlurQualityKey, BlurQuality.LOW)
    var animations by rememberPreference(EnableElementBlurAnimatorKey, true)
    var dynamicTheme by rememberPreference(DynamicThemeKey, true)

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_appearance),
                subtitle = "Visual performance and artwork styling for TV",
            )
        }
        item("blur") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_blur_quality),
                subtitle = if (blurQuality == BlurQuality.LOW) stringResource(R.string.tv_blur_low) else stringResource(R.string.tv_blur_high),
                options = BlurQuality.entries,
                selected = blurQuality,
                labelOf = { if (it == BlurQuality.LOW) "Low" else "High" },
                onSelect = { blurQuality = it },
                firstChipFocus = firstFocus,
            )
        }
        item("anim") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_animations),
                subtitle = "Smooth blur and motion transitions across screens",
                checked = animations,
                onCheckedChange = { animations = it },
            )
        }
        item("dyn_theme") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_dynamic_theme),
                subtitle = "Adapt ambient colors to the current album art",
                checked = dynamicTheme,
                onCheckedChange = { dynamicTheme = it },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvPrivacyStorageSection(firstFocus: FocusRequester) {
    var pauseListen by rememberPreference(PauseListenHistoryKey, false)
    var pauseSearch by rememberPreference(PauseSearchHistoryKey, false)
    var maxSongCache by rememberPreference(MaxSongCacheSizeKey, 1024)
    var maxImageCache by rememberPreference(MaxImageCacheSizeKey, 512)
    val songLimits = remember { listOf(128, 256, 512, 1024, 2048, 4096, -1) }
    val imageLimits = remember { listOf(128, 256, 512, 1024) }
    val unlimited = stringResource(R.string.tv_unlimited)

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_privacy_storage),
                subtitle = "Listening privacy and local cache limits on this TV",
            )
        }
        item("pause_listen") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_pause_listen_history),
                subtitle = "Stop recording played songs to your history",
                checked = pauseListen,
                onCheckedChange = { pauseListen = it },
                modifier = Modifier.focusRequester(firstFocus),
            )
        }
        item("pause_search") {
            TvSettingSwitchRow(
                title = stringResource(R.string.tv_pause_search_history),
                subtitle = "Stop saving recent TV search queries",
                checked = pauseSearch,
                onCheckedChange = { pauseSearch = it },
            )
        }
        item("song_cache") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_song_cache_limit),
                subtitle = formatCacheSize(maxSongCache, unlimited),
                options = songLimits,
                selected = if (maxSongCache in songLimits) maxSongCache else 1024,
                labelOf = { formatCacheSize(it, unlimited) },
                onSelect = { maxSongCache = it },
            )
        }
        item("img_cache") {
            TvSettingChipGroup(
                title = stringResource(R.string.tv_image_cache_limit),
                subtitle = formatCacheSize(maxImageCache, unlimited),
                options = imageLimits,
                selected = if (maxImageCache in imageLimits) maxImageCache else 512,
                labelOf = { formatCacheSize(it, unlimited) },
                onSelect = { maxImageCache = it },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvAboutSection(firstFocus: FocusRequester) {
    val popup = LocalZoomOutOverlayState.current
    val updateState by rememberUpdateState()

    TvSettingsList {
        item("hdr") {
            TvSettingHeader(
                title = stringResource(R.string.tv_settings_about),
                subtitle = "Mochy Music for Android TV",
            )
        }
        item("updates") {
            TvSettingActionRow(
                title = stringResource(R.string.tv_mochy_updates),
                subtitle = stringResource(R.string.tv_mochy_version, BuildConfig.VERSION_NAME),
                value = "Check",
                icon = R.drawable.sync,
                onClick = { popup.showUpdateSheet(updateState) },
                modifier = Modifier.focusRequester(firstFocus),
            )
        }
        item("support") {
            TvSettingActionRow(
                title = stringResource(R.string.tv_mochy_support),
                subtitle = stringResource(R.string.tv_mochy_support_detail),
                value = "Open",
                icon = R.drawable.favorite,
                onClick = { popup.showDonateSheet() },
            )
        }
    }
}

// ---- Shared TV Settings UI building blocks ----

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TvSettingsList(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    CompositionLocalProvider(LocalBringIntoViewSpec provides TvColumnPivot) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
internal fun TvSettingHeader(title: String, subtitle: String) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Text(title, style = TvText.PageTitle.copy(fontSize = 26.sp, lineHeight = 30.sp))
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = TvText.Body.copy(fontSize = 13.sp, color = Color(0xFF9C9CA6)))
    }
}

@Composable
internal fun TvSettingSectionLabel(label: String) {
    Text(
        label.uppercase(),
        style = TvText.Sub.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.1.sp,
            color = Color(0xFF8E8E98),
        ),
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
    )
}

@Composable
internal fun TvSettingSwitchRow(
    title: String,
    subtitle: String? = null,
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
        tween(180),
        label = "swTrack",
    )
    val thumbColor by animateColorAsState(
        when {
            checked && focused -> Color.White
            checked -> Color.Black
            else -> Color.White
        },
        tween(180),
        label = "swThumb",
    )
    val thumbOffset by animateDpAsState(if (checked) 18.dp else 2.dp, tween(180), label = "swOff")

    Row(
        modifier
            .fillMaxWidth()
            .tvClickable(
                shape = RoundedCornerShape(18.dp),
                look = TvFocusLook.Invert,
                focusedScale = 1.015f,
                interactionSource = interaction,
            ) { onCheckedChange(!checked) }
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.055f))
            .border(
                1.dp,
                if (focused) Color.White else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TvText.Item.copy(
                    fontSize = 14.sp,
                    color = if (focused) Color.Black else Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = TvText.Sub.copy(
                        fontSize = 11.sp,
                        color = if (focused) Color(0xFF3A3A40) else Color(0xFF9898A2),
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Box(
            Modifier
                .size(width = 40.dp, height = 24.dp)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = thumbOffset)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}

@Composable
internal fun TvSettingStepperRow(
    title: String,
    subtitle: String? = null,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onClick: () -> Unit = onIncrement,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || !focused) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> {
                        onDecrement()
                        true
                    }
                    Key.DirectionRight -> {
                        onIncrement()
                        true
                    }
                    else -> false
                }
            }
            .tvClickable(
                shape = RoundedCornerShape(18.dp),
                look = TvFocusLook.Invert,
                focusedScale = 1.015f,
                interactionSource = interaction,
                onClick = onClick,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.055f))
            .border(
                1.dp,
                if (focused) Color.White else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TvText.Item.copy(
                    fontSize = 14.sp,
                    color = if (focused) Color.Black else Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = TvText.Sub.copy(
                        fontSize = 11.sp,
                        color = if (focused) Color(0xFF3A3A40) else Color(0xFF9898A2),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Row(
            Modifier
                .clip(CircleShape)
                .background(if (focused) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("‹", style = TvText.Item.copy(fontSize = 14.sp, color = if (focused) Color.Black else Color(0xFF9C9CA6)))
            Text(
                valueText,
                style = TvText.Item.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (focused) Color.Black else Color.White,
                ),
            )
            Text("›", style = TvText.Item.copy(fontSize = 14.sp, color = if (focused) Color.Black else Color(0xFF9C9CA6)))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun <T> TvSettingChipGroup(
    title: String,
    subtitle: String? = null,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    firstChipFocus: FocusRequester? = null,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = TvText.Item.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = TvText.Sub.copy(fontSize = 11.sp, color = Color(0xFFB5B5BE)))
            }
        }
        Spacer(Modifier.height(10.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides TvRowPivot) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(options.size) { index ->
                    val option = options[index]
                    val isSelected = option == selected
                    val interaction = remember { MutableInteractionSource() }
                    val focused by interaction.collectIsFocusedAsState()
                    Box(
                        Modifier
                            .then(if (index == 0 && firstChipFocus != null) Modifier.focusRequester(firstChipFocus) else Modifier)
                            .tvClickable(
                                shape = CircleShape,
                                look = TvFocusLook.Invert,
                                focusedScale = 1.05f,
                                interactionSource = interaction,
                            ) { onSelect(option) }
                            .clip(CircleShape)
                            .background(
                                when {
                                    focused -> Color.White
                                    isSelected -> Color.White.copy(alpha = 0.22f)
                                    else -> Color.White.copy(alpha = 0.07f)
                                },
                            )
                            .border(
                                1.dp,
                                when {
                                    focused -> Color.White
                                    isSelected -> Color.White.copy(alpha = 0.45f)
                                    else -> Color.White.copy(alpha = 0.12f)
                                },
                                CircleShape,
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            labelOf(option),
                            style = TvText.Item.copy(
                                fontSize = 12.sp,
                                fontWeight = if (isSelected || focused) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (focused) Color.Black else Color.White,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvSettingActionRow(
    title: String,
    subtitle: String? = null,
    value: String? = null,
    icon: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .tvClickable(
                shape = RoundedCornerShape(18.dp),
                look = TvFocusLook.Invert,
                focusedScale = 1.015f,
                interactionSource = interaction,
                onClick = onClick,
            )
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.055f))
            .border(
                1.dp,
                if (focused) Color.White else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (focused) Color.Black.copy(alpha = 0.1f) else Color.White.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = if (focused) Color.Black else Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TvText.Item.copy(fontSize = 14.sp, color = if (focused) Color.Black else Color.White),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = TvText.Sub.copy(
                        fontSize = 11.sp,
                        color = if (focused) Color(0xFF3A3A40) else Color(0xFF9898A2),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (focused) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.1f))
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(
                    value,
                    style = TvText.Sub.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (focused) Color.Black else Color.White,
                    ),
                )
            }
        }
    }
}

internal fun tvAudioQualityLabel(quality: AudioQuality): String = when (quality) {
    AudioQuality.AUTO -> "Auto"
    AudioQuality.LOW -> "Low"
    AudioQuality.MEDIUM -> "Medium"
    AudioQuality.HIGH -> "High"
    AudioQuality.LOSSLESS -> "Lossless"
    AudioQuality.HI_RES_LOSSLESS -> "Hi-Res"
    AudioQuality.DOLBY_ATMOS -> "Dolby Atmos"
}

internal fun tvVideoQualityLabel(quality: VideoQuality): String = when (quality) {
    VideoQuality.AUTO -> "Auto"
    VideoQuality.Q2160 -> "2160p"
    VideoQuality.Q1440 -> "1440p"
    VideoQuality.Q1080 -> "1080p"
    VideoQuality.Q720 -> "720p"
    VideoQuality.Q480 -> "480p"
    VideoQuality.Q360 -> "360p"
    VideoQuality.Q240 -> "240p"
    VideoQuality.Q144 -> "144p"
}

internal fun tvLyricsProviderLabel(provider: PreferredLyricsProvider): String = when (provider) {
    PreferredLyricsProvider.LRCLIB -> "LRCLIB"
    PreferredLyricsProvider.KUGOU -> "KuGou"
    PreferredLyricsProvider.BETTER_LYRICS -> "Better Lyrics"
    PreferredLyricsProvider.SIMPMUSIC -> "SimpMusic"
    PreferredLyricsProvider.YOULYPLUS -> "YouLyPlus"
}

private fun formatCacheSize(mb: Int, unlimitedLabel: String): String = when {
    mb < 0 -> unlimitedLabel
    mb >= 1024 -> "${mb / 1024} GB"
    else -> "$mb MB"
}
