// the pages switched-on modules put in settings, each a row under modules with the module's own icon

package com.mochyy.mochymusic.ui.screens.settings.modules

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.di.ModulesEntryPoint
import com.mochyy.mochymusic.modules.skin.SkinSettings
import com.mochyy.mochymusic.ui.component.LookSettingsArrow
import com.mochyy.mochymusic.ui.component.LookSettingsCard
import com.mochyy.mochymusic.ui.component.LookSettingsRow
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.component.containerTransformSource
import com.mochyy.mochymusic.ui.screens.settings.SettingsGridCardCornerRadius
import com.mochyy.mochymusic.ui.screens.settings.settingsCardTransformKey
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import dagger.hilt.android.EntryPointAccessors

private val BubbleColor = Color(0xFF1C1C1E)
private val SelectedBubbleColor = Color(0xFF3A3A3E)
private val GridCardColor = Color(0xFF171718)
private val GridSelectedCardColor = Color(0xFF2B2B2F)
private val GridCardShape by squarable { RoundedCornerShape(SettingsGridCardCornerRadius) }
private val BubbleShape by squarable { RoundedCornerShape(22.dp) }
private val GridIconShape by squarable { RoundedCornerShape(16.dp) }

@Composable
fun ModuleSettingsPages(open: (String) -> Unit, selected: String? = null) {
    val rows = rememberModuleSettingsRows()
    rows.forEach { row ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(BubbleShape)
                .background(if (selected == row.route) SelectedBubbleColor else BubbleColor)
                .clickable { open(row.route) }
                .padding(horizontal = 16.dp),
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF333338)), contentAlignment = Alignment.Center) {
                ModuleLogo(row.moduleId, row.moduleName, size = 40, corner = 0.5f)
                if (row.icon != null) {
                    AsyncImage(
                        model = artModel(row.icon),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(row.title, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(row.subtitle, fontFamily = InterFontFamily, fontSize = 12.sp, color = Color.White.copy(alpha = 0.55f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** the same pages on one of a look's cards, nothing at all without any */
@Composable
internal fun LookModulePages(look: SkinSettings, open: (String) -> Unit) {
    val rows = rememberModuleSettingsRows()
    if (rows.isEmpty()) return
    LookSettingsCard(look) { rows.forEachIndexed { index, row -> LookModulePageRow(look, row, line = index > 0, open) } }
}

// a module's page as one of the look's rows, its own icon where the others have theirs
@Composable
private fun LookModulePageRow(look: SkinSettings, row: SettingsPageRow, line: Boolean, open: (String) -> Unit) {
    val item = SettingsItem(
        icon = if (row.icon != null) rememberAsyncImagePainter(artModel(row.icon)) else painterResource(R.drawable.puzzle),
        tintIcon = row.icon == null,
        title = { Text(row.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        onClick = { open(row.route) },
        trailingContent = { LookSettingsArrow(look) },
    )
    LookSettingsRow(look, item, line, place = row.moduleId.hashCode())
}

@Composable
fun ModuleSettingsGridPages(
    open: (String) -> Unit,
    selected: String? = null,
    enableExpandTransform: Boolean = false,
) {
    val rows = rememberModuleSettingsRows()
    rows.forEach { row ->
        val transformKey = if (enableExpandTransform) settingsCardTransformKey(row.route) else null
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(108.dp)
                .then(
                    if (transformKey != null) {
                        Modifier.containerTransformSource(transformKey, cornerRadius = SettingsGridCardCornerRadius)
                    } else {
                        Modifier
                    },
                )
                .clip(GridCardShape)
                .background(if (selected == row.route) GridSelectedCardColor else GridCardColor)
                .clickable { open(row.route) }
                .padding(horizontal = 16.dp, vertical = 15.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(56.dp)
                    .clip(GridIconShape),
                contentAlignment = Alignment.Center,
            ) {
                ModuleLogo(row.moduleId, row.moduleName, size = 56, corner = 0.28f)
                if (row.icon != null) {
                    AsyncImage(
                        model = artModel(row.icon),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp),
                    )
                }
            }
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(end = 72.dp)) {
                Text(
                    row.title,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    row.subtitle,
                    fontFamily = InterFontFamily,
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun rememberModuleSettingsRows(): List<SettingsPageRow> {
    //this shi is vibecoded bruh the module registry is a dagger entry point, so we can get it from the application context and then read its entries to find the modules that have pages in settings
    val context = LocalContext.current
    val registry = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, ModulesEntryPoint::class.java).moduleRegistry()
    }
    val entries by registry.entries.collectAsState()
    //prabowo anjingggggg
    return remember(entries) {
        entries.filter { it.active }.flatMap { entry ->
            val skin = (registry.module(entry.id) as? com.mochyy.mochymusic.modules.skin.SkinSource)?.skin
            skin?.pages.orEmpty().filter { it.inSettings }.map { page ->
                // the page's own icon, else its module's
                val icon = page.icon?.let { path -> skin?.resolve(path)?.let { if (it is java.io.File) it.path else it.toString() } } ?: entry.icon
                SettingsPageRow(modulePageRoute(entry.id, page.id), page.title, page.subtitle ?: entry.module.info.name, icon, entry.id, entry.module.info.name)
            }
        }
    }
}

private class SettingsPageRow(val route: String, val title: String, val subtitle: String, val icon: String?, val moduleId: String, val moduleName: String)
