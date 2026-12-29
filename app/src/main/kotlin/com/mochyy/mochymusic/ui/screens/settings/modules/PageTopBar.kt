// a module page's own top: the big title, the way back and round pieces of glass with its actions, scrolling away or holding still over the page

package com.mochyy.mochymusic.ui.screens.settings.modules

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.mochyy.mochymusic.LocalDatabase
import com.mochyy.mochymusic.R
import com.mochyy.mochymusic.constants.ProfilePicUriKey
import com.mochyy.mochymusic.db.MusicDatabase
import com.mochyy.mochymusic.module.catalog.ArtistItem
import com.mochyy.mochymusic.modules.skin.PageBlock
import com.mochyy.mochymusic.modules.skin.SheetKind
import com.mochyy.mochymusic.ui.component.GlassState
import com.mochyy.mochymusic.ui.component.LocalMenuState
import com.mochyy.mochymusic.ui.component.LookGlassButton
import com.mochyy.mochymusic.ui.component.MenuState
import com.mochyy.mochymusic.ui.menu.AlbumMenu
import com.mochyy.mochymusic.ui.menu.ArtistMenu
import com.mochyy.mochymusic.ui.menu.PlaylistMenu
import com.mochyy.mochymusic.ui.menu.YouTubeArtistMenu
import com.mochyy.mochymusic.ui.menu.YouTubePlaylistMenu
import com.mochyy.mochymusic.ui.theme.CircleShape
import com.mochyy.mochymusic.ui.theme.InterFontFamily
import com.mochyy.mochymusic.ui.theme.lookIcon
import com.mochyy.mochymusic.utils.rememberPreference
import com.mochyy.mochymusic.viewmodels.HomeViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [held] is the copy that stays over the page: its title is the small one that shows once the big one has gone */
@Composable
internal fun PageFloatingBarBlock(block: PageBlock.FloatingBar, page: PageContext, under: GlassState? = page.under, held: Boolean = false) {
    val title = block.title?.let { page.subject.fill(it, page.entry.values) }?.takeIf { it.isNotBlank() }
    // the buttons live over the page, so in the page itself only the title is left, under the room they stand in
    if (block.pinned && !held) {
        PageBigTitle(block, page, title, Modifier.fillMaxWidth().padding(top = 6.dp + if (block.under) block.buttons + 10.dp else 0.dp, bottom = 6.dp))
        return
    }
    if (!block.under) {
        PageBarRow(block, page, under) {
            if (title != null && !held) PageBigTitle(block, page, title, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center) {
            if (held && title != null) PageSmallTitle(title, block, page)
            PageBarRow(block, page, under) { Spacer(Modifier.weight(1f)) }
        }
        if (!held) PageBigTitle(block, page, title, Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp))
    }
}

@Composable
private fun PageBarRow(
    block: PageBlock.FloatingBar,
    page: PageContext,
    under: GlassState?,
    middle: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .reachRight(block.reach)
            .fillMaxWidth()
            .then(if (block.line) Modifier.drawBehind { drawLine(BarLine, Offset(0f, size.height), Offset(size.width, size.height), 0.6.dp.toPx()) } else Modifier)
            .padding(top = 6.dp, bottom = if (block.line) 10.dp else block.foot),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (block.groups.size > 1) 12.dp else 10.dp),
    ) {
        if (block.showBack) {
            LookGlassButton(under, Modifier.offset(x = -block.reach).size(block.buttons), onClick = { page.navController.navigateUp() }) {
                Icon(lookIcon(R.drawable.arrow_back), contentDescription = stringResource(R.string.back_button_desc), tint = Color.White, modifier = Modifier.size(block.buttons / 2))
            }
        }
        middle()
        block.groups.forEach { group ->
            val glass = group.filter { it != "profile" }
            if (glass.isNotEmpty()) PageBarGroup(glass, block, page, under)
        }
        if ("profile" in block.actions) ProfileAvatarButton(onClick = { page.navController.navigate("mochy_settings") })
    }
}

/** one piece of glass: a circle for a single action, a pill for more */
@Composable
private fun PageBarGroup(actions: List<String>, block: PageBlock.FloatingBar, page: PageContext, under: GlassState?) {
    val run = rememberBarActions(page)
    val known = remember(actions) { actions.mapNotNull { action -> iconOf(action)?.let { action to it } } }
    if (known.size == 1) {
        val (action, icon) = known.first()
        LookGlassButton(under, Modifier.size(block.buttons), active = action.isOn(page), onClick = { run(action) }) {
            Icon(lookIcon(icon), contentDescription = action, tint = Color.White, modifier = Modifier.size(block.buttons * IconShare))
        }
        return
    }
    if (known.isEmpty()) return
    LookGlassButton(under, Modifier.height(block.buttons), growsMenus = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            known.forEach { (action, icon) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = block.buttons * SlotShare, height = block.buttons)
                        .clickable(interactionSource = null, indication = null) { run(action) },
                ) {
                    if (action.isOn(page)) Box(Modifier.size(block.buttons * 0.8f).background(Color.White.copy(alpha = 0.2f), CircleShape))
                    Icon(lookIcon(icon), contentDescription = action, tint = Color.White, modifier = Modifier.size(block.buttons * IconShare))
                }
            }
        }
    }
}

@Composable
private fun PageBigTitle(block: PageBlock.FloatingBar, page: PageContext, title: String?, modifier: Modifier) {
    Text(
        text = title.orEmpty(),
        fontFamily = InterFontFamily,
        fontWeight = if (block.under || block.groups.size > 1 || block.reach > 0.dp) FontWeight.Bold else FontWeight.ExtraBold,
        fontSize = block.titleSize.sp,
        letterSpacing = block.titleSpacing.sp,
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.pullTitle(page.pull),
    )
}

// fades in between the buttons as the big title slides under them
@Composable
private fun PageSmallTitle(title: String, block: PageBlock.FloatingBar, page: PageContext) {
    val list = page.list ?: return
    Text(
        text = title,
        fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White,
        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = block.buttons * (block.actions.size * SlotShare + 0.6f))
            .graphicsLayer {
                val gone = if (list.firstVisibleItemIndex > 0) 1f else ((list.firstVisibleItemScrollOffset - 26.dp.toPx()) / 18.dp.toPx()).coerceIn(0f, 1f)
                alpha = gone
                translationY = (1f - gone) * 8.dp.toPx()
            },
    )
}

private fun String.isOn(page: PageContext): Boolean =
    (this == "search" && page.subjectSearchOpen) || (this == "sort" && page.subjectSort != SubjectSort.Default)

@DrawableRes
private fun iconOf(action: String): Int? = when (action) {
    "settings" -> R.drawable.settings
    "history" -> R.drawable.music_history
    "search" -> R.drawable.search_outline
    "sort" -> R.drawable.sort_lines
    "share" -> R.drawable.share
    "more" -> R.drawable.more_vert
    "createplaylist" -> R.drawable.add
    "newplaylist" -> R.drawable.playlist_add
    "addmusic" -> R.drawable.add
    else -> null
}

@Composable
private fun rememberBarActions(page: PageContext): (String) -> Unit {
    val context = LocalContext.current
    val menus = LocalMenuState.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    return { action ->
        when (action) {
            "settings" -> page.navController.navigate("mochy_settings")
            "history" -> page.navController.navigate("history")
            "createplaylist", "newplaylist" -> page.onRequestSheet(SheetKind.CreatePlaylist)
            "addmusic" -> page.library?.run(LibraryTool.AddMusic)
            "search" -> if (page.subject.hasSongs) page.onToggleSubjectSearch() else page.navController.navigate("search_input")
            "sort" -> openSortMenu(page, menus)
            "share" -> shareSubjectLink(context, page.subject)
            "more" -> if (page.library != null) openLibraryMenu(page, page.library, menus) else openSubjectMoreMenu(page, menus, database, scope)
        }
    }
}

private val PageSubject.hasSongs: Boolean
    get() = songs.isNotEmpty() || albumEntity != null || playlistEntity != null || onlinePlaylist != null

@Composable
private fun ProfileAvatarButton(onClick: () -> Unit) {
    val homeVm: HomeViewModel = hiltViewModel()
    val accountImg by homeVm.accountImageUrl.collectAsState()
    val profilePicUri by rememberPreference(ProfilePicUriKey, "")
    val url = remember(profilePicUri, accountImg) {
        profilePicUri.takeIf { it.isNotBlank() }?.let { if (it.contains("://")) it else "file://$it" } ?: accountImg
    }
    val req = rememberBoundedImageRequest(url, 128)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick),
    ) {
        if (req != null) {
            AsyncImage(
                model = req,
                contentDescription = stringResource(R.string.page_label_profile),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(painterResource(R.drawable.person), contentDescription = stringResource(R.string.page_label_profile), tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

private fun shareSubjectLink(context: android.content.Context, subject: PageSubject) {
    val url = subject.onlinePlaylist?.shareLink?.takeIf { it.isNotBlank() }
        ?: subject.albumEntity?.album?.playlistId?.let { "https://music.youtube.com/playlist?list=$it" }
        ?: subject.artist?.id?.let { "https://music.youtube.com/channel/$it" }
        ?: return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

private fun openSubjectMoreMenu(page: PageContext, menus: MenuState, database: MusicDatabase, scope: CoroutineScope) {
    val subject = page.subject
    when {
        subject.albumEntity != null -> menus.show {
            AlbumMenu(originalAlbum = subject.albumEntity, navController = page.navController, onDismiss = menus::dismiss)
        }
        subject.playlistEntity != null -> menus.show {
            PlaylistMenu(playlist = subject.playlistEntity, coroutineScope = scope, onDismiss = menus::dismiss, navController = page.navController)
        }
        subject.onlinePlaylist != null -> menus.show {
            YouTubePlaylistMenu(playlist = subject.onlinePlaylist, coroutineScope = scope, onDismiss = menus::dismiss)
        }
        subject.artist != null -> {
            val artistId = subject.artist.id
            scope.launch {
                val entity = withContext(Dispatchers.IO) { database.artist(artistId).firstOrNull() }
                if (entity != null) {
                    menus.show { ArtistMenu(originalArtist = entity, coroutineScope = scope, onDismiss = menus::dismiss) }
                } else {
                    val item = ArtistItem(id = artistId, title = subject.artist.name, thumbnail = subject.cover)
                    menus.show { YouTubeArtistMenu(artist = item, onDismiss = menus::dismiss) }
                }
            }
        }
    }
}

private val BarLine = Color.White.copy(alpha = 0.14f)
private const val SlotShare = 1.17f
private const val IconShare = 0.47f
