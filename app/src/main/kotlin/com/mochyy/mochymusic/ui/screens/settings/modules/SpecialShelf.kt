// what's on offer right now, on top of the special shelf, for whoever said no at launch and changed their mind

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.mochyy.mochymusic.modules.ModuleEntry
import com.mochyy.mochymusic.modules.special.SpecialInstall
import com.mochyy.mochymusic.modules.special.SpecialPack
import com.mochyy.mochymusic.ui.launch.DownloadButton
import com.mochyy.mochymusic.ui.launch.facts
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.viewmodels.ModulesViewModel
import kotlinx.coroutines.launch

/** the packs on offer today that aren't on this phone yet, or are in an older version */
internal fun missingSpecials(offered: List<SpecialPack>, installed: List<ModuleEntry>): List<SpecialPack> = offered.filter { pack ->
    val here = installed.firstOrNull { it.id == pack.moduleId } ?: return@filter true
    here.module.info.version != pack.version
}

@Composable
internal fun SpecialShelf(installed: List<ModuleEntry>, viewModel: ModulesViewModel) {
    val offered by viewModel.specials.offered.collectAsState()
    val missing = remember(offered, installed) { missingSpecials(offered, installed) }
    if (missing.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        missing.forEach { pack -> SpecialCard(pack, viewModel) }
    }
    Spacer(Modifier.height(14.dp))
}

@Composable
private fun SpecialCard(pack: SpecialPack, viewModel: ModulesViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember(pack.id) { mutableStateOf(false) }
    var failed by remember(pack.id) { mutableStateOf<Int?>(null) }
    val progress = remember(pack.id) { mutableFloatStateOf(0f) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(CardColor)) {
        pack.picture?.let { picture ->
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                Image(remember(picture) { picture.asImageBitmap() }, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to CardColor)))
            }
        }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 18.dp)) {
            Text(pack.name, fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.02).em, color = Color.White)
            Spacer(Modifier.height(2.dp))
            Text(
                failed?.let { stringResource(it) } ?: pack.facts(context),
                fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 16.sp,
                color = if (failed != null) Color(0xFFFF8A80) else Color(0xFF8A8A8E),
            )
            Spacer(Modifier.height(14.dp))
            DownloadButton(
                loading = loading,
                retry = failed != null,
                progress = { progress.floatValue },
                onClick = {
                    loading = true
                    failed = null
                    progress.floatValue = 0f
                    scope.launch {
                        val result = viewModel.specials.install(pack) { progress.floatValue = it }
                        failed = (result as? SpecialInstall.Failed)?.message
                        loading = false
                    }
                },
            )
        }
    }
}

private val CardColor = Color(0xFF1A1A1D)
