// a look's column of places at the start of a tablet's screen: its tabs, headings that fold their rows away, the playlists someone has, and the way to the settings at its foot (docs/wiki, your own nav bar)

package com.mochyy.mochymusic.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.AccountNameKey
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.db.entities.Playlist
import com.mochyy.mochymusic.modules.skin.ActiveBar
import com.mochyy.mochymusic.modules.skin.BarTarget
import com.mochyy.mochymusic.modules.skin.SideSection
import com.mochyy.mochymusic.modules.skin.SkinBarTab
import com.mochyy.mochymusic.modules.skin.SkinSidebar
import com.mochyy.mochymusic.ui.screens.Screens
import com.mochyy.mochymusic.ui.screens.settings.modules.modulePageRoute
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.ExactCornerShape
import com.mochyy.mochymusic.ui.theme.RoundedCornerShape
import com.mochyy.mochymusic.ui.utils.stableSystemBars
import com.mochyy.mochymusic.utils.rememberPreference

/** the colours every row is drawn in, worked out once for the whole column */
private class SideInk(val words: Color, val pictures: Color, val quiet: Color, val marker: Color, val shape: Shape)

@Composable
internal fun ModuleSidebar(
    active: ActiveBar,
    sidebar: SkinSidebar,
    navigationItems: List<Screens>,
    selectedTabRoute: String,
    /** the page on screen with its arguments filled in, and "module/page" while it's one of a module's */
    openedRoute: String?,
    currentPage: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    onOpenRoute: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** folds it up into the bar at the top, null for a column that's always out */
    onFold: (() -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = remember(sidebar, active.values, accent) {
        SideInk(
            words = sidebar.color?.onChrome(accent, active.values) ?: Color.White,
            pictures = (sidebar.iconColor ?: active.bar.active)?.onChrome(accent, active.values) ?: accent,
            quiet = sidebar.quiet?.onChrome(accent, active.values) ?: Color.White.copy(alpha = 0.5f),
            marker = sidebar.marker?.onChrome(accent, active.values) ?: Color.White.copy(alpha = 0.12f),
            shape = sidebar.corner?.let { ExactCornerShape(it) } ?: RoundedCornerShape(50),
        )
    }
    val sections = remember(sidebar, navigationItems) { sidebar.sections.map { it to slotsOf(it.items, navigationItems) } }
    val playlists = if (sidebar.sections.any(SideSection::playlists)) rememberSidePlaylists() else emptyList()
    val folded = remember { mutableStateListOf<Int>() }
    val lit = remember(sections, selectedTabRoute, openedRoute, currentPage) { litPlace(sections.flatMap { it.second }, active.skin.moduleId, selectedTabRoute, openedRoute, currentPage) }
    val ground = remember(sidebar, active.values, accent) { chromeBrush(sidebar.fill.ifEmpty { active.bar.fill }.ifEmpty { listOf(SideGround) }, sidebar.gradient, accent, active.values) }
    val top = WindowInsets.stableSystemBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.stableSystemBars.asPaddingValues().calculateBottomPadding()

    Column(modifier.width(sidebar.width).fillMaxHeight().background(ground)) {
        if (onFold != null) {
            Box(Modifier.fillMaxWidth().padding(top = top + SideButtonTop, end = SideButtonEnd), contentAlignment = Alignment.TopEnd) {
                SideButton(sidebar, active, ink, onFold)
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = if (onFold != null) 16.dp else top + 20.dp, bottom = 12.dp),
        ) {
            sections.forEachIndexed { at, (section, slots) ->
                val open = at !in folded
                if (section.title != null) {
                    item(key = "title-$at", contentType = "title") {
                        SideTitle(section.title, open, sidebar, ink) { if (open) folded += at else folded -= at }
                    }
                }
                if (open) {
                    places(at, slots, lit, active, sidebar, ink) { slot ->
                        when (val target = slot.tab.target) {
                            is BarTarget.Tab -> slot.screen?.let { onItemClick(it, it.route == selectedTabRoute && lit === slot) }
                            is BarTarget.Page -> onOpenRoute(modulePageRoute(active.skin.moduleId, target.id))
                            is BarTarget.Route -> onOpenRoute(target.route)
                            is BarTarget.Action, BarTarget.Sidebar -> Unit
                        }
                    }
                    if (section.playlists) {
                        items(playlists, key = { "list-${it.id}" }, contentType = { "playlist" }) { playlist ->
                            val route = playlist.sideRoute()
                            SideRow(lit = openedRoute == route, words = playlist.playlist.name, sidebar, ink, onTap = { onOpenRoute(route) }) {
                                AsyncImage(
                                    model = playlist.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(sidebar.iconSize + 8.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.08f)),
                                )
                            }
                        }
                    }
                }
            }
        }
        // always there whatever the look lists, so nobody can end up without a way to the settings
        SideAccount(sidebar, ink, Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = bottom + 10.dp)) { onOpenRoute("mochy_settings") }
    }
}

@Composable
private fun SideButton(sidebar: SkinSidebar, active: ActiveBar, ink: SideInk, onFold: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val slot = remember(sidebar.icon) { BarSlot(SkinBarTab(BarTarget.Sidebar, sidebar.icon, null, null), null) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SideButtonSize)
            .pressBounce(interaction, pressedScale = 0.9f)
            .clip(CircleShape)
            .background(ink.marker)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onFold),
    ) {
        TabPicture(slot, active.bar, active, NeverLit, ink.words, ink.words, stringResource(R.string.look_sidebar_fold), size = sidebar.iconSize)
    }
}

private fun LazyListScope.places(section: Int, slots: List<BarSlot>, lit: BarSlot?, active: ActiveBar, sidebar: SkinSidebar, ink: SideInk, onOpen: (BarSlot) -> Unit) {
    items(slots, key = { "$section-${it.name}" }, contentType = { "place" }) { slot ->
        val label = slot.tab.label ?: slot.screen?.let { stringResource(it.titleId) } ?: slot.name.replaceFirstChar { it.uppercase() }
        SideRow(lit = lit === slot, words = label, sidebar, ink, onTap = { onOpen(slot) }) {
            TabPicture(slot, active.bar, active, NeverLit, ink.pictures, ink.pictures, null, size = sidebar.iconSize)
        }
    }
}

// the exact page wins over the tab it belongs to, so an open list of albums lights its own row and not the library's
private fun litPlace(slots: List<BarSlot>, moduleId: String, tab: String, route: String?, page: String?): BarSlot? {
    if (page != null) return slots.firstOrNull { slot -> (slot.tab.target as? BarTarget.Page)?.let { "$moduleId/${it.id}" == page } == true }
    return slots.firstOrNull { (it.tab.target as? BarTarget.Route)?.route == route } ?: slots.firstOrNull { it.screen?.route == tab }
}

@Composable
private fun rememberSidePlaylists(): List<Playlist> {
    val database = LocalDatabase.current
    val flow = remember(database) { database.playlistsByNameAsc() }
    val playlists by flow.collectAsState(initial = emptyList())
    return playlists
}

// a playlist saved from youtube that was never synced has no songs here, so it opens online like it does in the library
private fun Playlist.sideRoute(): String =
    if (!playlist.isEditable && songCount == 0 && playlist.remoteSongCount != 0) "online_playlist/${playlist.browseId}" else "local_playlist/$id"

@Composable
private fun SideRow(lit: Boolean, words: String, sidebar: SkinSidebar, ink: SideInk, onTap: () -> Unit, picture: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shown = animateFloatAsState(if (lit) 1f else 0f, tween(180), label = "sidePlace")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(sidebar.rowHeight)
            .clip(ink.shape)
            .drawBehind { if (shown.value > 0f) drawRect(ink.marker, alpha = shown.value) }
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onTap)
            .padding(horizontal = 12.dp),
    ) {
        Box(Modifier.width(sidebar.iconSize + 8.dp), contentAlignment = Alignment.Center) { picture() }
        Text(words, color = ink.words, fontSize = sidebar.labelSize.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SideTitle(title: String, open: Boolean, sidebar: SkinSidebar, ink: SideInk, onToggle: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val turn = animateFloatAsState(if (open) 0f else -90f, tween(220), label = "sideTitle")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .height(sidebar.rowHeight)
            .clip(ink.shape)
            .clickable(interactionSource = interaction, indication = RemoteFocus, onClick = onToggle)
            .padding(start = 16.dp, end = 12.dp),
    ) {
        Text(title, color = ink.quiet, fontSize = sidebar.labelSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Icon(painterResource(R.drawable.expand_more), contentDescription = null, tint = ink.quiet, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn.value })
    }
}

@Composable
private fun SideAccount(sidebar: SkinSidebar, ink: SideInk, modifier: Modifier, onTap: () -> Unit) {
    val name by rememberPreference(AccountNameKey, "")
    val picture by rememberPreference(ProfilePicUriKey, "")
    Box(modifier) {
        SideRow(lit = false, words = name.ifBlank { stringResource(R.string.settings) }, sidebar, ink, onTap) {
            val size: Dp = sidebar.iconSize + 8.dp
            if (picture.isBlank()) {
                Icon(painterResource(R.drawable.settings), contentDescription = null, tint = ink.pictures, modifier = Modifier.size(sidebar.iconSize))
            } else {
                AsyncImage(
                    model = if ("://" in picture) picture else "file://$picture",
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
                )
            }
        }
    }
}

private val NeverLit: () -> Float = { 0f }

// where the button that folds it away sits, the bar at the top comes out of the same spot
internal val SideButtonSize = 44.dp
internal val SideButtonTop = 8.dp
internal val SideButtonEnd = 15.dp
private val SideGround = com.mochyy.mochymusic.modules.skin.SkinColor.Fixed(Color(0xFF141416))
