// SettingsGridView.kt

package com.mochyy.mochymusic.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.navigation.NavBackStackEntry
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.modules.browser.ModuleFeed
import com.mochyy.mochymusic.ui.component.SettingsHighlight
import com.mochyy.mochymusic.ui.component.containerTransformSource
import com.mochyy.mochymusic.ui.component.rememberResourcePainter
import com.mochyy.mochymusic.ui.motion.spring
import com.mochyy.mochymusic.ui.screens.devices.DeviceIntegrationRoute
import com.mochyy.mochymusic.ui.screens.settings.appmanager.AppManagerRoute
import com.mochyy.mochymusic.ui.screens.settings.integrations.IntegrationsRoute
import com.mochyy.mochymusic.ui.screens.settings.modules.ModuleBrowserRoute
import com.mochyy.mochymusic.ui.screens.settings.modules.ModuleSettingsGridPages
import com.mochyy.mochymusic.ui.screens.settings.modules.ModulesRoute
import com.mochyy.mochymusic.ui.screens.settings.storage.StorageRoute
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.LookShapes
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val SettingsGridCardCornerRadius = 20.dp
private val SettingsGridCardShape by squarable { RoundedCornerShape(SettingsGridCardCornerRadius) }
private val SettingsGridCardColor = Color(0xFF171718)
private val SettingsGridCardSelectedColor = Color(0xFF2B2B2F)
private val SettingsSectionLabelColor = Color(0xFFAEAEB2)
private val SettingsCardHeight = 108.dp
private val SettingsGridGap = 10.dp

// canonical shared-element key for a settings grid card; strips optional query parameters like app_manager?focus={focus}
fun settingsCardTransformKey(route: String): String {
    val base = route.substringBefore('?')
    return "settings-card-$base"
}

/**
 * Tracks which Settings sub-page back-stack entries were opened by tapping a Grid card,
 * so the container-expand transition and predictive-back shrink only run for Grid mode
 * (never for List mode, recommendations, search results, or cross-page links).
 */
internal object SettingsGridTransition {
    private var pendingKey: String? = null
    private val openedEntries = HashMap<String, String>()

    fun arm(route: String) {
        val key = settingsCardTransformKey(route)
        pendingKey = key
        com.mochyy.mochymusic.ui.component.armContainerTransformKey(key)
    }

    fun clearPending() {
        pendingKey = null
    }

    fun claimForEntry(entry: NavBackStackEntry, route: String?): Boolean {
        if (route == null) return false
        val key = settingsCardTransformKey(route)
        if (openedEntries[entry.id] == key) return true
        if (pendingKey == key) {
            pendingKey = null
            openedEntries[entry.id] = key
            val observer = object : LifecycleEventObserver {
                override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
                    if (event == Lifecycle.Event.ON_DESTROY) {
                        openedEntries.remove(entry.id)
                        source.lifecycle.removeObserver(this)
                    }
                }
            }
            entry.lifecycle.addObserver(observer)
            return true
        }
        return false
    }

    fun keyForEntry(entryId: String): String? = openedEntries[entryId]
}

internal fun LazyListScope.settingsGridItems(
    recommendations: List<RecommendedSetting>,
    selected: String?,
    enableExpandTransform: Boolean,
    open: (String) -> Unit,
    openFromGridCard: (String) -> Unit,
    itemModifier: Modifier = Modifier,
) {
    if (recommendations.isNotEmpty()) {
        item(key = "grid_recommendations", contentType = "grid_recommendations") {
            Column(modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                SettingsGridSectionTitle(
                    text = stringResource(R.string.settings_grid_section_recommendations),
                    topPadding = 2.dp,
                )
                GridRecommendationsCard(
                    recommendations = recommendations,
                    open = open,
                )
            }
        }
    }

    item(key = "grid_audio", contentType = "grid_audio") {
        Column(modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            SettingsGridSectionTitle(
                text = stringResource(R.string.settings_grid_section_audio),
                topPadding = if (recommendations.isNotEmpty()) 22.dp else 2.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(SettingsGridGap)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
                ) {
                    SettingsGridCard(
                        title = stringResource(R.string.settings_audio_lab_category),
                        iconRes = R.drawable.equalizer,
                        selected = selected == "audio_lab",
                        transformKey = if (enableExpandTransform) settingsCardTransformKey("audio_lab") else null,
                        onClick = { openFromGridCard("audio_lab") },
                        modifier = Modifier.weight(1f),
                        artwork = { AudioLabCardArtwork() },
                    )
                    SettingsGridCard(
                        title = stringResource(R.string.settings_playback_category),
                        iconRes = R.drawable.play,
                        selected = selected == PlaybackSettingsRoute,
                        transformKey = if (enableExpandTransform) settingsCardTransformKey(PlaybackSettingsRoute) else null,
                        onClick = { openFromGridCard(PlaybackSettingsRoute) },
                        modifier = Modifier.weight(1f),
                        artwork = { PlaybackCardArtwork() },
                    )
                }
                SettingsGridCard(
                    title = stringResource(R.string.lab_audio_quality),
                    iconRes = R.drawable.graphic_eq,
                    selected = selected == "audio_quality",
                    transformKey = if (enableExpandTransform) settingsCardTransformKey("audio_quality") else null,
                    onClick = { openFromGridCard("audio_quality") },
                    modifier = Modifier.fillMaxWidth(),
                    artwork = { AudioQualityCardArtwork() },
                )
            }
        }
    }

    item(key = "grid_behaviour_looks", contentType = "grid_behaviour_looks") {
        Column(modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            SettingsGridSectionTitle(
                text = stringResource(R.string.settings_grid_section_behaviour_looks),
            )
            SettingsGridCard(
                title = stringResource(R.string.settings_customisation_category),
                iconRes = R.drawable.palette,
                selected = selected == "customisation_settings",
                transformKey = if (enableExpandTransform) settingsCardTransformKey("customisation_settings") else null,
                onClick = { openFromGridCard("customisation_settings") },
                modifier = Modifier.fillMaxWidth(),
                artwork = { CustomisationsCardArtwork() },
            )
        }
    }

    item(key = "grid_player_manager", contentType = "grid_pair") {
        Row(
            modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = SettingsGridGap),
            horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
        ) {
            SettingsGridCard(
                title = stringResource(R.string.settings_now_playing),
                iconRes = R.drawable.lyrics,
                selected = selected == NowPlayingSettingsRoute,
                transformKey = if (enableExpandTransform) settingsCardTransformKey(NowPlayingSettingsRoute) else null,
                onClick = { openFromGridCard(NowPlayingSettingsRoute) },
                modifier = Modifier.weight(1f),
                artwork = { NowPlayingCardArtwork() },
            )
            SettingsGridCard(
                title = stringResource(R.string.app_manager),
                iconRes = R.drawable.network_node,
                selected = selected == AppManagerRoute,
                transformKey = if (enableExpandTransform) settingsCardTransformKey(AppManagerRoute) else null,
                onClick = { openFromGridCard(AppManagerRoute) },
                modifier = Modifier.weight(1f),
                artwork = { AppManagerCardArtwork() },
            )
        }
    }

    item(key = "grid_behaviour_security", contentType = "grid_pair") {
        Row(
            modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = SettingsGridGap),
            horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
        ) {
            SettingsGridCard(
                title = stringResource(R.string.settings_app_behaviour),
                iconRes = R.drawable.settings,
                selected = selected == "general_settings",
                transformKey = if (enableExpandTransform) settingsCardTransformKey("general_settings") else null,
                onClick = { openFromGridCard("general_settings") },
                modifier = Modifier.weight(1f),
                artwork = { AppBehaviourCardArtwork() },
            )
            SettingsGridCard(
                title = stringResource(R.string.security_settings),
                iconRes = R.drawable.security,
                selected = selected == SecuritySettingsRoute,
                transformKey = if (enableExpandTransform) settingsCardTransformKey(SecuritySettingsRoute) else null,
                onClick = { openFromGridCard(SecuritySettingsRoute) },
                modifier = Modifier.weight(1f),
                artwork = { SecurityCardArtwork() },
            )
        }
    }

    item(key = "grid_integrations", contentType = "grid_integrations") {
        Column(modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            SettingsGridSectionTitle(
                text = stringResource(R.string.settings_grid_section_integrations_module),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
            ) {
                SettingsGridCard(
                    title = stringResource(R.string.integrations),
                    iconRes = R.drawable.integration,
                    selected = selected == IntegrationsRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(IntegrationsRoute) else null,
                    onClick = { openFromGridCard(IntegrationsRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { IntegrationsCardArtwork() },
                )
                SettingsGridCard(
                    title = stringResource(R.string.settings_modules_category),
                    iconRes = R.drawable.library_add,
                    selected = selected == ModulesRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(ModulesRoute) else null,
                    onClick = { openFromGridCard(ModulesRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { ModuleManagerCardArtwork() },
                )
            }
        }
    }

    item(key = "grid_devices", contentType = "grid_devices") {
        Column(
            modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = SettingsGridGap),
            verticalArrangement = Arrangement.spacedBy(SettingsGridGap),
        ) {
            // device integration opens as an overlay sheet so it skips the page morph
            SettingsGridCard(
                title = stringResource(R.string.devices_title),
                iconRes = R.drawable.cast_connected,
                selected = false,
                transformKey = null,
                onClick = { open(DeviceIntegrationRoute) },
                modifier = Modifier.fillMaxWidth(),
                artwork = { DeviceIntegrationCardArtwork() },
            )

            if (ModuleFeed.FeedUrl.isNotBlank()) {
                SettingsGridCard(
                    title = stringResource(R.string.settings_module_store),
                    iconRes = R.drawable.puzzle,
                    selected = selected == ModuleBrowserRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(ModuleBrowserRoute) else null,
                    onClick = { openFromGridCard(ModuleBrowserRoute) },
                    modifier = Modifier.fillMaxWidth(),
                    artwork = {
                        Image(
                            painter = rememberResourcePainter(R.drawable.mochy_discord),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 18.dp, top = 8.dp)
                                .fillMaxHeight(),
                        )
                    },
                )
            }

            ModuleSettingsGridPages(
                open = openFromGridCard,
                selected = selected,
                enableExpandTransform = enableExpandTransform,
            )
        }
    }

    item(key = "grid_app_usage", contentType = "grid_app_usage") {
        Column(modifier = itemModifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            SettingsGridSectionTitle(
                text = stringResource(R.string.settings_grid_section_app_usage),
            )
            SettingsGridCard(
                title = stringResource(R.string.settings_storage_manager),
                iconRes = R.drawable.storage,
                selected = selected == StorageRoute,
                transformKey = if (enableExpandTransform) settingsCardTransformKey(StorageRoute) else null,
                onClick = { openFromGridCard(StorageRoute) },
                modifier = Modifier.fillMaxWidth(),
                artwork = { StorageCardArtwork() },
            )
        }
    }
}

@Composable
internal fun SettingsGridContent(
    recommendations: List<RecommendedSetting>,
    selected: String?,
    enableExpandTransform: Boolean,
    open: (String) -> Unit,
    openFromGridCard: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        // Recommendations
        if (recommendations.isNotEmpty()) {
            SettingsGridSectionTitle(
                text = stringResource(R.string.settings_grid_section_recommendations),
                topPadding = 2.dp,
            )
            GridRecommendationsCard(
                recommendations = recommendations,
                open = open,
            )
        }

        // Audio Stuff
        SettingsGridSectionTitle(
            text = stringResource(R.string.settings_grid_section_audio),
            topPadding = if (recommendations.isNotEmpty()) 22.dp else 2.dp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
        ) {
            SettingsGridCard(
                title = stringResource(R.string.settings_audio_lab_category),
                iconRes = R.drawable.equalizer,
                selected = selected == "audio_lab",
                transformKey = if (enableExpandTransform) settingsCardTransformKey("audio_lab") else null,
                onClick = { openFromGridCard("audio_lab") },
                modifier = Modifier.weight(1f),
                artwork = { AudioLabCardArtwork() },
            )
            SettingsGridCard(
                title = stringResource(R.string.settings_playback_category),
                iconRes = R.drawable.play,
                selected = selected == PlaybackSettingsRoute,
                transformKey = if (enableExpandTransform) settingsCardTransformKey(PlaybackSettingsRoute) else null,
                onClick = { openFromGridCard(PlaybackSettingsRoute) },
                modifier = Modifier.weight(1f),
                artwork = { PlaybackCardArtwork() },
            )
        }

        // App Behaviour and looks
        SettingsGridSectionTitle(
            text = stringResource(R.string.settings_grid_section_behaviour_looks),
        )
        Column(verticalArrangement = Arrangement.spacedBy(SettingsGridGap)) {
            SettingsGridCard(
                title = stringResource(R.string.settings_customisation_category),
                iconRes = R.drawable.palette,
                selected = selected == "customisation_settings",
                transformKey = if (enableExpandTransform) settingsCardTransformKey("customisation_settings") else null,
                onClick = { openFromGridCard("customisation_settings") },
                modifier = Modifier.fillMaxWidth(),
                artwork = { CustomisationsCardArtwork() },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
            ) {
                SettingsGridCard(
                    title = stringResource(R.string.settings_now_playing),
                    iconRes = R.drawable.lyrics,
                    selected = selected == NowPlayingSettingsRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(NowPlayingSettingsRoute) else null,
                    onClick = { openFromGridCard(NowPlayingSettingsRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { NowPlayingCardArtwork() },
                )
                SettingsGridCard(
                    title = stringResource(R.string.app_manager),
                    iconRes = R.drawable.network_node,
                    selected = selected == AppManagerRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(AppManagerRoute) else null,
                    onClick = { openFromGridCard(AppManagerRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { AppManagerCardArtwork() },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
            ) {
                SettingsGridCard(
                    title = stringResource(R.string.settings_app_behaviour),
                    iconRes = R.drawable.settings,
                    selected = selected == "general_settings",
                    transformKey = if (enableExpandTransform) settingsCardTransformKey("general_settings") else null,
                    onClick = { openFromGridCard("general_settings") },
                    modifier = Modifier.weight(1f),
                    artwork = { AppBehaviourCardArtwork() },
                )
                SettingsGridCard(
                    title = stringResource(R.string.security_settings),
                    iconRes = R.drawable.security,
                    selected = selected == SecuritySettingsRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(SecuritySettingsRoute) else null,
                    onClick = { openFromGridCard(SecuritySettingsRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { SecurityCardArtwork() },
                )
            }
        }

        // Integrations & module
        SettingsGridSectionTitle(
            text = stringResource(R.string.settings_grid_section_integrations_module),
        )
        Column(verticalArrangement = Arrangement.spacedBy(SettingsGridGap)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsGridGap),
            ) {
                SettingsGridCard(
                    title = stringResource(R.string.integrations),
                    iconRes = R.drawable.integration,
                    selected = selected == IntegrationsRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(IntegrationsRoute) else null,
                    onClick = { openFromGridCard(IntegrationsRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { IntegrationsCardArtwork() },
                )
                SettingsGridCard(
                    title = stringResource(R.string.settings_modules_category),
                    iconRes = R.drawable.library_add,
                    selected = selected == ModulesRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(ModulesRoute) else null,
                    onClick = { openFromGridCard(ModulesRoute) },
                    modifier = Modifier.weight(1f),
                    artwork = { ModuleManagerCardArtwork() },
                )
            }

            // Device integration opens as an overlay sheet, so it does not use a page container transform
            SettingsGridCard(
                title = stringResource(R.string.devices_title),
                iconRes = R.drawable.cast_connected,
                selected = false,
                transformKey = null,
                onClick = { open(DeviceIntegrationRoute) },
                modifier = Modifier.fillMaxWidth(),
                artwork = { DeviceIntegrationCardArtwork() },
            )

            if (ModuleFeed.FeedUrl.isNotBlank()) {
                SettingsGridCard(
                    title = stringResource(R.string.settings_module_store),
                    iconRes = R.drawable.puzzle,
                    selected = selected == ModuleBrowserRoute,
                    transformKey = if (enableExpandTransform) settingsCardTransformKey(ModuleBrowserRoute) else null,
                    onClick = { openFromGridCard(ModuleBrowserRoute) },
                    modifier = Modifier.fillMaxWidth(),
                    artwork = {
                        Image(
                            painter = rememberResourcePainter(R.drawable.mochy_discord),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 18.dp, top = 8.dp)
                                .fillMaxHeight(),
                        )
                    },
                )
            }

            ModuleSettingsGridPages(
                open = openFromGridCard,
                selected = selected,
                enableExpandTransform = enableExpandTransform,
            )
        }

        // App usage
        SettingsGridSectionTitle(
            text = stringResource(R.string.settings_grid_section_app_usage),
        )
        SettingsGridCard(
            title = stringResource(R.string.settings_storage_manager),
            iconRes = R.drawable.storage,
            selected = selected == StorageRoute,
            transformKey = if (enableExpandTransform) settingsCardTransformKey(StorageRoute) else null,
            onClick = { openFromGridCard(StorageRoute) },
            modifier = Modifier.fillMaxWidth(),
            artwork = { StorageCardArtwork() },
        )
    }
}

@Composable
private fun SettingsGridSectionTitle(
    text: String,
    topPadding: androidx.compose.ui.unit.Dp = 22.dp,
) {
    Text(
        text = text,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = SettingsSectionLabelColor,
        modifier = Modifier.padding(top = topPadding, bottom = 10.dp),
    )
}

@Composable
private fun GridRecommendationsCard(
    recommendations: List<RecommendedSetting>,
    open: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(SettingsGridCardShape)
            .background(SettingsGridCardColor),
    ) {
        recommendations.forEachIndexed { index, recommendation ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(0.8.dp)
                        .background(Color.White.copy(alpha = 0.08f)),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        recommendation.highlight?.let { SettingsHighlight.pending = it }
                        open(recommendation.route)
                    }
                    .padding(horizontal = 18.dp, vertical = 15.dp),
            ) {
                Icon(
                    painter = recommendation.icon(),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.height(7.dp))
                Text(
                    text = stringResource(recommendation.titleRes),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.settings_grid_crumb,
                        stringResource(recommendation.pageRes).lowercase(),
                    ),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun SettingsGridCard(
    title: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    transformKey: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artwork: @Composable BoxScope.() -> Unit,
) {
    val haptics = com.mochyy.mochymusic.ui.component.LocalMochyHaptics.current
    val bgColor = if (selected) SettingsGridCardSelectedColor else SettingsGridCardColor
    Box(
        modifier = modifier
            .height(SettingsCardHeight)
            .then(
                if (transformKey != null) {
                    Modifier.containerTransformSource(
                        key = transformKey,
                        cornerRadius = SettingsGridCardCornerRadius,
                    )
                } else {
                    Modifier
                },
            )
            .clip(SettingsGridCardShape)
            .background(bgColor)
            .then(
                if (selected) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), SettingsGridCardShape)
                } else {
                    Modifier
                },
            )
            .clickable {
                haptics.play(com.mochyy.mochymusic.ui.component.HapticCue.TAP)
                onClick()
            },
    ) {
        artwork()
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 16.dp, bottom = 15.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp),
            )
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.5.sp,
                lineHeight = 18.sp,
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SettingsViewSwitcher(
    isGridView: Boolean,
    onSelectGrid: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = com.mochyy.mochymusic.ui.component.LocalMochyHaptics.current
    val pillWidth = 116.dp
    val pillHeight = 42.dp
    val innerPad = 4.dp
    val segmentWidth = (pillWidth - innerPad * 2) / 2
    val pillShape = remember(LookShapes.roundness) { RoundedCornerShape(21.dp) }
    val thumbShape = remember(LookShapes.roundness) { RoundedCornerShape(17.dp) }

    // keep the state object so sliding only invalidates the draw layer
    val slideFraction = animateFloatAsState(
        targetValue = if (isGridView) 0f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "settingsViewPill",
    )

    val gridDesc = stringResource(R.string.settings_view_grid)
    val listDesc = stringResource(R.string.settings_view_list)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
    ) {
        SettingsGridSectionTitle(
            text = stringResource(R.string.settings_view_label),
            topPadding = 24.dp,
        )
        Box(
            modifier = Modifier
                .size(width = pillWidth, height = pillHeight)
                .clip(pillShape)
                .background(Color(0xFF232325)),
        ) {
            // Sliding active pill indicator
            Box(
                modifier = Modifier
                    .padding(innerPad)
                    .size(width = segmentWidth, height = pillHeight - innerPad * 2)
                    .graphicsLayer {
                        translationX = slideFraction.value * size.width
                    }
                    .clip(thumbShape)
                    .background(Color(0xFF3E3E42)),
            )

            // Subtle vertical center divider matching the mockup
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(1.dp)
                    .height(16.dp)
                    .background(Color.White.copy(alpha = 0.22f)),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = gridDesc
                            selected = isGridView
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (!isGridView) haptics.play(com.mochyy.mochymusic.ui.component.HapticCue.TAP)
                            onSelectGrid(true)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (isGridView) 0.95f else 0.55f),
                        modifier = Modifier.size(18.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = listDesc
                            selected = !isGridView
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (isGridView) haptics.play(com.mochyy.mochymusic.ui.component.HapticCue.TAP)
                            onSelectGrid(false)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (!isGridView) 0.95f else 0.55f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

// --- Cached decorative vector artworks (zero per-frame allocations) ---

@Composable
private fun BoxScope.AudioLabCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val barColor = Color(0xFF42623B)
                val barW = 16.dp.toPx()
                val corner = CornerRadius(barW / 2f, barW / 2f)
                val gap = 22.dp.toPx()
                val baseX = size.width * 0.72f
                val pivot = Offset(size.width * 0.78f, size.height * 0.28f)
                onDrawBehind {
                    rotate(degrees = 20f, pivot = pivot) {
                        // left shorter bar
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(baseX - gap, -22.dp.toPx()),
                            size = Size(barW, 72.dp.toPx()),
                            cornerRadius = corner,
                        )
                        // center longest bar
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(baseX, -24.dp.toPx()),
                            size = Size(barW, 102.dp.toPx()),
                            cornerRadius = corner,
                        )
                        // right medium bar
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(baseX + gap, -18.dp.toPx()),
                            size = Size(barW, 74.dp.toPx()),
                            cornerRadius = corner,
                        )
                    }
                }
            },
    )
}

@Composable
private fun BoxScope.AudioQualityCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val accent = Color(0xFF334957)
                val muted = Color(0xFF263540)
                val barW = 7.dp.toPx()
                val gap = 12.dp.toPx()
                val corner = CornerRadius(barW / 2f, barW / 2f)
                val heights = floatArrayOf(0.26f, 0.48f, 0.72f, 0.42f, 0.86f, 0.62f, 0.34f, 0.56f, 0.30f)
                val startX = size.width - (heights.size * gap) - 18.dp.toPx()
                val midY = size.height * 0.5f
                onDrawBehind {
                    heights.forEachIndexed { index, frac ->
                        val h = size.height * frac
                        drawRoundRect(
                            color = if (index % 2 == 0) accent else muted,
                            topLeft = Offset(startX + index * gap, midY - h / 2f),
                            size = Size(barW, h),
                            cornerRadius = corner,
                        )
                    }
                }
            },
    )
}

@Composable
private fun BoxScope.PlaybackCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val color = Color(0xFF342E42)
                val w = size.width
                val h = size.height
                val p1 = Offset(w * 0.62f, h * 0.30f)
                val p2 = Offset(w * 1.10f, h * 0.34f)
                val p3 = Offset(w * 0.80f, h * 1.12f)
                val path = roundedTrianglePath(p1, p2, p3, radius = 14.dp.toPx())
                onDrawBehind {
                    drawPath(path, color = color)
                }
            },
    )
}

@Composable
private fun BoxScope.CustomisationsCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val discColor = Color(0xFF23252C)
                val topWashColor = Color(0xFF243B27)
                val redDot = Color(0xFF7B4145)
                val greenDot = Color(0xFF396C3B)
                val blueDot = Color(0xFF34357A)
                val w = size.width
                val h = size.height
                val discCenter = Offset(w * 0.84f, h * 0.34f)
                val discRadius = h * 0.86f
                val washCenter = Offset(w * 0.90f, h * 0.06f)
                val washRadius = h * 0.42f
                val dotR = 11.5.dp.toPx()
                val redPos = Offset(w * 0.72f, h * 0.35f)
                val greenPos = Offset(w * 0.80f, h * 0.62f)
                val bluePos = Offset(w * 0.91f, h * 0.65f)
                onDrawBehind {
                    drawCircle(color = discColor, radius = discRadius, center = discCenter)
                    drawCircle(color = topWashColor, radius = washRadius, center = washCenter)
                    drawCircle(color = redDot, radius = dotR, center = redPos)
                    drawCircle(color = greenDot, radius = dotR, center = greenPos)
                    drawCircle(color = blueDot, radius = dotR, center = bluePos)
                }
            },
    )
}

@Composable
private fun BoxScope.NowPlayingCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val color = Color(0xFF1A5056)
                val boxSize = 84.dp.toPx()
                val radius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                val topLeft = Offset(size.width * 0.62f, -20.dp.toPx())
                val pivot = Offset(topLeft.x + boxSize / 2f, topLeft.y + boxSize / 2f)
                onDrawBehind {
                    rotate(degrees = 12f, pivot = pivot) {
                        drawRoundRect(
                            color = color,
                            topLeft = topLeft,
                            size = Size(boxSize, boxSize),
                            cornerRadius = radius,
                        )
                    }
                }
            },
    )
}

@Composable
private fun BoxScope.AppManagerCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val color = Color(0xFF1F5424)
                val stroke = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    // thick chevron pointing toward center-left with diagonal stem matching the mockup
                    moveTo(w * 0.78f, -10.dp.toPx())
                    lineTo(w * 0.70f, h * 0.32f)
                    lineTo(w * 1.06f, h * 0.44f)
                    moveTo(w * 0.72f, h * 0.30f)
                    lineTo(w * 1.08f, -6.dp.toPx())
                }
                onDrawBehind {
                    drawPath(path, color = color, style = stroke)
                }
            },
    )
}

@Composable
private fun BoxScope.AppBehaviourCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val color = Color(0xFF33394E)
                val center = Offset(size.width * 0.88f, size.height * 0.16f)
                val outerR = 46.dp.toPx()
                val innerR = 35.dp.toPx()
                val holeR = 16.dp.toPx()
                val teeth = 8
                val gearPath = Path().apply {
                    val step = (2.0 * PI / teeth).toFloat()
                    for (i in 0 until teeth) {
                        val a0 = i * step
                        val a1 = a0 + step * 0.18f
                        val a2 = a0 + step * 0.48f
                        val a3 = a0 + step * 0.66f
                        val p0 = Offset(center.x + innerR * cos(a0), center.y + innerR * sin(a0))
                        val p1 = Offset(center.x + outerR * cos(a1), center.y + outerR * sin(a1))
                        val p2 = Offset(center.x + outerR * cos(a2), center.y + outerR * sin(a2))
                        val p3 = Offset(center.x + innerR * cos(a3), center.y + innerR * sin(a3))
                        if (i == 0) moveTo(p0.x, p0.y) else lineTo(p0.x, p0.y)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                    }
                    close()
                }
                onDrawBehind {
                    drawPath(gearPath, color = color)
                    drawCircle(color = SettingsGridCardColor, radius = holeR, center = center)
                }
            },
    )
}

@Composable
private fun BoxScope.SecurityCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val shieldColor = Color(0xFF5A3F21)
                val cx = size.width * 0.84f
                val cy = size.height * 0.72f
                val sw = 44.dp.toPx()
                val sh = 50.dp.toPx()
                val shieldPath = Path().apply {
                    moveTo(cx, cy - sh)
                    cubicTo(cx + sw * 0.55f, cy - sh * 0.85f, cx + sw, cy - sh * 0.68f, cx + sw, cy - sh * 0.52f)
                    lineTo(cx + sw, cy + sh * 0.10f)
                    cubicTo(cx + sw, cy + sh * 0.62f, cx + sw * 0.45f, cy + sh * 0.90f, cx, cy + sh * 1.06f)
                    cubicTo(cx - sw * 0.45f, cy + sh * 0.90f, cx - sw, cy + sh * 0.62f, cx - sw, cy + sh * 0.10f)
                    lineTo(cx - sw, cy - sh * 0.52f)
                    cubicTo(cx - sw, cy - sh * 0.68f, cx - sw * 0.55f, cy - sh * 0.85f, cx, cy - sh)
                    close()
                }
                val lockW = 28.dp.toPx()
                val lockH = 22.dp.toPx()
                val lockTopLeft = Offset(cx - lockW / 2f, cy - 3.dp.toPx())
                val lockCorner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                val shackleR = 9.dp.toPx()
                val shackleStroke = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round)
                val shackleRect = Rect(
                    left = cx - shackleR,
                    top = lockTopLeft.y - shackleR * 1.15f,
                    right = cx + shackleR,
                    bottom = lockTopLeft.y + shackleR * 0.85f,
                )
                val shacklePath = Path().apply {
                    arcTo(shackleRect, startAngleDegrees = 180f, sweepAngleDegrees = 180f, forceMoveTo = true)
                    lineTo(shackleRect.right, lockTopLeft.y + 3.dp.toPx())
                    moveTo(shackleRect.left, shackleRect.center.y)
                    lineTo(shackleRect.left, lockTopLeft.y + 3.dp.toPx())
                }
                onDrawBehind {
                    rotate(degrees = -12f, pivot = Offset(cx, cy)) {
                        drawPath(shieldPath, color = shieldColor)
                        drawPath(shacklePath, color = SettingsGridCardColor, style = shackleStroke)
                        drawRoundRect(
                            color = SettingsGridCardColor,
                            topLeft = lockTopLeft,
                            size = Size(lockW, lockH),
                            cornerRadius = lockCorner,
                        )
                        // keyhole dot
                        drawCircle(
                            color = shieldColor,
                            radius = 2.8.dp.toPx(),
                            center = Offset(cx, lockTopLeft.y + lockH * 0.48f),
                        )
                    }
                }
            },
    )
}

@Composable
private fun BoxScope.IntegrationsCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val color = Color(0xFF414E34)
                val stroke = Stroke(width = 6.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val cx = size.width * 0.78f
                val cy = size.height * 0.25f
                val ringR = 20.dp.toPx()
                val dotR = 7.dp.toPx()
                val stemPath = Path().apply {
                    // top stem
                    moveTo(cx, cy - ringR)
                    lineTo(cx + 3.dp.toPx(), -14.dp.toPx())
                    // upper-left branch
                    moveTo(cx - 14.dp.toPx(), -6.dp.toPx())
                    lineTo(cx - 14.dp.toPx(), 12.dp.toPx())
                    // right branch
                    moveTo(cx + ringR, cy - 3.dp.toPx())
                    lineTo(size.width + 12.dp.toPx(), cy - 10.dp.toPx())
                }
                onDrawBehind {
                    drawCircle(color = color, radius = ringR, center = Offset(cx, cy), style = stroke)
                    drawCircle(color = color, radius = dotR, center = Offset(cx, cy))
                    drawPath(stemPath, color = color, style = stroke)
                }
            },
    )
}

@Composable
private fun BoxScope.ModuleManagerCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val color = Color(0xFF474952)
                val cx = size.width * 0.74f
                val cy = size.height * 0.26f
                val r = 21.dp.toPx()
                val dx = r * 0.88f
                val dy = r * 0.50f
                val topFace = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + dx, cy - dy)
                    lineTo(cx, cy)
                    lineTo(cx - dx, cy - dy)
                    close()
                }
                val leftFace = Path().apply {
                    moveTo(cx - dx, cy - dy)
                    lineTo(cx, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - dx, cy + dy)
                    close()
                }
                val rightFace = Path().apply {
                    moveTo(cx + dx, cy - dy)
                    lineTo(cx, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx + dx, cy + dy)
                    close()
                }
                val seamStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val arcStroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                val arcRect = Rect(
                    left = cx - 44.dp.toPx(),
                    top = cy - 42.dp.toPx(),
                    right = cx + 44.dp.toPx(),
                    bottom = cy + 44.dp.toPx(),
                )
                onDrawBehind {
                    drawArc(
                        color = color.copy(alpha = 0.75f),
                        startAngle = -70f,
                        sweepAngle = 125f,
                        useCenter = false,
                        topLeft = arcRect.topLeft,
                        size = arcRect.size,
                        style = arcStroke,
                    )
                    drawLine(
                        color = color.copy(alpha = 0.75f),
                        start = Offset(cx - 22.dp.toPx(), -10.dp.toPx()),
                        end = Offset(cx - 8.dp.toPx(), cy - 16.dp.toPx()),
                        strokeWidth = 5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawPath(topFace, color = color)
                    drawPath(leftFace, color = color)
                    drawPath(rightFace, color = color)
                    // crisp seams separating cube faces
                    drawLine(SettingsGridCardColor, Offset(cx - dx, cy - dy), Offset(cx, cy), strokeWidth = seamStroke.width)
                    drawLine(SettingsGridCardColor, Offset(cx + dx, cy - dy), Offset(cx, cy), strokeWidth = seamStroke.width)
                    drawLine(SettingsGridCardColor, Offset(cx, cy), Offset(cx, cy + r), strokeWidth = seamStroke.width)
                }
            },
    )
}

@Composable
private fun BoxScope.DeviceIntegrationCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val frameFill = Color(0xFF1E1E21)
                val frameBorder = Color(0xFF39393E)
                val frontFill = Color(0xFF3D3D42)
                val w = size.width
                val h = size.height
                val radius = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                val backTopLeft = Offset(w * 0.54f, -14.dp.toPx())
                val backSize = Size(w * 0.28f, h * 0.66f)
                val frontTopLeft = Offset(w * 0.85f, h * 0.34f)
                val frontSize = Size(w * 0.22f, h * 0.82f)
                val borderStroke = Stroke(width = 1.6.dp.toPx())
                onDrawBehind {
                    drawRoundRect(color = frameFill, topLeft = backTopLeft, size = backSize, cornerRadius = radius)
                    drawRoundRect(
                        color = frameBorder,
                        topLeft = backTopLeft,
                        size = backSize,
                        cornerRadius = radius,
                        style = borderStroke,
                    )
                    drawRoundRect(color = frontFill, topLeft = frontTopLeft, size = frontSize, cornerRadius = radius)
                }
            },
    )
}

@Composable
private fun BoxScope.StorageCardArtwork() {
    Box(
        modifier = Modifier
            .matchParentSize()
            .drawWithCache {
                val slabColor = Color(0xFF617188)
                val topSlabColor = Color(0xFF56657A)
                val w = size.width
                val h = size.height
                val slabW = 104.dp.toPx()
                val slabH = 18.dp.toPx()
                val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                val startX = w - 76.dp.toPx()
                val pivot = Offset(w * 0.86f, h * 0.50f)
                val dotR = 2.4.dp.toPx()
                onDrawBehind {
                    rotate(degrees = 12f, pivot = pivot) {
                        // top trapezoidal/angled server cap peeking from top edge
                        drawRoundRect(
                            color = topSlabColor,
                            topLeft = Offset(startX + 4.dp.toPx(), -10.dp.toPx()),
                            size = Size(slabW, 24.dp.toPx()),
                            cornerRadius = corner,
                        )
                        // 3 stacked drive layers
                        for (i in 0..2) {
                            val y = 20.dp.toPx() + i * 24.dp.toPx()
                            drawRoundRect(
                                color = slabColor,
                                topLeft = Offset(startX, y),
                                size = Size(slabW, slabH),
                                cornerRadius = corner,
                            )
                            // subtle drive status dot on the right side
                            drawCircle(
                                color = SettingsGridCardColor,
                                radius = dotR,
                                center = Offset(startX + 64.dp.toPx(), y + slabH / 2f),
                            )
                        }
                    }
                }
            },
    )
}

private fun roundedTrianglePath(a: Offset, b: Offset, c: Offset, radius: Float): Path {
    val pts = listOf(a, b, c)
    return Path().apply {
        for (i in 0..2) {
            val prev = pts[(i + 2) % 3]
            val curr = pts[i]
            val next = pts[(i + 1) % 3]
            val toPrev = (prev - curr).normalized()
            val toNext = (next - curr).normalized()
            val start = curr + toPrev * radius
            val end = curr + toNext * radius
            if (i == 0) moveTo(start.x, start.y) else lineTo(start.x, start.y)
            quadraticTo(curr.x, curr.y, end.x, end.y)
        }
        close()
    }
}

private fun Offset.normalized(): Offset {
    val len = kotlin.math.hypot(x.toDouble(), y.toDouble()).toFloat()
    return if (len > 0.001f) Offset(x / len, y / len) else Offset.Zero
}
