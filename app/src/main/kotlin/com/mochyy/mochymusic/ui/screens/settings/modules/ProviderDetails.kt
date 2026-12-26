package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.modules.ModuleSupport
import com.mochyy.mochymusic.modules.security.ModuleTraffic
import com.mochyy.mochymusic.modules.web.WebModule
import com.mochyy.mochymusic.ui.component.sheetHandleRoom
import com.mochyy.mochymusic.ui.player.menu.MenuSheetSurface
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.safeOpenUri
import com.mochyy.mochymusic.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun ProviderDetails(entry: ModuleEntry) {
    val support = remember(entry.module) { ModuleSupport.details(entry.module) }
    if (entry.source is com.mochyy.mochymusic.modules.ModuleSource.Link) {
        val context = LocalContext.current
        val prefs = remember(context) { context.getSharedPreferences("web_updates", android.content.Context.MODE_PRIVATE) }
        var enabled by remember(entry.id) { mutableStateOf(prefs.getBoolean(entry.id, false)) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.module_auto_web), color = Color.White, modifier = Modifier.weight(1f))
            com.mochyy.mochymusic.ui.component.AppSwitch(checked = enabled, onCheckedChange = {
                enabled = it
                prefs.edit().putBoolean(entry.id, it).apply()
            })
        }
    }
    if (support != null) {
        Text(stringResource(R.string.module_support_title, entry.module.info.name),
            color = Color.White, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Color.White.copy(alpha = 0.1f)).clickable { ModuleSupport.open(entry.module) }.padding(18.dp))
    }
    var expanded by remember(entry.module) { mutableStateOf(false) }
    val overlay = com.mochyy.mochymusic.ui.component.LocalZoomOutOverlayState.current
    var permissions by remember(entry.module) { mutableStateOf(ModuleTraffic.hosts(entry.id)) }
    val policyKey = remember(entry.module) { ModuleTraffic.policyKey(entry.id) }
    fun askToAllow(host: String) {
        var sheet: com.mochyy.mochymusic.ui.component.PopupSheetHandle? = null
        sheet = overlay.showWithHandle {
            ModuleSheetBody(onGoBack = { sheet?.dismiss() }) {
                WarningHeader(stringResource(R.string.module_allow_host, host))
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.module_allow_host_detail, entry.module.info.name, host),
                    color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, lineHeight = 20.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(24.dp))
                com.mochyy.mochymusic.ui.component.SheetPillButton(
                    text = stringResource(R.string.module_approve_host),
                    onClick = {
                        ModuleTraffic.setAllowed(entry.id, host, true, policyKey)
                        permissions = ModuleTraffic.hosts(entry.id)
                        sheet?.dismiss()
                    },
                )
            }
        }
    }
    Column(Modifier.padding(vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
        .background(Color.White.copy(alpha = 0.08f)).clickable {
            expanded = !expanded
            permissions = ModuleTraffic.hosts(entry.id)
        }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.module_traffic), fontWeight = FontWeight.SemiBold, color = Color.White,
                modifier = Modifier.weight(1f))
            Text(if (expanded) "−" else "+", fontSize = 21.sp, color = Color.White)
        }
        val hosts = ModuleTraffic.recent(entry.id)
        Text(if (hosts.isEmpty()) stringResource(R.string.module_traffic_empty)
            else hosts.take(if (expanded) 8 else 1).joinToString("\n"),
            fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
        if (expanded && permissions.isNotEmpty()) {
            Text(stringResource(R.string.module_network_permissions), color = Color.White,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp))
            permissions.forEach { (host, allowed) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(host, modifier = Modifier.weight(1f), color = Color.White, fontSize = 14.sp)
                    com.mochyy.mochymusic.ui.component.AppSwitch(checked = allowed, onCheckedChange = { on ->
                        if (on) askToAllow(host) else {
                            ModuleTraffic.setAllowed(entry.id, host, false, policyKey)
                            permissions = ModuleTraffic.hosts(entry.id)
                        }
                    })
                }
            }
        }
    }
}

@Composable
internal fun ProviderSupportPrompt(busy: Boolean) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val modules = LocalPlayerConnection.current?.service?.sourceModules
    val pending by ModuleSupport.pending.collectAsState()
    var shown by remember { mutableStateOf<ModuleSupport.Request?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pending, busy, shown, modules) {
        val request = pending ?: return@LaunchedEffect
        if (shown != null || (!request.manual && (busy || modules == null))) return@LaunchedEffect
        if (!request.manual) delay(850)
        if (ModuleSupport.pending.value !== request) return@LaunchedEffect
        if (!request.manual && (modules?.module(request.module.info.id) !== request.module ||
                !modules.isEnabled(request.module.info.id))) {
            ModuleSupport.pending.compareAndSet(request, null)
            return@LaunchedEffect
        }
        val accepted = ModuleSupport.claim(context.dataStore, request)
        if (ModuleSupport.pending.compareAndSet(request, null) && accepted) shown = request
    }
    val request = shown ?: return
    val module = request.module
    val config = remember(module) { ModuleSupport.details(module) } ?: return
    val destination = config.url.toHttpUrlOrNull() ?: return
    val icon by produceState<ByteArray?>(null, module) {
        val url = config.icon ?: return@produceState
        value = withContext(Dispatchers.IO) { runCatching { (module as? WebModule)?.supportIcon(url) }.getOrNull() }
    }
    MenuSheetSurface(onDismiss = { shown = null }, wrapHeight = true) { _ ->
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(top = sheetHandleRoom()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (icon != null) coil3.compose.AsyncImage(model = icon, contentDescription = null,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(16.dp)))
            else ModuleLogo(module.info.id, module.info.name, size = 64)
            Text(stringResource(R.string.module_support_title, module.info.name), color = Color.White,
                fontWeight = FontWeight.Bold, fontSize = 20.sp, textAlign = TextAlign.Center)
            config.message?.take(320)?.let { Text(it, color = Color.White, textAlign = TextAlign.Center) }
            Text(config.label?.take(48).orEmpty().ifBlank { stringResource(R.string.module_support_visit, destination.host) },
                fontWeight = FontWeight.Bold, color = Color.Black, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).clickable {
                    shown = null
                    uri.safeOpenUri(context, destination.toString())
                }.padding(16.dp))
            Text(destination.host, color = Color.LightGray, fontSize = 13.sp)
            Text(stringResource(R.string.module_support_later), color = Color.White,
                modifier = Modifier.clickable { shown = null }.padding(10.dp))
            if (!request.manual) Text(stringResource(R.string.module_support_mute), color = Color.LightGray,
                modifier = Modifier.clickable {
                    scope.launch { ModuleSupport.mute(context.dataStore, module.info.id) }
                    shown = null
                }.padding(10.dp))
        }
    }
}
