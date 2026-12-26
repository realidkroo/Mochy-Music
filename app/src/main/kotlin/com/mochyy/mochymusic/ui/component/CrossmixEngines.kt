// the listeners crossmix can hear songs with: mochy's own, then every crossmix pack that's switched on

package com.mochyy.mochymusic.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.mochyy.mochymusic.LocalPlayerConnection
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.module.bridge.BridgedModule
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.ui.player.info.ModuleIcon
import com.mochyy.mochymusic.ui.screens.setup.onboarding.SquircleShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/** one listener to pick; mochy's own has a blank id, the way it's saved */
internal class CrossmixEngineOption(val id: String, val name: String)

/** mochy's own first; on its own while no crossmix pack is on, and then there's nothing to pick */
@Composable
internal fun rememberCrossmixEngines(): List<CrossmixEngineOption> {
    val modules = LocalPlayerConnection.current?.service?.sourceModules
    val entries by (modules?.entries ?: remember { MutableStateFlow(emptyList<ModuleEntry>()) }).collectAsState()
    // the list stays empty until something asks for it, and opening the modules reads their files
    LaunchedEffect(modules) {
        if (modules != null && modules.entries.value.isEmpty()) withContext(Dispatchers.IO) { modules.refresh() }
    }
    val builtIn = stringResource(R.string.crossmix_engine_mochy)
    return remember(entries, builtIn) {
        listOf(CrossmixEngineOption("", builtIn)) +
            entries.filter { it.active && (it.module as? BridgedModule)?.supportsCrossmix == true }
                .map { CrossmixEngineOption(it.id, it.module.info.name) }
    }
}

/** where [id] sits in the list; a pack that's gone or switched off reads as mochy's own, which is what really listens then */
internal fun List<CrossmixEngineOption>.indexOfEngine(id: String): Int = indexOfFirst { it.id == id }.coerceAtLeast(0)

/** a pack's own icon, or the mochy mark */
@Composable
internal fun CrossmixEngineIcon(engine: CrossmixEngineOption, size: Dp) {
    if (engine.id.isNotEmpty()) return ModuleIcon(engine.id, engine.name, size)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size).clip(SquircleShape).background(Color.White.copy(alpha = 0.16f)),
    ) {
        Icon(painterResource(R.drawable.ic_mochy_mark), contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
    }
}
