package com.mochyy.mochymusic.tv.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.tv.BuildConfig
import com.mochyy.mochymusic.tv.R
import com.mochyy.mochymusic.tv.data.TvAudioQuality
import com.mochyy.mochymusic.tv.data.TvEqPreset
import com.mochyy.mochymusic.tv.data.TvSettings
import com.mochyy.mochymusic.tv.isLowRamDevice

@Composable
fun TvSettingsScreen(
    settings: TvSettings,
    sleepRemainingMinutes: Int?,
    audioSessionId: Int,
    onToggleLowPower: () -> Unit,
    onToggleMotion: () -> Unit,
    onImportPlaylist: () -> Unit,
    onCycleAudioQuality: () -> Unit,
    onCycleEqPreset: () -> Unit,
    onToggleSpatialAudio: () -> Unit,
    onToggleLoudnessBoost: () -> Unit,
    onCycleDiskCache: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOledShift: () -> Unit,
    onCycleSleepTimer: () -> Unit,
) {
    val context = LocalContext.current
    val isLowRam = context.isLowRamDevice()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvSpace.OverscanX,
            end = TvSpace.OverscanX,
            top = 16.dp,
            bottom = 48.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.nav_profile),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    tint = TvColors.TextPrimary,
                )
                Text(stringResource(R.string.profile_settings_title), style = TvText.Title)
            }
        }

        item(key = "phone_import") {
            SettingRow(
                title = stringResource(R.string.tv_import_title),
                subtitle = stringResource(R.string.tv_import_subtitle),
                value = stringResource(R.string.tv_import_open),
                onClick = onImportPlaylist,
            )
        }

        item(key = "fx_section") {
            Text(stringResource(R.string.audio_fx_title), style = TvText.Section)
        }

        item(key = "eq_preset") {
            SettingRow(
                title = stringResource(R.string.audio_fx_preset),
                subtitle = settings.eqPreset.description,
                value = settings.eqPreset.label,
                onClick = onCycleEqPreset,
            )
        }

        item(key = "spatial") {
            SettingRow(
                title = stringResource(R.string.audio_fx_spatial),
                subtitle = "Widens stereo soundstage via Android hardware Virtualizer DSP.",
                value = if (settings.spatialAudio) "ON" else "OFF",
                onClick = onToggleSpatialAudio,
            )
        }

        item(key = "loudness") {
            SettingRow(
                title = stringResource(R.string.audio_fx_loudness),
                subtitle = "Gentle +4.5 dB loudness boost for quiet tracks on TV speakers.",
                value = if (settings.loudnessBoost) "ON" else "OFF",
                onClick = onToggleLoudnessBoost,
            )
        }

        item(key = "playback_section") {
            Text("Playback & Performance", style = TvText.Section)
        }

        item(key = "low_power") {
            SettingRow(
                title = stringResource(R.string.tv_experience_mode),
                subtitle = stringResource(R.string.setting_low_power_desc),
                value = stringResource(if (settings.lowPowerMode) R.string.tv_mode_lite else R.string.tv_mode_normal),
                onClick = onToggleLowPower,
            )
        }

        if (!settings.lowPowerMode) {
            item(key = "motion") {
                SettingRow(
                    title = stringResource(R.string.tv_motion),
                    subtitle = stringResource(R.string.tv_motion_description),
                    value = if (settings.motionEnabled) "ON" else "OFF",
                    onClick = onToggleMotion,
                )
            }
        }

        item(key = "quality") {
            SettingRow(
                title = stringResource(R.string.setting_audio_quality),
                subtitle = "Lower bitrate saves bandwidth & buffers faster on older TV boxes.",
                value = settings.audioQuality.label,
                onClick = onCycleAudioQuality,
            )
        }

        item(key = "disk_cache") {
            SettingRow(
                title = stringResource(R.string.setting_disk_cache),
                subtitle = "Applies on next app restart (64 / 128 / 256 MB).",
                value = "${settings.diskCacheMb} MB",
                onClick = onCycleDiskCache,
            )
        }

        item(key = "sleep_timer") {
            SettingRow(
                title = stringResource(R.string.sleep_timer),
                subtitle = "Automatically pauses playback after the selected time.",
                value = sleepRemainingMinutes?.let { "$it min" } ?: stringResource(R.string.sleep_off),
                onClick = onCycleSleepTimer,
            )
        }

        item(key = "keep_screen_on") {
            SettingRow(
                title = stringResource(R.string.setting_keep_screen_on),
                subtitle = "Prevents TV screensaver while music is playing.",
                value = if (settings.keepScreenOn) "ON" else "OFF",
                onClick = onToggleKeepScreenOn,
            )
        }

        item(key = "oled_shift") {
            SettingRow(
                title = stringResource(R.string.setting_oled_shift),
                subtitle = stringResource(R.string.setting_oled_shift_desc),
                value = if (settings.oledBurnInShift) "ON" else "OFF",
                onClick = onToggleOledShift,
            )
        }

        item(key = "about") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TvCardShape)
                    .background(TvColors.Surface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("${stringResource(R.string.about_title)} · v${BuildConfig.VERSION_NAME}", style = TvText.Section)
                Text(
                    "Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · Low-RAM: ${if (isLowRam) "Yes" else "No"} · DSP Session: ${if (audioSessionId > 0) "#$audioSessionId" else "Idle"}",
                    style = TvText.Sub,
                )
                Text(stringResource(R.string.about_credits), style = TvText.Sub)
            }
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    value: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusable(scaleOnFocus = 1.02f, onClick = onClick)
            .background(TvColors.Card)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = TvText.Item)
            Text(subtitle, style = TvText.Sub)
        }
        Text(value, style = TvText.Section.copy(color = TvColors.AccentMuted))
    }
}

fun nextAudioQuality(current: TvAudioQuality): TvAudioQuality = when (current) {
    TvAudioQuality.LOW -> TvAudioQuality.MEDIUM
    TvAudioQuality.MEDIUM -> TvAudioQuality.HIGH
    TvAudioQuality.HIGH -> TvAudioQuality.LOW
}

fun nextEqPreset(current: TvEqPreset): TvEqPreset {
    val entries = TvEqPreset.entries
    return entries[(entries.indexOf(current) + 1) % entries.size]
}

fun nextDiskCacheMb(current: Int): Int = when (current) {
    64 -> 128
    128 -> 256
    else -> 64
}
