package com.mochyy.mochymusic.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.constants.NativeTidalClientIdKey
import com.mochyy.mochymusic.constants.NativeTidalClientSecretKey
import com.mochyy.mochymusic.linkresolver.StreamingPlatform
import com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState
import com.mochyy.mochymusic.ui.component.PopupSheetHandle
import com.mochyy.mochymusic.ui.component.PopupSheetState
import com.mochyy.mochymusic.ui.component.SheetPillButton
import com.mochyy.mochymusic.ui.player.menu.resolvedSheetRowSurface
import com.mochyy.mochymusic.ui.player.menu.resolvedSheetRowCorner
import com.mochyy.mochymusic.ui.screens.devices.SheetTitle
import com.mochyy.mochymusic.utils.rememberPreference
import kotlinx.coroutines.launch

private val nativeCredentialProviders = listOf(StreamingPlatform.TIDAL)

/** Provider directory. Each provider opens its own graphical configuration page. */
fun PopupSheetState.showNativeProviderCredentialsSheet() {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(
        buttonBar = { SheetPillButton(text = "Done", onClick = { handle?.dismiss() }) },
        tag = "mochy-native-provider-connections",
    ) {
        val overlay = LocalZoomOutOverlayState.current
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            SheetTitle("Provider connections")
            Text(
                "Credentials are optional. Every provider stays available in the share menu even when you skip setup.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            nativeCredentialProviders.forEach { provider ->
                ProviderConnectionRow(provider) { overlay.showNativeProviderCredentialSheet(provider) }
            }
        }
    }
}

private fun PopupSheetState.showNativeProviderCredentialSheet(provider: StreamingPlatform) {
    var handle: PopupSheetHandle? = null
    handle = showWithHandle(
        buttonBar = { SheetPillButton(text = "Done", onClick = { handle?.dismiss() }) },
        tag = "mochy-native-provider-${provider.id}",
    ) {
        NativeProviderCredentialsContent(provider)
    }
}

@Composable
private fun ProviderConnectionRow(provider: StreamingPlatform, onClick: () -> Unit) {
    val description = "Optional TIDAL Client ID and Client Secret; search links work without credentials."
    val actionLabel = "Configure"
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(resolvedSheetRowCorner())).background(resolvedSheetRowSurface())
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(provider.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(actionLabel, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
        }
        Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
    }
}

@Composable
private fun NativeProviderCredentialsContent(provider: StreamingPlatform) {
    var clientId by rememberPreference(NativeTidalClientIdKey, "")
    var clientSecret by rememberPreference(NativeTidalClientSecretKey, "")
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetTitle("TIDAL API credentials")
        Text(
            "Credentials are optional. Without them Mochy provides a TIDAL search link. With Client ID and Client Secret, Mochy uses the TIDAL Client Credentials grant and returns only verified catalog matches.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
        )
        CredentialTextField("Client ID", clientId, { clientId = it }, "TIDAL application Client ID", "https://developer.tidal.com/")
        CredentialTextField("Client Secret", clientSecret, { clientSecret = it }, "TIDAL application Client Secret", "https://developer.tidal.com/")
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CredentialTextField(label: String, value: String, onValue: (String) -> Unit, hint: String, docs: String) {
    val context = LocalContext.current
    var reveal by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(resolvedSheetRowCorner())).background(resolvedSheetRowSurface())
                .padding(start = 15.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                BasicTextField(
                    value = value,
                    onValueChange = onValue,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp),
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    decorationBox = { innerTextField ->
                        Box {
                            if (value.isEmpty()) Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), fontSize = 14.sp)
                            innerTextField()
                        }
                    },
                )
            }
            Text(if (reveal) "Hide" else "Show", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                modifier = Modifier.clickable { reveal = !reveal }.padding(horizontal = 3.dp, vertical = 8.dp))
            Text("Clear", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                modifier = Modifier.clickable { onValue("") }.padding(horizontal = 3.dp, vertical = 8.dp))
        }
        Text("Open official setup guide", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
            modifier = Modifier.clickable { openProviderDocs(context, docs) })
    }
}

@Composable
private fun ProviderCredentialGroup(
    name: String,
    description: String,
    clientId: String,
    onClientId: (String) -> Unit,
    token: String,
    onToken: (String) -> Unit,
    tokenLabel: String,
    openDocs: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    var revealToken by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(name, color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp)
        Text(description, color = Color.White.copy(alpha = 0.62f), fontSize = 12.sp)
        OutlinedTextField(
            value = clientId, onValueChange = onClientId, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Client ID / Application ID") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        )
        OutlinedTextField(
            value = token, onValueChange = onToken, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(tokenLabel) },
            visualTransformation = if (revealToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Clear", color = Color.White.copy(alpha = 0.7f), modifier = Modifier.clickable { onToken("") }.padding(horizontal = 4.dp))
                    Text(if (revealToken) "Hide" else "Show", color = Color.White.copy(alpha = 0.75f), modifier = Modifier.clickable { revealToken = !revealToken }.padding(horizontal = 4.dp))
                }
            },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onConnect) { Text("Connect with $name") }
            OutlinedButton(onClick = onDisconnect, enabled = token.isNotBlank()) { Text("Disconnect") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text("Open official developer docs", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.clickable(onClick = openDocs).padding(vertical = 6.dp))
        }
    }
}

private fun openProviderDocs(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
