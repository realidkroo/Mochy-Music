// settings' front page for a look with its own settings style: the same categories as mochy's list, as rows on a few grouped cards

package com.mochyy.mochymusic.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.skin.SkinSettings
import com.mochyy.mochymusic.modules.browser.ModuleFeed
import com.mochyy.mochymusic.ui.component.LookSettingsArrow
import com.mochyy.mochymusic.ui.component.LookSettingsCard
import com.mochyy.mochymusic.ui.component.LookSettingsRow
import com.mochyy.mochymusic.ui.component.SettingsItem
import com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute
import com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerRoute
import com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationsRoute
import com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute
import com.mochyy.mochymusic.ui.screens.settings.modules.LookModulePages

/** one page of settings: where it goes, its name and its icon */
internal class SettingsCategory(val route: String, @StringRes val title: Int, @DrawableRes val icon: Int)

// what belongs together, in the order mochy's own list has them
private val SettingsFrontGroups: List<List<SettingsCategory>> = listOf(
    listOf(
        SettingsCategory("audio_lab", R.string.settings_audio_lab_category, R.drawable.equalizer),
        SettingsCategory("audio_quality", R.string.lab_audio_quality, R.drawable.graphic_eq),
        SettingsCategory(PlaybackSettingsRoute, R.string.settings_playback_category, R.drawable.play),
        SettingsCategory(NowPlayingSettingsRoute, R.string.settings_now_playing, R.drawable.lyrics),
    ),
    listOf(
        SettingsCategory("general_settings", R.string.settings_app_behaviour, R.drawable.settings),
        SettingsCategory("customisation_settings", R.string.settings_customisation_category, R.drawable.palette),
        SettingsCategory("storage_settings", R.string.storage, R.drawable.storage),
        SettingsCategory(SecuritySettingsRoute, R.string.security_settings, R.drawable.security),
    ),
    listOf(
        SettingsCategory(IntegrationsRoute, R.string.integrations, R.drawable.integration),
        SettingsCategory(DeviceIntegrationRoute, R.string.devices_title, R.drawable.cast_connected),
        SettingsCategory("modules", R.string.settings_modules_category, R.drawable.library_add),
        SettingsCategory(AppManagerRoute, R.string.app_manager, R.drawable.network_node),
    ),
)

@Composable
internal fun LookSettingsFront(look: SkinSettings, open: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(look.gap)) {
        LookModulePages(look, open)
        var place = 0
        SettingsFrontGroups.forEach { group ->
            LookSettingsCard(look) {
                group.forEachIndexed { index, category -> CategoryRow(look, category, index > 0, place++, open) }
                if (group.any { it.route == "modules" } && ModuleFeed.FeedUrl.isNotBlank()) {
                    CategoryRow(look, StoreCategory, line = true, place++, open)
                }
            }
        }
    }
}

private val StoreCategory = SettingsCategory(ModuleBrowserRoute, R.string.settings_module_store, R.drawable.puzzle)

@Composable
private fun CategoryRow(look: SkinSettings, category: SettingsCategory, line: Boolean, place: Int, open: (String) -> Unit) {
    val item = SettingsItem(
        icon = painterResource(category.icon),
        title = { Text(stringResource(category.title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        onClick = { open(category.route) },
        trailingContent = { LookSettingsArrow(look) },
    )
    LookSettingsRow(look, item, line, place = place)
}
