// LinkResolversSheet.kt

package com.mochyy.mochymusic.ui.screens.settings

import android.content.Intent
import android.content.ClipData
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.constants.AllowApproximateResultsKey
import com.mochyy.mochymusic.constants.IsrcFirstMatchingKey
import com.mochyy.mochymusic.constants.MatchingAccuracyKey
import com.mochyy.mochymusic.constants.ResolverDiagnosticsKey
import com.mochyy.mochymusic.constants.ShareToStreamingAppsKey
import com.mochyy.mochymusic.constants.ShowStreamingProviderSelectionKey
import com.mochyy.mochymusic.constants.StrictRecordingVerificationKey
import com.mochyy.mochymusic.constants.StreamingProviderVisibilityKey
import com.mochyy.mochymusic.constants.UseResolutionCacheKey
import com.mochyy.mochymusic.constants.VersionDetectionKey
import com.mochyy.mochymusic.linkresolver.MatchingAccuracy
import com.mochyy.mochymusic.linkresolver.LinkResolverService
import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.ui.component.AppSwitch
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.player.menu.resolvedSheetRowSurface
import com.mochyy.mochymusic.ui.player.menu.resolvedSheetRowCorner
import com.mochyy.mochymusic.ui.screens.devices.SheetTitle
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.utils.rememberEnumPreference
import com.mochyy.mochymusic.utils.dataStore
import com.mochyy.mochymusic.utils.get
import kotlinx.coroutines.launch

private val resolverProviders = listOf(
    StreamingPlatform.SPOTIFY,
    StreamingPlatform.APPLE_MUSIC,
    StreamingPlatform.DEEZER,
    StreamingPlatform.TIDAL,
    StreamingPlatform.SOUNDCLOUD,
    StreamingPlatform.YOUTUBE_MUSIC,
    StreamingPlatform.YOUTUBE,
    StreamingPlatform.PANDORA,
    StreamingPlatform.AMAZON_MUSIC,
)

/** Native-only resolver settings. */
fun PopupSheetState.showLinkResolversSheet() {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(
        buttonBar = { SheetPillButton(text = "Done", onClick = { handle?.dismiss() }) },
        tag = "streaming-link-resolver-settings",
    ) {
        val overlay = LocalZoomOutOverlayState.current
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val legacyStrict = context.dataStore.get(StrictRecordingVerificationKey, true)
        val (matchingAccuracy, setMatchingAccuracy) = rememberEnumPreference(
            MatchingAccuracyKey,
            defaultValue = if (legacyStrict) MatchingAccuracy.STRICT else MatchingAccuracy.BALANCED,
        )
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            SheetTitle("Link resolvers")
            Text("Mochy Native resolves links on your device. Spotify works without login; TIDAL catalog matching is optional and uses application credentials.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            SettingsSectionTitle("General")
            ResolverPreferenceRow("Enable resolver", ShareToStreamingAppsKey, true)
            ResolverPreferenceRow("Show provider selection", ShowStreamingProviderSelectionKey, true)
            SettingsSectionTitle("Share menu providers")
            resolverProviders.forEach { ProviderVisibilityRow(it) }
            SettingsSectionTitle("Matching preferences")
            Text("Matching mode", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(MatchingAccuracy.BALANCED, MatchingAccuracy.STRICT).forEach { option ->
                    Box(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                            .background(if (matchingAccuracy == option) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { setMatchingAccuracy(option) }.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(if (option == MatchingAccuracy.STRICT) "Strict" else "Balanced", color = Color.White, fontSize = 13.sp,
                            fontWeight = if (matchingAccuracy == option) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            ResolverPreferenceRow("ISRC-first matching", IsrcFirstMatchingKey, true)
            ResolverPreferenceRow("Version detection", VersionDetectionKey, true)
            ResolverPreferenceRow("Allow approximate results", AllowApproximateResultsKey, false)
            SettingsSectionTitle("Cache")
            ResolverPreferenceRow("Local resolution cache", UseResolutionCacheKey, true)
        }
    }
}

internal suspend fun shareResolverDiagnostics(context: android.content.Context) {
        val report = LinkResolverService.readDiagnostics(context).ifBlank { "No resolver diagnostics have been recorded." }
        runCatching {
            val directory = File(context.cacheDir, "resolver-diagnostics").apply { mkdirs() }
            val file = File(directory, "mochy-resolver-diagnostics.txt")
            file.writeText(report)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Mochy link resolver diagnostics")
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, "Mochy resolver diagnostics", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Export diagnostics").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 7.dp))
}

@Composable
private fun ProviderVisibilityRow(platform: StreamingPlatform) {
    val (visible, setVisible) = rememberPreference(StreamingProviderVisibilityKey(platform.id), true)
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(resolvedSheetRowCorner())).background(resolvedSheetRowSurface())
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(platform.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, modifier = Modifier.weight(1f))
        AppSwitch(checked = visible, onCheckedChange = setVisible)
    }
}

@Composable
private fun ResolverPreferenceRow(
    title: String,
    key: androidx.datastore.preferences.core.Preferences.Key<Boolean>,
    defaultValue: Boolean,
) {
    val (enabled, setEnabled) = rememberPreference(key, defaultValue)
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(resolvedSheetRowCorner())).background(resolvedSheetRowSurface())
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, modifier = Modifier.weight(1f))
        AppSwitch(checked = enabled, onCheckedChange = setEnabled)
    }
}

@Composable
private fun SettingsActionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(resolvedSheetRowCorner())).background(resolvedSheetRowSurface())
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    }
}
