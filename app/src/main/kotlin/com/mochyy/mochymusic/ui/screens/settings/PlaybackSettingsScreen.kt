package com.mochyy.mochymusic.ui.screens.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.pluralStringResource
import kotlin.math.roundToInt
import androidx.navigation.NavController
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.DontSkipOnFailureKey
import com.mochyy.mochymusic.constants.MixWithOtherAppsKey
import com.mochyy.mochymusic.constants.PauseOnMute
import com.mochyy.mochymusic.constants.PreloadModulesKey
import com.mochyy.mochymusic.constants.PreloadAheadKey
import com.mochyy.mochymusic.constants.PreloadAheadMobileKey
import com.mochyy.mochymusic.constants.PreloadSecondsMobileKey
import com.mochyy.mochymusic.constants.PreloadSecondsMobileDefault
import com.mochyy.mochymusic.constants.PreloadSecondsKey
import com.mochyy.mochymusic.constants.PreloadSecondsDefault
import com.mochyy.mochymusic.constants.PreloadSecondsMin
import com.mochyy.mochymusic.constants.PreloadSecondsMax
import com.mochyy.mochymusic.constants.PreloadAheadMax
import com.mochyy.mochymusic.constants.PreloadWholeSongKey
import com.mochyy.mochymusic.constants.PreloadWholeSongMobileKey
import com.mochyy.mochymusic.constants.PersistentQueueKey
import com.mochyy.mochymusic.constants.PersistentShuffleAcrossQueuesKey
import com.mochyy.mochymusic.constants.ResumeOnBluetoothConnectKey
import com.mochyy.mochymusic.constants.SkipSilenceKey
import com.mochyy.mochymusic.constants.StopPlaybackOnTaskRemovedKey
import com.mochyy.mochymusic.constants.StreamFailureTimeoutKey
import com.mochyy.mochymusic.ui.component.DefaultPlayerSeekBarSlider
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.component.SubSettingsScaffold
import com.mochyy.mochymusic.ui.component.SubSettingsSearchBar
import com.mochyy.mochymusic.ui.screens.settings.appmanager.showSlotSheet
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.utils.rememberPreference

const val PlaybackSettingsRoute = "playback_settings"

// settings > playback: how music keeps going, shares the speaker, and what happens when a song won't load
@Composable
fun PlaybackSettingsScreen(navController: NavController) {
    var query by remember { mutableStateOf("") }

    SubSettingsScaffold(
        title = stringResource(R.string.settings_playback_category),
        onBack = { navController.navigateUp() },
        searchBar = { SubSettingsSearchBar(query = query, onQueryChange = { query = it }) },
    ) {
        SettingsSection(stringResource(R.string.settings_section_listening), (listeningItems() + upNextItems(navController)).matching(query))
        SettingsSection(stringResource(R.string.settings_section_preload), preloadItems().matching(query))
        SettingsSection(stringResource(R.string.settings_section_failures), failureItems().matching(query))
        SettingsSection(stringResource(R.string.settings_related), relatedItems(navController).matching(query))
        Spacer(Modifier.height(140.dp))
    }
}

// where up next comes from once the queue runs out: the app graph's queue slot, in its sheet
@Composable
private fun upNextItems(navController: NavController): List<SettingsItem> {
    val appManager: com.mochyy.mochymusic.viewmodels.AppManagerViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val slots by appManager.slots.collectAsState()
    val overlay = com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState.current
    val queue = slots[com.mochyy.mochymusic.modules.graph.Slot.Queue]
    val queueMoodsSupported by com.mochyy.mochymusic.backend.CatalogBackend.queueMoodsSupported.collectAsState()
    val queueMoodsEnabled by com.mochyy.mochymusic.backend.CatalogBackend.queueMoodsEnabled.collectAsState()
    return buildList {
        add(
            linkItem(
                key = "Up next from",
                title = stringResource(R.string.settings_up_next_from),
                value = if (queue?.live == false) stringResource(R.string.stack_off) else queue?.rows?.firstOrNull { !it.paused && it.usable }?.name.orEmpty(),
                icon = painterResource(R.drawable.queue_music),
                onClick = {
                    overlay.showSlotSheet(
                        com.mochyy.mochymusic.modules.graph.Slot.Queue,
                        appManager,
                        onOpenModule = { id -> navController.navigate(com.mochyy.mochymusic.ui.screens.settings.modules.moduleRoute(id)) },
                        onOpenGraph = { navController.navigate(com.mochyy.mochymusic.ui.screens.settings.appmanager.appManagerRoute(com.mochyy.mochymusic.modules.graph.Slot.Queue)) },
                    )
                },
            ),
        )
        if (queueMoodsSupported) {
            add(
                switchItem(
                    key = "Queue moods",
                    title = stringResource(R.string.playback_queue_moods),
                    description = stringResource(R.string.playback_queue_moods_desc),
                    icon = painterResource(R.drawable.discover_tune),
                    checked = queueMoodsEnabled,
                    onCheckedChange = { com.mochyy.mochymusic.backend.CatalogBackend.setQueueMoodsEnabled(it) },
                ),
            )
        }
    }
}

@Composable
private fun listeningItems(): List<SettingsItem> {
    val (stopOnTaskRemoved, onStopOnTaskRemoved) = rememberPreference(StopPlaybackOnTaskRemovedKey, defaultValue = false)
    val (mixWithOtherApps, onMixWithOtherAppsChange) = rememberPreference(MixWithOtherAppsKey, defaultValue = false)
    val (resumeOnBluetooth, onResumeOnBluetoothChange) = rememberPreference(ResumeOnBluetoothConnectKey, defaultValue = false)
    val (pauseOnMute, onPauseOnMuteChange) = rememberPreference(PauseOnMute, defaultValue = false)
    val (persistentQueue, onPersistentQueueChange) = rememberPreference(PersistentQueueKey, defaultValue = true)
    val (persistentShuffle, onPersistentShuffleChange) = rememberPreference(PersistentShuffleAcrossQueuesKey, defaultValue = true)
    val (skipSilence, onSkipSilenceChange) = rememberPreference(SkipSilenceKey, defaultValue = false)
    val context = LocalContext.current
    var batteryUnrestricted by remember { mutableStateOf(true) }
    val batteryScope = rememberCoroutineScope()
    LaunchedEffect(context) {
        batteryUnrestricted = withContext(Dispatchers.IO) {
            isBatteryUnrestricted(context)
        }
    }
    // asked again on the way back from android's prompt, so the row leaves once it's allowed
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        batteryScope.launch(Dispatchers.IO) {
            batteryUnrestricted = isBatteryUnrestricted(context)
        }
    }
    return listOf(
        switchItem(
            key = "Keep playing even when closed",
            title = stringResource(R.string.playback_keep_playing),
            icon = painterResource(R.drawable.clear_all),
            checked = !stopOnTaskRemoved,
            onCheckedChange = { onStopOnTaskRemoved(!it) },
        ),
        // realme, oppo and xiaomi close a swiped away app even mid song unless it's let off battery optimisation
        linkItem(
            key = "Let Mochy run in the background",
            title = stringResource(R.string.playback_run_in_background),
            value = stringResource(R.string.playback_run_in_background_desc),
            icon = rememberVectorPainter(Icons.Rounded.BatteryChargingFull),
            onClick = { askToRunInBackground(context) },
            visible = !stopOnTaskRemoved && !batteryUnrestricted,
            isSubOption = true,
        ),
        switchItem(
            key = "Play alongside other apps",
            title = stringResource(R.string.playback_mix_other_apps),
            icon = painterResource(R.drawable.volume_up),
            checked = mixWithOtherApps,
            onCheckedChange = onMixWithOtherAppsChange,
        ),
        switchItem(
            key = "Resume on Bluetooth connection",
            title = stringResource(R.string.playback_resume_bluetooth),
            icon = painterResource(R.drawable.bluetooth),
            checked = resumeOnBluetooth,
            onCheckedChange = onResumeOnBluetoothChange,
        ),
        switchItem(
            key = "Pause when muted",
            title = stringResource(R.string.pause_music_when_media_is_muted),
            icon = painterResource(R.drawable.volume_off),
            checked = pauseOnMute,
            onCheckedChange = onPauseOnMuteChange,
        ),
        switchItem(
            key = "Save Player's last state",
            title = stringResource(R.string.playback_save_state),
            icon = painterResource(R.drawable.cached),
            checked = persistentQueue,
            onCheckedChange = onPersistentQueueChange,
        ),
        // shuffle stays on from one playlist to the next, like spotify, until it's turned off
        switchItem(
            key = "Keep shuffle on",
            title = stringResource(R.string.settings_persistent_shuffle),
            icon = painterResource(R.drawable.shuffle),
            checked = persistentShuffle,
            onCheckedChange = onPersistentShuffleChange,
        ),
        switchItem(
            key = "Skip Silence",
            title = stringResource(R.string.playback_skip_silence),
            icon = painterResource(R.drawable.skip_next),
            checked = skipSilence,
            onCheckedChange = onSkipSilenceChange,
        ),
    )
}

// unknown counts as allowed, so the row never nags where android can't say
private fun isBatteryUnrestricted(context: Context): Boolean =
    context.getSystemService<PowerManager>()?.isIgnoringBatteryOptimizations(context.packageName) != false

// android's own allow prompt first, then the battery list or the app's page on phones that hide it
@SuppressLint("BatteryLife")
private fun askToRunInBackground(context: Context) {
    val app = Uri.parse("package:${context.packageName}")
    val tries = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app),
    )
    for (intent in tries) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

// getting the next songs ready ahead of time, Preloader.kt has how it works
@Composable
private fun preloadItems(): List<SettingsItem> {
    val (modules, onModulesChange) = rememberPreference(PreloadModulesKey, defaultValue = true)
    val (wholeSong, onWholeSongChange) = rememberPreference(PreloadWholeSongKey, defaultValue = true)
    val (wholeSongMobile, onWholeSongMobileChange) = rememberPreference(PreloadWholeSongMobileKey, defaultValue = false)
    return listOf(
        switchItem(
            key = "Preload from source modules",
            title = stringResource(R.string.settings_preload_modules),
            icon = painterResource(R.drawable.download),
            checked = modules,
            onCheckedChange = onModulesChange,
            description = stringResource(R.string.settings_preload_modules_desc),
        ),
        switchItem(
            key = "Preload the whole next song",
            title = stringResource(R.string.settings_preload_whole),
            icon = painterResource(R.drawable.music_note),
            checked = wholeSong,
            onCheckedChange = onWholeSongChange,
            description = stringResource(R.string.settings_preload_whole_desc),
        ),
        switchItem(
            key = "Whole song on mobile data",
            title = stringResource(R.string.settings_preload_whole_mobile),
            icon = painterResource(R.drawable.music_note),
            checked = wholeSongMobile,
            onCheckedChange = onWholeSongMobileChange,
            subOptionOf = wholeSong,
            description = stringResource(R.string.settings_preload_whole_mobile_desc),
        ),
        preloadSongsItem("Songs ahead to preload", R.string.settings_preload_ahead, PreloadAheadKey),
        preloadSecondsItem("Seconds of next song to preload", R.string.settings_preload_seconds, PreloadSecondsKey, PreloadSecondsDefault),
        preloadSongsItem("Songs ahead on mobile data", R.string.settings_preload_ahead_mobile, PreloadAheadMobileKey),
        preloadSecondsItem("Seconds on mobile data", R.string.settings_preload_seconds_mobile, PreloadSecondsMobileKey, PreloadSecondsMobileDefault),
    )
}

@Composable
private fun preloadSongsItem(key: String, title: Int, preference: Preferences.Key<Int>): SettingsItem {
    val (songs, onChange) = rememberPreference(preference, defaultValue = 1)
    return SettingsItem(
        title = { ValueTitle(stringResource(title), pluralStringResource(R.plurals.settings_blend_ahead_value, songs, songs)) },
        highlightKey = key,
        searchText = stringResource(title),
        description = {
            Text(stringResource(R.string.settings_preload_ahead_desc))
            DefaultPlayerSeekBarSlider(
                value = songs.toFloat(),
                onValueChange = { onChange(it.roundToInt().coerceIn(1, PreloadAheadMax)) },
                valueRange = 1f..PreloadAheadMax.toFloat(),
                steps = PreloadAheadMax - 2,
                modifier = Modifier.padding(top = 8.dp),
            )
        },
        icon = painterResource(R.drawable.queue_music),
        iconShape = CircleShape,
    )
}

@Composable
private fun preloadSecondsItem(key: String, title: Int, preference: Preferences.Key<Int>, default: Int): SettingsItem {
    val (seconds, onChange) = rememberPreference(preference, defaultValue = default)
    return SettingsItem(
        title = { ValueTitle(stringResource(title), stringResource(R.string.settings_seconds_short, seconds)) },
        highlightKey = key,
        searchText = stringResource(title),
        description = {
            Text(stringResource(R.string.settings_preload_seconds_desc))
            DefaultPlayerSeekBarSlider(
                value = seconds.toFloat(),
                onValueChange = { onChange((it / 5f).roundToInt() * 5) },
                valueRange = PreloadSecondsMin.toFloat()..PreloadSecondsMax.toFloat(),
                steps = (PreloadSecondsMax - PreloadSecondsMin) / 5 - 1,
                modifier = Modifier.padding(top = 8.dp),
            )
        },
        icon = painterResource(R.drawable.speed),
        iconShape = CircleShape,
    )
}

@Composable
private fun failureItems(): List<SettingsItem> {
    val (dontSkipOnFailure, onDontSkipOnFailureChange) = rememberPreference(DontSkipOnFailureKey, defaultValue = false)
    val (failureTimeout, onFailureTimeoutChange) = rememberPreference(StreamFailureTimeoutKey, defaultValue = 6)
    return listOf(
        switchItem(
            key = "Don't skip on failure",
            title = stringResource(R.string.settings_dont_skip_failure),
            icon = painterResource(R.drawable.skip_next),
            checked = dontSkipOnFailure,
            onCheckedChange = onDontSkipOnFailureChange,
        ),
        SettingsItem(
            title = { ValueTitle(stringResource(R.string.settings_skip_timeout), stringResource(R.string.settings_seconds_short, failureTimeout)) },
            highlightKey = "Skip timeout failure",
            searchText = stringResource(R.string.settings_skip_timeout),
            description = {
                DefaultPlayerSeekBarSlider(
                    value = failureTimeout.toFloat(),
                    onValueChange = { onFailureTimeoutChange(it.toInt()) },
                    valueRange = 5f..20f,
                    steps = 14,
                    modifier = Modifier.padding(top = 8.dp),
                )
            },
            icon = painterResource(R.drawable.speed),
            iconShape = CircleShape,
            isVisible = !dontSkipOnFailure,
            isSubOption = true,
        ),
    )
}

// the sound side of playback lives in audio lab, these take people there
@Composable
private fun relatedItems(navController: NavController): List<SettingsItem> = listOf(
    linkItem(
        key = "Transition crossfade",
        title = stringResource(R.string.transition_title),
        icon = painterResource(R.drawable.linear_scale),
        onClick = { navController.navigate("crossmix_settings") },
    ),
    linkItem(
        key = "Audio Pass output usb dac",
        title = stringResource(R.string.audiopass_hub_title),
        icon = rememberVectorPainter(Icons.Rounded.GraphicEq),
        onClick = { navController.navigate("audio_pass") },
    ),
)
