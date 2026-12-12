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
import com.mochyy.mochymusic.tv.link.TvLinkPhase
import com.mochyy.mochymusic.tv.link.TvLinkUiState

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
    onCycleCrossfade: () -> Unit = {},
    onTogglePreferMonochrome: () -> Unit = {},
    linkState: TvLinkUiState = TvLinkUiState(),
    onOpenPhonePairing: () -> Unit = {},
    onTogglePhoneControl: () -> Unit = {},
    onCheckPhoneNow: () -> Unit = {},
    onUnlinkPhone: () -> Unit = {},
) {
    val context = LocalContext.current
    val isLowRam = context.isLowRamDevice()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvSpace.OverscanX,
            end = TvSpace.OverscanX,
            top = TvSpace.TopBarOverlayOffset,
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

        item(key = "phone_link_section") {
            Text("Phone Link (Mochy Remote)", style = TvText.Section)
        }

        val linkedPhone = linkState.phone
        if (linkedPhone == null) {
            item(key = "pair_phone") {
                SettingRow(
                    title = "Connect Mochy Phone",
                    subtitle = "Pair with the Mochy Music phone app on the same Wi-Fi to control playback and send songs to this TV.",
                    value = "Pair",
                    onClick = onOpenPhonePairing,
                )
            }
        } else {
            val statusLabel = when (linkState.phase) {
                TvLinkPhase.CONNECTED -> "Connected"
                TvLinkPhase.LOOKING -> "Looking..."
                TvLinkPhase.AWAY -> "Phone away"
                TvLinkPhase.UNLINKED -> "Unlinked"
            }
            item(key = "linked_phone_status") {
                SettingRow(
                    title = "Linked: ${linkedPhone.name}",
                    subtitle = "${linkedPhone.host}:${linkedPhone.port} · Tap to check connection now.",
                    value = statusLabel,
                    onClick = onCheckPhoneNow,
                )
            }
            item(key = "phone_control_toggle") {
                SettingRow(
                    title = "Allow Phone Remote Control",
                    subtitle = "Let ${linkedPhone.name} play songs, skip, seek, and adjust volume on this TV.",
                    value = if (linkState.controlAllowed) "ON" else "OFF",
                    onClick = onTogglePhoneControl,
                )
            }
            item(key = "unlink_phone") {
                SettingRow(
                    title = "Unlink Phone",
                    subtitle = "Disconnect ${linkedPhone.name} from this TV.",
                    value = "Unlink",
                    onClick = onUnlinkPhone,
                )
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

        item(key = "music_source") {
            SettingRow(
                title = "Music Source (Monochrome)",
                subtitle = "Auto picks Monochrome FLAC on fast Wi-Fi/Ethernet and falls back to YouTube Music if unavailable or on slow networks.",
                value = if (settings.preferMonochrome) "Auto (Network)" else "YouTube First",
                onClick = onTogglePreferMonochrome,
            )
        }

        item(key = "quality") {
            SettingRow(
                title = stringResource(R.string.setting_audio_quality),
                subtitle = "Lower bitrate saves bandwidth & buffers faster on older TV boxes.",
                value = settings.audioQuality.label,
                onClick = onCycleAudioQuality,
            )
        }

        item(key = "crossfade") {
            SettingRow(
                title = "Crossfade / AutoMix",
                subtitle = "Smoothly blends the end of one song into the next (music only, skipped on videos).",
                value = when (settings.crossfadeSec) {
                    0 -> "OFF"
                    else -> "${settings.crossfadeSec}s AutoMix"
                },
                onClick = onCycleCrossfade,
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

fun nextCrossfadeSec(current: Int): Int = when (current) {
    0 -> 3
    3 -> 5
    5 -> 8
    8 -> 12
    else -> 0
}
