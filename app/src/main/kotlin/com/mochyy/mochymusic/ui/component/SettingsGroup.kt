// SettingsGroup.kt

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mochyy.mochymusic.modules.skin.SkinSettings
import com.mochyy.mochymusic.ui.motion.MotionGroup
import com.mochyy.mochymusic.ui.motion.curved
import com.mochyy.mochymusic.ui.motion.tween
import com.mochyy.mochymusic.ui.theme.LookControls
import com.mochyy.mochymusic.ui.theme.LookTheme
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.theme.squarable
import com.mochyy.mochymusic.ui.utils.animateFloatOnChange

private val ClassicCardShape by squarable { RoundedCornerShape(20.dp) }
private val GroupedCardShape by squarable { RoundedCornerShape(28.dp) }
private val ClusterPillShape by squarable { RoundedCornerShape(22.dp) }
private val HighlightFadeSpec by curved(MotionGroup.TABS) { MotionGroup.TABS.tween<Float>(durationMillis = 450) }
private val ClusterPillSpec by curved(MotionGroup.TABS) { MotionGroup.TABS.tween<Float>(durationMillis = 300) }

enum class SettingsGroupStyle {

    Classic,

    Grouped,
}

@Composable
fun SettingsGroup(
    title: String? = null,
    items: List<SettingsItem>,
    style: SettingsGroupStyle = SettingsGroupStyle.Classic,
) {
    LookControls.settings?.let { look ->
        LookSettingsGroup(look, title, items)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
    ) {

        title?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp, top = 8.dp)
            )
        }

        when (style) {
            SettingsGroupStyle.Classic -> ClassicItems(items)
            SettingsGroupStyle.Grouped -> GroupedItems(items)
        }
    }
}

// a look's group: its header, then every row on one card with a line between them, sub-options in a pill or flat like the rest
@Composable
private fun LookSettingsGroup(look: SkinSettings, title: String?, items: List<SettingsItem>) {
    Column(Modifier.fillMaxWidth()) {
        title?.let { LookSettingsHeader(look, it, Modifier.padding(top = 8.dp)) }
        val clusters = remember(items) { clusterItems(items) }
        val first = clusters.firstOrNull { it.parent.isVisible != false }
        LookSettingsCard(look) {
            clusters.forEach { cluster ->
                VisibleSettingsRow(cluster.parent.isVisible) {
                    if (cluster.subs.isEmpty() || !look.flatSubs) ClusterRows(cluster, line = cluster !== first)
                    else Column {
                        SettingsItemRow(cluster.parent, SettingsGroupStyle.Grouped, line = cluster !== first)
                        cluster.subs.forEach { sub -> VisibleSettingsRow(sub.isVisible) { SettingsItemRow(sub, SettingsGroupStyle.Grouped, line = true) } }
                    }
                }
            }
        }
    }
}

// rows without a visibility condition never enter or leave, so they need no transition or extra layout
@Composable
internal fun VisibleSettingsRow(visible: Boolean?, content: @Composable () -> Unit) {
    if (visible == null) {
        content()
    } else {
        AnimatedVisibility(
            visible = visible,
            enter = expandVertically(animationSpec = MotionGroup.TABS.tween(300)) + fadeIn(animationSpec = MotionGroup.TABS.tween(300)),
            exit = shrinkVertically(animationSpec = MotionGroup.TABS.tween(300)) + fadeOut(animationSpec = MotionGroup.TABS.tween(300)),
        ) { content() }
    }
}

@Composable
private fun ClassicItems(items: List<SettingsItem>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        val cardColor = LookTheme.cardFill(com.mochyy.mochymusic.ui.screens.search.SearchColors.Field)
        items.forEach { item ->
            VisibleSettingsRow(item.isVisible) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = ClassicCardShape,
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    border = LookTheme.border,
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    SettingsItemRow(item = item, style = SettingsGroupStyle.Classic)
                }
            }
        }
    }
}

private class ItemCluster(
    val parent: SettingsItem,
    val subs: MutableList<SettingsItem> = mutableListOf(),
)

private fun clusterItems(items: List<SettingsItem>): List<ItemCluster> {
    val clusters = ArrayList<ItemCluster>(items.size)
    items.forEach { item ->
        if (item.isSubOption && clusters.isNotEmpty()) {
            clusters.last().subs += item
        } else {
            clusters += ItemCluster(item)
        }
    }
    return clusters
}

@Composable
private fun GroupedItems(items: List<SettingsItem>) {
    val clusters = remember(items) { clusterItems(items) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = GroupedCardShape,
        colors = CardDefaults.cardColors(
            containerColor = LookTheme.cardFill(com.mochyy.mochymusic.ui.screens.search.SearchColors.Field)
        ),
        border = LookTheme.border,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            clusters.forEach { cluster ->
                VisibleSettingsRow(cluster.parent.isVisible) {
                    ClusterRows(cluster)
                }
            }
        }
    }
}

@Composable
private fun ClusterRows(cluster: ItemCluster, line: Boolean = false) {
    // skip the animated sub-option pill container altogether when a row has no sub-options
    if (cluster.subs.isEmpty()) {
        SettingsItemRow(item = cluster.parent, style = SettingsGroupStyle.Grouped, line = line)
        return
    }
    val hasVisibleSubs = cluster.subs.any { it.isVisible != false }
    val pillProgress = animateFloatOnChange(if (hasVisibleSubs) 1f else 0f, ClusterPillSpec)
    val pillBase = LookTheme.cardFill(Color(0xFF282830))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 6.dp * pillProgress.value,
                vertical = 3.dp * pillProgress.value,
            )
            .clip(ClusterPillShape)
            .drawBehind {
                val a = pillProgress.value
                if (a > 0.002f) drawRect(pillBase.copy(alpha = pillBase.alpha * a))
            }
    ) {
        Column {
            SettingsItemRow(item = cluster.parent, style = SettingsGroupStyle.Grouped)
            cluster.subs.forEach { sub ->
                VisibleSettingsRow(sub.isVisible) {
                    SettingsItemRow(item = sub, style = SettingsGroupStyle.Grouped)
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SettingsItemRow(
    item: SettingsItem,
    style: SettingsGroupStyle,
    // the line over the row, only a look draws those
    line: Boolean = false,
) {
    // only a requested row needs placement tracking, scrolling and a highlight animation
    val key = item.highlightKey
    val highlighted = if (key != null) {
        val requested by remember(key) { derivedStateOf { SettingsHighlight.pending == key || SettingsHighlight.active == key } }
        val engaged = remember(key) { androidx.compose.runtime.mutableStateOf(false) }
        if (requested && !engaged.value) androidx.compose.runtime.SideEffect { engaged.value = true }
        requested || engaged.value
    } else false
    val highlightModifier = if (key != null && highlighted) {
        val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        val settingsScroll = LocalSettingsScroll.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        val placement = remember { SettingsPlacement() }
        val isFlashing by remember(key) { derivedStateOf { SettingsHighlight.active == key } }
        androidx.compose.runtime.LaunchedEffect(key, SettingsHighlight.pending == key || isFlashing) {
            if (SettingsHighlight.pending != key) return@LaunchedEffect
            SettingsHighlight.pending = null
            SettingsHighlight.active = key
            // let the page finish opening first, or it scrolls while still sliding in
            kotlinx.coroutines.delay(320)
            val target = placement.coords
            if (settingsScroll != null && target != null) settingsScroll.reveal(target, density) else requester.bringIntoView()
            kotlinx.coroutines.delay(2400)
            if (SettingsHighlight.active == key) SettingsHighlight.active = null
        }
        val highlightAlpha = animateFloatOnChange(if (isFlashing) 1f else 0f, HighlightFadeSpec)
        val highlightColor = MaterialTheme.colorScheme.primary
        Modifier
            .bringIntoViewRequester(requester)
            .onPlaced { placement.coords = it }
            .drawBehind {
                val a = highlightAlpha.value
                if (a > 0.01f) {
                    drawRect(color = highlightColor.copy(alpha = 0.22f * a))
                }
            }
    } else {
        Modifier
    }

    LookControls.settings?.let { look ->
        LookSettingsRow(look, item, line, highlightModifier)
        return
    }

    val haptics = LocalMochyHaptics.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(highlightModifier)
            .clickable(enabled = item.enabled && item.onClick != null) {
                item.onClick?.invoke()
                // fired after onClick so switch rows play their toggle cue and debounce catches the trailing tap
                haptics.play(HapticCue.TAP)
            }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        item.icon?.let { icon ->
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(com.mochyy.mochymusic.ui.theme.CircleShape)
                    .background(Color(0xFFE5E5EA)),
                contentAlignment = Alignment.Center
            ) {
                if (item.showBadge) {
                    BadgedBox(
                        badge = {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.error
                            )
                        }
                    ) {
                        if (item.tintIcon) {
                            Icon(
                                painter = icon,
                                contentDescription = null,
                                tint = if (!item.enabled)
                                    Color(0xFF1C1C1E).copy(alpha = 0.38f)
                                else
                                    Color(0xFF1C1C1E),
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Image(
                                painter = icon,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                } else {
                    if (item.tintIcon) {
                        Icon(
                            painter = icon,
                            contentDescription = null,
                            tint = if (!item.enabled)
                                Color(0xFF1C1C1E).copy(alpha = 0.38f)
                            else
                                Color(0xFF1C1C1E),
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Image(
                            painter = icon,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(16.dp))
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {

            val titleBaseStyle = if (style == SettingsGroupStyle.Grouped) {
                MaterialTheme.typography.titleSmall
            } else {
                MaterialTheme.typography.titleMedium
            }
            val titleColor = when {
                !item.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                style == SettingsGroupStyle.Grouped -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onSurface
            }
            ProvideTextStyle(titleBaseStyle.copy(color = titleColor)) {
                item.title()
            }

            val descColor = if (!item.enabled) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }

            if (item.descriptionText != null) {
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = item.descriptionText,
                    style = MaterialTheme.typography.labelMedium,
                    color = descColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                item.description?.let { desc ->
                    Spacer(modifier = Modifier.height(2.dp))
                    ProvideTextStyle(
                        MaterialTheme.typography.labelMedium.copy(color = descColor)
                    ) {

                        desc()
                    }
                }
            }
        }

        item.trailingContent?.let { trailing ->
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

data class SettingsItem(
    val icon: Painter? = null,
    val title: @Composable () -> Unit,
    val description: (@Composable () -> Unit)? = null,

    // a live value under the title, like the picked language or a signed-in account
    val descriptionText: String? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val showBadge: Boolean = false,
    val isHighlighted: Boolean = false,
    val tintIcon: Boolean = true,
    val iconShape: Shape? = null,
    val enabled: Boolean = true,
    val isVisible: Boolean? = null,
    val isSubOption: Boolean = false,
    /** Identifier used by settings search to flash this row when the user arrives from a result. */
    val highlightKey: String? = null,
    // the title as shown in the app's language, so a page's own search finds it in any language
    val searchText: String? = null,
    val onClick: (() -> Unit)? = null
)
